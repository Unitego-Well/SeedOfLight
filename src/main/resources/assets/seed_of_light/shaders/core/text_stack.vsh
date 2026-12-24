#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:globals.glsl>
#ifdef LIT_FOG
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:sample_lightmap.glsl>
uniform sampler2D Sampler2;
out vec2 fogDistance;
#endif
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec4 GlyphBasisX;
in vec4 GlyphBasisY;
in vec4 GlyphBasisZ;
in vec4 GlyphLocal;
in vec4 GlyphShape;
in vec4 GlyphPad;
in vec4 GlyphScale;
in vec4 GlyphClock;
out vec2 atlasUV;
out vec2 cornerUV;
out vec2 localUV;
out vec4 tint;
out float phase;
flat out float glyphIndex;
flat out vec2 edgeStep;
flat out float boldStep;
flat out int secondary;
flat out float glyphAge;
flat out float highlight;
flat out float effectProgress;
vec3 lc_rotate(vec3 point, vec3 angles) {
    vec3 c = cos(radians(angles)), s = sin(radians(angles));
    point.xy = mat2(c.z,s.z,-s.z,c.z) * point.xy;
    point.xz = mat2(c.y,-s.y,s.y,c.y) * point.xz;
    point.yz = mat2(c.x,s.x,-s.x,c.x) * point.yz;
    return point;
}
void main() {
    glyphIndex = GlyphLocal.w;
    glyphAge = GlyphClock.x;
    effectProgress = GlyphScale.w;
    float birth = 1.0 - clamp(glyphAge / 5.0, 0.0, 1.0);
    highlight = GlyphClock.w < 0.0 ? 0.48 * birth * birth : GlyphClock.w;
    cornerUV = GlyphPad.zw;
    float radius = GlyphShape.z;
    float bold = max(0.0, GlyphShape.w);
    secondary = GlyphShape.w < 0.0 ? 1 : 0;
    vec2 size = GlyphShape.xy;
    phase = GameTime * 2400.0;
    vec3 local = GlyphLocal.xyz + vec3(GlyphPad.xy, 0.0);
    localUV = cornerUV + vec2((cornerUV.x * 2.0 - 1.0) * (radius + bold), GlyphPad.y) / size;
    edgeStep = vec2(radius) / size;
    boldStep = bold / size.x;
    atlasUV = UV0;
    tint = Color * ColorModulator;
    tint.a *= GlyphClock.z * (GlyphClock.y > 0.0 ? smoothstep(0.0, GlyphClock.y, glyphAge) : 1.0);
    vec3 animated = local;
    animated = lc_rotate(animated * GlyphScale.xyz, vec3(GlyphBasisX.w, GlyphBasisY.w, GlyphBasisZ.w));
    vec3 point = Position + mat3(GlyphBasisX.xyz, GlyphBasisY.xyz, GlyphBasisZ.xyz) * (animated - GlyphLocal.xyz);
    gl_Position = ProjMat * ModelViewMat * vec4(point, 1.0);
#ifdef LIT_FOG
    tint *= sample_lightmap(Sampler2, UV2);
    fogDistance = vec2(fog_spherical_distance(point), fog_cylindrical_distance(point));
#endif
}
