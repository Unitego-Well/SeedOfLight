#version 330
#ifdef LIT_FOG
#moj_import <minecraft:fog.glsl>
in vec2 fogDistance;
#endif
uniform sampler2D Sampler0;
in vec2 atlasUV;
in vec2 cornerUV;
flat in float glyphIndex;
flat in vec2 edgeStep;
flat in float boldStep;
flat in int secondary;
flat in float glyphAge;
flat in float highlight;
flat in float effectProgress;
in vec2 localUV;
in vec4 tint;
in float phase;
out vec4 fragColor;

vec4 lc_over(vec4 base, vec4 layer, float strength, vec3 blended) {
    float src = clamp(layer.a * strength, 0.0, 1.0);
    float alpha = src + base.a * (1.0 - src);
    vec3 rgb = (1.0 - src) * base.a * base.rgb + src * mix(layer.rgb, blended, base.a);
    return vec4(alpha > 0.0 ? rgb / alpha : vec3(0.0), alpha);
}
vec4 lc_normal(vec4 base, vec4 layer, float s) { return lc_over(base, layer, s, layer.rgb); }
vec4 lc_replace(vec4 base, vec4 layer, float s) { return mix(base, layer, s); }
vec4 lc_add(vec4 base, vec4 layer, float s) { return lc_over(base, layer, s, min(vec3(1.0), base.rgb + layer.rgb)); }
vec4 lc_multiply(vec4 base, vec4 layer, float s) { return lc_over(base, layer, s, base.rgb * layer.rgb); }
vec4 lc_screen(vec4 base, vec4 layer, float s) { return lc_over(base, layer, s, 1.0 - (1.0 - base.rgb) * (1.0 - layer.rgb)); }
vec4 lc_overlay(vec4 base, vec4 layer, float s) {
    vec3 blend = mix(2.0 * base.rgb * layer.rgb, 1.0 - 2.0 * (1.0 - base.rgb) * (1.0 - layer.rgb), step(vec3(0.5), base.rgb));
    return lc_over(base, layer, s, blend);
}
mat2 atlasBasis;
vec2 atlasOrigin;
vec4 sampleGlyph(vec2 p) {
    if (any(lessThan(p, vec2(0.0))) || any(greaterThan(p, vec2(1.0)))) return vec4(0.0);
    vec2 span = atlasBasis * vec2(1.0);
    vec2 center = atlasOrigin + 0.5 * span;
    vec2 extent = max(vec2(0.0), 0.5 * (abs(span) - 1.0 / vec2(textureSize(Sampler0, 0))));
    vec4 ink = texture(Sampler0, clamp(atlasOrigin + atlasBasis * p, center - extent, center + extent));
#ifdef INTENSITY
    ink = vec4(1.0, 1.0, 1.0, ink.r);
#endif
    return ink;
}
vec4 shape(vec2 p) {
    vec4 mainInk = sampleGlyph(p);
    if (boldStep == 0.0) return mainInk;
    vec4 extra = sampleGlyph(p - vec2(boldStep, 0.0));
    return extra.a > mainInk.a ? extra : mainInk;
}
void main() {
    mat2 screenBasis = mat2(dFdx(cornerUV), dFdy(cornerUV));
    if (secondary != 0 || determinant(screenBasis) == 0.0) discard;
    atlasBasis = mat2(dFdx(atlasUV), dFdy(atlasUV)) * inverse(screenBasis);
    atlasOrigin = atlasUV - atlasBasis * cornerUV;
    vec4 ink = shape(localUV);
    float coverage = ink.a;
    vec4 stackBase = vec4(ink.rgb * tint.rgb, 1.0);
    fragColor = stackBase;
    fragColor.rgb = mix(fragColor.rgb, vec3(1.0), highlight);
    fragColor.a *= coverage;
#ifdef LC_OUTLINE
    float dilated = coverage;
    for (int dx = -1; dx <= 1; ++dx) for (int dy = -1; dy <= 1; ++dy) {
        if (dx != 0 || dy != 0) dilated = max(dilated, shape(localUV + vec2(dx,dy) * edgeStep).a);
    }
    float ring = max(0.0, dilated - coverage);
    vec3 edge = vec3(float((LC_OUTLINE >> 16) & 255), float((LC_OUTLINE >> 8) & 255), float(LC_OUTLINE & 255)) / 255.0;
    float total = fragColor.a + ring;
    fragColor.rgb = (fragColor.rgb * fragColor.a + edge * ring) / max(total, 0.00001);
    fragColor.a = total;
#endif
    fragColor.a *= tint.a;
    if (fragColor.a <= 0.0) discard;
#ifdef LIT_FOG
    fragColor = apply_fog(fragColor, fogDistance.x, fogDistance.y, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif
}
