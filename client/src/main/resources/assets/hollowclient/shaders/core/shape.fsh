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

LOC(0) in vec2 pos;
LOC(1) in vec4 tint;
LOC(2) flat in vec4 box;
LOC(3) flat in vec3 kind;

LOC(0) out vec4 fragColor;

// Exact distance to a box with its corners sawn off, like a cut stone.
float cutBox(vec2 p, vec2 b, float c) {
    p = abs(p) - b;
    p = p.y > p.x ? p.yx : p.xy;
    p.y += c;
    const float k = -0.41421356;
    if (p.y < 0.0 && p.y + p.x * k < 0.0) return p.x;
    if (p.x < p.y) return (p.x + p.y) * 0.70710678;
    return length(p);
}

float roundBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float corner(vec2 p, int mask, float c) {
    int bit = p.y < 0.0 ? (p.x < 0.0 ? 1 : 2) : (p.x < 0.0 ? 8 : 4);
    return (mask & bit) != 0 ? c : 0.0;
}

void main() {
    int type = int(kind.x + 0.5);
    vec4 c = tint;
    if (type == 3) {
        c.a *= texture(Sampler0, pos).r;
    } else if (type == 5) {
        // soft orb of light
        vec2 q = pos / box.xy;
        float f = max(0.0, 1.0 - dot(q, q));
        c.a *= pow(f, kind.y);
    } else if (type != 6) {
        float r = corner(pos, int(kind.z + 0.5), box.z);
        float d = (type == 1 || type == 4) ? roundBox(pos, box.xy, r) : cutBox(pos, box.xy, r);
        if (type == 2 || type == 4) {
            // light that only spills outwards
            float f = 1.0 - clamp(d / kind.y, 0.0, 1.0);
            c.a *= f * f * clamp(d + 0.5, 0.0, 1.0);
        } else {
            if (box.w > 0.0) d = abs(d + box.w * 0.5) - box.w * 0.5;
            c.a *= clamp(0.5 - d, 0.0, 1.0);
        }
    }
    // a touch of noise, so dark purple gradients stay smooth instead of showing bands
    float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    c.rgb += (n - 0.5) / 255.0;
    fragColor = c * ColorModulator;
}
