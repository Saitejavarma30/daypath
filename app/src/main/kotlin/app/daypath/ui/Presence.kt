package app.daypath.ui

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable // tells-ok: the presence shows the assistant's state, and stays still when the phone asks for less motion
import androidx.compose.animation.core.rememberInfiniteTransition // tells-ok: the presence shows the assistant's state, and stays still when the phone asks for less motion
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.daypath.data.Area
import kotlin.math.cos
import kotlin.math.sin

enum class PresenceState { Idle, Listening, Thinking, Speaking, Done, Failed }

private val Standard = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)
private val EmphasizedDecel = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val StandardDecel = CubicBezierEasing(0f, 0f, 0f, 1f)

/** Set to true to hold every looping animation still, as the screenshot tests do. */
val LocalStill = staticCompositionLocalOf { false }

/** True when the phone is set to remove animations. Every loop in the app stops then. */
@Composable
fun reduceMotion(): Boolean {
    val context = LocalContext.current
    val off = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    return off || LocalStill.current
}

/** A value that swings between two ends for as long as it is on screen, or stays at
 *  [from] when motion is off. No animation is started at all in that case. */
@Composable
private fun swing(still: Boolean, from: Float, to: Float, ms: Int, easing: Easing, back: Boolean = true): Float {
    if (still) return from
    val loop = rememberInfiniteTransition(label = "swing") // tells-ok: the presence shows the assistant's state, and stays still when the phone asks for less motion
    val value by loop.animateFloat(from, to, infiniteRepeatable(tween(ms, easing = easing), if (back) RepeatMode.Reverse else RepeatMode.Restart), label = "swing") // tells-ok: the presence shows the assistant's state, and stays still when the phone asks for less motion
    return value
}

/** Daybreak, the assistant's presence: a sun on a dotted arc of the day above a horizon,
 *  inside a soft orb in the area's colour. Drawn on a 100-unit box: horizon at y 64 from
 *  x 16 to 84, arc centred on (50, 64) with radius 28. Sun angle 0 is noon, negative is morning. */
@Composable
fun Presence(state: PresenceState, area: Area, size: Dp, modifier: Modifier = Modifier) {
    val palette = colors
    val c = palette.tone(area)
    val failed = state == PresenceState.Failed
    val still = reduceMotion()

    val orb by animateColorAsState(if (failed) palette.failOrb else c.orb, tween(600, easing = StandardDecel), label = "orb")
    val line by animateColorAsState(if (failed) palette.failDot else c.dot, tween(600, easing = StandardDecel), label = "line")
    val sun by animateColorAsState(if (failed) palette.failDot else c.sun, tween(600, easing = StandardDecel), label = "sun")
    val glowAlpha by animateFloatAsState(if (failed) 0f else 1f, tween(600), label = "glow")

    val restAngle = when (state) {
        PresenceState.Done -> 0f
        PresenceState.Failed -> 72f
        else -> -38f
    }
    val angle by animateFloatAsState(restAngle, tween(if (state == PresenceState.Done) 420 else 600, easing = EmphasizedDecel), label = "angle")

    // Only the loop the current state needs is running.
    val breathe = swing(still || state != PresenceState.Idle, 1f, 1.04f, 2400, Standard)
    val travel = swing(still || state != PresenceState.Thinking, -70f, 70f, 1800, Standard)
    val flow = swing(still || state != PresenceState.Speaking, 0f, -26f, 1200, LinearEasing, back = false)
    val bars = swing(still || state != PresenceState.Listening, 0.55f, 1f, 700, FastOutSlowInEasing)

    val settle = remember { Animatable(1f) }
    LaunchedEffect(state) {
        if (state == PresenceState.Done && !still) {
            settle.snapTo(0.94f)
            settle.animateTo(1.05f, tween(250, easing = EmphasizedDecel))
            settle.animateTo(1f, tween(170, easing = EmphasizedDecel))
        }
    }

    val grow = when {
        still -> 1f
        state == PresenceState.Idle -> breathe
        state == PresenceState.Done -> settle.value
        else -> 1f
    }
    val sunAngle = if (state == PresenceState.Thinking && !still) travel else if (state == PresenceState.Thinking) 20f else angle
    val label = when (state) {
        PresenceState.Idle -> "Daypath"
        PresenceState.Listening -> "Daypath is listening"
        PresenceState.Thinking -> "Daypath is working"
        PresenceState.Speaking -> "Daypath is replying"
        PresenceState.Done -> "Daypath finished"
        PresenceState.Failed -> "Daypath could not finish"
    }

    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        val s = this.size.minDimension
        val u = s / 100f
        scale(grow, grow, center) {
            if (glowAlpha > 0f && size >= 40.dp) drawCircle(
                Brush.radialGradient(listOf(c.glow.copy(alpha = c.glow.alpha * glowAlpha), Color.Transparent), center, s * 0.95f), // tells-ok: the orb's glow is part of the owner's design
                radius = s * 0.95f,
            )
            drawCircle(Brush.radialGradient(listOf(palette.orbHi, orb, orb), Offset(s * 0.5f, s * 0.22f), s * 0.8f), radius = s / 2f) // tells-ok: the orb is part of the owner's design
            drawCircle(palette.orbRim, radius = s / 2f - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))

            val stroke = when { size < 30.dp -> 7f; size < 60.dp -> 6f; else -> 4.5f } * u
            val sunRadius = when { size < 30.dp -> 11f; size < 60.dp -> 10f; else -> 9f } * u
            val horizon = 64f * u

            if (state == PresenceState.Listening) {
                val level = if (still) 0.8f else bars
                listOf(10f, 20f, 30f, 18f, 12f).forEachIndexed { i, h ->
                    // Neighbouring bars move against each other, so it reads as a voice and not a pulse.
                    val height = h * u * if (i % 2 == 0) level else 1.55f - level
                    val x = (26f + i * 12f) * u
                    drawLine(line, Offset(x, horizon - height / 2), Offset(x, horizon + height / 2), stroke, StrokeCap.Round)
                }
            } else {
                val speaking = state == PresenceState.Speaking
                val effect = if (speaking) PathEffect.dashPathEffect(floatArrayOf(7f * u, 6f * u), flow * u)
                else PathEffect.dashPathEffect(floatArrayOf(0.1f * u, 9.8f * u), 0f)
                drawArc(
                    color = line.copy(alpha = if (speaking) 0.9f else 0.75f),
                    startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(22f * u, 36f * u), size = Size(56f * u, 56f * u),
                    style = Stroke(width = if (speaking) stroke * 0.75f else stroke * 0.9f, cap = StrokeCap.Round, pathEffect = effect),
                )
                val rad = Math.toRadians(sunAngle.toDouble())
                val sx = 50f * u + 28f * u * sin(rad).toFloat()
                val sy = horizon - 28f * u * cos(rad).toFloat()
                clipRect(bottom = if (failed) horizon else this.size.height) {
                    if (!failed && size >= 30.dp) drawCircle(sun.copy(alpha = 0.18f), sunRadius * 1.9f, Offset(sx, sy))
                    drawCircle(sun, sunRadius, Offset(sx, sy))
                }
                drawLine(line, Offset(16f * u, horizon), Offset(84f * u, horizon), stroke, StrokeCap.Round)
            }
        }
    }
}

/** The screen's background: the base colour with three soft pools of the area's colour
 *  that drift over about half a minute. They stand still when the phone removes animations. */
@Composable
fun GlowBackground(area: Area, modifier: Modifier = Modifier) {
    val palette = colors
    val blobs = palette.tone(area).blobs
    val still = reduceMotion()
    val a = swing(still, 0f, 1f, 26000, FastOutSlowInEasing)
    val b = swing(still, 0f, 1f, 32000, FastOutSlowInEasing)
    val d = swing(still, 0f, 1f, 29000, FastOutSlowInEasing)
    Box(
        modifier.fillMaxSize().background(palette.bg).drawBehind {
            val p = listOf(a, b, d)
            fun pool(color: Color, x: Float, y: Float, radius: Float) = drawCircle(
                Brush.radialGradient(listOf(color, color.copy(alpha = color.alpha * 0.6f), Color.Transparent), Offset(x, y), radius), // tells-ok: the glow background is the owner's design
                radius, Offset(x, y),
            )
            val dp = density
            pool(blobs[0], (70 + 60 * p[0]) * dp, (90 + 40 * p[0]) * dp, 300 * dp)
            pool(blobs[1], size.width - (30 + 50 * p[1]) * dp, (470 - 60 * p[1]) * dp, 280 * dp)
            pool(blobs[2], (120 + 70 * p[2]) * dp, size.height - (40 + 30 * p[2]) * dp, 300 * dp)
        },
    )
}
