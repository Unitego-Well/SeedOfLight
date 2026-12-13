#ifndef LOBECORP_SDF_VOLUME_INCLUDED
#define LOBECORP_SDF_VOLUME_INCLUDED

const int LOBECORP_SDF_MAX_INSTRUCTIONS = 64;

struct LobecorpSdfInstruction {
    ivec4 operation;
    vec4 first;
    vec4 second;
};

layout(std140) uniform LobecorpSdfVolume {
    ivec4 lobecorpSdfProgramInfo;
    vec4 lobecorpSdfOffsetScale;
    vec4 lobecorpSdfInverseRotation;
    LobecorpSdfInstruction lobecorpSdfInstructions[LOBECORP_SDF_MAX_INSTRUCTIONS];
};

float lobecorpSdfLength(vec3 value) {
    float magnitude = max(abs(value.x), max(abs(value.y), abs(value.z)));
    return magnitude == 0.0 ? 0.0 : magnitude * length(value / magnitude);
}

float lobecorpSdfDistanceLocal(vec3 position) {
    float distances[LOBECORP_SDF_MAX_INSTRUCTIONS];
    int depth = 0;
    for (int index = 0; index < lobecorpSdfProgramInfo.x; index++) {
        LobecorpSdfInstruction instruction = lobecorpSdfInstructions[index];
        int opcode = instruction.operation.x;
        vec3 offset = position - instruction.first.xyz;
        if (opcode == 0) {
            distances[depth++] = lobecorpSdfLength(offset) - instruction.first.w;
        } else if (opcode == 1) {
            vec3 distanceToBox = abs(offset) - instruction.second.xyz;
            distances[depth++] = lobecorpSdfLength(max(distanceToBox, vec3(0.0)))
                + min(max(distanceToBox.x, max(distanceToBox.y, distanceToBox.z)), 0.0);
        } else if (opcode == 2) {
            vec3 segment = instruction.second.xyz - instruction.first.xyz;
            float segmentLength = lobecorpSdfLength(segment);
            vec3 direction = segmentLength == 0.0 ? vec3(0.0) : segment / segmentLength;
            float along = clamp(dot(offset, direction), 0.0, segmentLength);
            distances[depth++] = lobecorpSdfLength(offset - direction * along) - instruction.first.w;
        } else {
            float right = distances[--depth];
            float left = distances[depth - 1];
            if (opcode == 3) {
                distances[depth - 1] = min(left, right);
            } else if (opcode == 4) {
                distances[depth - 1] = max(left, right);
            } else {
                distances[depth - 1] = max(left, -right);
            }
        }
    }
    return distances[0];
}

vec3 lobecorpSdfToLocalRelative(vec3 positionRelativeToOrigin) {
    vec3 position = (positionRelativeToOrigin - lobecorpSdfOffsetScale.xyz) / lobecorpSdfOffsetScale.w;
    vec3 doubledCross = 2.0 * cross(lobecorpSdfInverseRotation.xyz, position);
    return position + lobecorpSdfInverseRotation.w * doubledCross
        + cross(lobecorpSdfInverseRotation.xyz, doubledCross);
}

float lobecorpSdfDistanceRelative(vec3 positionRelativeToOrigin) {
    return lobecorpSdfDistanceLocal(lobecorpSdfToLocalRelative(positionRelativeToOrigin)) * lobecorpSdfOffsetScale.w;
}

bool lobecorpSdfContainsRelative(vec3 positionRelativeToOrigin, float worldTolerance) {
    return lobecorpSdfDistanceRelative(positionRelativeToOrigin) <= worldTolerance;
}

#endif