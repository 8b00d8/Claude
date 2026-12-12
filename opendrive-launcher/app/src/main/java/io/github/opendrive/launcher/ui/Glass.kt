package io.github.opendrive.launcher.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Liquid Glass refraction, as an AGSL shader (Android 13+). Inside a band along the panel's edge
 * the backdrop is bent towards the centre, the way light bends through the rounded rim of a thick
 * piece of glass, with a little chromatic split between red, green and blue.
 */
private const val LIQUID_GLASS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float band;
uniform float strength;

float sdf(float2 p) {
    float2 c = size * 0.5;
    float2 q = abs(p - c) - (c - float2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

half4 main(float2 p) {
    float d = sdf(p);
    float2 n = float2(sdf(p + float2(1.0, 0.0)) - sdf(p - float2(1.0, 0.0)),
                      sdf(p + float2(0.0, 1.0)) - sdf(p - float2(0.0, 1.0)));
    n = n / max(length(n), 0.0001);
    float inside = clamp(-d, 0.0, band);
    float t = 1.0 - inside / band;
    float bend = strength * t * t * t;
    float2 o = -n * bend;
    half4 g = content.eval(p + o);
    half r = content.eval(p + o * 1.18).r;
    half b = content.eval(p + o * 0.82).b;
    // a thin bright line where the light enters the glass, strongest at the top-left
    float rim = smoothstep(2.5, 0.0, inside) * (0.55 + 0.45 * dot(n, normalize(float2(-0.6, -1.0))));
    half3 col = half3(r, g.g, b) + half3(rim * 0.35);
    return half4(col, g.a);
}
"""

private class GlassShader @RequiresApi(33) constructor() {
    val shader = RuntimeShader(LIQUID_GLASS)
}

/** Draws the part of the blurred wallpaper that lies under this element. */
private fun DrawScope.drawBackdrop(bd: Backdrop, pos: Offset) {
    val img = bd.blurred
    val sx = img.width / bd.width.toFloat()
    val sy = img.height / bd.height.toFloat()
    // visible part, in root pixels, clamped to the wallpaper
    val left = max(0f, pos.x); val top = max(0f, pos.y)
    val right = min(bd.width.toFloat(), pos.x + size.width)
    val bottom = min(bd.height.toFloat(), pos.y + size.height)
    if (right - left < 1f || bottom - top < 1f) return
    val src = IntOffset((left * sx).toInt().coerceIn(0, img.width - 1), (top * sy).toInt().coerceIn(0, img.height - 1))
    val srcSize = IntSize(
        ((right - left) * sx).roundToInt().coerceIn(1, img.width - src.x),
        ((bottom - top) * sy).roundToInt().coerceIn(1, img.height - src.y),
    )
    drawImage(
        img, src, srcSize,
        dstOffset = IntOffset((left - pos.x).roundToInt(), (top - pos.y).roundToInt()),
        dstSize = IntSize((right - left).roundToInt(), (bottom - top).roundToInt()),
        filterQuality = FilterQuality.High,
    )
}

/**
 * The surface every card is made of. Its material follows the theme: Liquid Glass (blurred,
 * refracting backdrop with a specular rim), solid, outlined neon, HUD brackets or brutalist.
 */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    shape: CornerBasedShape = C.Shape,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val s = C.skin
    val bw = s.border.dp
    val click = if (onClick != null) Modifier.clickable(
        remember { MutableInteractionSource() }, ripple(color = s.acc), onClick = onClick,
    ) else Modifier

    when (s.style) {
        Style.GLASS, Style.CLEAR -> GlassSurface(modifier, shape, click, padding, content)
        Style.SOLID -> Box(
            modifier
                .clip(shape)
                .background(Brush.verticalGradient(listOf(s.panel, s.panel.copy(alpha = min(1f, s.panel.alpha + .05f)))))
                .border(bw, Brush.verticalGradient(listOf(s.line, s.line.copy(alpha = s.line.alpha * .4f))), shape)
                .then(click)
                .padding(padding),
            content = content,
        )
        Style.OUTLINE -> Box(
            modifier
                .then(if (s.glow == 1) Modifier.shadow(14.dp, shape, ambientColor = s.line, spotColor = s.line) else Modifier)
                .clip(shape)
                .background(s.panel)
                .border(bw, s.line, shape)
                .then(click)
                .padding(padding),
            content = content,
        )
        Style.HUD -> Box(
            modifier
                .clip(shape)
                .background(Brush.linearGradient(listOf(s.panel, s.panel.copy(alpha = s.panel.alpha * .5f))))
                .border(bw, s.line.copy(alpha = s.line.alpha * .6f), shape)
                .drawWithContent {
                    drawContent()
                    val l = 18.dp.toPx(); val w = 2.5.dp.toPx(); val i = 7.dp.toPx()
                    val col = s.acc
                    fun bracket(x: Float, y: Float, dx: Float, dy: Float) {
                        drawLine(col, Offset(x, y), Offset(x + dx * l, y), w, StrokeCap.Square)
                        drawLine(col, Offset(x, y), Offset(x, y + dy * l), w, StrokeCap.Square)
                    }
                    bracket(i, size.height - i, 1f, -1f)
                    bracket(size.width - i, i, -1f, 1f)
                    // scale ticks along the top edge
                    var x = size.width * .3f
                    while (x < size.width * .7f) { drawLine(col.copy(alpha = .35f), Offset(x, 0f), Offset(x, 5.dp.toPx()), 1.dp.toPx()); x += 8.dp.toPx() }
                }
                .then(click)
                .padding(padding),
            content = content,
        )
        Style.BRUTAL -> Box(
            modifier
                .drawBehind {
                    val o = 6.dp.toPx()
                    translate(o, o) { drawOutline(shape.createOutline(size, layoutDirection, this), Color(0xFF111111)) }
                }
                .clip(shape)
                .background(s.panel)
                .border(bw, s.line, shape)
                .then(click)
                .padding(padding),
            content = content,
        )
    }
}

@Composable
private fun GlassSurface(
    modifier: Modifier,
    shape: CornerBasedShape,
    click: Modifier,
    padding: Dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val s = C.skin
    val bd = LocalBackdrop.current
    var pos by remember { mutableStateOf(Offset.Zero) }
    val glass = remember { if (Build.VERSION.SDK_INT >= 33) GlassShader() else null }
    val clear = s.style == Style.CLEAR

    Box(
        modifier
            .onGloballyPositioned { pos = it.positionInRoot() }
            .clip(shape),
    ) {
        // 1. the backdrop, blurred and bent at the rim
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (glass != null && Build.VERSION.SDK_INT >= 33 && size.width > 0f) {
                        val r = min(shape.topStart.toPx(size, this), min(size.width, size.height) / 2)
                        glass.shader.setFloatUniform("size", size.width, size.height)
                        glass.shader.setFloatUniform("radius", r)
                        glass.shader.setFloatUniform("band", min(28.dp.toPx(), min(size.width, size.height) / 3))
                        glass.shader.setFloatUniform("strength", (if (clear) 16 else 22).dp.toPx())
                        renderEffect = RenderEffect.createRuntimeShaderEffect(glass.shader, "content").asComposeRenderEffect()
                    }
                }
                .drawBehind {
                    if (bd != null) drawBackdrop(bd, pos) else drawRect(s.bg)
                },
        )
        // 2. tint, inner light and the specular rim
        Box(
            Modifier
                .matchParentSize()
                .background(s.panel)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = if (s.light) .30f else .10f), Color.Transparent, Color.Black.copy(alpha = if (s.light) 0f else .06f)),
                    )
                )
                .drawBehind {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val w = 1.3.dp.toPx()
                    drawOutline(
                        outline,
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = if (clear) .85f else .65f), Color.White.copy(alpha = .08f), Color.White.copy(alpha = .35f)),
                            Offset(0f, 0f), Offset(size.width, size.height),
                        ),
                        style = Stroke(w * 2),
                    )
                    if (Build.VERSION.SDK_INT < 33) {
                        // without the shader, suggest the glass edge with a soft inner glow
                        drawOutline(outline, Color.White.copy(alpha = .07f), style = Stroke(10.dp.toPx()))
                    }
                },
        )
        Box(Modifier.then(click).padding(padding), content = content)
    }
}

/** Small round or squircle button background that suits the theme. */
fun Modifier.chip(shape: CornerBasedShape, selected: Boolean = false): Modifier {
    val s = C.skin
    val fill = if (selected) s.acc else C.Button
    val base = this.clip(shape).background(fill)
    return when (s.style) {
        Style.BRUTAL -> base.border(2.dp, s.line, shape)
        Style.OUTLINE, Style.HUD -> base.border(1.dp, if (selected) s.acc else s.line.copy(alpha = s.line.alpha * .7f), shape)
        Style.GLASS, Style.CLEAR -> base.border(1.dp, Color.White.copy(alpha = if (selected) .4f else .18f), shape)
        else -> base
    }
}

/** A tiny path helper for the car outline drawings. */
fun carBody(w: Float, h: Float): Path = Path().apply {
    moveTo(w * .5f, 0f)
    cubicTo(w * .9f, 0f, w, h * .06f, w, h * .2f)
    lineTo(w, h * .84f)
    cubicTo(w, h * .96f, w * .86f, h, w * .5f, h)
    cubicTo(w * .14f, h, 0f, h * .96f, 0f, h * .84f)
    lineTo(0f, h * .2f)
    cubicTo(0f, h * .06f, w * .1f, 0f, w * .5f, 0f)
    close()
}
