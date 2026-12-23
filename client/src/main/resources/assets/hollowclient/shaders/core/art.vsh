#version 330
//#if MC >= 260300
#extension GL_ARB_separate_shader_objects : require
#define LOC(n) layout(location = n)
layout(std140) uniform DynamicTransforms { mat4 ModelViewMat; mat4 TextureMat; vec4 ColorModulator; vec3 ModelOffset; };
//#else
#define LOC(n)
layout(std140) uniform DynamicTransforms { mat4 ModelViewMat; vec4 ColorModulator; vec3 ModelOffset; mat4 TextureMat; };
//#endif
layout(std140) uniform Projection { mat4 ProjMat; };

LOC(0) in vec3 Position;
LOC(1) in vec4 Color;
LOC(2) in vec2 UV0;
LOC(3) in ivec2 UV1;
LOC(4) in ivec2 UV2;
LOC(5) in float LineWidth;

LOC(0) out vec2 uv;
LOC(1) out vec4 tint;
LOC(2) out vec2 clock;
LOC(3) flat out vec4 box;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    tint = Color;
    clock = vec2((float(UV1.x) + 32768.0 + (float(UV1.y) + 32768.0) * 65536.0) * 0.001, LineWidth);
    box = vec4(vec2(UV2) / 32767.0, 0.0, 0.0);
}
