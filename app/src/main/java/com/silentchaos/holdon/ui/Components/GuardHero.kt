package com.silentchaos.holdon.ui.Components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What the outline is drawn around — and so, what is being protected.
 *
 * [PHONE] is the device itself: the charger alarm and pocket alarm guard a
 * thing, and the thing is this phone. [RING] is a space around a person: Smart
 * Safety does not guard the handset, it keeps watch over whoever is carrying
 * it, which is a different promise and should not borrow the same picture.
 */
enum class GuardShape { PHONE, RING }

/**
 * The home screen's one bold element: whatever is being guarded, drawn at size.
 *
 * It carries the state without a word.
 *  - Idle: a thin, unlit outline.
 *  - Charging (phone only): the outline fills from the bottom like a battery,
 *    so the charge level is the shape itself rather than a gauge beside it.
 *  - Live: a light sweeps the edge, like someone walking the perimeter. That is
 *    the only animation on the screen and it runs only when something really is
 *    watching, so movement always means awake.
 */
@Composable
fun GuardHero(
    glyph: Int,
    live: Boolean,
    headline: String,
    support: String,
    shape: GuardShape = GuardShape.PHONE,
    /**
     * Whether the sentry light moves. Defaults to [live], but Smart Safety
     * separates the two: armed and waiting is lit and still, and the light only
     * walks the ring while a check-in is actually open.
     */
    sweeping: Boolean = live,
    fillFraction: Float = 0f,
    caption: String? = null
) {
    val scheme = MaterialTheme.colorScheme

    val outline by animateColorAsState(
        targetValue = if (live) scheme.primary else scheme.outlineVariant,
        animationSpec = tween(400),
        label = "guardOutline"
    )
    val fill by animateFloatAsState(
        targetValue = fillFraction.coerceIn(0f, 1f),
        animationSpec = tween(700),
        label = "guardFill"
    )

    // One sweep every four seconds: present, but never flickering at you.
    val sweep = rememberInfiniteTransition(label = "sentry")
    val phase by sweep.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sentryPhase"
    )

    val measure = remember { PathMeasure() }

    val width: Dp = if (shape == GuardShape.PHONE) 150.dp else 220.dp
    val height: Dp = if (shape == GuardShape.PHONE) 240.dp else 220.dp

    Column(horizontalAlignment = Alignment.CenterHorizontally) {

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(width = width, height = height)
        ) {
            Canvas(modifier = Modifier.size(width = width, height = height)) {
                val stroke = 2.5.dp.toPx()
                val body = Rect(
                    offset = Offset(stroke, stroke),
                    size = Size(size.width - stroke * 2, size.height - stroke * 2)
                )

                val outlinePath = Path().apply {
                    when (shape) {
                        GuardShape.PHONE ->
                            addRoundRect(RoundRect(body, CornerRadius(28.dp.toPx())))

                        GuardShape.RING ->
                            addOval(body)
                    }
                }

                if (fill > 0f) {
                    clipPath(outlinePath) {
                        drawRect(
                            color = outline.copy(alpha = 0.16f),
                            topLeft = Offset(0f, size.height * (1f - fill)),
                            size = Size(size.width, size.height * fill)
                        )
                    }
                }

                drawPath(
                    path = outlinePath,
                    color = outline.copy(alpha = if (live) 0.9f else 0.45f),
                    style = Stroke(width = stroke)
                )

                if (sweeping) {
                    measure.setPath(outlinePath, forceClosed = true)
                    val total = measure.length
                    val tail = total * 0.22f
                    val start = phase * total
                    val lit = Path()

                    measure.getSegment(start, minOf(start + tail, total), lit, true)
                    if (start + tail > total) {
                        measure.getSegment(0f, start + tail - total, lit, true)
                    }
                    drawPath(
                        path = lit,
                        color = scheme.primary,
                        style = Stroke(width = stroke * 1.6f, cap = StrokeCap.Round)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(glyph),
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = if (live) scheme.primary else scheme.onSurfaceVariant
                )
                if (caption != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        Text(
            text = headline,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
            color = if (live) scheme.primary else scheme.onSurface
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = support,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = scheme.onSurfaceVariant
        )
    }
}
