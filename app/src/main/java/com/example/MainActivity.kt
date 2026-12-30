package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.FolioDatabase
import com.example.data.repository.FolioRepository
import com.example.data.repository.ThemePreferencesRepository
import com.example.data.supabase.SupabaseClient
import com.example.data.supabase.SupabaseSyncService
import com.example.ui.FolioApp
import com.example.ui.FolioViewModel
import com.example.ui.theme.FolioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = FolioDatabase.getInstance(applicationContext)
        val repository = FolioRepository(
            noteDao = database.noteDao(),
            taskDao = database.taskDao(),
            mindMapDao = database.mindMapDao(),
            noteTemplateDao = database.noteTemplateDao()
        )
        val themePreferences = ThemePreferencesRepository(applicationContext)
        val supabaseClient = SupabaseClient()
        val supabaseSyncService = SupabaseSyncService(
            context = applicationContext,
            supabaseClient = supabaseClient,
            repository = repository
        )
        val viewModelFactory = FolioViewModel.provideFactory(
            repository = repository,
            themePreferences = themePreferences,
            supabaseClient = supabaseClient,
            supabaseSyncService = supabaseSyncService
        )

        setContent {
            val viewModel: FolioViewModel = viewModel(factory = viewModelFactory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = uiState.isDarkMode ?: systemDark

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            FolioTheme(
                darkTheme = isDark,
                language = uiState.language
            ) {
                FolioApp(
                    uiState = uiState,
                    isDarkTheme = isDark,
                    viewModel = viewModel
                )
            }
        }
    }
}
