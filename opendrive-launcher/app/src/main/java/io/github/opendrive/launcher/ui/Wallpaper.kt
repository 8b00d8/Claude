package io.github.opendrive.launcher.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The theme wallpaper, rendered once into a bitmap, plus a small blurred copy that the Liquid
 * Glass panels sample from (see Glass.kt).
 */
class Backdrop(val sharp: ImageBitmap, val blurred: ImageBitmap, val width: Int, val height: Int)

object Wallpaper {

    fun render(skin: Skin, w: Int, h: Int, density: Float): ImageBitmap {
        val img = ImageBitmap(max(1, w), max(1, h))
        val scope = CanvasDrawScope()
        scope.draw(Density(density), LayoutDirection.Ltr, Canvas(img), Size(w.toFloat(), h.toFloat())) {
            paint(skin, density)
        }
        return img
    }

    /** Renders the wallpaper and its blurred copy for glass panels. Call off the main thread. */
    fun backdrop(skin: Skin, w: Int, h: Int, density: Float): Backdrop {
        val sharp = render(skin, w, h, density)
        val blurred = if (skin.isGlass) {
            val factor = 6
            val small = Bitmap.createScaledBitmap(
                sharp.asAndroidBitmap(), max(1, w / factor), max(1, h / factor), true,
            ).copy(Bitmap.Config.ARGB_8888, true)
            blur(small, if (skin.style == Style.CLEAR) 1 else 5, if (skin.style == Style.CLEAR) 1.15f else 1.6f)
            small.asImageBitmap()
        } else sharp
        return Backdrop(sharp, blurred, w, h)
    }

    // ---- painters ----

    private fun DrawScope.paint(s: Skin, d: Float) {
        val c = s.wallColors
        val W = size.width; val H = size.height; val M = max(W, H)
        drawRect(s.bg)
        when (s.wall) {
            Wall.MESH -> {
                val spots = listOf(Offset(.12f, .18f), Offset(.88f, .12f), Offset(.28f, .92f), Offset(.82f, .82f))
                spots.forEachIndexed { i, p ->
                    val col = c[i % c.size]
                    drawCircle(
                        Brush.radialGradient(listOf(col, col.copy(alpha = 0f)), Offset(p.x * W, p.y * H), M * .62f),
                        M * .62f, Offset(p.x * W, p.y * H),
                    )
                }
                // a gentle sheen across the middle, like a product photo
                drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (s.light) .25f else .05f), Color.Transparent),
                    Offset(0f, 0f), Offset(W * .6f, H)))
            }
            Wall.SYNTH -> {
                val horizon = H * .56f
                drawRect(Brush.verticalGradient(listOf(c[0], c[1], Color(0xFF4A0E5C)), 0f, horizon), size = Size(W, horizon))
                val sunR = min(W, H) * .26f
                val sun = Offset(W * .62f, horizon - sunR * .25f)
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE259), Color(0xFFFF7A3D), c[2]), sun.y - sunR, sun.y + sunR), sunR, sun)
                var y = sun.y + sunR * .05f; var gap = 2f * d
                while (y < sun.y + sunR) { drawRect(c[1], Offset(sun.x - sunR, y), Size(sunR * 2, gap)); y += gap * 4; gap *= 1.25f }
                drawRect(c[0], Offset(0f, horizon), Size(W, H - horizon))
                val line = c[2].copy(alpha = .75f)
                for (i in 0..14) { // receding horizontal lines
                    val t = i / 14f; val yy = horizon + (H - horizon) * t * t
                    drawLine(line, Offset(0f, yy), Offset(W, yy), 1.2f * d)
                }
                for (i in -12..12) { // converging verticals
                    val x0 = W / 2 + i * W * .035f
                    drawLine(line, Offset(x0, horizon), Offset(W / 2 + i * W * .22f, H), 1.2f * d)
                }
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, c[3].copy(alpha = .22f), Color.Transparent), horizon - 40 * d, horizon + 40 * d))
            }
            Wall.CARBON -> {
                val cell = 7f * d
                var y = 0f; var row = 0
                while (y < H) {
                    var x = 0f; var col = 0
                    while (x < W) {
                        val flip = (row + col) % 2 == 0
                        val a = if (flip) Color(0xFF262626) else Color(0xFF121212)
                        val b = if (flip) Color(0xFF121212) else Color(0xFF242424)
                        drawRect(Brush.linearGradient(listOf(a, b), Offset(x, y), Offset(x + cell, y + cell)), Offset(x, y), Size(cell, cell))
                        x += cell; col++
                    }
                    y += cell; row++
                }
                drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .7f)), Offset(W / 2, H / 2), M * .75f))
                drawRect(Brush.linearGradient(listOf(Color.Transparent, s.acc.copy(alpha = .16f), Color.Transparent), Offset(W * .3f, 0f), Offset(W * .7f, H)))
            }
            Wall.VIGNETTE -> {
                drawRect(Brush.radialGradient(listOf(c[0], c[1]), Offset(W * .5f, H * .35f), M * .8f))
                for (i in 0 until 3) { // fine gold pinstripes
                    val yy = H * (.86f + i * .012f)
                    drawLine(s.acc.copy(alpha = .10f), Offset(0f, yy), Offset(W, yy), d * .8f)
                }
            }
            Wall.SCAN -> {
                drawRect(Brush.radialGradient(listOf(Color(0xFF0B2A10), c[0]), Offset(W / 2, H / 2), M * .7f))
                var y = 0f
                while (y < H) { drawRect(Color.Black.copy(alpha = .35f), Offset(0f, y), Size(W, d)); y += 3 * d }
            }
            Wall.PAPER -> {
                drawRect(Brush.verticalGradient(listOf(c[0], c[1])))
                val r = Random(7)
                val pts = List(28000) { Offset(r.nextFloat() * W, r.nextFloat() * H) }
                drawPoints(pts, PointMode.Points, Color.Black.copy(alpha = .06f), d)
            }
            Wall.AURORA -> {
                val r = Random(3)
                drawPoints(List(260) { Offset(r.nextFloat() * W, r.nextFloat() * H * .7f) }, PointMode.Points, Color.White.copy(alpha = .5f), d * 1.6f, StrokeCap.Round)
                listOf(c[1] to .30f, c[2] to .45f, c[3] to .58f).forEachIndexed { k, (col, base) ->
                    val p = Path()
                    val amp = H * .08f
                    p.moveTo(0f, H * base)
                    var x = 0f
                    while (x <= W) { p.lineTo(x, H * base + amp * sin(x / W * 2 * PI * (1.3 + k * .4) + k).toFloat()); x += W / 60 }
                    x = W
                    while (x >= 0) { p.lineTo(x, H * base + H * .32f + amp * sin(x / W * 2 * PI * (1.1 + k * .3) + k * 2).toFloat()); x -= W / 60 }
                    p.close()
                    drawPath(p, Brush.verticalGradient(listOf(Color.Transparent, col.copy(alpha = .55f), Color.Transparent), H * base - amp, H * base + H * .32f + amp))
                }
            }
            Wall.DOTS -> {
                drawRect(Brush.radialGradient(listOf(c[1], c[0]), Offset(W / 2, H * .4f), M * .7f))
                val step = 6 * d
                val pts = ArrayList<Offset>()
                var y = step / 2
                while (y < H) { var x = step / 2; while (x < W) { pts += Offset(x, y); x += step }; y += step }
                drawPoints(pts, PointMode.Points, s.acc.copy(alpha = .07f), 2.2f * d, StrokeCap.Round)
            }
            Wall.HEX -> {
                drawRect(Brush.radialGradient(listOf(c[1], c[0]), Offset(W * .5f, H * .45f), M * .7f))
                val r = 26 * d; val hw = sqrt(3f) * r
                val line = s.acc.copy(alpha = .09f)
                var row = 0; var y = 0f
                while (y < H + r) {
                    var x = if (row % 2 == 0) 0f else hw / 2
                    while (x < W + hw) {
                        val p = Path()
                        for (k in 0..5) {
                            val a = PI / 3 * k + PI / 6
                            val px = x + r * cos(a).toFloat(); val py = y + r * sin(a).toFloat()
                            if (k == 0) p.moveTo(px, py) else p.lineTo(px, py)
                        }
                        p.close(); drawPath(p, line, style = Stroke(d))
                        x += hw
                    }
                    y += r * 1.5f; row++
                }
            }
            Wall.CONFETTI -> {
                val r = Random(11)
                val ink = Color(0xFF111111)
                repeat(26) { i ->
                    val col = c[1 + i % 3]
                    val p = Offset(r.nextFloat() * W, r.nextFloat() * H)
                    val sz = (18 + r.nextFloat() * 46) * d
                    when (i % 3) {
                        0 -> { drawCircle(col, sz / 2, p); drawCircle(ink, sz / 2, p, style = Stroke(2.5f * d)) }
                        1 -> rotate(r.nextFloat() * 90, p) {
                            drawRect(col, p - Offset(sz / 2, sz / 2), Size(sz, sz))
                            drawRect(ink, p - Offset(sz / 2, sz / 2), Size(sz, sz), style = Stroke(2.5f * d))
                        }
                        else -> {
                            val path = Path(); path.moveTo(p.x - sz, p.y)
                            for (k in 1..4) path.quadraticTo(p.x - sz + (k - .5f) * sz / 2, p.y + (if (k % 2 == 0) -1 else 1) * sz / 3, p.x - sz + k * sz / 2, p.y)
                            drawPath(path, col, style = Stroke(7f * d, cap = StrokeCap.Round))
                        }
                    }
                }
            }
            Wall.TOPO -> {
                drawRect(Brush.linearGradient(listOf(c[0], c[1]), Offset(0f, 0f), Offset(W, H)))
                val centres = listOf(Offset(W * .25f, H * .35f), Offset(W * .8f, H * .7f))
                for (cen in centres) for (k in 1..16) {
                    val p = Path(); val base = k * 22f * d
                    for (j in 0..72) {
                        val a = j / 72.0 * 2 * PI
                        val rr = base * (1 + .12f * sin(a * 3 + k * .5).toFloat() + .06f * cos(a * 5).toFloat())
                        val px = cen.x + rr * cos(a).toFloat(); val py = cen.y + rr * .7f * sin(a).toFloat()
                        if (j == 0) p.moveTo(px, py) else p.lineTo(px, py)
                    }
                    p.close(); drawPath(p, lerp(c[2], s.acc, .2f).copy(alpha = .28f), style = Stroke(d))
                }
            }
        }
    }

    // ---- blur: three box passes approximate a gaussian; also boosts saturation like real glass ----

    private fun blur(bmp: Bitmap, radius: Int, saturation: Float) {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(3) {
            boxH(px, tmp, w, h, radius)
            boxV(tmp, px, w, h, radius)
        }
        if (saturation != 1f) for (i in px.indices) {
            val p = px[i]
            val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            fun sat(v: Int) = (l + (v - l) * saturation).toInt().coerceIn(0, 255)
            px[i] = (p and -0x1000000) or (sat(r) shl 16) or (sat(g) shl 8) or sat(b)
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun boxH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            var ra = 0; var rr = 0; var rg = 0; var rb = 0
            val row = y * w
            for (i in -r..r) {
                val p = src[row + i.coerceIn(0, w - 1)]
                ra += p ushr 24; rr += (p shr 16) and 255; rg += (p shr 8) and 255; rb += p and 255
            }
            for (x in 0 until w) {
                dst[row + x] = ((ra / div) shl 24) or ((rr / div) shl 16) or ((rg / div) shl 8) or (rb / div)
                val pOut = src[row + (x - r).coerceIn(0, w - 1)]
                val pIn = src[row + (x + r + 1).coerceIn(0, w - 1)]
                ra += (pIn ushr 24) - (pOut ushr 24)
                rr += ((pIn shr 16) and 255) - ((pOut shr 16) and 255)
                rg += ((pIn shr 8) and 255) - ((pOut shr 8) and 255)
                rb += (pIn and 255) - (pOut and 255)
            }
        }
    }

    private fun boxV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (x in 0 until w) {
            var ra = 0; var rr = 0; var rg = 0; var rb = 0
            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                ra += p ushr 24; rr += (p shr 16) and 255; rg += (p shr 8) and 255; rb += p and 255
            }
            for (y in 0 until h) {
                dst[y * w + x] = ((ra / div) shl 24) or ((rr / div) shl 16) or ((rg / div) shl 8) or (rb / div)
                val pOut = src[(y - r).coerceIn(0, h - 1) * w + x]
                val pIn = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                ra += (pIn ushr 24) - (pOut ushr 24)
                rr += ((pIn shr 16) and 255) - ((pOut shr 16) and 255)
                rg += ((pIn shr 8) and 255) - ((pOut shr 8) and 255)
                rb += (pIn and 255) - (pOut and 255)
            }
        }
    }
}
