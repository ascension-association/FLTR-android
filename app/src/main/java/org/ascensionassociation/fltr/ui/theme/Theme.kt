package org.ascensionassociation.fltr.ui.theme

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
// icon, splash screen, pairing illustration) uses a cool blue-grey tint,
// in both modes, so the artwork's plum outlines stay readable.

object Brand {
    val Backdrop = Color(0xFFDDE3EE)   // keep in sync with @color/brand_backdrop
}

// ---- Theme 03, "Soft Relief" -----------------------------------------------
// Neumorphism, kept accessible. Light mode is a mid grey-blue rather than
// near white, with a soft (not pure white) highlight, so it isn't glaring. In light mode cards share the canvas colour and
// are pressed out of it by a paired highlight and shadow. In dark mode the
// shadows go: a faint top highlight and one step of elevation do the job.
// Violet for everyday actions, a violet-to-pink ring for time left, apricot
// for running low, red for paused or out of time.

private val LightColors = lightColorScheme(
    primary = Color(0xFF5D3ACB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2CAF0),
    onPrimaryContainer = Color(0xFF230F66),
    secondary = Color(0xFF0C6E50),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCBE0D8),
    onSecondaryContainer = Color(0xFF00382A),
    tertiary = Color(0xFFA82A35),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEBD0D4),
    onTertiaryContainer = Color(0xFF5C0E14),
    error = Color(0xFFA82A35),
    onError = Color.White,
    errorContainer = Color(0xFFEBD0D4),
    onErrorContainer = Color(0xFF5C0E14),
    background = Color(0xFFD9DEE6),
    onBackground = Color(0xFF20232E),
    surface = Color(0xFFD9DEE6),
    onSurface = Color(0xFF20232E),
    surfaceVariant = Color(0xFFCFD5DF),
    onSurfaceVariant = Color(0xFF4C5265),
    // Cards are the canvas colour: the relief shadows separate them.
    surfaceContainerLowest = Color(0xFFD9DEE6),
    surfaceContainerLow = Color(0xFFD5DAE3),
    surfaceContainer = Color(0xFFD2D8E1),
    surfaceContainerHigh = Color(0xFFCFD5DF),
    surfaceContainerHighest = Color(0xFFC7CDD8),
    outline = Color(0xFF6E7488),
    outlineVariant = Color(0xFFC6CCD7),
)

// Dark: lighter means closer, so cards (surfaceContainerLowest, which the app
// uses for cards) sit one step above the page and raised controls above that.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFB19CFF),
    onPrimary = Color(0xFF1E1440),
    primaryContainer = Color(0xFF3A3460),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFF5ED0A0),
    onSecondary = Color(0xFF00382A),
    secondaryContainer = Color(0xFF1F3D37),
    onSecondaryContainer = Color(0xFFC6F2DF),
    tertiary = Color(0xFFFF8F9B),
    onTertiary = Color(0xFF5C0E14),
    tertiaryContainer = Color(0xFF4E2530),
    onTertiaryContainer = Color(0xFFFFD9DD),
    error = Color(0xFFFF8F9B),
    onError = Color(0xFF5C0E14),
    errorContainer = Color(0xFF4E2530),
    onErrorContainer = Color(0xFFFFD9DD),
    background = Color(0xFF1D1E26),
    onBackground = Color(0xFFE9E8F2),
    surface = Color(0xFF1D1E26),
    onSurface = Color(0xFFE9E8F2),
    surfaceVariant = Color(0xFF2F3040),
    onSurfaceVariant = Color(0xFFA09FB4),
    surfaceContainerLowest = Color(0xFF25262F),
    surfaceContainerLow = Color(0xFF21222B),
    surfaceContainer = Color(0xFF292A34),
    surfaceContainerHigh = Color(0xFF2F3040),
    surfaceContainerHighest = Color(0xFF33344A),
    outline = Color(0xFF6E6D82),
    outlineVariant = Color(0xFF2E2F3B),
)

/** Light-mode card relief: a highlight up-left and a shadow down-right. */
@Immutable
data class Relief(val highlight: Color, val shade: Color, val offset: Dp, val blur: Dp)

/** Colours outside Material's roles: status accents, card depth and avatars. */
@Immutable
data class FltrColors(
    val good: Color,
    val goodContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val onWarnContainer: Color,
    /** Plain drop shadow under cards; used where [relief] can't be drawn. */
    val cardShadow: Dp,
    /** Neumorphic card relief (light mode only). */
    val relief: Relief?,
    /** A faint highlight along a card's top edge (dark mode, instead of shadows). */
    val cardEdge: Color?,
    /** The time-left ring is drawn with this gradient when it shows "on track". */
    val ringGradient: List<Color>?,
    /** Avatar fills paired with the initial colour that passes contrast on each. */
    val avatars: List<Pair<Color, Color>>,
)

private val LightExtra = FltrColors(
    good = Color(0xFF0C6E50),
    goodContainer = Color(0xFFCBE0D8),
    warn = Color(0xFF944506),
    warnContainer = Color(0xFFEED7CA),
    onWarnContainer = Color(0xFF4A1E04),
    cardShadow = 2.dp,
    relief = Relief(highlight = Color(0xFFEEF1F5), shade = Color(0xFFB8BFCC), offset = 5.dp, blur = 12.dp),
    cardEdge = null,
    ringGradient = listOf(Color(0xFF7A55F0), Color(0xFFD84FB4)),
    avatars = listOf(
        Color(0xFF6440D6) to Color.White,
        Color(0xFFC2378F) to Color.White,
        Color(0xFF167E9C) to Color.White,
        Color(0xFF1E8A55) to Color.White,
    ),
)

private val DarkExtra = FltrColors(
    good = Color(0xFF5ED0A0),
    goodContainer = Color(0xFF1F3D37),
    warn = Color(0xFFFFA877),
    warnContainer = Color(0xFF4A2E24),
    onWarnContainer = Color(0xFFFFE0CC),
    cardShadow = 0.dp,
    relief = null,
    cardEdge = Color.White.copy(alpha = 0.06f),
    ringGradient = listOf(Color(0xFF9B82FF), Color(0xFFF08BD0)),
    avatars = listOf(
        Color(0xFFA992FF) to Color(0xFF111111),
        Color(0xFFF08BD0) to Color(0xFF111111),
        Color(0xFF6CC7E0) to Color(0xFF111111),
        Color(0xFF71D3A0) to Color(0xFF111111),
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

// Soft Relief: 22dp cards, 14dp controls.
private val FltrShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FltrTheme(darkTheme: Boolean = isDarkTheme(), content: @Composable () -> Unit) {
    val scheme: ColorScheme = if (darkTheme) DarkColors else LightColors
    androidx.compose.runtime.CompositionLocalProvider(
        LocalFltrColors provides if (darkTheme) DarkExtra else LightExtra,
    ) {
        MaterialTheme(colorScheme = scheme, typography = FltrTypography, shapes = FltrShapes, content = content)
    }
}

/** Dark or light: the parent's choice (ThemePrefs), else the phone's, else dark. */
@Composable
fun isDarkTheme(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = androidx.compose.runtime.remember { ThemePrefs.get(context) }
    return prefs.dark ?: ThemePrefs.systemDark(androidx.compose.ui.platform.LocalConfiguration.current.uiMode)
}

object FltrTheme {
    val colors: FltrColors
        @Composable get() = LocalFltrColors.current
}
