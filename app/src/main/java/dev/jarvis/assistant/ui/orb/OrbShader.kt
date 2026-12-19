package dev.jarvis.assistant.ui.orb

import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

/**
 * The liquid-glass orb as a GPU shader (AGSL, Android 13 and newer). A hollow glass sphere whose light gathers in curved,
 * silky crescents along the rim (a crisp edge, thin white and violet lines beside it), now and then filling with azure,
 * inside a soft glow. On older Android
 * versions, or if the phone refuses the shader, JarvisOrb draws the simpler canvas version instead.
 */
internal object OrbShader {
    const val AGSL = """
uniform float2 uSize;
uniform float uTime;
uniform float3 uTint;
uniform float uGlow;
uniform float uEnergy;

float sq(float x) {
    return x * x;
}

float sstep(float a, float b, float x) {
    float k = clamp((x - a) / (b - a), 0.0, 1.0);
    return k * k * (3.0 - 2.0 * k);
}

half4 main(float2 fc) {
    float2 q = (fc - uSize * 0.5) / (uSize.x * 0.5 * 0.62);
    float px = q.x;
    float py = q.y;
    float t = uTime;
    float r = length(q);
    float3 tint = uTint;
    float3 white = float3(0.80, 0.94, 1.0);
    float3 violet = float3(0.42, 0.22, 0.95);
    float3 cyan = float3(0.30, 0.75, 1.0);
    float wx = px + 0.07 * sin(2.1 * py + 0.8 * t) + 0.04 * sin(3.7 * px - 0.6 * t + 1.0);
    float wy = py + 0.07 * sin(2.3 * px - 0.7 * t + 2.0) + 0.04 * sin(3.3 * py + 0.9 * t);
    float f = sstep(0.62, 0.95, 0.5 + 0.5 * sin(0.42 * t - 0.6));
    float a = 0.38 * t + 0.9;
    float d = 0.42 + 0.50 * (1.0 - f) + 0.10 * sin(0.8 * t);
    float rr = 1.05 + 0.25 * f + 0.10 * sin(0.6 * t + 1.0);
    float slide = sstep(0.55, 1.0, f) * 1.6;
    float cx = -d * cos(a) - slide * cos(a);
    float cy = -d * sin(a) - slide * sin(a);
    float u = length(float2(wx - cx, wy - cy)) - rr;
    float disc = r < 1.0 ? 1.0 : 0.0;
    float outside = 1.0 - disc;
    float edge = clamp((1.0 - r) / 0.012, 0.0, 1.0);
    float rc = clamp(r, 0.0, 1.0);
    float z = sqrt(clamp(1.0 - rc * rc, 0.0, 1.0));
    float fres = pow(1.0 - z, 2.2);
    float lit = sstep(-0.02, 0.10, u);
    float sm = 0.5 + 0.5 * sin(3.1 * wx + 1.7 * sin(2.0 * wy + 0.5 * t) + 0.35 * t) * sin(2.6 * wy + 1.3 * sin(1.9 * wx - 0.4 * t) - 0.3 * t);
    float sm2 = 0.5 + 0.5 * sin(5.3 * (wx + wy) + 2.2 * sin(3.1 * wx - wy + 0.2 * t));
    float smoke = 0.65 * sm + 0.35 * sm2;
    float up = max(u, 0.0);
    float body = 0.10 + 0.90 * exp(-up / 0.30);
    float3 col = float3(0.004, 0.014, 0.075) * (0.5 + 0.8 * r);
    float3 litcol = tint * (0.10 + 0.75 * body * (0.45 + 0.55 * smoke) + 0.10 * f);
    litcol += cyan * ((0.22 + 0.14 * smoke) * f * sstep(-0.3, 0.6, u));
    col += litcol * lit * (0.55 + 0.45 * (1.0 - fres));
    float l1 = exp(-sq((u - 0.07 - 0.02 * sin(4.0 * wx + t)) / 0.012));
    float l2 = exp(-sq((u - 0.16 - 0.02 * sin(4.0 * wx + t + 1.0)) / 0.010));
    float l3 = exp(-sq((u - 0.26 - 0.02 * sin(4.0 * wx + t + 2.0)) / 0.012));
    float l4 = exp(-sq((u + 0.05 - 0.02 * sin(4.0 * wx + t + 3.0)) / 0.012));
    float sk = 0.4 + 0.6 * smoke;
    col += (l1 * 0.55 * white + l2 * 0.35 * violet + l3 * 0.22 * tint + l4 * 0.35 * violet) * sk * uEnergy * disc;
    col += exp(-sq(u / 0.012)) * 0.9 * uEnergy * (white * 0.9 + tint * 0.2) * disc;
    col += exp(-up / 0.10) * 0.35 * (u > 0.0 ? 1.0 : 0.0) * tint * disc;
    float side = sstep(-0.1, 0.4, u);
    float rimline = exp(-sq((r - 0.985) / 0.014));
    col += rimline * (0.22 + 0.9 * side) * (tint * 0.55 + white * 0.5);
    col += fres * 0.10 * side * tint;
    col *= disc * edge;
    float hal = exp(-sq((r - 1.0) / 0.42)) * (0.10 + 0.16 * f) * uGlow;
    col += hal * outside * tint;
    col += exp(-sq((r - 1.0) / 0.05)) * 0.25 * (0.3 + 0.7 * side) * outside * white;
    col = 1.0 - exp(-col * 1.55);
    float alpha = clamp(max(col.r, max(col.g, col.b)), 0.0, 1.0);
    return half4(half3(col), half(alpha));
}
"""

    /** Null when the phone refuses the shader; the caller then draws the canvas version. */
    @RequiresApi(33)
    fun create(): Any? = try {
        RuntimeShader(AGSL)
    } catch (_: Exception) {
        null
    }

    @RequiresApi(33)
    fun brush(shader: Any, widthPx: Float, heightPx: Float, time: Float, tint: Color, glow: Float, energy: Float): Brush {
        val s = shader as RuntimeShader
        s.setFloatUniform("uSize", widthPx, heightPx)
        s.setFloatUniform("uTime", time)
        s.setFloatUniform("uTint", tint.red, tint.green, tint.blue)
        s.setFloatUniform("uGlow", glow)
        s.setFloatUniform("uEnergy", energy)
        return ShaderBrush(s)
    }
}
