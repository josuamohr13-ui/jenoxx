#version 330

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

// Motion Blur: das letzte Bild deckend mit fester Staerke (BLUR_ALPHA kommt als Shader-Define) ueberblenden.
void main() {
    fragColor = vec4(texture(InSampler, texCoord).rgb, BLUR_ALPHA);
}
