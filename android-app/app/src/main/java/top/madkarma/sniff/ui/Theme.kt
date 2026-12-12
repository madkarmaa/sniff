package top.madkarma.sniff.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Tonal schemes of the launcher icon's green, #356859, from Material's color utilities.
private val BrandLightColors =
    lightColorScheme(
        primary = Color(0xFF116B57),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFA2F2D8),
        onPrimaryContainer = Color(0xFF005140),
        inversePrimary = Color(0xFF87D6BD),
        secondary = Color(0xFF4B635B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFCEE9DD),
        onSecondaryContainer = Color(0xFF344C43),
        tertiary = Color(0xFF416276),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFC4E7FF),
        onTertiaryContainer = Color(0xFF284B5E),
        background = Color(0xFFF5FBF6),
        onBackground = Color(0xFF171D1A),
        surface = Color(0xFFF5FBF6),
        onSurface = Color(0xFF171D1A),
        surfaceVariant = Color(0xFFDBE5DF),
        onSurfaceVariant = Color(0xFF3F4945),
        surfaceTint = Color(0xFF116B57),
        inverseSurface = Color(0xFF2B322F),
        inverseOnSurface = Color(0xFFECF2EE),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF93000A),
        outline = Color(0xFF6F7975),
        outlineVariant = Color(0xFFBFC9C3),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFF5FBF6),
        surfaceContainer = Color(0xFFE9EFEB),
        surfaceContainerHigh = Color(0xFFE3EAE5),
        surfaceContainerHighest = Color(0xFFDEE4E0),
        surfaceContainerLow = Color(0xFFEFF5F1),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFD5DBD7),
    )

private val BrandDarkColors =
    darkColorScheme(
        primary = Color(0xFF87D6BD),
        onPrimary = Color(0xFF00382C),
        primaryContainer = Color(0xFF005140),
        onPrimaryContainer = Color(0xFFA2F2D8),
        inversePrimary = Color(0xFF116B57),
        secondary = Color(0xFFB2CCC2),
        onSecondary = Color(0xFF1D352D),
        secondaryContainer = Color(0xFF344C43),
        onSecondaryContainer = Color(0xFFCEE9DD),
        tertiary = Color(0xFFA8CBE2),
        onTertiary = Color(0xFF0E3446),
        tertiaryContainer = Color(0xFF284B5E),
        onTertiaryContainer = Color(0xFFC4E7FF),
        background = Color(0xFF0F1512),
        onBackground = Color(0xFFDEE4E0),
        surface = Color(0xFF0F1512),
        onSurface = Color(0xFFDEE4E0),
        surfaceVariant = Color(0xFF3F4945),
        onSurfaceVariant = Color(0xFFBFC9C3),
        surfaceTint = Color(0xFF87D6BD),
        inverseSurface = Color(0xFFDEE4E0),
        inverseOnSurface = Color(0xFF2B322F),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF89938E),
        outlineVariant = Color(0xFF3F4945),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF343B38),
        surfaceContainer = Color(0xFF1B211E),
        surfaceContainerHigh = Color(0xFF252B29),
        surfaceContainerHighest = Color(0xFF303633),
        surfaceContainerLow = Color(0xFF171D1A),
        surfaceContainerLowest = Color(0xFF090F0D),
        surfaceDim = Color(0xFF0F1512),
    )

/** The wallpaper colors on Android 12 (API 31) and newer, the brand colors before. */
@Composable
internal fun SniffTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme =
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> BrandDarkColors
            else -> BrandLightColors
        }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
