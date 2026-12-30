package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsForLanguage

private val FolioLightColorScheme = lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = PaperSurface,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = CoralSecondaryLight,
    onSecondary = PaperSurface,
    secondaryContainer = CoralContainerLight,
    onSecondaryContainer = OnCoralContainerLight,
    tertiary = SageTertiaryLight,
    onTertiary = PaperSurface,
    tertiaryContainer = SageContainerLight,
    onTertiaryContainer = OnSageContainerLight,
    background = PaperBackground,
    onBackground = InkPrimary,
    surface = PaperSurface,
    onSurface = InkPrimary,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLow = PaperSurfaceContainer,
    surfaceContainer = PaperSurfaceVariant,
    outline = InkOutline,
    outlineVariant = InkOutlineVariant,
    error = CoralSecondaryLight,
    onError = PaperSurface
)

private val FolioDarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = ObsidianBackground,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = CoralSecondaryDark,
    onSecondary = ObsidianBackground,
    secondaryContainer = CoralContainerDark,
    onSecondaryContainer = OnCoralContainerDark,
    tertiary = SageTertiaryDark,
    onTertiary = ObsidianBackground,
    tertiaryContainer = SageContainerDark,
    onTertiaryContainer = OnSageContainerDark,
    background = ObsidianBackground,
    onBackground = ChalkPrimary,
    surface = ObsidianSurface,
    onSurface = ChalkPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ChalkSecondary,
    surfaceContainerLow = ObsidianSurfaceContainer,
    surfaceContainer = ObsidianSurfaceVariant,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = CoralSecondaryDark,
    onError = ObsidianBackground
)

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val LocalFolioColors = staticCompositionLocalOf { LightExtendedColors }

object FolioThemeExtras {
    val colors: FolioExtendedColors
        @Composable get() = LocalFolioColors.current
}

@Composable
fun FolioTheme(
    darkTheme: Boolean,
    language: AppLanguage = AppLanguage.EN,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FolioDarkColorScheme else FolioLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val typography = if (language == AppLanguage.AR) ArabicFolioTypography else FolioTypography
    val strings = stringsForLanguage(language)

    CompositionLocalProvider(
        LocalFolioColors provides extendedColors,
        LocalLayoutDirection provides layoutDirection,
        LocalAppLanguage provides language,
        LocalAppStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = FolioShapes,
            content = content
        )
    }
}
