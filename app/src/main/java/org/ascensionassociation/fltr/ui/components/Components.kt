package org.ascensionassociation.fltr.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.nativePaint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ascensionassociation.fltr.R
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.ui.theme.Relief

/** The official astronaut. */
@Composable
fun Astronaut(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.fltr_astronaut),
        contentDescription = null,
        modifier = modifier,
    )
}

/**
 * A "Soft Relief" card. Light mode: the card is pressed out of the canvas by a
 * paired highlight and shadow (a plain drop shadow before Android 9, which
 * can't draw coloured shadows). Dark mode: no shadow, a faint top highlight.
 */
@Composable
fun StickerCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val extra = FltrTheme.colors
    val relief = extra.relief?.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.P }
    val shadow = if (relief != null) 0.dp else extra.cardShadow
    val border = extra.cardEdge?.let { BorderStroke(1.dp, Brush.verticalGradient(listOf(it, Color.Transparent))) }
    val m = if (relief != null) modifier.softRelief(shape, color, relief) else modifier
    if (onClick != null) {
        Surface(onClick = onClick, modifier = m, shape = shape, color = color, shadowElevation = shadow, border = border) {
            Column(Modifier.padding(18.dp), content = content)
        }
    } else {
        Surface(modifier = m, shape = shape, color = color, shadowElevation = shadow, border = border) {
            Column(Modifier.padding(18.dp), content = content)
        }
    }
}

/** Draws the neumorphic highlight/shadow pair behind a card of [color]. */
private fun Modifier.softRelief(shape: Shape, color: Color, relief: Relief) = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val off = relief.offset.toPx()
    val blur = relief.blur.toPx()
    drawIntoCanvas { canvas ->
        val paint = Paint().apply { this.color = color }
        val fp = paint.nativePaint
        fp.setShadowLayer(blur, -off, -off, relief.highlight.toArgb())
        canvas.drawOutline(outline, paint)
        fp.setShadowLayer(blur, off, off, relief.shade.toArgb())
        canvas.drawOutline(outline, paint)
    }
}

/**
 * Ring showing how much of today's time is left, like a fuel gauge.
 */
@Composable
fun TimeRing(
    fraction: Float,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    stroke: Dp = 8.dp,
    color: Color = MaterialTheme.colorScheme.secondary,
    track: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable () -> Unit = {},
) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "ring")
    // "On track" (the default colour) uses the theme's gradient, when it has one.
    val gradient = FltrTheme.colors.ringGradient?.takeIf { color == MaterialTheme.colorScheme.secondary }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val px = stroke.toPx()
            val inset = px / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - px, this.size.height - px)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = Stroke(px))
            if (animated > 0f) {
                val stroke = Stroke(px, cap = StrokeCap.Round)
                if (gradient != null) {
                    val brush = Brush.linearGradient(gradient, start = Offset.Zero, end = Offset(this.size.width, this.size.height))
                    drawArc(brush, -90f, 360f * animated, false, topLeft, arcSize, style = stroke)
                } else {
                    drawArc(color, -90f, 360f * animated, false, topLeft, arcSize, style = stroke)
                }
            }
        }
        content()
    }
}

/** A round initial badge with a colour picked from the name. */
@Composable
fun PersonAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val avatars = FltrTheme.colors.avatars
    val (bg, ink) = avatars[(name.lowercase().hashCode() and 0x7fffffff) % avatars.size]
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(),
            color = ink,
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    icon: ImageVector? = null,
) {
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = content) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

/**
 * A centred illustration with a message and up to two actions: empty lists,
 * "connect to your home Wi-Fi", and so on.
 */
@Composable
fun Illustrated(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    primary: Pair<String, () -> Unit>? = null,
    secondary: Pair<String, () -> Unit>? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Astronaut(Modifier.widthIn(max = 220.dp).fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (primary != null) {
            Spacer(Modifier.height(24.dp))
            Button(shape = MaterialTheme.shapes.small, onClick = primary.second, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                // As large as the message above it: the default label style looked undersized here.
                Text(primary.first, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (secondary != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = secondary.second, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(secondary.first, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
