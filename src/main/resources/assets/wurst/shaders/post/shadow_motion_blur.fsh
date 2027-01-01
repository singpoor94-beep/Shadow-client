#version 330

#moj_import <minecraft:globals.glsl>

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

layout(std140) uniform MotionBlurConfig {
    vec4 BlurParams;
};

out vec4 fragColor;

void main() {
    vec2 dir = BlurParams.xy;
    float radial = BlurParams.z;
    vec2 stepVec = dir + (texCoord - vec2(0.5)) * radial;

    vec4 acc = vec4(0.0);
    float total = 0.0;

    for (int i = -4; i <= 4; i++) {
        float fi = float(i) / 4.0;
        float w = 1.0 - abs(fi) * 0.52;
        vec2 uv = clamp(texCoord + stepVec * fi, vec2(0.001), vec2(0.999));
        acc += texture(DiffuseSampler, uv) * w;
        total += w;
    }

    fragColor = vec4((acc / total).rgb, 1.0);
}
