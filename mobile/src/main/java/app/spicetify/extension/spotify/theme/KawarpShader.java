package app.spicetify.extension.spotify.theme;

import android.annotation.TargetApi;
import android.graphics.BitmapShader;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

/*
 * Domain warp and output shader adapted from @kawarp/core index.ts (MIT).
 * Copyright (c) 2026 Better Lyrics. Upstream f4a4b29464d2d045d73748fe3c94aa7e311bc09d.
 * See mobile/licenses/KAWARP-MIT-LICENSE.
 */
@TargetApi(33)
final class KawarpShader {
    static final String AGSL =
            "uniform shader cover;\n" +
            "uniform float2 extent;\n" +
            "uniform float time;\n" +
            "uniform float3 base;\n" +
            "uniform float opacity;\n" +
            "uniform float brightness;\n" +
            "uniform float cssSaturation;\n" +
            "  float3 mod289(float3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }\n" +
            "  float2 mod289(float2 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }\n" +
            "  float3 permute(float3 x) { return mod289(((x*34.0)+1.0)*x); }\n" +
            "\n" +
            "  float snoise(float2 v) {\n" +
            "    const float4 C = float4(0.211324865405187, 0.366025403784439,\n" +
            "                        -0.577350269189626, 0.024390243902439);\n" +
            "    float2 i  = floor(v + dot(v, C.yy));\n" +
            "    float2 x0 = v - i + dot(i, C.xx);\n" +
            "    float2 i1 = (x0.x > x0.y) ? float2(1.0, 0.0) : float2(0.0, 1.0);\n" +
            "    float4 x12 = x0.xyxy + C.xxzz;\n" +
            "    x12.xy -= i1;\n" +
            "    i = mod289(i);\n" +
            "    float3 p = permute(permute(i.y + float3(0.0, i1.y, 1.0)) + i.x + float3(0.0, i1.x, 1.0));\n" +
            "    float3 m = max(0.5 - float3(dot(x0,x0), dot(x12.xy,x12.xy), dot(x12.zw,x12.zw)), 0.0);\n" +
            "    m = m*m; m = m*m;\n" +
            "    float3 x = 2.0 * fract(p * C.www) - 1.0;\n" +
            "    float3 h = abs(x) - 0.5;\n" +
            "    float3 ox = floor(x + 0.5);\n" +
            "    float3 a0 = x - ox;\n" +
            "    m *= 1.79284291400159 - 0.85373472095314 * (a0*a0 + h*h);\n" +
            "    float3 g;\n" +
            "    g.x = a0.x * x0.x + h.x * x0.y;\n" +
            "    g.yz = a0.yz * x12.xz + h.yz * x12.yw;\n" +
            "    return 130.0 * dot(m, g);\n" +
            "  }\n" +
            "\n" +
            "\n" +
            "  float hash(float3 p) {\n" +
            "    p = fract(p * 0.1031);\n" +
            "    p += dot(p, p.zyx + 31.32);\n" +
            "    return fract((p.x + p.y) * p.z);\n" +
            "  }\n" +
            "\n" +
            "\n" +
            "half4 main(float2 p) {\n" +
            "    // Desktop uploads artwork without flipping and samples it bottom-up.\n" +
            "    float2 uv = float2(p.x / extent.x, 1.0 - p.y / extent.y);\n" +
            "    float t = time * 0.05;\n" +
            "    float2 center = uv - 0.5;\n" +
            "    float weight = 1.0 - smoothstep(0.0, 0.7, length(center));\n" +
            "    float n1 = snoise(uv * 0.35 + float2(t, t * 0.7));\n" +
            "    float n2 = snoise(uv * 0.35 + float2(-t * 0.8, t * 0.5) + float2(50.0, 50.0));\n" +
            "    float n3 = snoise(uv * 0.9 + float2(t * 1.2, -t) + float2(100.0, 0.0));\n" +
            "    float n4 = snoise(uv * 0.9 + float2(-t, t * 1.1) + float2(0.0, 100.0));\n" +
            "    float2 warped = clamp(uv + float2(n1 * 0.65 + n3 * 0.35, n2 * 0.65 + n4 * 0.35) * weight, 0.0, 1.0);\n" +
            "    float3 color = float3(cover.eval(warped * 128.0).rgb);\n" +
            "    color *= 1.0 - dot(center, center) * 0.3;\n" +
            "    float gray = dot(color, float3(0.299, 0.587, 0.114));\n" +
            "    color = mix(float3(gray), color, 1.2);\n" +
            "    float dither = (hash(float3(floor(uv * extent * 0.5), floor(time * 60.0))) - 0.5) * 0.008;\n" +
            "    color = clamp(color + dither, 0.0, 1.0);\n" +
            "    // DefaultDynamic's desktop CSS saturation and brightness compensation.\n" +
            "    float cssGray = dot(color, float3(0.213, 0.715, 0.072));\n" +
            "    color = clamp(mix(float3(cssGray), color, cssSaturation) * brightness, 0.0, 1.0);\n" +
            "    return half4(half3(mix(base, color, opacity)), 1.0);\n" +
            "}\n";
    private final RuntimeShader shader = new RuntimeShader(AGSL);

    KawarpShader(BitmapShader cover, int accent, boolean light) {
        shader.setInputShader("cover", cover);
        float luma = (float) KawarpMath.luma(accent);
        boolean red = DynamicPalette.redDominant(accent);
        float base = light ? 1f : 10f / 255f;
        shader.setFloatUniform("base", base, base, base);
        shader.setFloatUniform("opacity", red ? .32f : light ? .3f : .4f - .3f * luma);
        shader.setFloatUniform("brightness", red ? .85f : light ? .92f : .9f - .5f * luma);
        shader.setFloatUniform("cssSaturation", red ? .85f : light ? 1.15f : .9f);
    }

    Shader update(int width, int height, float time) {
        shader.setFloatUniform("extent", width, height);
        shader.setFloatUniform("time", time);
        return shader;
    }
}
