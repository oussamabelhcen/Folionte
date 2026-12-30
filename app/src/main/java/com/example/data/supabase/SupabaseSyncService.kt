package com.example.data.supabase

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.backup.WorkspaceBackupManager
import com.example.data.model.BackupParseResult
import com.example.data.model.BackupRestoreMode
import com.example.data.model.UserPreferencesSnapshot
import com.example.data.repository.FolioRepository
import org.json.JSONArray
import org.json.JSONObject

enum class CloudSyncStatus {
    LOCAL_ONLY,
    SYNCING,
    SYNCED,
    OFFLINE,
    ERROR
}

data class SyncOutcome(
    val status: CloudSyncStatus,
    val message: String,
    val refreshedSession: SupabaseSession? = null,
    val syncedAtMillis: Long? = null
)

/**
 * Offline-first sync orchestrator between Room local storage and Supabase tables
 * (`notes`, `tasks`, `mind_maps`). Never loses local data when offline or unconfigured.
 */
class SupabaseSyncService(
    private val context: Context,
    private val supabaseClient: SupabaseClient,
    private val repository: FolioRepository
) {
    val isSupabaseConfigured: Boolean
        get() = supabaseClient.isConfigured

    fun isNetworkOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun syncWorkspace(session: SupabaseSession?): SyncOutcome {
        if (!supabaseClient.isConfigured || session == null) {
            return SyncOutcome(CloudSyncStatus.LOCAL_ONLY, "Running in Local Only mode")
        }
        if (!isNetworkOnline()) {
            return SyncOutcome(CloudSyncStatus.OFFLINE, "Offline — changes stay saved locally")
        }

        var activeSession: SupabaseSession = session
        val localSnapshot = repository.buildFullBackupSnapshot(UserPreferencesSnapshot())
        val localJson = JSONObject(WorkspaceBackupManager.encodeToJson(localSnapshot))

        val notesRows = wrapRowsForTable(localJson.optJSONArray("notes") ?: JSONArray(), activeSession.userId)
        val tasksRows = wrapRowsForTable(
            items = localJson.optJSONArray("tasks") ?: JSONArray(),
            userId = activeSession.userId,
            includeRepeatColumn = true
        )
        val mindMapRows = wrapRowsForTable(localJson.optJSONArray("mindMapBoards") ?: JSONArray(), activeSession.userId)

        // Push local records (auto-refresh token once on 401)
        val pushNotes = pushWithRefresh("notes", notesRows, activeSession) { refreshed -> activeSession = refreshed }
        if (pushNotes is SupabaseResult.Error) {
            return SyncOutcome(CloudSyncStatus.ERROR, pushNotes.message)
        }
        val pushTasks = pushWithRefresh("tasks", tasksRows, activeSession) { refreshed -> activeSession = refreshed }
        if (pushTasks is SupabaseResult.Error) {
            return SyncOutcome(CloudSyncStatus.ERROR, pushTasks.message)
        }
        val pushMaps = pushWithRefresh("mind_maps", mindMapRows, activeSession) { refreshed -> activeSession = refreshed }
        if (pushMaps is SupabaseResult.Error) {
            return SyncOutcome(CloudSyncStatus.ERROR, pushMaps.message)
        }

        // Pull remote records and merge into Room (newer updatedAt wins)
        val remoteNotes = supabaseClient.fetchTableRows("notes", activeSession.accessToken, activeSession.userId)
        if (remoteNotes is SupabaseResult.Error) {
            return SyncOutcome(CloudSyncStatus.ERROR, remoteNotes.message)
        }
        val remoteTasks = supabaseClient.fetchTableRows("tasks", activeSession.accessToken, activeSession.userId)
        if (remoteTasks is SupabaseResult.Error) {
            return SyncOutcome(CloudSyncStatus.ERROR, remoteTasks.message)
        }
        val remoteMaps = supabaseClient.fetchTableRows("mind_maps", activeSession.accessToken, activeSession.userId)
        if (remoteMaps is SupabaseResult.Error) {
            return SyncOutcome(CloudSyncStatus.ERROR, remoteMaps.message)
        }

        val remoteEnvelope = JSONObject().apply {
            put("schemaVersion", 1)
            put("notes", unwrapPayloadArray((remoteNotes as SupabaseResult.Success).data))
            put("tasks", unwrapPayloadArray((remoteTasks as SupabaseResult.Success).data))
            put("mindMapBoards", unwrapPayloadArray((remoteMaps as SupabaseResult.Success).data))
            put("customTemplates", JSONArray())
        }

        when (val parsed = WorkspaceBackupManager.parseAndValidate(remoteEnvelope.toString())) {
            is BackupParseResult.Success -> {
                repository.restoreBackup(parsed.data, BackupRestoreMode.MERGE)
            }
            is BackupParseResult.Error -> {
                return SyncOutcome(CloudSyncStatus.ERROR, parsed.message)
            }
        }

        val now = System.currentTimeMillis()
        return SyncOutcome(
            status = CloudSyncStatus.SYNCED,
            message = "Synced with Supabase cloud",
            refreshedSession = activeSession,
            syncedAtMillis = now
        )
    }

    private suspend fun pushWithRefresh(
        table: String,
        rows: JSONArray,
        session: SupabaseSession,
        onRefreshed: (SupabaseSession) -> Unit
    ): SupabaseResult<Unit> {
        val first = supabaseClient.upsertTableRows(table, session.accessToken, rows)
        if (first is SupabaseResult.Error && first.httpCode == 401 && session.refreshToken.isNotBlank()) {
            val refreshed = supabaseClient.refreshSession(session.refreshToken, session.email)
            if (refreshed is SupabaseResult.Success) {
                onRefreshed(refreshed.data)
                return supabaseClient.upsertTableRows(table, refreshed.data.accessToken, rows)
            }
        }
        return first
    }

    private fun wrapRowsForTable(
        items: JSONArray,
        userId: String,
        includeRepeatColumn: Boolean = false
    ): JSONArray {
        val result = JSONArray()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isBlank()) continue
            val row = JSONObject().apply {
                put("id", id)
                put("user_id", userId)
                put("updated_at", item.optLong("updatedAt", System.currentTimeMillis()))
                if (includeRepeatColumn) {
                    put("repeat", item.optString("repeat", "none").ifBlank { "none" })
                }
                put("payload", item)
            }
            result.put(row)
        }
        return result
    }

    private fun unwrapPayloadArray(rows: JSONArray): JSONArray {
        val result = JSONArray()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val payload = row.optJSONObject("payload")
                ?: row.optString("payload").takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: row
            if (row !== payload && (!payload.has("repeat") || payload.isNull("repeat")) && row.has("repeat") && !row.isNull("repeat")) {
                val topRepeat = row.optString("repeat").takeIf { it.isNotBlank() }
                if (topRepeat != null) {
                    payload.put("repeat", topRepeat)
                }
            }
            result.put(payload)
        }
        return result
    }
}
