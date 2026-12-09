package dev.hlmv.app.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hlmv.app.R

private val GoogleSansFamily = FontFamily(
    Font(R.font.googlesans_regular, FontWeight.Normal)
)

private val DarkColors = darkColorScheme(
    // Identity: warm charcoal surfaces with a Half-Life lambda orange accent,
    // deliberately distinct from the usual blue Material baseline.
    primary = Color(0xFFFFAB5E),
    onPrimary = Color(0xFF3D1E00),
    primaryContainer = Color(0xFF6B3A14),
    onPrimaryContainer = Color(0xFFFFDDB8),
    inversePrimary = Color(0xFF8A4B12),
    secondary = Color(0xFFD8B28F),
    onSecondary = Color(0xFF332211),
    secondaryContainer = Color(0xFF4A3826),
    onSecondaryContainer = Color(0xFFF5E3CC),
    tertiary = Color(0xFF9FB6CC),
    onTertiary = Color(0xFF10202E),
    tertiaryContainer = Color(0xFF334556),
    onTertiaryContainer = Color(0xFFD6E6F5),
    background = Color(0xFF0D0C0A),
    onBackground = Color(0xFFE9E4DC),
    surface = Color(0xFF0D0C0A),
    onSurface = Color(0xFFE9E4DC),
    surfaceVariant = Color(0xFF26221C),
    onSurfaceVariant = Color(0xFFBDB2A4),
    surfaceTint = Color(0xFFFFAB5E),
    inverseSurface = Color(0xFFE9E4DC),
    inverseOnSurface = Color(0xFF171310),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF3A0B0B),
    errorContainer = Color(0xFF5F1C1C),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF6E6355),
    outlineVariant = Color(0xFF443C31),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2F2A23),
    surfaceDim = Color(0xFF14120F),
    surfaceContainer = Color(0xFF1D1A16),
    surfaceContainerHigh = Color(0xFF26221C),
    surfaceContainerHighest = Color(0xFF322C24),
    surfaceContainerLow = Color(0xFF171410),
    surfaceContainerLowest = Color(0xFF0D0C0A)
)

private val LightColors = lightColorScheme()

val HlmvShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val HlmvTypography = Typography(
    displayLarge = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.25).sp),
    displaySmall = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineLarge = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineMedium = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    headlineSmall = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.15.sp),
    titleSmall = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.25.sp),
    bodyMedium = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    bodySmall = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelLarge = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = GoogleSansFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.3.sp)
)

@Composable
fun HlmvTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = HlmvTypography,
        shapes = HlmvShapes,
        content = content
    )
}
