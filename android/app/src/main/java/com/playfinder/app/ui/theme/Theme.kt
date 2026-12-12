package com.playfinder.app.ui.theme

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// PlayFinder design tokens — dark navy panels, vivid green primary and a
// distinct accent per sport, matching the web/Android reference boards.
val BrandGreen = Color(0xFF00E676)
val BrandAmber = Color(0xFFF59E0B)
val BrandOrange = Color(0xFFFF6B00)
val BrandBlue = Color(0xFF2563EB)
val BrandRed = Color(0xFFFF3B30)
val BrandNavy = Color(0xFF0F172A)

/** Deep navy/teal panel sitting on the [BrandNavy] background. */
val BrandPanel = Color(0xFF12263A)
val BrandPanelVariant = Color(0xFF1B344D)
val BrandOutline = Color(0xFF2F4E6E)

/**
 * Accent colour for a sport, by storage key (e.g. "badminton") or by a
 * Chinese label containing the sport name (e.g. an activity type).
 * 羽毛球 cyan, 籃球 orange, 排球 blue, 網球 lime, 足球 green.
 */
fun sportColor(sport: String): Color = when {
    sport.contains("badminton", ignoreCase = true) || sport.contains("羽毛球") ->
        Color(0xFF22D3EE)
    sport.contains("basketball", ignoreCase = true) || sport.contains("籃球") ->
        BrandOrange
    sport.contains("volleyball", ignoreCase = true) || sport.contains("排球") ->
        BrandBlue
    sport.contains("tennis", ignoreCase = true) || sport.contains("網球") ->
        Color(0xFFA3E635)
    sport.contains("soccer", ignoreCase = true) ||
        sport.contains("football", ignoreCase = true) || sport.contains("足球") ->
        BrandGreen
    else -> BrandGreen
}

/** Shared Play Finder wordmark for top app bars (no image asset needed). */
@Composable
fun PlayFinderBrandTitle(subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = BrandGreen, shape = RoundedCornerShape(9.dp)) {
            Text(
                "▶",
                color = BrandNavy,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                "Play Finder",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = BrandGreen
            )
        }
    }
}

private val LightScheme = lightColorScheme(
    primary = BrandGreen,
    onPrimary = BrandNavy,
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = BrandAmber,
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFDE68A),
    error = BrandRed,
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFECACA),
    background = BrandNavy,
    onBackground = Color(0xFFF8FAFC),
    surface = BrandPanel,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = BrandPanelVariant,
    onSurfaceVariant = Color(0xFFA8BDD6),
    outline = BrandOutline,
    outlineVariant = Color(0xFF1E3A52)
)

private val DarkScheme = darkColorScheme(
    primary = BrandGreen,
    onPrimary = BrandNavy,
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = BrandAmber,
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFDE68A),
    error = BrandRed,
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFECACA),
    background = BrandNavy,
    onBackground = Color(0xFFF1F5F9),
    surface = BrandPanel,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = BrandPanelVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = BrandOutline,
    outlineVariant = Color(0xFF1E3A52)
)

@Composable
fun PlayFinderTheme(
    darkTheme: Boolean = true,
    // Brand tokens by default so Web and Android stay visually consistent;
    // dynamic colour remains available as an opt-in.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> DarkScheme
        else -> LightScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(20.dp)
        ),
        content = content
    )
}
