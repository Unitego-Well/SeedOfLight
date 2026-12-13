#version 330

uniform sampler2D WindowTexture;
in vec2 texturePosition;
out vec4 color;

void main() {
    color = texture(WindowTexture, texturePosition);
}
