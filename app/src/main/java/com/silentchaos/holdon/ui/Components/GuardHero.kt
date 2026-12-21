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
import androidx.compose.ui.unit.dp
import com.silentchaos.holdon.R
import com.silentchaos.holdon.ui.ProtectionModeUI

/**
 * The home screen's one bold element: the phone being guarded, drawn at size.
 *
 * It carries three facts at once, without a word.
 *  - The outline *is* the phone. Nothing else on the screen is drawn.
 *  - While charging, it fills from the bottom like a battery, so the charge
 *    level is the shape itself rather than a separate gauge.
 *  - While armed, a light sweeps its edge — a sentry walking the perimeter.
 *    That motion is the only animation on the screen, and it runs only when
 *    something really is watching, so movement always means "awake".
 */
@Composable
fun GuardHero(
    mode: ProtectionModeUI,
    armed: Boolean,
    charging: Boolean,
    batteryPercent: Int,
    headline: String,
    support: String,
    /** Overrides the glyph inside the frame, for tabs that are not alarm modes. */
    glyph: Int? = null
) {
    val scheme = MaterialTheme.colorScheme

    val outline by animateColorAsState(
        targetValue = if (armed) scheme.primary else scheme.outlineVariant,
        animationSpec = tween(400),
        label = "guardOutline"
    )
    val fillLevel by animateFloatAsState(
        targetValue = if (charging) batteryPercent / 100f else 0f,
        animationSpec = tween(700),
        label = "batteryFill"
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

    Column(horizontalAlignment = Alignment.CenterHorizontally) {

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(width = 150.dp, height = 240.dp)
        ) {
            Canvas(modifier = Modifier.size(width = 150.dp, height = 240.dp)) {
                val stroke = 2.5.dp.toPx()
                val radius = CornerRadius(28.dp.toPx())
                val body = Rect(
                    offset = Offset(stroke, stroke),
                    size = Size(size.width - stroke * 2, size.height - stroke * 2)
                )
                val phone = Path().apply { addRoundRect(RoundRect(body, radius)) }

                // Charge level, clipped to the phone's own shape.
                if (fillLevel > 0f) {
                    clipPath(phone) {
                        drawRect(
                            color = outline.copy(alpha = 0.16f),
                            topLeft = Offset(0f, size.height * (1f - fillLevel)),
                            size = Size(size.width, size.height * fillLevel)
                        )
                    }
                }

                drawPath(
                    path = phone,
                    color = outline.copy(alpha = if (armed) 0.9f else 0.45f),
                    style = Stroke(width = stroke)
                )

                if (armed) {
                    measure.setPath(phone, forceClosed = true)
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
                    painter = painterResource(glyph ?: glyphFor(mode, armed, charging)),
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = if (armed) scheme.primary else scheme.onSurfaceVariant
                )
                if (charging) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "$batteryPercent%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        Text(
            text = headline,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
            color = if (armed) scheme.primary else scheme.onSurface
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

private fun glyphFor(mode: ProtectionModeUI, armed: Boolean, charging: Boolean): Int = when {
    armed -> R.drawable.ic_watching
    mode == ProtectionModeUI.PICKPOCKET -> R.drawable.ic_pickpocket
    charging -> R.drawable.smartphone_charging
    else -> R.drawable.smartphone
}
