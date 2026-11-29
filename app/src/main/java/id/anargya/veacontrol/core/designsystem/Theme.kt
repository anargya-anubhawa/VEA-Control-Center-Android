package id.anargya.veacontrol.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.anargya.veacontrol.R

/**
 * Design tokens from PRD2 §6. Deliberately not Material defaults: graphite surfaces,
 * hairline borders, one emerald accent.
 */
object VeaColors {
    val Background = Color(0xFF0B0D10)
    val Surface = Color(0xFF12161C)
    val Elevated = Color(0xFF191F27)
    val Border = Color(0xFF252D38)
    val Accent = Color(0xFF39D98A)
    val Warning = Color(0xFFF5B942)
    val Error = Color(0xFFF06464)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF8994A3)

    // Light theme counterparts
    val LightBackground = Color(0xFFF6F7F9)
    val LightSurface = Color(0xFFFFFFFF)
    val LightElevated = Color(0xFFF0F2F5)
    val LightBorder = Color(0xFFDCE1E8)
    val LightTextPrimary = Color(0xFF11151A)
    val LightTextSecondary = Color(0xFF5C6674)
}

val VeaFontUi = FontFamily(Font(R.font.inter, FontWeight.Normal))
val VeaFontMono = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

/** Extra tokens Material has no slot for. */
data class VeaTokens(
    val border: Color,
    val elevated: Color,
    val textSecondary: Color,
    val tierOk: Color = VeaColors.Accent,
    val tierWarn: Color = VeaColors.Warning,
    val tierError: Color = VeaColors.Error
)

val LocalVeaTokens = staticCompositionLocalOf {
    VeaTokens(VeaColors.Border, VeaColors.Elevated, VeaColors.TextSecondary)
}

private fun veaTypography(): Typography {
    val base = Typography()
    return base.copy(
        headlineMedium = base.headlineMedium.copy(fontFamily = VeaFontUi, fontWeight = FontWeight.SemiBold),
        headlineSmall = base.headlineSmall.copy(fontFamily = VeaFontUi, fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontFamily = VeaFontUi, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        titleMedium = base.titleMedium.copy(fontFamily = VeaFontUi, fontWeight = FontWeight.Medium),
        titleSmall = base.titleSmall.copy(fontFamily = VeaFontUi, fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.copy(fontFamily = VeaFontUi),
        bodyMedium = base.bodyMedium.copy(fontFamily = VeaFontUi),
        bodySmall = base.bodySmall.copy(fontFamily = VeaFontUi),
        labelLarge = base.labelLarge.copy(fontFamily = VeaFontUi, fontWeight = FontWeight.Medium),
        labelMedium = base.labelMedium.copy(fontFamily = VeaFontUi),
        labelSmall = base.labelSmall.copy(fontFamily = VeaFontUi)
    )
}

private fun darkScheme() = darkColorScheme(
    primary = VeaColors.Accent,
    onPrimary = Color(0xFF052E1B),
    secondary = VeaColors.TextSecondary,
    onSecondary = VeaColors.Background,
    background = VeaColors.Background,
    onBackground = VeaColors.TextPrimary,
    surface = VeaColors.Surface,
    onSurface = VeaColors.TextPrimary,
    surfaceVariant = VeaColors.Elevated,
    onSurfaceVariant = VeaColors.TextSecondary,
    surfaceContainer = VeaColors.Elevated,
    outline = VeaColors.Border,
    outlineVariant = VeaColors.Border,
    error = VeaColors.Error,
    onError = VeaColors.Background
)

private fun lightScheme() = lightColorScheme(
    primary = Color(0xFF139A5C),
    onPrimary = Color.White,
    secondary = VeaColors.LightTextSecondary,
    background = VeaColors.LightBackground,
    onBackground = VeaColors.LightTextPrimary,
    surface = VeaColors.LightSurface,
    onSurface = VeaColors.LightTextPrimary,
    surfaceVariant = VeaColors.LightElevated,
    onSurfaceVariant = VeaColors.LightTextSecondary,
    surfaceContainer = VeaColors.LightElevated,
    outline = VeaColors.LightBorder,
    outlineVariant = VeaColors.LightBorder,
    error = Color(0xFFC63B3B),
    onError = Color.White
)

@Composable
fun VeaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) darkScheme() else lightScheme()
    val tokens = if (darkTheme) {
        VeaTokens(VeaColors.Border, VeaColors.Elevated, VeaColors.TextSecondary)
    } else {
        VeaTokens(VeaColors.LightBorder, VeaColors.LightElevated, VeaColors.LightTextSecondary)
    }
    CompositionLocalProvider(LocalVeaTokens provides tokens) {
        MaterialTheme(
            colorScheme = scheme,
            typography = veaTypography(),
            content = content
        )
    }
}

/** Monospace style for terminal/log text. */
val VeaMonoStyle = TextStyle(fontFamily = VeaFontMono, fontSize = 12.sp, lineHeight = 16.sp)
