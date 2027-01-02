package com.shiny.music.ui.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.shiny.music.ui.component.LocalGlassEffectConfig
import com.shiny.music.ui.component.backdrop.BackdropEffectScope
import com.shiny.music.ui.component.backdrop.effects.runtimeShaderEffect
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.AppTheme
import com.shiny.music.ui.liquid.customize.CustomizeLook
import kotlinx.coroutines.launch

@Composable
internal fun opticalGlassEnabled() =
    CustomizeLook.theme == AppTheme.LiquidGlass && LocalGlassEffectConfig.current.glassAvailable

@Composable
internal fun opticalMotionEnabled() = CustomizeLook.animations && !rememberReducedMotion() &&
    !CustomizeLook.glassTuning.value.low

// A smooth pulse between adjacent stops. Reverse drags follow the same curve.
internal fun lensTravel(position: Float): Float {
    val t = position - kotlin.math.floor(position)
    val pulse = 4f * t * (1f - t)
    return pulse * pulse
}

// Coordinates are in the downsampled layer, including the blur gutter.
// Bend only the shoulder of the lens so text beneath the centre stays stable.
private const val LensSource = """
uniform shader content;
uniform float2 extent;
uniform float gutter;
uniform float radius;
uniform float shoulder;
uniform float bend;
uniform float split;
uniform float shield;

half4 main(float2 xy) {
    float2 p = xy - gutter - extent;
    float2 q = abs(p) - extent + radius;
    float2 outer = max(q, float2(0.0));
    float len = length(outer);
    float depth = radius - len - min(max(q.x, q.y), 0.0);
    float2 axis = q.x > q.y ? float2(1.0,0.0) : float2(0.0,1.0);
    float2 normal = sign(p) * (len > 0.001 ? outer / max(len, 0.001) : axis);
    float bevel = 1.0 - smoothstep(0.0, shoulder, max(0.0, depth));
    float2 samplePos = xy - normal * (bend * bevel * bevel);
    half4 c = content.eval(samplePos);
    if (split > 0.0 && bevel > 0.01) {
        float2 delta = normal * (split * bevel);
        c.r = content.eval(samplePos + delta).r;
        c.b = content.eval(samplePos - delta).b;
    }
    float3 rgb = float3(c.rgb);
    float light = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    rgb *= 1.0 - shield * smoothstep(0.18, 0.88, light);
    float glint = dot(normal, float2(-0.48,-0.877));
    rgb += float3(0.84,0.93,1.0) * (0.028 + 0.105 * glint * glint) * bevel * bevel * float(c.a);
    return half4(half3(min(rgb, float3(c.a))), c.a);
}
"""

@androidx.annotation.RequiresApi(33)
internal fun BackdropEffectScope.opticalLens(scale: Float, width: Float, amount: Float, disperse: Boolean, shield: Float) {
    val bounds = size
    val limit = bounds.minDimension * 0.5f
    if (limit <= 0f) return
    val corner = (shape as? CornerBasedShape)?.topStart?.toPx(bounds / scale, this)
    val inset = padding.toInt().toFloat()
    try {
        runtimeShaderEffect("shiny.optical", LensSource, "content") {
            setFloatUniform("extent", bounds.width / 2f, bounds.height / 2f)
            setFloatUniform("gutter", inset)
            setFloatUniform("radius", corner?.let { (it * scale).coerceAtMost(limit) } ?: limit)
            setFloatUniform("shoulder", width.coerceIn(0.01f, maxOf(0.01f, limit * 0.83f)))
            setFloatUniform("bend", amount.coerceAtMost(limit * 0.48f))
            setFloatUniform("split", if (disperse) 0.65f * density * scale else 0f)
            setFloatUniform("shield", shield)
        }
    } catch (_: IllegalArgumentException) {
        // Keep the preceding blur and tint if a vendor rejects the shader.
    }
}

internal val Rim = Brush.linearGradient(
    0f to Color(0x6AFFFFFF), 0.34f to Color(0x15E4F4FF),
    0.67f to Color(0x0FFFFFFF), 1f to Color(0x44DBEAFF),
)
private val Wash = Brush.verticalGradient(
    0f to Color(0x14FFFFFF), 0.48f to Color(0x03FFFFFF), 1f to Color(0x09131F42),
)

// Scrolling groups and popup windows have no independent backdrop. Keep them cheap.
internal fun Modifier.opticalPanel(shape: Shape, fill: Color) =
    clip(shape).background(fill).background(Wash).border(0.75.dp, Rim, shape)

@Composable
internal fun Modifier.opticalResponse(shape: Shape, deform: Boolean): Modifier {
    if (!opticalMotionEnabled()) return this
    val force = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var point by remember { mutableStateOf(Offset.Zero) }
    return pointerInput(Unit) {
        awaitEachGesture {
            val start = awaitFirstDown(false, PointerEventPass.Initial)
            point = start.position
            scope.launch { force.animateTo(1f, spring(0.9f, 680f)) }
            try {
                while (true) {
                    val next = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == start.id } ?: break
                    if (!next.pressed) break
                    point = next.position
                }
            } finally {
                scope.launch { force.animateTo(0f, spring(0.68f, 410f)) }
            }
        }
    }.then(if (deform) Modifier.graphicsLayer {
        val f = force.value
        scaleX = 1f + 0.009f * f
        scaleY = 1f - 0.025f * f
        translationX = (point.x / size.width.coerceAtLeast(1f) - 0.5f).coerceIn(-0.5f, 0.5f) * 3.dp.toPx() * f
    } else Modifier).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(1.25.dp.toPx())
        val glow = Brush.radialGradient(listOf(Color.White, Color.Transparent), point, 96.dp.toPx())
        onDrawWithContent {
            drawContent()
            val f = force.value.coerceIn(0f, 1f)
            if (f > 0f) {
                drawOutline(outline, glow, alpha = 0.085f * f)
                drawOutline(outline, glow, alpha = 0.55f * f, style = stroke)
            }
        }
    }
}
