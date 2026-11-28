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
// icon, splash screen, pairing illustration) uses the Layers slate-blue tint,
// in both modes, so the artwork's plum outlines stay readable.

object Brand {
    val Backdrop = Color(0xFFDFE6F2)   // keep in sync with @color/brand_backdrop
}

// ---- Theme 07, "Layers" ----------------------------------------------------
// Three clearly stepped surfaces (page, card, raised control), quiet secondary
// text, slate blue for everyday actions and orange only for things that need
// attention. Green means time left, red means paused or out of time.

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E4E86),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE6F2),
    onPrimaryContainer = Color(0xFF14284A),
    secondary = Color(0xFF11804F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCF0E5),
    onSecondaryContainer = Color(0xFF00391F),
    tertiary = Color(0xFFC4322E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFBE3E1),
    onTertiaryContainer = Color(0xFF5C0E0C),
    error = Color(0xFFC4322E),
    onError = Color.White,
    errorContainer = Color(0xFFFBE3E1),
    onErrorContainer = Color(0xFF5C0E0C),
    background = Color(0xFFEEF1F5),
    onBackground = Color(0xFF161A21),
    surface = Color(0xFFEEF1F5),
    onSurface = Color(0xFF161A21),
    surfaceVariant = Color(0xFFE5E9F0),
    onSurfaceVariant = Color(0xFF576070),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F9FB),
    surfaceContainer = Color(0xFFE9EDF2),
    surfaceContainerHigh = Color(0xFFE5E9F0),
    surfaceContainerHighest = Color(0xFFDDE2EA),
    outline = Color(0xFF7D8696),
    outlineVariant = Color(0xFFDDE1E8),
)

// Dark: lighter means closer, so cards (surfaceContainerLowest, which the app
// uses for cards) sit one step above the page and raised controls above that.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFA3BBEA),
    onPrimary = Color(0xFF10203D),
    primaryContainer = Color(0xFF2A3850),
    onPrimaryContainer = Color(0xFFDCE6F8),
    secondary = Color(0xFF63D19C),
    onSecondary = Color(0xFF00391F),
    secondaryContainer = Color(0xFF17402E),
    onSecondaryContainer = Color(0xFFC8F0DA),
    tertiary = Color(0xFFFF8C86),
    onTertiary = Color(0xFF5C0E0C),
    tertiaryContainer = Color(0xFF4F2224),
    onTertiaryContainer = Color(0xFFFFDAD7),
    error = Color(0xFFFF8C86),
    onError = Color(0xFF5C0E0C),
    errorContainer = Color(0xFF4F2224),
    onErrorContainer = Color(0xFFFFDAD7),
    background = Color(0xFF111418),
    onBackground = Color(0xFFECEFF3),
    surface = Color(0xFF111418),
    onSurface = Color(0xFFECEFF3),
    surfaceVariant = Color(0xFF262B34),
    onSurfaceVariant = Color(0xFF98A1AE),
    surfaceContainerLowest = Color(0xFF1A1E24),
    surfaceContainerLow = Color(0xFF161A1F),
    surfaceContainer = Color(0xFF1E232A),
    surfaceContainerHigh = Color(0xFF262B34),
    surfaceContainerHighest = Color(0xFF2E343E),
    outline = Color(0xFF6B7482),
    outlineVariant = Color(0xFF2B313B),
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
    good = Color(0xFF11804F),
    goodContainer = Color(0xFFDCF0E5),
    warn = Color(0xFFB54A0C),
    warnContainer = Color(0xFFFCE6D8),
    onWarnContainer = Color(0xFF4A1C00),
    cardShadow = 2.dp,
    avatars = listOf(
        Color(0xFF2E4E86) to Color.White,
        Color(0xFFB54A0C) to Color.White,
        Color(0xFF0F7C70) to Color.White,
        Color(0xFF7347B8) to Color.White,
    ),
)

private val DarkExtra = FltrColors(
    good = Color(0xFF63D19C),
    goodContainer = Color(0xFF17402E),
    warn = Color(0xFFFF9B63),
    warnContainer = Color(0xFF4F2A14),
    onWarnContainer = Color(0xFFFFDCC8),
    cardShadow = 0.dp,
    avatars = listOf(
        Color(0xFFA3BBEA) to Color(0xFF111111),
        Color(0xFFFF9B63) to Color(0xFF111111),
        Color(0xFF5ECFC0) to Color(0xFF111111),
        Color(0xFFB89AF0) to Color(0xFF111111),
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

// Layers: 14dp cards, 10dp controls.
private val FltrShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(14.dp),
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
