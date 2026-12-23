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
LOC(2) in vec2 pos;
LOC(3) flat in vec4 box;

LOC(0) out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, uv) * tint;
    int mask = int(box.w + 0.5);
    int bit = pos.y < 0.0 ? (pos.x < 0.0 ? 1 : 2) : (pos.x < 0.0 ? 8 : 4);
    float r = (mask & bit) != 0 ? box.z : 0.0;
    vec2 q = abs(pos) - box.xy;
    float d = max(max(q.x, q.y), (q.x + q.y + r) * 0.70710678);
    c.a *= clamp(0.5 - d, 0.0, 1.0);
    fragColor = c * ColorModulator;
}
