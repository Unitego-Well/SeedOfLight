#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:light.glsl>
#moj_import <minecraft:sample_lightmap.glsl>
#moj_import <seed_of_light:horde_data.glsl>

in vec3 Position;
in vec2 UV0;
uniform sampler2D Animation;
uniform sampler2D Wave;
uniform sampler2D Split;
uniform sampler2D Sampler2;
out vec2 texCoord;
out vec4 lighting;
out float sphericalDistance;
out float cylindricalDistance;

void main() {
    vec4 origin = vector4(Wave, 0);
    vec4 bend = vector4(Wave, 4);
    vec4 destination = vector4(Wave, 8);
    vec4 motion = vector4(Wave, 12);
    bool modern = abs(scalar(Wave, 18) - 20.0) < 0.01 && abs(scalar(Wave, 19) - 8.0) < 0.01;
    vec3 point;
    vec2 forward;
    vec2 right;
    float scale;
    vec2 light;
    int frame;
    if (modern) {
        int at = 20 + gl_InstanceID * 8;
        vec4 pose = vector4(Wave, at);
        vec4 state = vector4(Wave, at + 4);
        point = pose.xyz - origin.xyz;
        scale = pose.w;
        forward = normalize(state.yz);
        right = vec2(forward.y, -forward.x);
        light = vec2(mod(state.x, 16.0), floor(state.x / 16.0));
        frame = int(state.w);
    } else {
        float first = length(bend.xyz);
        vec3 second = destination.xyz - bend.xyz;
        float total = first + length(second);
        float row = floor(float(gl_InstanceID) / bend.w);
        float lane = mod(float(gl_InstanceID), bend.w) - (bend.w - 1.0) * 0.5;
        float station = mod(origin.w * 0.23 - row * total / destination.w, total);
        vec3 direction = station < first ? bend.xyz / first : second / max(0.001, total - first);
        point = station < first ? direction * station : bend.xyz + direction * (station - first);
        forward = normalize(direction.xz);
        right = vec2(forward.y, -forward.x);
        point.xz += right * (lane * 1.8);
        scale = smoothstep(0.0, 1.0, min(station, total - station));
        frame = int(fract(origin.w / motion.z + float(gl_InstanceID) * 0.618034) * motion.y);
        light = vec2(scalar(Wave, 16), scalar(Wave, 17));
    }
    for (int index = 0; index < (modern ? 0 : int(motion.w)); ++index) {
        vec4 region = vector4(Split, index * 5);
        if (region.z <= 0.0 || point.y > scalar(Split, index * 5 + 4) || point.y + 2.0 < region.w) continue;
        vec2 delta = point.xz - region.xy;
        float clearance = length(delta) - region.z;
        float side = dot(delta, right) < 0.0 ? -1.0 : 1.0;
        point.xz += right * side * (1.0 - smoothstep(-region.z, 2.0, clearance)) * region.z;
        scale *= smoothstep(-0.25, 0.25, length(point.xz - region.xy) - region.z);
    }
    int offset = (frame * int(motion.x) + gl_VertexID) * 6;
    vec3 position = motion.y > 0.0 ? vector3(Animation, offset) : Position;
    vec3 normal = vector3(Animation, offset + 3);
    mat2 basis = mat2(right, forward);
    position.xz = basis * position.xz;
    normal.xz = basis * normal.xz;
    vec3 relative = origin.xyz + point + position * scale;
    gl_Position = ProjMat * ModelViewMat * vec4(relative, 1.0);
    lighting = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, vec4(1.0))
        * sample_lightmap(Sampler2, ivec2(light * 16.0));
    texCoord = UV0;
    sphericalDistance = length(relative);
    cylindricalDistance = max(length(relative.xz), abs(relative.y));
}
