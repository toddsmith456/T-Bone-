// SPDX-License-Identifier: MIT
package dev.meadowmark.scene

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb

/**
 * The sky as one AGSL pass (Android 13+): a three-stop vertical gradient plus
 * the sun (or moon) bloom, finished with per-pixel dithering so the long,
 * gentle gradient never shows bands on 8-bit panels.
 *
 * Older devices use [LandscapePainter]'s gradient-brush fallback instead.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class SkyShader private constructor(private val shader: RuntimeShader) {

    val brush: ShaderBrush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader = shader
    }

    fun update(
        horizon: Float,
        lowStop: Float,
        sunX: Float,
        sunY: Float,
        bloomRadius: Float,
        bloomStrength: Float,
        high: Color,
        low: Color,
        haze: Color,
        glow: Color,
    ) {
        shader.setFloatUniform("uHorizon", horizon)
        shader.setFloatUniform("uLowStop", lowStop)
        shader.setFloatUniform("uSun", sunX, sunY)
        shader.setFloatUniform("uBloomRadius", bloomRadius)
        shader.setFloatUniform("uBloomStrength", bloomStrength)
        shader.setColorUniform("uHigh", high.toArgb())
        shader.setColorUniform("uLow", low.toArgb())
        shader.setColorUniform("uHaze", haze.toArgb())
        shader.setColorUniform("uGlow", glow.toArgb())
    }

    companion object {
        private const val SOURCE = """
            uniform float uHorizon;
            uniform float uLowStop;
            uniform float2 uSun;
            uniform float uBloomRadius;
            uniform float uBloomStrength;
            layout(color) uniform half4 uHigh;
            layout(color) uniform half4 uLow;
            layout(color) uniform half4 uHaze;
            layout(color) uniform half4 uGlow;

            half4 main(float2 p) {
                float t = clamp(p.y / uHorizon, 0.0, 1.0);
                half3 c;
                if (t < uLowStop) {
                    c = mix(uHigh.rgb, uLow.rgb, half(t / uLowStop));
                } else {
                    c = mix(uLow.rgb, uHaze.rgb, half((t - uLowStop) / (1.0 - uLowStop)));
                }
                float d = distance(p, uSun) / uBloomRadius;
                float g = uBloomStrength * exp(-3.0 * d * d);
                c = mix(c, uGlow.rgb, half(g));
                // Interleaved-gradient noise: ±0.75 of one 8-bit step.
                float n = fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715))));
                c += half((n - 0.5) * (1.5 / 255.0));
                return half4(c, 1.0);
            }
        """

        /** Returns null if the shader cannot be built on this device; callers fall back to brushes. */
        fun createOrNull(): SkyShader? =
            runCatching { SkyShader(RuntimeShader(SOURCE)) }.getOrNull()
    }
}

/** API-guarded factory, safe to call on every Android version. */
internal fun createSkyShaderOrNull(): SkyShader? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) SkyShader.createOrNull() else null
