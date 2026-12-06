package dev.hlmv.app.render

object Shaders {
    const val MESH_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in float aBone;
uniform mat4 uMvp;
layout(std140) uniform Bones { mat4 uBones[256]; };
out vec3 vNormal;
out vec2 vUv;
out vec3 vWorldPos;
void main() {
    int b = clamp(int(aBone + 0.5), 0, 255);
    mat4 skin = uBones[b];
    vec4 wp = skin * vec4(aPos, 1.0);
    vNormal = mat3(skin) * aNormal;
    vUv = aUv;
    vWorldPos = wp.xyz;
    gl_Position = uMvp * wp;
}
"""

    const val MESH_FRAG = """#version 300 es
precision mediump float;
in vec3 vNormal;
in vec2 vUv;
in vec3 vWorldPos;
uniform sampler2D uTex;
uniform vec3 uLight;
uniform vec3 uCamPos;
uniform int uMode;
uniform float uAlphaTest;
uniform float uFullbright;
uniform float uFlatShade;
uniform float uChrome;
out vec4 fragColor;
void main() {
    vec4 t = texture(uTex, vUv);
    if (uAlphaTest > 0.5 && t.a < 0.5) discard;
    vec3 n = normalize(vNormal);
    if (uFlatShade > 0.5) {
        vec3 faceNormal = cross(dFdx(vWorldPos), dFdy(vWorldPos));
        if (length(faceNormal) > 1e-5) n = normalize(faceNormal);
    }
    float d = abs(dot(n, normalize(uLight)));
    float l = uFullbright > 0.5 ? 1.0 : 0.55 + 0.45 * d;
    vec3 base = uMode == 1 ? vec3(0.78, 0.82, 0.92) : t.rgb;
    if (uChrome > 0.5) {
        vec3 viewDir = normalize(vWorldPos - uCamPos);
        vec3 r = reflect(viewDir, n);
        vec3 env = vec3(0.5) + 0.5 * r;
        base = mix(base, env, 0.65);
        l = 0.85 + 0.15 * l;
    }
    fragColor = vec4(base * l, t.a);
}
"""

    const val GRID_VERT = """#version 300 es
layout(location = 0) in vec2 aCorner;
uniform mat4 uMvp;
uniform vec3 uCenter;
uniform float uGridY;
uniform float uGridExtent;
out vec3 vWorld;
void main() {
    vec2 p = aCorner * uGridExtent;
    vec3 world = vec3(uCenter.x + p.x, uGridY, uCenter.z + p.y);
    vWorld = world;
    gl_Position = uMvp * vec4(world, 1.0);
}
"""

    const val GRID_FRAG = """#version 300 es
precision highp float;
in vec3 vWorld;
uniform float uGridStep;
uniform float uMajorStep;
uniform float uGridExtent;
uniform vec3 uCenter;
uniform float uLineWidthPx;
uniform vec4 uMinorColor;
uniform vec4 uMajorColor;
out vec4 fragColor;
float gridLine(vec2 p, float step, float widthPx, float minorFade) {
    vec2 q = p / step;
    vec2 d = fwidth(q);
    vec2 g = abs(fract(q - 0.5) - 0.5);
    vec2 px = g / max(d, vec2(0.00001));
    float dMin = min(px.x, px.y);
    float aa = 1.0 - smoothstep(widthPx * 0.5, widthPx * 0.5 + 1.0, dMin);
    float fade = minorFade > 0.5 ? (1.0 - smoothstep(0.25, 0.75, max(d.x, d.y))) : 1.0;
    return aa * fade;
}
void main() {
    vec2 p = vWorld.xz - uCenter.xz;
    float minor = gridLine(p, uGridStep, uLineWidthPx, 1.0);
    float major = gridLine(p, uMajorStep, uLineWidthPx * 1.5, 0.0);
    float edge = 1.0 - smoothstep(0.72, 1.0, length(p) / uGridExtent);
    vec4 minorColor = vec4(uMinorColor.rgb, uMinorColor.a * minor);
    vec4 majorColor = vec4(uMajorColor.rgb, uMajorColor.a * major);
    vec4 color = max(minorColor, majorColor);
    color.a *= edge;
    if (color.a < 0.002) discard;
    fragColor = color;
}
"""

    const val AXIS_LINE_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aStart;
layout(location = 1) in vec3 aEnd;
layout(location = 2) in float aSide;
layout(location = 3) in float aEndSide;
uniform mat4 uMvp;
uniform vec2 uViewport;
uniform float uLineWidthPx;
out float vSide;
void main() {
    vec4 clip0 = uMvp * vec4(aStart, 1.0);
    vec4 clip1 = uMvp * vec4(aEnd, 1.0);
    vec2 ndc0 = clip0.xy / max(abs(clip0.w), 0.00001) * sign(clip0.w);
    vec2 ndc1 = clip1.xy / max(abs(clip1.w), 0.00001) * sign(clip1.w);
    vec2 screen0 = ndc0 * uViewport * 0.5;
    vec2 screen1 = ndc1 * uViewport * 0.5;
    vec2 dir = screen1 - screen0;
    if (dot(dir, dir) < 0.0001) dir = vec2(1.0, 0.0); else dir = normalize(dir);
    vec2 normal = vec2(-dir.y, dir.x);
    vec4 clip = mix(clip0, clip1, aEndSide);
    vec2 offset = normal * aSide * uLineWidthPx * 0.5;
    clip.xy += offset * 2.0 / uViewport * clip.w;
    gl_Position = clip;
    vSide = aSide;
}
"""

    const val LINE_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uMvp;
void main() {
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val WIRE_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in float aBone;
uniform mat4 uMvp;
layout(std140) uniform Bones { mat4 uBones[256]; };
void main() {
    int b = clamp(int(aBone + 0.5), 0, 255);
    vec4 wp = uBones[b] * vec4(aPos, 1.0);
    gl_Position = uMvp * wp;
}
"""

    const val AXIS_LINE_FRAG = """#version 300 es
precision highp float;
in float vSide;
uniform vec4 uColor;
out vec4 fragColor;
void main() {
    float edge = 1.0 - abs(vSide);
    float aa = max(fwidth(edge), 0.001);
    float alpha = smoothstep(0.0, aa, edge);
    fragColor = vec4(uColor.rgb, uColor.a * alpha);
}
"""

    const val LINE_FRAG = """#version 300 es
precision mediump float;
uniform vec4 uColor;
out vec4 fragColor;
void main() {
    fragColor = uColor;
}
"""
}
