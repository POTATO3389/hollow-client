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

void main() {
    float t = clock.x, life = clock.y;
    // near things move more than far ones when the mouse moves
    vec2 p = uv, m = box.xy * vec2(0.013, 0.009);
    for (int i = 0; i < 4; i++) p = uv + m * (0.34 - texture(Sampler0, p).a);
    vec4 s = texture(Sampler0, p);
    vec3 c = s.rgb;
    // candles and windows flicker
    float warm = smoothstep(0.08, 0.42, c.r - c.b);
    float flick = noise(p * vec2(13.0, 9.0) + t * vec2(1.7, 2.6)) * 0.65 + noise(vec2(t * 6.0, floor(p.x * 7.0))) * 0.35;
    c *= 1.0 + warm * (flick - 0.5) * 0.36 * life;
    // a slow gleam travels over the crystals
    float violet = smoothstep(0.16, 0.5, c.b - c.g), lum = dot(c, vec3(0.3, 0.5, 0.2));
    float wave = noise(p * vec2(6.0, 3.5) - t * vec2(0.13, 0.05)) * noise(p * vec2(2.6, 1.7) + t * vec2(0.05, -0.07));
    c += c * violet * smoothstep(0.22, 0.62, lum) * (wave - 0.22) * 0.9 * life;
    // shafts of light from the opening in the roof
    float ang = (p.x - 0.66) / (p.y + 0.42);
    float ray = noise(vec2(ang * 13.0 + t * 0.05, 1.7)) * noise(vec2(ang * 31.0 - t * 0.07, 4.1));
    ray *= smoothstep(0.85, 0.0, p.y) * smoothstep(0.55, 0.05, abs(p.x - 0.60)) * smoothstep(0.1, 0.5, s.a);
    c += vec3(0.46, 0.27, 0.80) * ray * 0.55 * life;
    float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    fragColor = vec4(c + (n - 0.5) / 255.0, 1.0) * tint * ColorModulator;
}
