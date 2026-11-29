package org.ascensionassociation.fltr.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ascensionassociation.fltr.R

// ---- Brand ------------------------------------------------------------------
// The astronaut artwork keeps its own colours. What sits behind it (launcher
// icon, splash screen, pairing illustration) uses the Night Desk lavender tint,
// in both modes, so the artwork's plum outlines stay readable.

object Brand {
    val Backdrop = Color(0xFFE7E1FC)   // keep in sync with @color/brand_backdrop
}

// ---- Theme 04, "Night Desk" ------------------------------------------------
// A hued dark base (deep indigo, not neutral grey) with violet accents that
// glow against it, paired with a near-white lavender light mode so both feel
// like the same product. Violet for everyday actions, green means time left,
// amber means running low, red means paused or out of time.

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B3FE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E1FC),
    onPrimaryContainer = Color(0xFF1E0F6B),
    secondary = Color(0xFF0F7F5A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDAF0E6),
    onSecondaryContainer = Color(0xFF00382A),
    tertiary = Color(0xFFC22E49),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFBE2E7),
    onTertiaryContainer = Color(0xFF5A0A1D),
    error = Color(0xFFC22E49),
    onError = Color.White,
    errorContainer = Color(0xFFFBE2E7),
    onErrorContainer = Color(0xFF5A0A1D),
    background = Color(0xFFF5F4FC),
    onBackground = Color(0xFF17163A),
    surface = Color(0xFFF5F4FC),
    onSurface = Color(0xFF17163A),
    surfaceVariant = Color(0xFFEEEDFA),
    onSurfaceVariant = Color(0xFF5B5A7E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAF9FE),
    surfaceContainer = Color(0xFFF0EFFA),
    surfaceContainerHigh = Color(0xFFEEEDFA),
    surfaceContainerHighest = Color(0xFFE4E2F4),
    outline = Color(0xFF7D7BA0),
    outlineVariant = Color(0xFFE2E0F3),
)

// Dark: lighter means closer, so cards (surfaceContainerLowest, which the app
// uses for cards) sit one step above the page and raised controls above that.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF9483FF),
    onPrimary = Color(0xFF120E33),
    primaryContainer = Color(0xFF2C2A66),
    onPrimaryContainer = Color(0xFFE3DEFF),
    secondary = Color(0xFF55D6A4),
    onSecondary = Color(0xFF00382A),
    secondaryContainer = Color(0xFF1B3F46),
    onSecondaryContainer = Color(0xFFC6F2DF),
    tertiary = Color(0xFFFF8095),
    onTertiary = Color(0xFF5A0A1D),
    tertiaryContainer = Color(0xFF4E2140),
    onTertiaryContainer = Color(0xFFFFD9DF),
    error = Color(0xFFFF8095),
    onError = Color(0xFF5A0A1D),
    errorContainer = Color(0xFF4E2140),
    onErrorContainer = Color(0xFFFFD9DF),
    background = Color(0xFF0E0F2A),
    onBackground = Color(0xFFECEBFA),
    surface = Color(0xFF0E0F2A),
    onSurface = Color(0xFFECEBFA),
    surfaceVariant = Color(0xFF22254D),
    onSurfaceVariant = Color(0xFFA3A4C8),
    surfaceContainerLowest = Color(0xFF181A3A),
    surfaceContainerLow = Color(0xFF13152F),
    surfaceContainer = Color(0xFF1C1E42),
    surfaceContainerHigh = Color(0xFF22254D),
    surfaceContainerHighest = Color(0xFF2A2D58),
    outline = Color(0xFF6C6E9A),
    outlineVariant = Color(0xFF262955),
)

/** Colours outside Material's roles: status accents, card depth and avatars. */
@Immutable
data class FltrColors(
    val good: Color,
    val goodContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val onWarnContainer: Color,
    /** Cards cast a soft shadow in light mode; dark mode uses surface steps instead. */
    val cardShadow: Dp,
    /** Avatar fills paired with the initial colour that passes contrast on each. */
    val avatars: List<Pair<Color, Color>>,
)

private val LightExtra = FltrColors(
    good = Color(0xFF0F7F5A),
    goodContainer = Color(0xFFDAF0E6),
    warn = Color(0xFF935600),
    warnContainer = Color(0xFFFBEBD3),
    onWarnContainer = Color(0xFF3D2400),
    cardShadow = 2.dp,
    avatars = listOf(
        Color(0xFF3F63E0) to Color.White,
        Color(0xFF8A45E0) to Color.White,
        Color(0xFF11877C) to Color.White,
        Color(0xFFC23C86) to Color.White,
    ),
)

private val DarkExtra = FltrColors(
    good = Color(0xFF55D6A4),
    goodContainer = Color(0xFF1B3F46),
    warn = Color(0xFFF4B860),
    warnContainer = Color(0xFF48381F),
    onWarnContainer = Color(0xFFFFE3BD),
    cardShadow = 0.dp,
    avatars = listOf(
        Color(0xFF7C96FF) to Color(0xFF111111),
        Color(0xFFB98AFF) to Color(0xFF111111),
        Color(0xFF5CD3C7) to Color(0xFF111111),
        Color(0xFFF08BC0) to Color(0xFF111111),
    ),
)

val LocalFltrColors = staticCompositionLocalOf { LightExtra }

// ---- Type: Nunito (variable font, bundled) --------------------------------

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: Int) = Font(
    R.font.nunito,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Nunito = FontFamily(
    nunito(400), nunito(500), nunito(600), nunito(700), nunito(800), nunito(900),
)

private fun TextStyle.n(weight: FontWeight) = copy(fontFamily = Nunito, fontWeight = weight)

private val Base = Typography()

private val FltrTypography = Typography(
    displayLarge = Base.displayLarge.n(FontWeight.Black),
    displayMedium = Base.displayMedium.n(FontWeight.Black),
    displaySmall = Base.displaySmall.n(FontWeight.ExtraBold),
    headlineLarge = Base.headlineLarge.n(FontWeight.ExtraBold),
    headlineMedium = Base.headlineMedium.n(FontWeight.ExtraBold),
    headlineSmall = Base.headlineSmall.n(FontWeight.ExtraBold),
    titleLarge = Base.titleLarge.n(FontWeight.ExtraBold),
    titleMedium = Base.titleMedium.n(FontWeight.Bold).copy(fontSize = 17.sp),
    titleSmall = Base.titleSmall.n(FontWeight.Bold),
    bodyLarge = Base.bodyLarge.n(FontWeight.Medium),
    bodyMedium = Base.bodyMedium.n(FontWeight.Medium),
    bodySmall = Base.bodySmall.n(FontWeight.Medium),
    labelLarge = Base.labelLarge.n(FontWeight.Bold),
    labelMedium = Base.labelMedium.n(FontWeight.Bold),
    labelSmall = Base.labelSmall.n(FontWeight.Bold),
)

// Night Desk: 18dp cards, 12dp controls.
private val FltrShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FltrTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val scheme: ColorScheme = if (darkTheme) DarkColors else LightColors
    androidx.compose.runtime.CompositionLocalProvider(
        LocalFltrColors provides if (darkTheme) DarkExtra else LightExtra,
    ) {
        MaterialTheme(colorScheme = scheme, typography = FltrTypography, shapes = FltrShapes, content = content)
    }
}

object FltrTheme {
    val colors: FltrColors
        @Composable get() = LocalFltrColors.current
}
