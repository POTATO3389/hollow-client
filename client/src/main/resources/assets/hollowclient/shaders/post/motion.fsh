#version 330
//#if MC >= 260300
#extension GL_ARB_separate_shader_objects : require
//#endif

// Blurs every pixel along the way it has moved since the last picture.

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
};

layout(std140) uniform MotionConfig {
    mat4 Before;  // from pixel and depth to the place in the last picture
    mat4 Place;   // from pixel and depth to the place in the world, seen from the camera
    vec4 BoxMin;  // what moves along with the camera; w: how much of the movement is blurred
    vec4 BoxMax;  // w: 1 when there is such a box
    vec4 Limit;   // x: longest blur in pixels
};

//#if MC >= 260300
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;
//#else
in vec2 texCoord;
out vec4 fragColor;
//#endif

bool along(vec2 uv) {
    if (BoxMax.w < 0.5) return false;
    vec4 p = Place * vec4(uv, textureLod(DepthSampler, uv, 0.0).r, 1.0);
    vec3 at = p.xyz / p.w;
    return all(greaterThan(at, BoxMin.xyz)) && all(lessThan(at, BoxMax.xyz));
}

void main() {
    vec3 here = textureLod(InSampler, texCoord, 0.0).rgb;
    fragColor = vec4(here, 1.0);
    vec4 q = Before * vec4(texCoord, textureLod(DepthSampler, texCoord, 0.0).r, 1.0);
    if (q.w <= 0.0 || along(texCoord)) return;
    vec2 way = (texCoord - q.xy / q.w) * BoxMin.w;
    float far = length(way * OutSize);
    if (far < 0.75) return;
    if (far > Limit.x) {
        way *= Limit.x / far;
        far = Limit.x;
    }
    int steps = int(clamp(far * 0.5, 4.0, 20.0));
    // a different start for every pixel turns the steps into fine grain
    float start = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec3 sum = vec3(0.0);
    float many = 0.0;
    for (int i = 0; i < steps; i++) {
        vec2 uv = texCoord + way * ((float(i) + start) / float(steps) - 0.5);
        if (along(uv)) continue;
        vec3 c = textureLod(InSampler, uv, 0.0).rgb;
        // light adds up in squares, so bright things leave bright streaks
        sum += c * c;
        many += 1.0;
    }
    if (many > 0.0) fragColor.rgb = sqrt(sum / many);
}
