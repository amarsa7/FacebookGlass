package com.example.glass

import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import com.example.config.GlassConfig

/**
 * Hardware-accelerated AGSL Liquid Glass shader (Android 13 / API 33+).
 *
 * Optical SDF refraction, chromatic dispersion, and specular rim math are inspired by
 * the open-source `Kyant0/backdrop` project (Apache License 2.0) and `maciasdav/InstaGlass`
 * (MIT License). See THIRD_PARTY_NOTICES.md for full attribution details.
 */
object LiquidGlassShader {

    /**
     * AGSL fragment shader that samples a pre-blurred backdrop (`uBackdrop`) through
     * a signed-distance-field rounded capsule lens, bends edge rays inward using the
     * bezel normal, splits RGB channels subtly for chromatic dispersion, applies tint,
     * and adds directional Fresnel rim highlights.
     */
    val CAPSULE_AGSL: String = """
        uniform shader uBackdrop;
        uniform float2 uSize;
        uniform float uCornerRadius;
        uniform float uRefraction;
        uniform float uDispersion;
        uniform float uRimStrength;
        uniform float uOpacity;
        uniform float4 uTint;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
        }

        float2 computeNormal(float2 p, float2 b, float r) {
            float eps = 1.5;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            float2 n = float2(dx, dy);
            float len = max(length(n), 0.0001);
            return n / len;
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = uSize * 0.5;
            float2 p = fragCoord - halfSize;
            float radius = min(uCornerRadius, min(halfSize.x, halfSize.y));
            float dist = sdRoundedBox(p, halfSize, radius);

            // Soft anti-aliased capsule mask
            float alphaMask = 1.0 - smoothstep(-1.0, 1.0, dist);
            if (alphaMask <= 0.001) {
                return half4(0.0);
            }

            float bezelWidth = max(min(uSize.y * 0.42, 34.0), 8.0);
            float edgeT = clamp(1.0 + dist / bezelWidth, 0.0, 1.0);
            float bezelCurve = edgeT * edgeT * (3.0 - 2.0 * edgeT);

            float2 n = computeNormal(p, halfSize, radius);

            // Snell-inspired edge refraction offset
            float dispMag = uRefraction * bezelCurve * 26.0;
            float2 baseOffset = -n * dispMag;

            // Subtle chromatic aberration near curved bezel
            float caMag = uDispersion * bezelCurve * 6.5;
            float2 uvR = clamp(fragCoord + baseOffset - n * caMag, float2(0.5), uSize - float2(0.5));
            float2 uvG = clamp(fragCoord + baseOffset, float2(0.5), uSize - float2(0.5));
            float2 uvB = clamp(fragCoord + baseOffset + n * caMag, float2(0.5), uSize - float2(0.5));

            half4 sR = uBackdrop.eval(uvR);
            half4 sG = uBackdrop.eval(uvG);
            half4 sB = uBackdrop.eval(uvB);
            float3 refracted = float3(sR.r, sG.g, sB.b);

            // Blend user tint smoothly across the glass body (stronger in center for legibility)
            float tintMix = clamp(uOpacity * (0.48 - 0.14 * bezelCurve), 0.04, 0.82);
            float3 glassColor = mix(refracted, uTint.rgb, tintMix);

            // Subtle inner brightness boost for luminous glass clarity
            float lumaLift = (1.0 - uOpacity) * 0.08 + 0.03;
            glassColor = clamp(glassColor + float3(lumaLift), 0.0, 1.0);

            // Directional studio light specular rim (top-left primary + bottom-right bounce)
            float2 lightDir = normalize(float2(-0.55, -0.83));
            float2 bounceDir = normalize(float2(0.55, 0.83));
            float rimBand = 1.0 - smoothstep(0.0, 4.2, abs(dist + 1.0));
            float innerGlow = pow(bezelCurve, 3.0) * 0.22;

            float specPrimary = max(dot(n, lightDir), 0.0);
            float specBounce = max(dot(n, bounceDir), 0.0) * 0.45;
            float rimLight = (specPrimary + specBounce) * rimBand * uRimStrength;
            float edgeStroke = rimBand * 0.28 * uRimStrength;

            glassColor += float3(rimLight * 0.92 + edgeStroke + innerGlow * uRimStrength * 0.45);
            glassColor = clamp(glassColor, 0.0, 1.0);

            float outAlpha = alphaMask * clamp(max(sG.a, 0.72), 0.0, 1.0);
            return half4(half3(glassColor * outAlpha), half(outAlpha));
        }
    """.trimIndent()

    fun supportsFullAgsl(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun supportsHardwareBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * Builds a real GPU [RenderEffect] pipeline:
     * - API 33+: Gaussian Blur chained into the AGSL Liquid Glass refraction shader.
     * - API 31–32: Gaussian Blur only (no RuntimeShader API on Android 12).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun buildRenderEffect(
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        config: GlassConfig,
    ): RenderEffect? {
        if (widthPx <= 1f || heightPx <= 1f) return null
        val safeBlur = config.blurRadius.coerceIn(0f, GlassConfig.MAX_BLUR)
        val blurEffect = if (safeBlur >= 0.5f) {
            RenderEffect.createBlurEffect(safeBlur, safeBlur, Shader.TileMode.CLAMP)
        } else {
            null
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return blurEffect
        }

        val shader = createConfiguredShader(widthPx, heightPx, cornerRadiusPx, config)
        val glassEffect = RenderEffect.createRuntimeShaderEffect(shader, "uBackdrop")
        return if (blurEffect != null) {
            RenderEffect.createChainEffect(glassEffect, blurEffect)
        } else {
            glassEffect
        }
    }

    private val cachedShader = object : ThreadLocal<RuntimeShader>() {}

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createConfiguredShader(
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        config: GlassConfig,
    ): RuntimeShader {
        val colorInt = (config.tintColorHex and 0xFFFFFFFFL).toInt()
        val r = Color.red(colorInt) / 255f
        val g = Color.green(colorInt) / 255f
        val b = Color.blue(colorInt) / 255f

        val shader = cachedShader.get() ?: RuntimeShader(CAPSULE_AGSL).also { cachedShader.set(it) }
        return shader.apply {
            setFloatUniform("uSize", widthPx, heightPx)
            setFloatUniform("uCornerRadius", cornerRadiusPx)
            setFloatUniform("uRefraction", config.refractionStrength)
            setFloatUniform("uDispersion", config.chromaticDispersion)
            setFloatUniform("uRimStrength", config.rimHighlightStrength)
            setFloatUniform("uOpacity", config.opacity)
            setFloatUniform("uTint", r, g, b, 1f)
        }
    }
}
