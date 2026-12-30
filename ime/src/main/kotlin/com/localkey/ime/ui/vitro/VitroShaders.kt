package com.localkey.ime.ui.vitro

/**
 * AGSL shaders implementing `itshedimisawi/vitro` Liquid Glass:
 * - Two-pass separable Gaussian blur (`BlurAcross` + `Material`)
 * - Multi-shape smooth-union (`MaxShapes = 8`) + dropped shadows (`Shadow`)
 * - iOS 26 cubic rim bending (`slope^3`), RGB dispersion, adaptive light/dark material veil,
 *   luma-calibrated specular rim glints, and interactive touch press glow
 * - Lightweight single-pass `KeyMaterial` for individual keyboard keys & cards
 */
object VitroShaders {

    const val Backdrop = "backdrop"
    const val Content = "content"
    const val MaxShapes = 8
    const val MaxBlurTaps = 16
    const val MaxBlurSigma = MaxBlurTaps * 2 / 3f

    private const val BlurHeader = """
uniform float blurCount;
uniform float blurCentre;
uniform float2 blurTaps[$MaxBlurTaps];
uniform float2 viewSize;

float2 inView(float2 p) {
    return clamp(p, float2(0.5), max(viewSize - 0.5, float2(1.0)));
}
"""

    const val BlurAcross = BlurHeader + """
uniform shader content;

half4 main(float2 coord) {
    half4 sum = content.eval(inView(coord)) * blurCentre;
    for (int i = 0; i < $MaxBlurTaps; i++) {
        if (float(i) >= blurCount) { break; }
        float2 tap = float2(blurTaps[i].x, 0.0);
        sum += (content.eval(inView(coord + tap)) + content.eval(inView(coord - tap))) * blurTaps[i].y;
    }
    return sum;
}
"""

    private const val Outline = """
uniform float count;
uniform float blend;
uniform float4 frames[$MaxShapes];
uniform float4 corners[$MaxShapes];
uniform float4 grows[$MaxShapes];
uniform float4 clips[$MaxShapes];
uniform float density;

bool isAway(float2 coord, float4 frame, float2 grow, float4 clip, float reach) {
    if (coord.x < clip.x || coord.y < clip.y || coord.x >= clip.z || coord.y >= clip.w) {
        return true;
    }
    float2 off = abs(coord - frame.xy) - frame.zw * grow;
    return max(off.x, off.y) > reach;
}

float radiusAt(float2 p, float4 radii) {
    float2 side = p.x < 0.0 ? radii.xw : radii.yz;
    return p.y < 0.0 ? side.x : side.y;
}

float signedDistance(float2 p, float2 halfSize, float4 radii) {
    float r = radiusAt(p, radii);
    float2 q = abs(p) - halfSize + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 outward(float2 p, float2 halfSize, float4 radii) {
    float r = radiusAt(p, radii);
    float2 q = abs(p) - halfSize + r;
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 maxQ = max(q, float2(0.0));
    float qLen = length(maxQ);
    if (qLen > 0.0001) {
        return (maxQ / qLen) * s;
    }
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

float shapeDistance(float2 coord, float4 frame, float4 radii, float2 grow) {
    return signedDistance((coord - frame.xy) / grow, frame.zw, radii) * min(grow.x, grow.y);
}

float share(float joined, float next) {
    return clamp(0.5 + 0.5 * (joined - next) / max(blend, 0.0001), 0.0, 1.0);
}

float join(float joined, float next, float h) {
    return mix(joined, next, h) - blend * h * (1.0 - h);
}
"""

    const val Shadow = Outline + """
uniform float2 shadow;

half4 main(float2 coord) {
    float sd = 100000.0;
    float dropped = 100000.0;
    float opacity = 0.0;
    float clear = 1.0;
    float joined = 0.0;
    float spread = max(shadow.x, 1.0);
    float reach = spread + shadow.y + blend + 1.0;
    for (int i = 0; i < $MaxShapes; i++) {
        if (float(i) >= count) { break; }
        if (isAway(coord, frames[i], grows[i].xy, clips[i], reach)) { continue; }
        float d = shapeDistance(coord, frames[i], corners[i], grows[i].xy);
        sd = join(sd, d, share(sd, d));
        float below = shapeDistance(coord - float2(0.0, shadow.y), frames[i], corners[i], grows[i].xy);
        float h = share(dropped, below);
        joined = max(joined, 4.0 * h * (1.0 - h));
        dropped = join(dropped, below, h);
        opacity = mix(opacity, grows[i].z, h);
        clear *= 1.0 - grows[i].z * (1.0 - smoothstep(-spread, spread, below));
    }
    float cover = clamp(0.5 - sd, 0.0, 1.0);
    float merged = opacity * (1.0 - smoothstep(-spread, spread, dropped));
    return half4(0.0, 0.0, 0.0, mix(1.0 - clear, merged, joined) * (1.0 - cover));
}
"""

    private const val MaterialShadingBody = """
    float3 weights = float3(0.2126, 0.7152, 0.0722);
    color = max(mix(float3(dot(color, weights)), color, saturation), 0.0);

    float facing = dot(dir, light);
    float rim = 1.0 - smoothstep(0.75 * density, 1.25 * density, inset);
    float edge = rim * (${VitroOptics.RimFloor} + (1.0 - ${VitroOptics.RimFloor}) * abs(facing)) * highlight;

    float veil = brightness;
    float luma = min(dot(color, weights), 1.0);
    float3 pale = color * (1.0 + veil);
    float3 deep = pale;
    if (veil >= 0.0) {
        pale = mix(color, float3(luma), ${VitroOptics.LightWash} * veil) +
            veil * (${VitroOptics.LightVeil} - ${VitroOptics.LightFade} * luma);
        float lift = ${VitroOptics.DarkLift} * pow(1.0 - luma, 16.0);
        float shade = ${VitroOptics.DarkShade} * pow(max(luma - ${VitroOptics.DarkKnee}, 0.0), 1.5);
        float3 vivid = max(mix(float3(luma), color, 1.0 + ${VitroOptics.DarkVivid} * veil), 0.0);
        deep = max(vivid * (1.0 + ${VitroOptics.DarkGain} * veil) + veil * (lift - shade), 0.0);
    }

    float3 paleSeen = min(pale, 1.0);
    float paleLit = clamp(dot(paleSeen, weights), 0.02, 1.0);
    float3 paleVivid = max(mix(float3(paleLit), paleSeen, 1.0 + ${VitroOptics.LightRimVivid} * edge), 0.0);
    pale += paleVivid * (1.0 + ${VitroOptics.LightRim} * edge * (1.0 - paleLit) / paleLit) - paleSeen;

    float3 deepSeen = min(deep, 1.0);
    float deepLit = clamp(dot(deepSeen, weights), 0.02, 1.0);
    float3 deepVivid = max(mix(float3(deepLit), deepSeen, 1.0 + ${VitroOptics.DarkRimVivid} * edge), 0.0);
    deep += max(deepVivid * (1.0 + edge * (${VitroOptics.DarkRimGain} + ${VitroOptics.DarkRimLift} / deepLit)) - deepSeen, 0.0);

    color = mix(pale, deep, dark);
    color = mix(color, tint.rgb, tint.a);
    color *= 1.0 - dimming;
    color = clamp(color + glow, 0.0, 1.0);
"""

    const val Material = Outline + BlurHeader + """
uniform shader backdrop;
uniform float4 traits[$MaxShapes];
uniform float4 tints[$MaxShapes];
uniform float bevel;
uniform float depth;
uniform float dispersion;
uniform float zoom;
uniform float saturation;
uniform float brightness;
uniform float2 light;
uniform float highlight;
uniform float2 shadow;
uniform float outputAlpha;

float3 seen(float2 p) {
    float3 sum = backdrop.eval(inView(p)).rgb * blurCentre;
    for (int i = 0; i < $MaxBlurTaps; i++) {
        if (float(i) >= blurCount) { break; }
        float2 tap = float2(0.0, blurTaps[i].x);
        sum += (backdrop.eval(inView(p + tap)).rgb + backdrop.eval(inView(p - tap)).rgb) * blurTaps[i].y;
    }
    return sum;
}

half4 main(float2 coord) {
    float sd = 100000.0;
    float2 normal = float2(0.0);
    float2 pivot = float2(0.0);
    float dark = 0.0;
    float dimming = 0.0;
    float glow = 0.0;
    float4 tint = float4(0.0);
    float owner = 0.0;
    for (int i = 0; i < $MaxShapes; i++) {
        if (float(i) >= count) { break; }
        if (isAway(coord, frames[i], grows[i].xy, clips[i], blend + 1.0)) { continue; }
        float2 p = coord - frames[i].xy;
        float2 halfSize = frames[i].zw;
        float d = shapeDistance(coord, frames[i], corners[i], grows[i].xy);
        float h = share(sd, d);
        if (h > 0.5) { owner = float(i); }
        sd = join(sd, d, h);
        normal = mix(normal, outward(p / grows[i].xy, halfSize, corners[i]), h);
        pivot = mix(pivot, frames[i].xy, h);
        dark = mix(dark, traits[i].x, h);
        dimming = mix(dimming, traits[i].y, h);
        tint = mix(tint, tints[i], h);
        float2 reach = p - traits[i].zw;
        float spot = exp(-dot(reach, reach) / max(halfSize.y * halfSize.y * 6.0, 1.0));
        glow = mix(glow, grows[i].w * (0.7 + 0.3 * spot), h);
    }
    float cover = clamp(0.5 - sd, 0.0, 1.0);
    if (cover <= 0.0) {
        return half4(0.0);
    }

    float inset = max(-sd, 0.0);
    float2 dir = normal / max(length(normal), 0.0001);
    float slope = 1.0 - clamp(inset / max(bevel, 1.0), 0.0, 1.0);
    float2 shift = -dir * depth * slope * slope * slope;
    float2 p = coord - pivot;

    float fringe = 2.0 * dispersion;
    float3 color;
    if (fringe == 0.0 || slope == 0.0) {
        color = seen(pivot + (p + shift) * zoom);
    } else {
        color = float3(
            seen(pivot + (p + shift * (1.0 - fringe)) * zoom).r,
            seen(pivot + (p + shift) * zoom).g,
            seen(pivot + (p + shift * (1.0 + fringe)) * zoom).b
        );
    }

    if (shadow.x > 0.0) {
        float2 under = pivot + (p + shift) * zoom;
        float spread = max(shadow.x, 1.0);
        for (int i = 0; i < $MaxShapes; i++) {
            if (float(i) >= owner) { break; }
            if (isAway(under, frames[i], grows[i].xy, clips[i], spread + shadow.y + 1.0)) { continue; }
            float below = shapeDistance(under - float2(0.0, shadow.y), frames[i], corners[i], grows[i].xy);
            float apart = clamp(shapeDistance(coord, frames[i], corners[i], grows[i].xy) / max(blend, 0.0001), 0.0, 1.0);
            color *= 1.0 - grows[i].z * (1.0 - smoothstep(-spread, spread, below)) * apart;
        }
    }
""" + MaterialShadingBody + """
    if (shadow.x > 0.0) {
        float spread = max(shadow.x, 1.0);
        for (int i = 0; i < $MaxShapes; i++) {
            if (float(i) >= count) { break; }
            if (float(i) <= owner) { continue; }
            if (isAway(coord, frames[i], grows[i].xy, clips[i], spread + shadow.y + 1.0)) { continue; }
            float below = shapeDistance(coord - float2(0.0, shadow.y), frames[i], corners[i], grows[i].xy);
            float apart = clamp(shapeDistance(coord, frames[i], corners[i], grows[i].xy) / max(blend, 0.0001), 0.0, 1.0);
            color *= 1.0 - grows[i].z * (1.0 - smoothstep(-spread, spread, below)) * apart;
        }
    }

    float outCover = cover * clamp(outputAlpha, 0.0, 1.0);
    return half4(color * outCover, outCover);
}
"""

    /**
     * Single-pass AGSL keycap shader sharing Vitro's exact cubic rim bending (`slope^3`),
     * RGB dispersion, adaptive dark/light veil, and iOS 26 specular rim curve across 40+ keys.
     */
    const val KeyMaterial = """
uniform shader uBackdrop;
uniform float2 uCenter;
uniform float2 uHalfSize;
uniform float2 uViewOffset;
uniform float uCornerRadius;
uniform float uBevel;
uniform float uDepth;
uniform float uDispersion;
uniform float uBlurStep;
uniform float uDensity;
uniform float uSaturation;
uniform float uBrightness;
uniform float uDark;
uniform float uDimming;
uniform float2 uLight;
uniform float uHighlight;
uniform float4 uTint;
uniform float uGlow;
uniform float uBackdropAlpha;

float3 softSample(float2 uv, float stepPx) {
    if (stepPx <= 0.2) {
        return uBackdrop.eval(uv).rgb;
    }
    float3 c = uBackdrop.eval(uv).rgb * 0.40;
    c += uBackdrop.eval(uv + float2(stepPx, 0.0)).rgb * 0.15;
    c += uBackdrop.eval(uv - float2(stepPx, 0.0)).rgb * 0.15;
    c += uBackdrop.eval(uv + float2(0.0, stepPx)).rgb * 0.15;
    c += uBackdrop.eval(uv - float2(0.0, stepPx)).rgb * 0.15;
    return c;
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - uCenter;
    float2 q = abs(p) - (uHalfSize - uCornerRadius);
    float2 maxQ = max(q, float2(0.0));
    float qLen = length(maxQ);
    float sd = qLen + min(max(q.x, q.y), 0.0) - uCornerRadius;

    float cover = clamp(0.5 - sd, 0.0, 1.0);
    if (cover <= 0.0) {
        return half4(0.0);
    }

    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 dir = (qLen > 0.0001)
        ? (maxQ / qLen) * s
        : (q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y));

    float inset = max(-sd, 0.0);
    float slope = 1.0 - clamp(inset / max(uBevel, 1.0), 0.0, 1.0);
    float2 shift = -dir * uDepth * slope * slope * slope;
    float2 baseUv = fragCoord + uViewOffset;

    float fringe = 2.0 * uDispersion;
    float3 color;
    if (fringe == 0.0 || slope == 0.0) {
        color = softSample(baseUv + shift, uBlurStep);
    } else {
        color = float3(
            softSample(baseUv + shift * (1.0 - fringe), uBlurStep).r,
            softSample(baseUv + shift, uBlurStep).g,
            softSample(baseUv + shift * (1.0 + fringe), uBlurStep).b
        );
    }

    float saturation = uSaturation;
    float brightness = uBrightness;
    float dark = uDark;
    float dimming = uDimming;
    float2 light = uLight;
    float highlight = uHighlight;
    float density = uDensity;
    float4 tint = uTint;
    float glow = uGlow;
""" + MaterialShadingBody + """
    float alpha = clamp(mix(0.14, 0.98, uBackdropAlpha) + edge * 0.22, 0.0, 1.0) * cover;
    return half4(color * alpha, alpha);
}
"""

    /**
     * Transparent-overlay Vitro optics shader for `LIVE_APP_BLUR` mode where SurfaceFlinger
     * provides cross-window blur underneath: renders Vitro's cubic `slope^3` glass meniscus,
     * directional `-45°` specular rim highlights, subtle prismatic rim dispersion, and press glow
     * while preserving transparent center transmission over live blurred apps.
     */
    const val LiveOverlayMaterial = """
uniform float2 uCenter;
uniform float2 uHalfSize;
uniform float4 uCornerRadii;
uniform float uBevel;
uniform float uDispersion;
uniform float uDensity;
uniform float2 uLight;
uniform float uHighlight;
uniform float4 uTint;
uniform float uGlow;
uniform float2 uTouchOffset;
uniform float uBottomShade;

float liveRadiusAt(float2 p, float4 radii) {
    float2 side = p.x < 0.0 ? radii.xw : radii.yz;
    return p.y < 0.0 ? side.x : side.y;
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - uCenter;
    float cornerR = liveRadiusAt(p, uCornerRadii);
    float2 q = abs(p) - (uHalfSize - cornerR);
    float2 maxQ = max(q, float2(0.0));
    float qLen = length(maxQ);
    float sd = qLen + min(max(q.x, q.y), 0.0) - cornerR;

    float cover = clamp(0.5 - sd, 0.0, 1.0);
    if (cover <= 0.0) {
        return half4(0.0);
    }

    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 dir = (qLen > 0.0001)
        ? (maxQ / qLen) * s
        : (q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y));

    float inset = max(-sd, 0.0);
    float slope = 1.0 - clamp(inset / max(uBevel, 1.0), 0.0, 1.0);
    float cubicSlope = slope * slope * slope;

    float facing = dot(dir, uLight);
    float rim = 1.0 - smoothstep(0.75 * uDensity, 1.25 * uDensity, inset);
    float edgeMask = (p.y > 0.0 && cornerR < 1.0 && abs(dir.y) > 0.5) ? 0.0 : 1.0;
    float edge = rim * (${VitroOptics.RimFloor} + (1.0 - ${VitroOptics.RimFloor}) * abs(facing)) * uHighlight * edgeMask;

    // Soft glass meniscus inner glow + subtle edge sheen along dock borders
    float innerLens = cubicSlope * (0.10 + 0.18 * abs(facing)) * uHighlight;
    float prismSplit = clamp((dir.x - dir.y) * 0.707, -1.0, 1.0);
    float3 prismTint = mix(
        float3(0.58, 0.80, 1.0),
        float3(1.0, 0.86, 0.94),
        0.5 + 0.5 * prismSplit
    );
    float3 rimColor = mix(float3(1.0), prismTint, clamp(uDispersion * 5.0 * cubicSlope, 0.0, 0.45));

    float2 reach = p - uTouchOffset;
    float spot = exp(-dot(reach, reach) / max(uHalfSize.y * uHalfSize.y * 6.0, 1.0));
    float touchLift = uGlow * (0.65 + 0.35 * spot);

    float bottomShade = smoothstep(uHalfSize.y * 1.45, uHalfSize.y * 2.0, fragCoord.y) * uBottomShade;
    float3 rgb = uTint.rgb * 0.85 + rimColor * (edge * 0.68 + innerLens * 0.22) + float3(touchLift);
    rgb = clamp(rgb, 0.0, 1.0);

    float bevelAlpha = edge * 0.44 + innerLens * 0.14;
    float baseAlpha = uTint.a + bottomShade + cubicSlope * 0.06;
    float alpha = clamp(max(baseAlpha, bevelAlpha) + touchLift * 0.75, 0.0, 0.95) * cover;
    return half4(rgb * alpha, alpha);
}
"""
}
