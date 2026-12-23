#version 330
//#if MC >= 260300
#extension GL_ARB_separate_shader_objects : require
#define LOC(n) layout(location = n)
layout(std140) uniform DynamicTransforms { mat4 ModelViewMat; mat4 TextureMat; vec4 ColorModulator; vec3 ModelOffset; };
//#else
#define LOC(n)
layout(std140) uniform DynamicTransforms { mat4 ModelViewMat; vec4 ColorModulator; vec3 ModelOffset; mat4 TextureMat; };
//#endif

uniform sampler2D Sampler0;

LOC(0) in vec2 uv;
LOC(1) in vec4 tint;
LOC(2) in vec2 clock;
LOC(3) flat in vec4 box;

LOC(0) out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float fog(vec2 p) {
    float v = 0.0, a = 0.55;
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p;
        a *= 0.5;
    }
    return v;
}

void main() {
    float t = clock.x;
    vec2 p = vec2(uv.x * box.x / box.y, uv.y);
    // two sheets of mist sliding past each other
    float a = fog(p * 2.1 + vec2(t * 0.021, -t * 0.012));
    float b = fog(p * 3.4 - vec2(t * 0.017, t * 0.009) + a);
    float mist = smoothstep(0.35, 0.95, a * 0.6 + b * 0.55);
    // slow shafts of light falling from the opening
    float ang = (p.x - 0.95 * box.x / box.y) / (p.y + 0.55);
    float ray = noise(vec2(ang * 9.0 + t * 0.03, 1.7)) * noise(vec2(ang * 23.0 - t * 0.05, 4.1));
    ray *= smoothstep(1.05, 0.0, uv.y);
    vec3 c = mix(vec3(0.29, 0.13, 0.62), vec3(0.74, 0.50, 1.0), b) * mist * 0.55 + vec3(0.78, 0.58, 1.0) * ray * 0.8;
    float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    c += (n - 0.5) / 255.0;
    float alpha = clamp(max(c.r, max(c.g, c.b)), 0.0, 1.0);
    fragColor = vec4(c / max(alpha, 0.001), alpha * clock.y) * tint * ColorModulator;
}
