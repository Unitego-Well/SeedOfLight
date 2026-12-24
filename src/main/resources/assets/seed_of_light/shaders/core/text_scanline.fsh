#version 330
#ifdef LIT_FOG
#moj_import <minecraft:fog.glsl>
in vec2 fogDistance;
#endif
uniform sampler2D Sampler0;
in vec2 atlasUV;
in vec2 localUV;
in vec4 tint;
in float phase;
out vec4 fragColor;
void main() {
    vec4 ink = texture(Sampler0, atlasUV);
#ifdef INTENSITY
    ink = vec4(1.0, 1.0, 1.0, ink.r);
#endif
    fragColor = ink * tint;
    if (fragColor.a < 0.1) discard;
    float band = pow(max(0.0, cos(6.283185 * (localUV.y - phase))), 5.0);
    fragColor.rgb = mix(fragColor.rgb, vec3(0.35, 0.9, 1.0), band * (0.15 + 0.12 * float(LEVEL)));
#ifdef LIT_FOG
    fragColor = apply_fog(fragColor, fogDistance.x, fogDistance.y, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif
}
