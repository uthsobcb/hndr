package dev.uthsob.hndr.core.designsystem

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.uthsob.hndr.domain.model.Settings
import dev.uthsob.hndr.domain.model.ThemeMode

/** Brand colors. Orange is used for fills and icons; text links use [HackerDeckColors.link] for contrast. */
object Brand {
    val Orange = Color(0xFFFF6600)
    val OrangeDark = Color(0xFFFF7A26)
    val Success = Color(0xFF16A34A)
    val Destructive = Color(0xFFDC2626)
    val Ink = Color(0xFF171717)
}

@Immutable
data class HackerDeckColors(val link: Color, val success: Color, val skip: Color, val border: Color)

private val LightScheme = lightColorScheme(
    primary = Brand.Orange,
    onPrimary = Brand.Ink, // near-black on orange: ~7:1, white would be ~2.9:1
    primaryContainer = Color(0xFFFFEDE0),
    onPrimaryContainer = Color(0xFF7A2E00),
    secondary = Color(0xFF404040),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFEDE9),
    onSecondaryContainer = Brand.Ink,
    background = Color(0xFFF8F7F4),
    onBackground = Brand.Ink,
    surface = Color(0xFFFFFFFF),
    onSurface = Brand.Ink,
    surfaceVariant = Color(0xFFF1EFEB),
    onSurfaceVariant = Color(0xFF6B6B6B), // #737373 is 4.5:1 on white only barely; nudged for small text
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAF8),
    surfaceContainer = Color(0xFFF4F3F0),
    surfaceContainerHigh = Color(0xFFEFEDE9),
    surfaceContainerHighest = Color(0xFFE9E7E3),
    outline = Color(0xFFA8A29E),
    outlineVariant = Color(0xFFE7E5E4),
    error = Brand.Destructive,
    onError = Color.White,
)

private val DarkScheme = darkColorScheme(
    primary = Brand.OrangeDark,
    onPrimary = Color(0xFF140800),
    primaryContainer = Color(0xFF3A1D0A),
    onPrimaryContainer = Color(0xFFFFD2B5),
    secondary = Color(0xFFD4D4D4),
    onSecondary = Color(0xFF101010),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFF5F5F5),
    background = Color(0xFF101010),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF1C1C1C),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF242424),
    onSurfaceVariant = Color(0xFFA3A3A3),
    surfaceContainerLowest = Color(0xFF0B0B0B),
    surfaceContainerLow = Color(0xFF161616),
    surfaceContainer = Color(0xFF1C1C1C),
    surfaceContainerHigh = Color(0xFF232323),
    surfaceContainerHighest = Color(0xFF2A2A2A),
    outline = Color(0xFF525252),
    outlineVariant = Color(0xFF292929),
    error = Color(0xFFF87171),
    onError = Color(0xFF101010),
)

private val Sans = FontFamily.SansSerif

val HackerDeckTypography = Typography(
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp),
)

private val HackerDeckShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalSettings = staticCompositionLocalOf { Settings() }
val LocalHackerDeckColors = staticCompositionLocalOf {
    HackerDeckColors(Color(0xFFC2410C), Brand.Success, Color(0xFF525252), Color(0xFFE7E5E4))
}

@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun HackerDeckTheme(settings: Settings = Settings(), content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings.themeMode)
    val scheme: ColorScheme = if (dark) DarkScheme else LightScheme
    val extra = if (dark) {
        HackerDeckColors(link = Color(0xFFFF9A52), success = Color(0xFF4ADE80), skip = Color(0xFFA3A3A3), border = Color(0xFF292929))
    } else {
        HackerDeckColors(link = Color(0xFFC2410C), success = Brand.Success, skip = Color(0xFF525252), border = Color(0xFFE7E5E4))
    }
    CompositionLocalProvider(LocalSettings provides settings, LocalHackerDeckColors provides extra) {
        MaterialTheme(colorScheme = scheme, typography = HackerDeckTypography, shapes = HackerDeckShapes, content = content)
    }
}

/** Haptics that respect the user's setting. */
class Haptics(private val view: android.view.View, private val enabled: Boolean) {
    fun confirm() = perform(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    fun reject() = perform(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.VIRTUAL_KEY)
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)
    private fun perform(type: Int) { if (enabled) view.performHapticFeedback(type) }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    val enabled = LocalSettings.current.haptics
    return remember(view, enabled) { Haptics(view, enabled) }
}
