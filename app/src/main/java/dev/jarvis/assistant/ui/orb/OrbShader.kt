package dev.jarvis.assistant.ui.orb

import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

/**
 * The liquid-glass orb as a GPU shader (AGSL, Android 13 and newer). A sphere whose lit region has a curved, silky fold
 * with a bright line and a violet line beside it, swept slowly back and forth, inside a soft glow. On older Android
 * versions, or if the phone refuses the shader, JarvisOrb draws the simpler canvas version instead.
 */
internal object OrbShader {
    const val AGSL = """
uniform float2 uSize;
uniform float uTime;
uniform float3 uTint;
uniform float uGlow;
uniform float uEnergy;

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
    float3 white = float3(0.85, 0.95, 1.0);
    // The violet line is pulled towards the chosen colour so a green or red orb is not crossed by a blue-violet stripe.
    float3 purple = mix(float3(0.45, 0.25, 1.0), tint, 0.45);
    float a = 0.55 * t + 0.6;
    float dx = cos(a);
    float dy = sin(a);
    float warp = 0.17 * sin(1.9 * py + 1.1 * t + 0.5) + 0.13 * sin(2.4 * px - 0.9 * t) + 0.04 * sin(4.5 * (px + py) + 1.5 * t);
    float g = px * dx + py * dy + warp + 0.55 * sin(0.31 * t + 1.0) * (r * r - 0.5);
    float level = 0.15 + 0.85 * sin(0.45 * t);
    float s = level - g;
    float disc = r < 1.0 ? 1.0 : 0.0;
    float outside = r >= 1.0 ? 1.0 : 0.0;
    float edge = clamp((1.0 - r) / 0.012, 0.0, 1.0);
    float inside = sstep(-0.03, 0.30, s);
    float near = exp(-max(s, 0.0) / 0.24) * inside;
    float low = 0.5 + 0.5 * sin(2.0 * px + 0.7 * t) * sin(1.7 * py - 0.5 * t);
    float bright = 0.18 + 0.55 * near + 0.18 * low * inside;
    float rc = clamp(r, 0.0, 1.0);
    float3 fillcol = tint * (bright * 1.05) * (0.75 + 0.25 * (1.0 - rc * rc));
    // The dark side of the glass is the chosen colour, very dark (it used to be a fixed navy, which stayed blue for every colour).
    float3 inner = tint * tint * 0.14 + float3(0.003, 0.003, 0.003);
    float3 base = inner * (0.4 + 0.8 * r);
    float3 col = base + fillcol * inside;
    float silk = pow(0.5 + 0.5 * sin(26.0 * (s + 0.10 * sin(3.0 * px + t) + 0.06 * sin(5.0 * py - 0.8 * t))), 10.0);
    col += silk * 0.16 * exp(-abs(s) / 0.45) * disc * (tint * 0.9 + white * 0.3);
    float ridge1 = exp(-(s / 0.026) * (s / 0.026)) * 0.70 + exp(-abs(s) / 0.10) * 0.22;
    float ridge2 = exp(-((s - 0.11) / 0.020) * ((s - 0.11) / 0.020)) * 0.55;
    float ridge3 = exp(-((s + 0.08) / 0.025) * ((s + 0.08) / 0.025)) * 0.30;
    col += ridge1 * uEnergy * (white * 0.85 + tint * 0.25);
    col += ridge2 * uEnergy * purple;
    col += ridge3 * tint;
    float fres = sstep(0.90, 1.0, r);
    float meet = exp(-(s / 0.16) * (s / 0.16));
    float rim = fres * (0.08 + 1.0 * meet + 0.55 * sstep(0.0, 0.5, s) * (1.0 - 0.5 * (1.0 - sstep(0.9, 1.0, r))));
    col += rim * (tint * 0.6 + white * 0.55);
    col *= disc * edge;
    float halo = exp(-((r - 1.0) / 0.30) * ((r - 1.0) / 0.30)) * (0.07 + 0.16 * sstep(-0.4, 0.6, level)) * uGlow;
    col += halo * outside * tint;
    col += exp(-((r - 1.0) / 0.05) * ((r - 1.0) / 0.05)) * 0.22 * (meet + 0.3 * sstep(0.0, 0.5, s)) * outside * white;
    col = 1.0 - exp(-col * 1.5);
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
