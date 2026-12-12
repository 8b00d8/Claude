package io.github.opendrive.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The speedometer, drawn in the theme's own style: Apple-like arc, full ring, analogue needle
 * dial, segmented LED bar or a plain digital read-out with a ruler.
 */
@Composable
fun SpeedGauge(speed: Float?, unit: String, modifier: Modifier = Modifier, max: Float = 180f) {
    val shown by animateFloatAsState(speed ?: 0f, tween(450), label = "speed")
    val f = (shown / max).coerceIn(0f, 1f)
    val s = C.skin
    val text = speed?.let { "%d".format(it.toInt()) } ?: "--"

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = min(maxWidth.value, maxHeight.value)
        val numberSize = (side * when (s.gauge) {
            GaugeStyle.NEEDLE -> .17f
            GaugeStyle.DIGITAL, GaugeStyle.SEGMENT -> .36f
            else -> .30f
        }).toInt().coerceIn(36, 150)

        when (s.gauge) {
            GaugeStyle.ARC, GaugeStyle.RING -> {
                Canvas(Modifier.size(side.dp)) { ring(f, s.gauge == GaugeStyle.RING) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BigNumber(text, numberSize)
                    Label(unit)
                }
            }
            GaugeStyle.NEEDLE -> {
                Canvas(Modifier.size(side.dp)) { needle(f, max) }
                Column(Modifier.padding(top = (side * .42f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BigNumber(text, numberSize)
                    Label(unit)
                }
            }
            GaugeStyle.SEGMENT -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BigNumber(text, numberSize, weight = FontWeight.Bold)
                Label(unit)
                Spacer(Modifier.height(14.dp))
                Canvas(Modifier.width((side * 1.1f).dp).height(26.dp)) { segments(f) }
            }
            GaugeStyle.DIGITAL -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BigNumber(text, numberSize)
                Label(unit)
                Spacer(Modifier.height(12.dp))
                Canvas(Modifier.width((side * 1.1f).dp).height(30.dp)) { ruler(f) }
            }
        }
    }
}

private fun DrawScope.ring(f: Float, full: Boolean) {
    val s = C.skin
    val w = size.minDimension * if (full) .075f else .06f
    val inset = w / 2 + 2.dp.toPx()
    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
    val tl = Offset(inset, inset)
    val start = if (full) -90f else 135f
    val sweep = if (full) 360f else 270f
    val track = s.ink.copy(alpha = .10f)
    drawArc(track, start, sweep, false, tl, arcSize, style = Stroke(w, cap = StrokeCap.Round))
    if (full) drawCircle(s.ink.copy(alpha = .06f), size.minDimension / 2 - w * 2.2f, style = Stroke(1.dp.toPx()))
    if (f > 0.001f) {
        val brush = Brush.sweepGradient(
            if (full) listOf(s.acc, s.cool, s.acc) else listOf(s.cool, s.acc, s.acc, s.warm, s.cool),
        )
        rotate(if (full) -90f else 0f) {
            drawArc(brush, if (full) 0f else 135f, sweep * f, false, tl, arcSize, style = Stroke(w, cap = StrokeCap.Round))
        }
        if (s.glow == 1) drawArc(s.acc.copy(alpha = .25f), start, sweep * f, false, tl, arcSize, style = Stroke(w * 2.2f, cap = StrokeCap.Round))
    }
    if (!full) { // minor ticks inside the arc, like a watch face
        val r1 = size.minDimension / 2 - w * 1.9f
        val r2 = r1 - 6.dp.toPx()
        for (i in 0..27) {
            val a = Math.toRadians(135.0 + 270.0 * i / 27)
            val c = center
            drawLine(
                s.ink.copy(alpha = if (i % 3 == 0) .35f else .14f),
                Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                Offset(c.x + r2 * cos(a).toFloat(), c.y + r2 * sin(a).toFloat()),
                if (i % 3 == 0) 2.dp.toPx() else 1.dp.toPx(), StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.needle(f: Float, max: Float) {
    val s = C.skin
    val c = center
    val r = size.minDimension / 2 - 4.dp.toPx()
    val start = 150.0; val sweep = 240.0
    drawCircle(s.ink.copy(alpha = .05f), r)
    drawCircle(s.acc.copy(alpha = .55f), r, style = Stroke(2.dp.toPx()))
    // red zone, racing style
    drawArc(
        s.warm.copy(alpha = .8f), (start + sweep * .8).toFloat(), (sweep * .2).toFloat(), false,
        Offset(c.x - r * .86f, c.y - r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(6.dp.toPx()),
    )
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.argb((s.dim.alpha * 255).toInt(), (s.dim.red * 255).toInt(), (s.dim.green * 255).toInt(), (s.dim.blue * 255).toInt())
        textSize = r * .11f
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = when (s.font) {
            FontKind.SERIF -> android.graphics.Typeface.SERIF
            FontKind.MONO -> android.graphics.Typeface.MONOSPACE
            else -> android.graphics.Typeface.DEFAULT
        }
    }
    val steps = 36
    for (i in 0..steps) {
        val a = Math.toRadians(start + sweep * i / steps)
        val major = i % 4 == 0
        val r1 = r * .95f; val r2 = r * if (major) .82f else .89f
        drawLine(
            if (major) s.ink else s.ink.copy(alpha = .45f),
            Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
            Offset(c.x + r2 * cos(a).toFloat(), c.y + r2 * sin(a).toFloat()),
            (if (major) 2.5f else 1.2f).dp.toPx(),
        )
        if (major) {
            val rt = r * .68f
            drawContext.canvas.nativeCanvas.drawText(
                "${(max * i / steps).toInt()}", c.x + rt * cos(a).toFloat(), c.y + rt * sin(a).toFloat() + paint.textSize / 3, paint,
            )
        }
    }
    val a = Math.toRadians(start + sweep * f)
    val tip = Offset(c.x + r * .9f * cos(a).toFloat(), c.y + r * .9f * sin(a).toFloat())
    val tail = Offset(c.x - r * .14f * cos(a).toFloat(), c.y - r * .14f * sin(a).toFloat())
    drawLine(s.warm.copy(alpha = .35f), tail, tip, 9.dp.toPx(), StrokeCap.Round)
    drawLine(s.warm, tail, tip, 3.5f.dp.toPx(), StrokeCap.Round)
    drawCircle(s.ink, 9.dp.toPx())
    drawCircle(s.bg, 4.dp.toPx())
}

private fun DrawScope.segments(f: Float) {
    val s = C.skin
    val n = 30; val gap = 3.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
    for (i in 0 until n) {
        val t = (i + .5f) / n
        val col = when { t > .85f -> s.warm; t > .65f -> s.cool; else -> s.acc }
        val h = size.height * (.45f + .55f * t)
        val lit = t <= f
        drawRect(if (lit) col else s.ink.copy(alpha = .10f), Offset(i * (w + gap), size.height - h), Size(w, h))
        if (lit && s.glow == 1) drawRect(col.copy(alpha = .25f), Offset(i * (w + gap) - 2, size.height - h - 2), Size(w + 4, h + 4))
    }
}

private fun DrawScope.ruler(f: Float) {
    val s = C.skin
    val y = size.height * .35f
    drawLine(s.ink.copy(alpha = .4f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    for (i in 0..36) {
        val x = size.width * i / 36
        val major = i % 6 == 0
        drawLine(s.ink.copy(alpha = if (major) .8f else .35f), Offset(x, y), Offset(x, y + (if (major) 12 else 6).dp.toPx()), 1.dp.toPx())
    }
    val x = size.width * f
    drawLine(s.acc, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
    drawRect(s.acc.copy(alpha = .18f), Offset(0f, y - 4.dp.toPx()), Size(x, 4.dp.toPx()))
}

/** Gear selector strip: P R N D with the current one highlighted. */
@Composable
fun GearStrip(gear: String?, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (g in listOf("P", "R", "N", "D")) {
            val on = gear?.startsWith(g) == true || (g == "D" && gear == "S")
            Text(
                if (on && g == "D" && gear == "S") "S" else g,
                style = MaterialTheme.typography.titleMedium,
                color = if (on) C.Accent else C.Dim.copy(alpha = C.Dim.alpha * .6f),
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

/** Top view of the car with a value at each corner (tyres) or windows shaded by how open they are. */
@Composable
fun CarTopView(
    modifier: Modifier = Modifier,
    windows: List<Int?> = emptyList(),
    doors: List<Int?> = emptyList(),
    trunkOpen: Boolean = false,
) {
    val s = C.skin
    Canvas(modifier) {
        val w = size.height * .46f
        val h = size.height
        val left = (size.width - w) / 2
        val body = carBody(w, h)
        drawContext.canvas.save()
        drawContext.canvas.translate(left, 0f)
        drawPath(body, s.ink.copy(alpha = .08f))
        drawPath(body, s.ink.copy(alpha = .45f), style = Stroke(2.dp.toPx()))
        // glass roof
        drawRoundRect(s.ink.copy(alpha = .12f), Offset(w * .16f, h * .30f), Size(w * .68f, h * .40f), androidx.compose.ui.geometry.CornerRadius(w * .12f))
        // windscreen / rear screen
        drawRoundRect(s.cool.copy(alpha = .25f), Offset(w * .14f, h * .2f), Size(w * .72f, h * .08f), androidx.compose.ui.geometry.CornerRadius(w * .06f))
        drawRoundRect(s.cool.copy(alpha = .18f), Offset(w * .18f, h * .76f), Size(w * .64f, h * .05f), androidx.compose.ui.geometry.CornerRadius(w * .05f))
        // four side windows: brighter = more open
        val wins = listOf(
            Offset(-w * .015f, h * .33f), Offset(w * .955f, h * .33f),
            Offset(-w * .015f, h * .52f), Offset(w * .955f, h * .52f),
        )
        wins.forEachIndexed { i, o ->
            val open = (windows.getOrNull(i) ?: 0) / 100f
            drawRoundRect(lerpColor(s.ink.copy(alpha = .3f), s.acc, open), o, Size(w * .06f, h * .15f), androidx.compose.ui.geometry.CornerRadius(4f))
            if ((doors.getOrNull(i) ?: 0) == 1) drawCircle(s.warm, 6.dp.toPx(), Offset(o.x + if (i % 2 == 0) -10.dp.toPx() else 14.dp.toPx(), o.y + h * .07f))
        }
        if (trunkOpen) drawRoundRect(s.warm, Offset(w * .25f, h * .955f), Size(w * .5f, h * .03f), androidx.compose.ui.geometry.CornerRadius(4f))
        drawContext.canvas.restore()
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))
