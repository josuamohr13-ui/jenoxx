#version 150

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

// Glas-Effekt: vier versetzte Kopien mitteln (STEP = Versatz in Bildpunkten, kommt als Shader-Define).
void main() {
    vec2 o = STEP / vec2(textureSize(InSampler, 0));
    vec3 sum = texture(InSampler, texCoord + o).rgb + texture(InSampler, texCoord - o).rgb
            + texture(InSampler, texCoord + vec2(o.x, -o.y)).rgb + texture(InSampler, texCoord + vec2(-o.x, o.y)).rgb;
    fragColor = vec4(sum * 0.25, 1.0);
}
