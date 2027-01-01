#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// Dunkler Rand als schwarze, halb durchsichtige Flaeche (so passt er mit ins HUD-Bild)
uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    fragColor = vec4(0.0, 0.0, 0.0, texture(InSampler, texCoord).r * ColorModulator.r);
}
