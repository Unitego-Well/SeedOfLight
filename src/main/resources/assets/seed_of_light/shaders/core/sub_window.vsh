#version 330

out vec2 texturePosition;

void main() {
    texturePosition = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(2.0 * texturePosition - 1.0, 0.0, 1.0);
}
