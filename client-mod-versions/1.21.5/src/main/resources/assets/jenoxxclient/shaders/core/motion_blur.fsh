#version 150

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

// Motion Blur: das letzte Bild ist immer deckend; die Staerke kommt nur aus der Vertex-Farbe.
void main() {
    vec4 color = vec4(texture(Sampler0, texCoord0).rgb, 1.0) * vertexColor;
    fragColor = color * ColorModulator;
}
