package com.example.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppStrings

enum class VoiceInputLanguage(
    val localeTag: String,
    val nativeLabel: String,
    val shortBadge: String
) {
    AR_MA("ar-MA", "العربية (المغرب)", "AR-MA"),
    FR_FR("fr-FR", "Français (France)", "FR"),
    EN_US("en-US", "English (US)", "EN");

    companion object {
        fun fromTag(tag: String?): VoiceInputLanguage? {
            if (tag.isNullOrBlank()) return null
            return entries.find { it.localeTag.equals(tag.trim(), ignoreCase = true) }
        }

        fun resolve(savedTag: String?, appLanguage: AppLanguage): VoiceInputLanguage {
            return fromTag(savedTag) ?: when (appLanguage) {
                AppLanguage.AR -> AR_MA
                AppLanguage.FR -> FR_FR
                AppLanguage.EN -> EN_US
            }
        }
    }
}

object VoiceInputHelper {

    fun isSpeechRecognitionAvailable(context: Context): Boolean {
        val probe = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        return probe.resolveActivity(context.packageManager) != null
    }

    fun buildRecognizerIntent(
        strings: AppStrings,
        voiceLanguage: VoiceInputLanguage
    ): Intent {
        val localeTag = voiceLanguage.localeTag
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, strings.voiceInputPrompt)
        }
    }

    fun extractRecognizedText(resultCode: Int, data: Intent?): String? {
        if (resultCode != Activity.RESULT_OK) return null
        return data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /**
     * Appends recognized speech to existing text without replacing it, inserting a separating
     * space only when needed.
     */
    fun appendSpokenText(existing: String, spoken: String): String {
        val cleaned = spoken.trim()
        if (cleaned.isEmpty()) return existing
        if (existing.isBlank()) return cleaned
        return if (existing.last().isWhitespace()) {
            existing + cleaned
        } else {
            "$existing $cleaned"
        }
    }
}

@Composable
fun rememberVoiceInputLauncher(
    strings: AppStrings,
    voiceLanguage: VoiceInputLanguage,
    onTextRecognized: (String) -> Unit,
    onUnavailable: () -> Unit,
    onNoMatch: () -> Unit
): () -> Unit {
    val context = LocalContext.current
    val latestStrings by rememberUpdatedState(strings)
    val latestVoiceLanguage by rememberUpdatedState(voiceLanguage)
    val latestOnText by rememberUpdatedState(onTextRecognized)
    val latestOnUnavailable by rememberUpdatedState(onUnavailable)
    val latestOnNoMatch by rememberUpdatedState(onNoMatch)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = VoiceInputHelper.extractRecognizedText(result.resultCode, result.data)
            if (spoken != null) {
                latestOnText(spoken)
            } else {
                latestOnNoMatch()
            }
        }
    }

    return {
        if (!VoiceInputHelper.isSpeechRecognitionAvailable(context)) {
            latestOnUnavailable()
        } else {
            try {
                launcher.launch(
                    VoiceInputHelper.buildRecognizerIntent(
                        strings = latestStrings,
                        voiceLanguage = latestVoiceLanguage
                    )
                )
            } catch (_: ActivityNotFoundException) {
                latestOnUnavailable()
            } catch (_: SecurityException) {
                latestOnUnavailable()
            }
        }
    }
}
