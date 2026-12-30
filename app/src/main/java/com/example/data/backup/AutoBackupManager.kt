package com.example.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.model.AutoBackupFileInfo
import com.example.data.model.BackupParseResult
import com.example.data.model.WorkspaceBackupData
import com.example.data.repository.FolioRepository
import com.example.data.repository.ThemePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale

data class AutoBackupScanResult(
    val files: List<AutoBackupFileInfo> = emptyList(),
    val latestValidBackup: WorkspaceBackupData? = null,
    val latestValidFileName: String? = null,
    val errorMessage: String? = null
)

sealed interface AutoBackupWriteResult {
    data class Written(val timestampMillis: Long, val fileName: String) : AutoBackupWriteResult
    data object SkippedEmptyDatabase : AutoBackupWriteResult
    data object SkippedUnchanged : AutoBackupWriteResult
    data object SkippedNoFolder : AutoBackupWriteResult
    data class Error(val message: String) : AutoBackupWriteResult
}

/**
 * Automatic local-folder JSON backup manager using Android Storage Access Framework (SAF).
 * - Persists read/write tree URI permission across restarts.
 * - Never overwrites backups when the local database is empty.
 * - Writes safely via temp file + rename (with partial-file cleanup on failure).
 * - Retains only the last 3 backup files.
 * - Uses java.util.Calendar exclusively (minSdk 24 compatible).
 */
object AutoBackupManager {

    private const val MAX_BACKUPS_TO_KEEP = 3
    private const val MAX_BACKUP_READ_BYTES = 15 * 1024 * 1024 // 15 MB safety cap
    private const val BACKUP_PREFIX = "workspace-backup-"
    private const val JSON_SUFFIX = ".json"
    private const val TMP_SUFFIX = ".tmp"
    private const val MIME_JSON = "application/json"
    private const val MIME_TEMP = "application/octet-stream"

    private val backupMutex = Mutex()

    @Volatile
    private var lastWrittenHash: String? = null

    @Volatile
    private var lastWrittenFolderUri: String? = null

    fun takePersistableFolderPermission(
        context: Context,
        newTreeUri: Uri,
        previousTreeUriString: String?
    ): Result<String> = runCatching {
        val resolver = context.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(newTreeUri, flags)

        if (!previousTreeUriString.isNullOrBlank() && previousTreeUriString != newTreeUri.toString()) {
            runCatching {
                resolver.releasePersistableUriPermission(Uri.parse(previousTreeUriString), flags)
            }
        }

        // Invalidate cached hash when switching folders so the new folder gets an initial write
        if (previousTreeUriString != newTreeUri.toString()) {
            lastWrittenHash = null
            lastWrittenFolderUri = null
        }

        resolveFolderDisplayName(context, newTreeUri)
    }

    fun hasPersistedFolderPermission(context: Context, treeUri: Uri): Boolean {
        val target = treeUri.toString()
        return context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri.toString() == target && perm.isReadPermission && perm.isWritePermission
        }
    }

    fun resolveFolderDisplayName(context: Context, treeUri: Uri): String {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!treeDocId.isNullOrBlank()) {
            val cleanedPath = treeDocId.substringAfter(':', treeDocId).trim('/')
            if (cleanedPath.isNotEmpty()) {
                return cleanedPath
            }
            val docUri = runCatching {
                DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            }.getOrNull()
            if (docUri != null) {
                val displayName = querySingleDisplayName(context.contentResolver, docUri)
                if (!displayName.isNullOrBlank()) return displayName
            }
        }
        return treeUri.lastPathSegment?.substringAfter(':')?.trim('/')?.ifBlank { null }
            ?: "Selected folder"
    }

    suspend fun backupIfConfigured(
        context: Context,
        repository: FolioRepository,
        preferences: ThemePreferencesRepository,
        forceWrite: Boolean = false
    ): AutoBackupWriteResult = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            val folderUriStr = preferences.getAutoBackupFolderUriOnce()
            if (folderUriStr.isNullOrBlank()) {
                return@withLock AutoBackupWriteResult.SkippedNoFolder
            }

            val treeUri = runCatching { Uri.parse(folderUriStr) }.getOrNull()
            if (treeUri == null) {
                val msg = "Invalid backup folder URI"
                preferences.recordAutoBackupError(msg)
                return@withLock AutoBackupWriteResult.Error(msg)
            }

            if (!hasPersistedFolderPermission(context, treeUri)) {
                val msg = "Backup folder access was revoked. Please choose a folder again."
                preferences.recordAutoBackupError(msg)
                return@withLock AutoBackupWriteResult.Error(msg)
            }

            try {
                val prefsSnapshot = preferences.getSnapshotOnce()
                val snapshot = repository.buildFullBackupSnapshot(prefsSnapshot)

                // Guard: never overwrite backups with an empty database
                if (snapshot.isEmptyWorkspace()) {
                    return@withLock AutoBackupWriteResult.SkippedEmptyDatabase
                }

                val payloadHash = computeDeterministicHash(snapshot)
                val resolver = context.contentResolver
                val existingBackups = listBackupFiles(resolver, treeUri)

                if (!forceWrite &&
                    existingBackups.isNotEmpty() &&
                    lastWrittenFolderUri == folderUriStr &&
                    lastWrittenHash == payloadHash
                ) {
                    return@withLock AutoBackupWriteResult.SkippedUnchanged
                }

                val jsonPayload = WorkspaceBackupManager.encodeToJson(snapshot)
                val payloadBytes = jsonPayload.toByteArray(Charsets.UTF_8)
                val finalFileName = buildUniqueBackupFileName(
                    timestampMillis = snapshot.exportedAt,
                    existingNames = existingBackups.map { it.displayName }.toSet()
                )

                val writtenName = writeSafelyToTree(
                    resolver = resolver,
                    treeUri = treeUri,
                    finalFileName = finalFileName,
                    payloadBytes = payloadBytes
                )

                // Clean up any leftover temp files and prune older backups beyond last 3
                cleanupStaleTempFiles(resolver, treeUri)
                pruneOldBackups(resolver, treeUri, keepCount = MAX_BACKUPS_TO_KEEP)

                lastWrittenHash = payloadHash
                lastWrittenFolderUri = folderUriStr

                val now = System.currentTimeMillis()
                preferences.recordAutoBackupSuccess(now)
                AutoBackupWriteResult.Written(timestampMillis = now, fileName = writtenName)
            } catch (e: Exception) {
                val message = e.message?.takeIf { it.isNotBlank() } ?: "Could not write backup file"
                preferences.recordAutoBackupError(message)
                AutoBackupWriteResult.Error(message)
            }
        }
    }

    suspend fun scanFolderForBackups(
        context: Context,
        treeUri: Uri
    ): AutoBackupScanResult = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            try {
                val resolver = context.contentResolver
                val files = listBackupFiles(resolver, treeUri)
                if (files.isEmpty()) {
                    return@withLock AutoBackupScanResult(files = emptyList())
                }

                var firstError: String? = null
                for (file in files) {
                    when (val parsed = readAndParseFileInternal(resolver, Uri.parse(file.uriString))) {
                        is BackupParseResult.Success -> {
                            return@withLock AutoBackupScanResult(
                                files = files,
                                latestValidBackup = parsed.data,
                                latestValidFileName = file.displayName
                            )
                        }
                        is BackupParseResult.Error -> {
                            if (firstError == null) firstError = parsed.message
                        }
                    }
                }

                AutoBackupScanResult(
                    files = files,
                    errorMessage = firstError ?: "No valid backup files found in folder"
                )
            } catch (e: Exception) {
                AutoBackupScanResult(
                    errorMessage = e.message?.takeIf { it.isNotBlank() } ?: "Could not read backup folder"
                )
            }
        }
    }

    suspend fun readAndParseBackupFile(
        context: Context,
        fileUri: Uri
    ): BackupParseResult = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            readAndParseFileInternal(context.contentResolver, fileUri)
        }
    }

    fun markHashAfterRestore(backup: WorkspaceBackupData, folderUriString: String?) {
        if (!folderUriString.isNullOrBlank()) {
            lastWrittenHash = computeDeterministicHash(backup)
            lastWrittenFolderUri = folderUriString
        }
    }

    private fun readAndParseFileInternal(
        resolver: ContentResolver,
        fileUri: Uri
    ): BackupParseResult {
        return try {
            val rawBytes = resolver.openInputStream(fileUri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BACKUP_READ_BYTES) {
                        return BackupParseResult.Error("Backup file exceeds maximum supported size.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: return BackupParseResult.Error("Could not open backup file.")

            WorkspaceBackupManager.parseAndValidate(String(rawBytes, Charsets.UTF_8))
        } catch (e: Exception) {
            BackupParseResult.Error("Could not read backup file: ${e.message ?: "unexpected error"}")
        }
    }

    private fun writeSafelyToTree(
        resolver: ContentResolver,
        treeUri: Uri,
        finalFileName: String,
        payloadBytes: ByteArray
    ): String {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val tempFileName = finalFileName.removeSuffix(JSON_SUFFIX) + TMP_SUFFIX

        // Step 1: Write completely to a temporary file first so an interrupted write never corrupts backups
        val tempUri = DocumentsContract.createDocument(resolver, parentDocUri, MIME_TEMP, tempFileName)
        if (tempUri != null) {
            try {
                writeAllBytesAndSync(resolver, tempUri, payloadBytes)
                val renamedUri = runCatching {
                    DocumentsContract.renameDocument(resolver, tempUri, finalFileName)
                }.getOrNull()
                if (renamedUri != null) {
                    val actualName = querySingleDisplayName(resolver, renamedUri) ?: finalFileName
                    if (actualName.endsWith(JSON_SUFFIX, ignoreCase = true)) {
                        return actualName
                    }
                    // Some providers append an extra extension when renaming from octet-stream; fall back cleanly
                    runCatching { DocumentsContract.deleteDocument(resolver, renamedUri) }
                } else {
                    runCatching { DocumentsContract.deleteDocument(resolver, tempUri) }
                }
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, tempUri) }
                throw e
            }
        }

        // Step 2: Provider fallback when renameDocument isn't supported — create final file and delete on failure
        val finalUri = DocumentsContract.createDocument(resolver, parentDocUri, MIME_JSON, finalFileName)
            ?: throw IllegalStateException("Unable to create backup file in selected folder")
        try {
            writeAllBytesAndSync(resolver, finalUri, payloadBytes)
            return querySingleDisplayName(resolver, finalUri) ?: finalFileName
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, finalUri) }
            throw e
        }
    }

    private fun writeAllBytesAndSync(
        resolver: ContentResolver,
        docUri: Uri,
        payloadBytes: ByteArray
    ) {
        val pfd = runCatching { resolver.openFileDescriptor(docUri, "wt") }.getOrNull()
            ?: runCatching { resolver.openFileDescriptor(docUri, "w") }.getOrNull()
        if (pfd != null) {
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { fos ->
                    fos.write(payloadBytes)
                    fos.flush()
                    runCatching { descriptor.fileDescriptor.sync() }
                }
            }
        } else {
            val stream = resolver.openOutputStream(docUri, "wt")
                ?: resolver.openOutputStream(docUri)
                ?: throw IllegalStateException("Unable to open output stream for backup file")
            stream.use { out ->
                out.write(payloadBytes)
                out.flush()
            }
        }
    }

    private fun listBackupFiles(
        resolver: ContentResolver,
        treeUri: Uri
    ): List<AutoBackupFileInfo> {
        val children = queryChildDocuments(resolver, treeUri)
        val managedBackups = children.filter { child ->
            !child.isDirectory &&
                child.displayName.startsWith(BACKUP_PREFIX, ignoreCase = true) &&
                child.displayName.endsWith(JSON_SUFFIX, ignoreCase = true) &&
                !child.displayName.endsWith(TMP_SUFFIX, ignoreCase = true)
        }
        val candidates = if (managedBackups.isNotEmpty()) {
            managedBackups
        } else {
            // Also recognize any manually exported .json backup file when scanning a folder for restore
            children.filter { child ->
                !child.isDirectory &&
                    child.displayName.endsWith(JSON_SUFFIX, ignoreCase = true) &&
                    !child.displayName.endsWith(TMP_SUFFIX, ignoreCase = true)
            }
        }
        return candidates
            .sortedWith(
                compareByDescending<ChildDoc> { it.lastModified }
                    .thenByDescending { it.displayName }
            )
            .map { doc ->
                AutoBackupFileInfo(
                    uriString = doc.uri.toString(),
                    displayName = doc.displayName,
                    lastModifiedMillis = doc.lastModified
                )
            }
    }

    private fun pruneOldBackups(
        resolver: ContentResolver,
        treeUri: Uri,
        keepCount: Int
    ) {
        val managedBackups = queryChildDocuments(resolver, treeUri)
            .filter { child ->
                !child.isDirectory &&
                    child.displayName.startsWith(BACKUP_PREFIX, ignoreCase = true) &&
                    child.displayName.endsWith(JSON_SUFFIX, ignoreCase = true) &&
                    !child.displayName.endsWith(TMP_SUFFIX, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<ChildDoc> { it.lastModified }
                    .thenByDescending { it.displayName }
            )

        if (managedBackups.size > keepCount) {
            managedBackups.drop(keepCount).forEach { oldFile ->
                runCatching { DocumentsContract.deleteDocument(resolver, oldFile.uri) }
            }
        }
    }

    private fun cleanupStaleTempFiles(resolver: ContentResolver, treeUri: Uri) {
        val staleTemps = queryChildDocuments(resolver, treeUri).filter { child ->
            !child.isDirectory &&
                child.displayName.startsWith(BACKUP_PREFIX, ignoreCase = true) &&
                child.displayName.endsWith(TMP_SUFFIX, ignoreCase = true)
        }
        staleTemps.forEach { tmp ->
            runCatching { DocumentsContract.deleteDocument(resolver, tmp.uri) }
        }
    }

    private data class ChildDoc(
        val uri: Uri,
        val displayName: String,
        val lastModified: Long,
        val isDirectory: Boolean
    )

    private fun queryChildDocuments(resolver: ContentResolver, treeUri: Uri): List<ChildDoc> {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val results = mutableListOf<ChildDoc>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                if (docId.isNullOrBlank() || name.isNullOrBlank()) continue
                val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                results.add(
                    ChildDoc(
                        uri = docUri,
                        displayName = name,
                        lastModified = modified,
                        isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    )
                )
            }
        }
        return results
    }

    private fun querySingleDisplayName(resolver: ContentResolver, docUri: Uri): String? {
        return runCatching {
            resolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun buildUniqueBackupFileName(
        timestampMillis: Long,
        existingNames: Set<String>
    ): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val base = String.format(
            Locale.US,
            "%s%04d-%02d-%02d-%02d%02d%02d",
            BACKUP_PREFIX,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            cal.get(Calendar.SECOND)
        )
        var candidate = "$base$JSON_SUFFIX"
        var suffix = 1
        while (candidate in existingNames) {
            candidate = "$base-$suffix$JSON_SUFFIX"
            suffix++
        }
        return candidate
    }

    private fun computeDeterministicHash(snapshot: WorkspaceBackupData): String {
        val normalized = WorkspaceBackupManager.encodeToJson(snapshot.copy(exportedAt = 0L))
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun WorkspaceBackupData.isEmptyWorkspace(): Boolean {
        return notes.isEmpty() &&
            tasks.isEmpty() &&
            mindMapBoards.isEmpty() &&
            customTemplates.isEmpty()
    }
}
