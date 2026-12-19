package com.example.game.engine

import android.opengl.GLES30
import android.util.Log

object Shaders {
  const val WORLD_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aColor;

uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat4 uLightVP;
uniform mat3 uNormalMat;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;
out vec4 vColor;
out vec4 vShadowCoord;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(uNormalMat * aNormal);
    vUv = aUv;
    vColor = aColor;
    vShadowCoord = uLightVP * wp;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

  const val WORLD_FRAG = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
in vec4 vColor;
in vec4 vShadowCoord;

uniform sampler2D uAlbedo;
uniform sampler2D uShadowMap;
uniform vec3 uSunDir;        // Normalized direction TOWARD sun
uniform vec3 uSunColor;
uniform vec3 uSkyColor;
uniform vec3 uGroundColor;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform int uUseFog;
uniform int uUseShadows;
uniform vec3 uCameraPos;
uniform vec4 uTint;
uniform float uSpecStrength;
uniform float uShininess;
uniform float uEmissive;

// Dynamic point light for muzzle flashes & explosions
uniform vec3 uPointPos;
uniform vec3 uPointColor;
uniform float uPointIntensity;

out vec4 fragColor;

float calcShadow(vec4 shadowCoord, float ndl) {
    vec3 proj = shadowCoord.xyz / shadowCoord.w;
    proj = proj * 0.5 + 0.5;
    if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) {
        return 1.0;
    }
    float bias = max(0.0022 * (1.0 - ndl), 0.0008);
    vec2 texel = 1.0 / vec2(textureSize(uShadowMap, 0));
    float shadow = 0.0;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            float d = texture(uShadowMap, proj.xy + vec2(x, y) * texel).r;
            shadow += (proj.z - bias > d) ? 0.34 : 1.0;
        }
    }
    return shadow / 9.0;
}

void main() {
    vec4 tex = texture(uAlbedo, vUv);
    vec3 baseColor = tex.rgb * vColor.rgb * uTint.rgb;

    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    float ndl = max(dot(N, L), 0.0);
    float shadow = (uUseShadows == 1 && ndl > 0.0) ? calcShadow(vShadowCoord, ndl) : 1.0;

    // Hemisphere ambient fill (golden savanna sky + dusty terracotta ground bounce)
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(uGroundColor, uSkyColor, hemi) * 0.56;

    // Warm sun diffuse + Blinn-Phong specular
    vec3 diffuse = uSunColor * ndl * shadow * 1.15;
    vec3 H = normalize(L + V);
    float spec = pow(max(dot(N, H), 0.0), max(uShininess, 1.0)) * uSpecStrength * shadow * ndl;

    // Subtle golden atmospheric rim highlight
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * max(dot(-V, L) * 0.5 + 0.5, 0.0) * 0.14;

    // Dynamic muzzle flash / explosion point light
    vec3 pLight = vec3(0.0);
    if (uPointIntensity > 0.01) {
        vec3 toP = uPointPos - vWorldPos;
        float dist2 = max(dot(toP, toP), 0.35);
        float pNdl = max(dot(N, normalize(toP)), 0.18);
        float att = uPointIntensity / (1.0 + dist2 * 0.09);
        pLight = uPointColor * pNdl * att;
    }

    vec3 color = baseColor * (ambient + diffuse + pLight + uEmissive) + uSunColor * (spec + rim);

    // Subtle savanna golden-dust exponential fog
    if (uUseFog == 1) {
        float dist = length(vWorldPos - uCameraPos);
        float fogF = clamp(1.0 - exp(-pow(dist * uFogDensity, 1.38)), 0.0, 0.92);
        // Brighter warm haze looking toward the sun
        float sunScatter = pow(max(dot(normalize(vWorldPos - uCameraPos), L), 0.0), 5.0) * 0.25;
        vec3 fogCol = mix(uFogColor, vec3(1.0, 0.78, 0.44), sunScatter);
        color = mix(color, fogCol, fogF);
    }

    // Subtle filmic tone curve + contrast
    color = color / (color + vec3(0.85));
    color = pow(max(color, vec3(0.0)), vec3(0.96));
    fragColor = vec4(color, vColor.a * uTint.a);
}
"""

  const val SHADOW_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uLightMVP;
void main() {
    gl_Position = uLightMVP * vec4(aPos, 1.0);
}
"""

  const val SHADOW_FRAG = """#version 300 es
precision highp float;
void main() {}
"""

  const val SKY_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProj;
out vec3 vDir;
void main() {
    vDir = aPos;
    vec4 pos = uViewProj * vec4(aPos, 1.0);
    gl_Position = pos.xyww;
}
"""

  const val SKY_FRAG = """#version 300 es
precision highp float;
in vec3 vDir;
uniform vec3 uSunDir;
uniform float uTime;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    vec3 dir = normalize(vDir);
    vec3 sun = normalize(uSunDir);
    float h = clamp(dir.y, -0.25, 1.0);

    // Crisp modern stylized rooftop sky gradient
    vec3 zenith = vec3(0.22, 0.42, 0.68);
    vec3 midSky = vec3(0.50, 0.66, 0.80);
    vec3 horizon = vec3(0.88, 0.80, 0.72);
    vec3 ground = vec3(0.26, 0.30, 0.34);

    vec3 col;
    if (h >= 0.0) {
        col = mix(horizon, midSky, smoothstep(0.0, 0.26, h));
        col = mix(col, zenith, smoothstep(0.20, 0.85, h));
    } else {
        col = mix(horizon, ground, smoothstep(0.0, -0.18, h));
    }

    // Subtle drifting cirrus haze clouds
    if (dir.y > 0.02) {
        vec2 uv = dir.xz / (dir.y + 0.18) * 1.35 + vec2(uTime * 0.012, uTime * 0.004);
        float c1 = noise(uv * 1.8);
        float c2 = noise(uv * 4.2 + 5.1);
        float cloud = smoothstep(0.46, 0.86, c1 * 0.68 + c2 * 0.32) * smoothstep(0.02, 0.18, dir.y);
        float sunDotC = max(dot(dir, sun), 0.0);
        vec3 cloudCol = mix(vec3(0.58, 0.42, 0.32), vec3(1.0, 0.86, 0.62), pow(sunDotC, 2.0) * 0.85 + 0.15);
        col = mix(col, cloudCol, cloud * 0.36);
    }

    // Sun glow + crisp solar disc
    float sunDot = max(dot(dir, sun), 0.0);
    col += vec3(1.0, 0.66, 0.28) * pow(sunDot, 10.0) * 0.42;
    col += vec3(1.0, 0.88, 0.58) * pow(sunDot, 90.0) * 0.85;
    col += vec3(1.0, 0.96, 0.85) * smoothstep(0.9985, 0.9994, sunDot) * 2.2;

    fragColor = vec4(col, 1.0);
}
"""

  const val FX_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
uniform mat4 uViewProj;
out vec4 vColor;
void main() {
    vColor = aColor;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""

  const val FX_FRAG = """#version 300 es
precision highp float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    fragColor = vColor;
}
"""

  const val VIEWMODEL_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aColor;

uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat3 uNormalMat;

out vec3 vNormal;
out vec3 vViewPos;
out vec2 vUv;
out vec4 vColor;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vViewPos = wp.xyz;
    vNormal = normalize(uNormalMat * aNormal);
    vUv = aUv;
    vColor = aColor;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

  const val VIEWMODEL_FRAG = """#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vViewPos;
in vec2 vUv;
in vec4 vColor;

uniform sampler2D uAlbedo;
uniform vec4 uTint;
uniform float uSpecStrength;
uniform float uShininess;
uniform float uEmissive;
uniform float uMuzzleGlow;

out vec4 fragColor;

void main() {
    vec4 tex = texture(uAlbedo, vUv);
    vec3 base = tex.rgb * vColor.rgb * uTint.rgb;
    vec3 N = normalize(vNormal);
    vec3 V = normalize(-vViewPos);

    // Key light: warm golden savanna sun from upper-right-front
    vec3 L1 = normalize(vec3(0.55, 0.72, 0.42));
    // Cool sky fill from left
    vec3 L2 = normalize(vec3(-0.75, 0.30, -0.35));

    float d1 = max(dot(N, L1), 0.0);
    float d2 = max(dot(N, L2), 0.0);
    vec3 H = normalize(L1 + V);
    float spec = pow(max(dot(N, H), 0.0), max(uShininess, 2.0)) * uSpecStrength * (d1 + 0.2);
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.2) * 0.22;

    vec3 light = vec3(0.32, 0.28, 0.25)
        + vec3(1.12, 0.90, 0.65) * d1
        + vec3(0.35, 0.42, 0.52) * d2
        + vec3(1.0, 0.62, 0.22) * uMuzzleGlow * max(dot(N, vec3(0.0, 0.0, -1.0)), 0.15)
        + vec3(uEmissive);

    vec3 col = base * light + vec3(1.0, 0.90, 0.72) * (spec + rim * 0.6);
    col = col / (col + vec3(0.75));
    fragColor = vec4(col, vColor.a * uTint.a);
}
"""

  fun compileProgram(vertSrc: String, fragSrc: String, tag: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc, "$tag-VS")
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc, "$tag-FS")
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    val linkStatus = IntArray(1)
    GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linkStatus, 0)
    if (linkStatus[0] == 0) {
      val log = GLES30.glGetProgramInfoLog(prog)
      Log.e("Shaders", "Link error in $tag: $log")
    }
    GLES30.glDeleteShader(vs)
    GLES30.glDeleteShader(fs)
    return prog
  }

  private fun compileShader(type: Int, src: String, tag: String): Int {
    val sh = GLES30.glCreateShader(type)
    GLES30.glShaderSource(sh, src)
    GLES30.glCompileShader(sh)
    val status = IntArray(1)
    GLES30.glGetShaderiv(sh, GLES30.GL_COMPILE_STATUS, status, 0)
    if (status[0] == 0) {
      val log = GLES30.glGetShaderInfoLog(sh)
      Log.e("Shaders", "Compile error in $tag: $log")
    }
    return sh
  }
}
