#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:globals.glsl>
#ifdef LIT_FOG
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:sample_lightmap.glsl>
in ivec2 UV2;
uniform sampler2D Sampler2;
out vec2 fogDistance;
#endif
in vec3 Position;
in vec4 Color;
in vec2 UV0;
out vec2 atlasUV;
out vec2 localUV;
out vec4 tint;
out float phase;
void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    atlasUV = UV0;
    int corner = gl_VertexID & 3;
    localUV = vec2(float(corner >= 2), float(corner == 1 || corner == 2));
    tint = Color * ColorModulator;
#ifdef LIT_FOG
    tint *= sample_lightmap(Sampler2, UV2);
    fogDistance = vec2(fog_spherical_distance(Position), fog_cylindrical_distance(Position));
#endif
    phase = GameTime * 2400.0;
}
