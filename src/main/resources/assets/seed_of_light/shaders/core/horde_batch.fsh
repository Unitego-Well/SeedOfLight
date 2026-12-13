#version 330

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;
in vec2 texCoord;
in vec4 lighting;
in float sphericalDistance;
in float cylindricalDistance;
out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord);
    if (color.a < 0.1) discard;
    fragColor = apply_fog(vec4(color.rgb * lighting.rgb, 1.0), sphericalDistance, cylindricalDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
