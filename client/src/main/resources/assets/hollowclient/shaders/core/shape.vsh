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

LOC(0) out vec2 pos;
LOC(1) out vec4 tint;
LOC(2) flat out vec4 box;
LOC(3) flat out vec3 kind;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    pos = UV0;
    tint = Color;
    // half size, corner cut, border width (all in real pixels)
    box = vec4(vec2(UV1) / 8.0, float(UV2.x) / 16.0, float(UV2.y & 255) / 8.0);
    kind = vec3(float((UV2.y >> 12) & 7), LineWidth, float((UV2.y >> 8) & 15));
}
