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
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uSkyColor;
uniform vec3 uGroundColor;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform int uUseFog;
uniform int uUseShadows;
uniform int uShadowSamples; // 0=fast 1-tap, 1=9-tap soft PCF, 2=16-tap ultra soft PCF
uniform vec3 uCameraPos;
uniform vec4 uTint;
uniform float uSpecStrength;
uniform float uShininess;
uniform float uEmissive;
uniform float uAmbientMult;
uniform float uWetness;     // 0=dry, >0=rain-slick darkened surface + sharper sheen

// Dynamic point light for muzzle flashes, explosions & bunker lamps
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
    float bias = max(0.0020 * (1.0 - ndl), 0.0007);
    vec2 texel = 1.0 / vec2(textureSize(uShadowMap, 0));

    if (uShadowSamples <= 0) {
        float d = texture(uShadowMap, proj.xy).r;
        return (proj.z - bias > d) ? 0.36 : 1.0;
    }
    if (uShadowSamples == 1) {
        float shadow = 0.0;
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                float d = texture(uShadowMap, proj.xy + vec2(x, y) * texel * 1.15).r;
                shadow += (proj.z - bias > d) ? 0.30 : 1.0;
            }
        }
        return shadow / 9.0;
    }
    // High quality 16-tap soft Poisson/grid PCF filter
    float shadow = 0.0;
    for (int x = -1; x <= 2; x++) {
        for (int y = -1; y <= 2; y++) {
            vec2 off = (vec2(x, y) - vec2(0.5)) * texel * 1.4;
            float d = texture(uShadowMap, proj.xy + off).r;
            shadow += (proj.z - bias > d) ? 0.26 : 1.0;
        }
    }
    return shadow / 16.0;
}

void main() {
    vec4 tex = texture(uAlbedo, vUv);
    float luma = dot(tex.rgb, vec3(0.299, 0.587, 0.114));

    // Procedural micro-detail normal perturbation from texture luminance gradients
    vec3 geomN = normalize(vNormal);
    vec3 dPosX = dFdx(vWorldPos);
    vec3 dPosY = dFdy(vWorldPos);
    float dHdx = dFdx(luma);
    float dHdy = dFdy(luma);
    float distToCam = length(vWorldPos - uCameraPos);
    float bumpFade = clamp(1.0 - distToCam * 0.018, 0.0, 1.0);
    vec3 bump = (dPosX * dHdx + dPosY * dHdy) * (1.8 * bumpFade);
    vec3 N = normalize(geomN - bump);

    vec3 baseColor = tex.rgb * vColor.rgb * uTint.rgb;
    // Rain wetness darkens porous albedo slightly and boosts specular tightness
    baseColor *= mix(1.0, 0.72, uWetness * (1.0 - uSpecStrength * 0.5));

    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    float ndl = max(dot(N, L), 0.0);
    float shadow = (uUseShadows == 1 && ndl > 0.0) ? calcShadow(vShadowCoord, ndl) : 1.0;

    // Hemisphere ambient fill (sky bounce + terrain bounce) modulated by micro AO
    float microAO = mix(0.84, 1.04, smoothstep(0.08, 0.75, luma));
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(uGroundColor, uSkyColor, hemi) * uAmbientMult * microAO;

    // Sun diffuse + Fresnel-boosted roughness/metallic Blinn-Phong specular
    vec3 diffuse = uSunColor * ndl * shadow * 1.18;
    vec3 H = normalize(L + V);
    float effSpec = clamp(uSpecStrength + uWetness * 0.42, 0.0, 1.0);
    float effShin = mix(max(uShininess, 2.0), max(uShininess * 1.9, 64.0), uWetness);
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 4.0);
    float spec = pow(max(dot(N, H), 0.0), effShin) * effSpec * shadow * (0.35 + ndl * 0.65);
    vec3 envReflect = mix(uGroundColor, uSkyColor, smoothstep(-0.2, 0.8, reflect(-V, N).y)) * fresnel * effSpec * 0.48;

    // Atmospheric rim edge highlight
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.2) * max(dot(-V, L) * 0.5 + 0.5, 0.0) * 0.16;

    // Dynamic muzzle flash / explosion / facility lamp point light
    vec3 pLight = vec3(0.0);
    if (uPointIntensity > 0.01) {
        vec3 toP = uPointPos - vWorldPos;
        float dist2 = max(dot(toP, toP), 0.30);
        float pNdl = max(dot(N, normalize(toP)), 0.18);
        float att = uPointIntensity / (1.0 + dist2 * 0.08);
        pLight = uPointColor * pNdl * att;
    }

    vec3 color = baseColor * (ambient + diffuse + pLight + uEmissive)
        + uSunColor * (spec + rim)
        + envReflect;

    // Height + exponential atmospheric fog with warm forward sun scatter
    if (uUseFog == 1) {
        float heightFactor = exp(-max(vWorldPos.y + 1.0, 0.0) * 0.045);
        float effDist = distToCam * mix(0.85, 1.15, heightFactor);
        float fogF = clamp(1.0 - exp(-pow(effDist * uFogDensity, 1.32)), 0.0, 0.94);
        float sunScatter = pow(max(dot(normalize(vWorldPos - uCameraPos), L), 0.0), 5.0) * 0.24;
        vec3 fogCol = mix(uFogColor, uSunColor, sunScatter);
        color = mix(color, fogCol, fogF);
    }

    // ACES-inspired filmic tone mapping
    vec3 mapped = (color * (2.51 * color + 0.03)) / (color * (2.43 * color + 0.59) + 0.14);
    fragColor = vec4(clamp(mapped, 0.0, 1.0), vColor.a * uTint.a);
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
uniform vec3 uSunColor;
uniform vec3 uZenithColor;
uniform vec3 uMidSkyColor;
uniform vec3 uHorizonColor;
uniform vec3 uGroundColor;
uniform float uCloudDensity;
uniform float uStarIntensity;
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

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.55;
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p *= 2.15;
        a *= 0.45;
    }
    return v;
}

void main() {
    vec3 dir = normalize(vDir);
    vec3 sun = normalize(uSunDir);
    float h = clamp(dir.y, -0.25, 1.0);

    vec3 col;
    if (h >= 0.0) {
        col = mix(uHorizonColor, uMidSkyColor, smoothstep(0.0, 0.28, h));
        col = mix(col, uZenithColor, smoothstep(0.22, 0.88, h));
    } else {
        col = mix(uHorizonColor, uGroundColor, smoothstep(0.0, -0.18, h));
    }

    // Starfield during sunset/night
    if (uStarIntensity > 0.02 && dir.y > 0.05) {
        vec2 starUv = floor(dir.xz / (dir.y + 0.35) * 140.0);
        float st = hash(starUv);
        float twinkle = 0.65 + 0.35 * sin(uTime * 2.4 + st * 40.0);
        float mask = step(0.992, st) * smoothstep(0.05, 0.30, dir.y);
        col += vec3(0.86, 0.92, 1.0) * mask * uStarIntensity * twinkle * 1.4;
    }

    // Drifting multi-octave volumetric-style clouds
    if (dir.y > 0.02 && uCloudDensity > 0.01) {
        vec2 uv = dir.xz / (dir.y + 0.20) * 1.4 + vec2(uTime * 0.014, uTime * 0.005);
        float cl = fbm(uv);
        float cloud = smoothstep(0.48 - uCloudDensity * 0.18, 0.82, cl) * smoothstep(0.02, 0.18, dir.y);
        float sunDotC = max(dot(dir, sun), 0.0);
        vec3 shadowCloud = mix(uZenithColor * 0.85, vec3(0.22, 0.24, 0.30), 0.45);
        vec3 litCloud = mix(uHorizonColor, uSunColor * 1.15, pow(sunDotC, 2.0) * 0.72 + 0.28);
        col = mix(col, mix(shadowCloud, litCloud, 0.38 + sunDotC * 0.62), cloud * clamp(uCloudDensity * 0.72, 0.1, 0.88));
    }

    // Sun / moon glow + crisp disc
    float sunDot = max(dot(dir, sun), 0.0);
    float discStrength = mix(2.2, 1.1, uStarIntensity);
    col += uSunColor * pow(sunDot, 8.0) * 0.42;
    col += uSunColor * pow(sunDot, 68.0) * 0.85;
    col += mix(uSunColor, vec3(1.0), 0.55) * smoothstep(0.9984, 0.9994, sunDot) * discStrength;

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

    vec3 L1 = normalize(vec3(0.55, 0.72, 0.42));
    vec3 L2 = normalize(vec3(-0.75, 0.30, -0.35));

    float d1 = max(dot(N, L1), 0.0);
    float d2 = max(dot(N, L2), 0.0);
    vec3 H = normalize(L1 + V);
    float spec = pow(max(dot(N, H), 0.0), max(uShininess, 2.0)) * uSpecStrength * (d1 + 0.25);
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.26;

    vec3 light = vec3(0.32, 0.28, 0.25)
        + vec3(1.15, 0.94, 0.68) * d1
        + vec3(0.38, 0.46, 0.56) * d2
        + vec3(1.0, 0.62, 0.22) * uMuzzleGlow * max(dot(N, vec3(0.0, 0.0, -1.0)), 0.15)
        + vec3(uEmissive);

    vec3 col = base * light + vec3(1.0, 0.92, 0.76) * (spec + rim * 0.65);
    col = (col * (2.4 * col + 0.04)) / (col * (2.3 * col + 0.55) + 0.12);
    fragColor = vec4(clamp(col, 0.0, 1.0), vColor.a * uTint.a);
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
