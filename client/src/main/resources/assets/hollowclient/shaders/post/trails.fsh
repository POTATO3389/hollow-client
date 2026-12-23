#version 330
//#if MC >= 260300
#extension GL_ARB_separate_shader_objects : require
//#endif

// Mixes the new picture with what is left of the ones before.

uniform sampler2D InSampler;
uniform sampler2D OldSampler;

layout(std140) uniform TrailsConfig {
    vec4 Keep;
};

//#if MC >= 260300
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;
//#else
in vec2 texCoord;
out vec4 fragColor;
//#endif

void main() {
    vec3 old = textureLod(OldSampler, texCoord, 0.0).rgb;
    vec3 way = textureLod(InSampler, texCoord, 0.0).rgb - old;
    // colours come in 256 steps; without going at least one, the end of a trail would stay forever
    vec3 go = sign(way) * min(abs(way), max(abs(way) * (1.0 - Keep.x), vec3(1.0 / 255.0)));
    fragColor = vec4(old + go, 1.0);
}
