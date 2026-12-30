package io.github.aamir21007.dolls.ui

import androidx.compose.ui.geometry.Size
import kotlin.math.ln
import kotlin.math.min

private const val SHAPE = """uniform float2 size;
uniform float2 corner;
uniform float3 rim;
uniform float dark;
uniform float lit;
uniform float4 milk;"""

private const val GLASS = """
half4 main(float2 p) {
    float2 mid = size * 0.5;
    float2 c = p - mid;
    float reach = corner.x;
    float n = corner.y;
    float2 m = clamp((abs(c) - mid + reach) / reach, 0.0, 1.2);
    float f = pow(pow(m.x, n) + pow(m.y, n), 1.0 / n);
    float2 g = f > 0.001 ? pow(m / f, float2(n - 1.0)) : float2(0.0);
    float len = max(length(g), 0.001);
    float deep = max((1.0 - f) * reach / len, 0.0);
    float t = clamp(1.0 - deep / rim.x, 0.0, 1.0);
    float3 col;
    float a = milk.a;
    if (t <= 0.0) {
        col = behind(p, 0.0);
        col = mix(col, milk.rgb, a);
    } else {
        float2 way = g / len * sign(c);
        float k = 1.0 - sqrt(max(1.0 - t * t, 0.0));
        float2 bend = way * (-k * rim.y);
        float clear = smoothstep(0.05, 0.75, t) * 0.85;
        float3 one = behind(p + bend, clear);
        col = float3(behind(p + bend * 0.90, clear).r, one.g, behind(p + bend * 1.10, clear).b);
        a = a * (1.0 - 0.72 * smoothstep(0.0, 0.85, t));
        col = mix(col, milk.rgb, a);
        float up = dot(way, float2(-0.55, -0.835));
        float sun = pow(max(up, 0.0), 1.8);
        float back = pow(max(-up, 0.0), 2.6);
        float line = 1.0 - smoothstep(rim.z * 0.6, rim.z * 1.9, deep);
        float glow = k * k;
        float strong = mix(1.0, 0.62, dark);
        col = mix(col, col * mix(0.86, 0.70, dark), smoothstep(0.25, 0.95, t) * (1.0 - line) * (0.35 + 0.65 * max(-up, 0.0)));
        col += strong * (glow * (0.20 * sun + 0.10 * back) + line * (0.95 * sun + 0.50 * back + 0.16));
    }
    float top = clamp(1.0 - p.y / min(size.y, rim.x * 7.0), 0.0, 1.0);
    col += top * top * mix(0.10, 0.045, dark);
    col = mix(col, float3(1.0), lit * mix(0.35, 0.12, dark));
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

/**
 * What the graphics chip does for every dot of a pane of glass. The middle lets the softened landscape through; along
 * the rim the glass is rounded, so the landscape behind it is squeezed together, splits into a hint of colour and
 * catches the light from the upper left. The same text runs on the phone (Android 13 and newer) and in the preview;
 * older phones get the simpler drawing in Glass.kt.
 */
const val LENS = """
uniform shader soft;
uniform shader sharp;
uniform float2 org;
uniform float2 dots;
uniform float scale;
uniform float fold;
uniform float4 under;
$SHAPE
float3 behind(float2 p, float clear) {
    float2 a = (p - org) / scale;
    float3 c = float3(soft.eval(a / fold).rgb);
    if (clear > 0.0) {
        float2 b = floor(a) + 0.5 + clamp((fract(a) - 0.5) * scale * 0.7, -0.5, 0.5);
        c = mix(c, float3(sharp.eval(b).rgb), clear);
    }
    return mix(c, under.rgb, clamp((a.y - dots.y) * 0.5, 0.0, 1.0));
}
$GLASS"""

/** The same glass over things that move: whatever has been drawn behind it shines through, already softened. */
const val PANE = """
uniform shader content;
$SHAPE
float3 behind(float2 p, float clear) { return float3(content.eval(p).rgb); }
$GLASS"""

/** How the corners of [smooth] look to the lens: how far they reach along the edge, and how square they are. */
class Corner(size: Size, radius: Float) {
    private val most = min(size.width, size.height) / 2; private val r = min(radius, most).coerceAtLeast(0.01f)
    val reach = min(r * 1.45f, most).coerceAtLeast(0.01f)
    val power: Float = run { val c = r * 0.10f + (1.45f - reach / r) * r * 0.62f; (ln(0.5f) / ln(1f - (reach + 3 * c) / (8 * reach))).coerceIn(2f, 8f) }
}
