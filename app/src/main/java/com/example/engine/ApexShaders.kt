package com.example.engine

import android.opengl.GLES20
import android.util.Log

object ApexShaders {

    // -------------------------------------------------------------------------
    // 1. VOLUMETRIC CLOUDS + RAYLEIGH/MIE ATMOSPHERIC SCATTERING SKY DOME
    // -------------------------------------------------------------------------
    const val SKY_VERTEX = """
        uniform mat4 uViewProjNoTrans;
        attribute vec3 aPosition;
        varying vec3 vDir;
        void main() {
            vDir = aPosition;
            vec4 pos = uViewProjNoTrans * vec4(aPosition, 1.0);
            gl_Position = pos.xyww;
        }
    """

    const val SKY_FRAGMENT = """
        precision mediump float;
        varying vec3 vDir;
        uniform vec3 uSunDir;
        uniform vec3 uZenithColor;
        uniform vec3 uHorizonColor;
        uniform vec3 uSunColor;
        uniform float uTime;
        uniform float uCloudCoverage;
        uniform float uNightFactor;
        uniform float uFogFactor;

        float hash(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
        }

        float noise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(hash(i + vec2(0.0, 0.0)), hash(i + vec2(1.0, 0.0)), u.x),
                mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x),
                u.y
            );
        }

        float fbm(vec2 p) {
            float v = 0.0;
            float a = 0.52;
            mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
            for (int i = 0; i < 4; i++) {
                v += a * noise(p);
                p = rot * p * 2.04 + vec2(13.1, 7.7);
                a *= 0.5;
            }
            return v;
        }

        void main() {
            vec3 dir = normalize(vDir);
            vec3 sunDir = normalize(uSunDir);
            float h = clamp(dir.y, -0.15, 1.0);

            // Rayleigh sky gradient
            float zenithT = pow(max(h, 0.0), 0.58);
            vec3 sky = mix(uHorizonColor, uZenithColor, zenithT);

            // Mie forward scattering halo around sun
            float sunDot = max(dot(dir, sunDir), 0.0);
            float mie = pow(sunDot, 12.0) * 0.42 + pow(sunDot, 160.0) * 1.15;
            float sunDisc = smoothstep(0.9965, 0.9988, sunDot);
            sky += uSunColor * (mie * (1.0 - uFogFactor * 0.55) + sunDisc * 2.1) * (1.0 - uNightFactor * 0.75);

            // Warm horizon band near sunset/sunrise
            float horizonBand = exp(-abs(h) * 6.5);
            sky += uSunColor * horizonBand * 0.25 * (0.4 + 0.6 * max(dot(normalize(vec3(dir.x, 0.0, dir.z)), normalize(vec3(sunDir.x, 0.0, sunDir.z))), 0.0)) * (1.0 - uNightFactor * 0.6);

            // Stars at night / dusk
            if (uNightFactor > 0.15 && h > 0.03) {
                vec2 starUv = floor(dir.xz / (h + 0.18) * 140.0);
                float s = hash(starUv);
                if (s > 0.992) {
                    float twinkle = 0.65 + 0.35 * sin(uTime * 3.0 + s * 60.0);
                    sky += vec3(0.85, 0.92, 1.0) * (uNightFactor * smoothstep(0.03, 0.35, h) * twinkle * 0.9);
                }
            }

            // Volumetric-style layered FBM clouds with silver-lining scattering
            if (h > 0.01) {
                vec2 cloudUv = dir.xz / (h + 0.22) * 1.65;
                vec2 drift1 = vec2(uTime * 0.018, uTime * 0.008);
                vec2 drift2 = vec2(uTime * 0.030, -uTime * 0.006);
                float baseCloud = fbm(cloudUv + drift1);
                float detailCloud = fbm(cloudUv * 2.3 + drift2);
                float density = smoothstep(0.82 - uCloudCoverage * 0.45, 0.98 - uCloudCoverage * 0.15, baseCloud * 0.72 + detailCloud * 0.35);

                // Fake directional self-shadow toward sun
                float towardSun = fbm(cloudUv + drift1 + sunDir.xz * 0.18);
                float lit = clamp(1.0 - (towardSun - baseCloud) * 3.4, 0.25, 1.0);
                vec3 cloudShadow = mix(uZenithColor * 0.45, vec3(0.14, 0.18, 0.27), uNightFactor * 0.7);
                vec3 cloudBright = mix(vec3(0.95, 0.97, 1.0), uSunColor * 1.25, 0.45 + 0.35 * pow(sunDot, 3.0));
                vec3 cloudColor = mix(cloudShadow, cloudBright, lit);
                // Silver lining near sun
                cloudColor += uSunColor * pow(sunDot, 7.0) * 0.55 * (1.0 - density * 0.5);

                float horizonFade = smoothstep(0.01, 0.19, h);
                sky = mix(sky, cloudColor, density * horizonFade * (0.88 - uNightFactor * 0.25));
            }

            // Lower hemisphere ground haze
            if (dir.y < 0.0) {
                sky = mix(sky, uHorizonColor * 0.55, smoothstep(0.0, -0.18, dir.y));
            }

            gl_FragColor = vec4(sky, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 2. WORLD / TERRAIN / TRACK LIT SHADER (Dynamic Sun, Headlights, Wet Specular, Fog)
    // -------------------------------------------------------------------------
    const val WORLD_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec3 aColor;
        attribute float aRoughness;
        varying vec3 vWorldPos;
        varying vec3 vNormal;
        varying vec3 vColor;
        varying float vRoughness;
        void main() {
            vec4 world = uModel * vec4(aPosition, 1.0);
            vWorldPos = world.xyz;
            vNormal = normalize(mat3(uModel) * aNormal);
            vColor = aColor;
            vRoughness = aRoughness;
            gl_Position = uMVP * vec4(aPosition, 1.0);
        }
    """

    const val WORLD_FRAGMENT = """
        precision mediump float;
        varying vec3 vWorldPos;
        varying vec3 vNormal;
        varying vec3 vColor;
        varying float vRoughness;

        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform vec3 uAmbientColor;
        uniform vec3 uHorizonColor;
        uniform float uFogDensity;
        uniform float uWetness;
        uniform vec3 uHeadlightPos;
        uniform vec3 uHeadlightDir;
        uniform float uHeadlightPower;
        uniform float uTime;

        void main() {
            vec3 n = normalize(vNormal);
            vec3 v = normalize(uCamPos - vWorldPos);
            vec3 l = normalize(uSunDir);

            // Directional sun/moon + hemisphere fill
            float ndl = max(dot(n, l), 0.0);
            float hemi = 0.5 + 0.5 * n.y;
            vec3 ambient = mix(uAmbientColor * 0.65, uAmbientColor * 1.25, hemi);
            vec3 color = vColor * (ambient + uSunColor * ndl * 1.12);

            // Blinn-Phong specular (boosted dramatically on wet roads & rain puddles)
            vec3 h = normalize(l + v);
            float specPow = mix(96.0, 14.0, clamp(vRoughness * (1.0 - uWetness * 0.65), 0.05, 1.0));
            float spec = pow(max(dot(n, h), 0.0), specPow);
            float specStrength = mix(0.18, 0.95, uWetness) * (1.0 - vRoughness * 0.55);
            color += uSunColor * spec * specStrength;

            // Rain puddle shimmer on flat road surfaces
            if (uWetness > 0.15 && n.y > 0.85) {
                float ripple = sin(vWorldPos.x * 1.7 + uTime * 5.0) * cos(vWorldPos.z * 1.5 - uTime * 4.2);
                color += uHorizonColor * (0.08 + 0.05 * ripple) * uWetness * (1.0 - vRoughness);
            }

            // Dynamic car headlight spotlight cone
            if (uHeadlightPower > 0.01) {
                vec3 toFrag = vWorldPos - uHeadlightPos;
                float dist = length(toFrag);
                if (dist < 68.0) {
                    vec3 fragDir = toFrag / max(dist, 0.001);
                    float cone = smoothstep(0.68, 0.94, dot(fragDir, normalize(uHeadlightDir)));
                    float atten = 1.0 / (1.0 + 0.0018 * dist * dist);
                    float hlDiff = max(dot(n, -fragDir), 0.18);
                    color += vec3(0.92, 0.97, 1.0) * cone * atten * hlDiff * uHeadlightPower * 2.1;
                }
            }

            // Atmospheric distance scattering fog
            float dist = length(vWorldPos - uCamPos);
            float fogAmt = 1.0 - exp(-pow(dist * uFogDensity, 1.55));
            fogAmt = clamp(fogAmt, 0.0, 0.96);
            color = mix(color, uHorizonColor, fogAmt);

            gl_FragColor = vec4(color, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 3. METALLIC CLEARCOAT CAR SHADER (Fresnel rim, glossy reflections, emissive)
    // -------------------------------------------------------------------------
    const val CAR_VERTEX = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec3 aColor;
        attribute float aEmissive;
        varying vec3 vWorldPos;
        varying vec3 vNormal;
        varying vec3 vColor;
        varying float vEmissive;
        void main() {
            vec4 world = uModel * vec4(aPosition, 1.0);
            vWorldPos = world.xyz;
            vNormal = normalize(mat3(uModel) * aNormal);
            vColor = aColor;
            vEmissive = aEmissive;
            gl_Position = uMVP * vec4(aPosition, 1.0);
        }
    """

    const val CAR_FRAGMENT = """
        precision mediump float;
        varying vec3 vWorldPos;
        varying vec3 vNormal;
        varying vec3 vColor;
        varying float vEmissive;

        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform vec3 uAmbientColor;
        uniform vec3 uHorizonColor;
        uniform float uBrakeLight;
        uniform float uHeadlightPower;
        uniform vec3 uPaintTint;
        uniform vec3 uAccentTint;
        uniform float uWetness;

        void main() {
            vec3 baseColor = vColor;
            // Sentinel markers encoded in vertex color channel ratios
            if (vEmissive > 0.75) {
                // Headlights / LED accent
                float glow = 1.35 + uHeadlightPower * 1.4;
                gl_FragColor = vec4(baseColor * glow, 1.0);
                return;
            }
            if (vEmissive > 0.35 && vEmissive <= 0.75) {
                // Brake / tail light bar
                float glow = 1.1 + uBrakeLight * 2.2;
                gl_FragColor = vec4(baseColor * glow, 1.0);
                return;
            }

            vec3 n = normalize(vNormal);
            vec3 v = normalize(uCamPos - vWorldPos);
            vec3 l = normalize(uSunDir);
            vec3 r = reflect(-v, n);

            float ndl = max(dot(n, l), 0.0);
            vec3 lit = baseColor * (uAmbientColor * 1.1 + uSunColor * ndl * 1.15);

            // Metallic clearcoat specular
            vec3 h = normalize(l + v);
            float spec = pow(max(dot(n, h), 0.0), 48.0);
            lit += uSunColor * spec * 1.25;

            // Fresnel sky reflection rim
            float fresnel = pow(1.0 - max(dot(n, v), 0.0), 3.0);
            vec3 envRefl = mix(uHorizonColor, vec3(0.95, 0.98, 1.0), clamp(r.y * 0.5 + 0.5, 0.0, 1.0));
            lit = mix(lit, envRefl, fresnel * (0.34 + uWetness * 0.22));

            gl_FragColor = vec4(lit, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 4. PARTICLE SHADER (Smoke, Dust, Rain, Snow, Sparks, Nitro Flames)
    // -------------------------------------------------------------------------
    const val PARTICLE_VERTEX = """
        uniform mat4 uMVP;
        uniform float uPointScale;
        attribute vec3 aPosition;
        attribute vec4 aColor;
        attribute float aSize;
        varying vec4 vColor;
        void main() {
            vColor = aColor;
            vec4 pos = uMVP * vec4(aPosition, 1.0);
            gl_Position = pos;
            gl_PointSize = clamp(aSize * uPointScale / max(pos.w, 1.0), 1.5, 64.0);
        }
    """

    const val PARTICLE_FRAGMENT = """
        precision mediump float;
        varying vec4 vColor;
        uniform float uStreakMode;
        void main() {
            vec2 uv = gl_PointCoord - vec2(0.5);
            if (uStreakMode > 0.5) {
                // Elongated rain streak shape
                float rx = abs(uv.x) * 8.0;
                float ry = abs(uv.y) * 2.1;
                float alpha = (1.0 - smoothstep(0.0, 0.9, rx)) * (1.0 - smoothstep(0.0, 1.0, ry));
                if (alpha < 0.05) discard;
                gl_FragColor = vec4(vColor.rgb, vColor.a * alpha);
            } else {
                float d = length(uv);
                float alpha = smoothstep(0.5, 0.06, d);
                if (alpha < 0.04) discard;
                gl_FragColor = vec4(vColor.rgb, vColor.a * alpha);
            }
        }
    """

    // -------------------------------------------------------------------------
    // 5. FULLSCREEN POST-PROCESS SHADER (Radial Motion Blur + Color Grading + ACES)
    // -------------------------------------------------------------------------
    const val POST_VERTEX = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            vTexCoord = aTexCoord;
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """

    const val POST_FRAGMENT = """
        precision mediump float;
        varying vec2 vTexCoord;
        uniform sampler2D uSceneTex;
        uniform float uBlurAmount;
        uniform float uNitroAmount;
        uniform vec3 uColorTint;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uExposure;

        vec3 acesToneMap(vec3 x) {
            const float a = 2.51;
            const float b = 0.03;
            const float c = 2.43;
            const float d = 0.59;
            const float e = 0.14;
            return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
        }

        void main() {
            vec2 center = vec2(0.5, 0.44);
            vec2 delta = vTexCoord - center;
            float dist = length(delta);

            // Speed-proportional radial motion blur
            vec3 color = vec3(0.0);
            float blur = uBlurAmount * (0.35 + dist * 1.45);
            if (blur > 0.002) {
                const int SAMPLES = 8;
                vec2 stepVec = delta * blur * 0.038;
                for (int i = 0; i < SAMPLES; i++) {
                    float fi = float(i) / float(SAMPLES - 1);
                    vec2 sampleUv = clamp(vTexCoord - stepVec * fi, 0.002, 0.998);
                    color += texture2D(uSceneTex, sampleUv).rgb;
                }
                color /= float(SAMPLES);
            } else {
                color = texture2D(uSceneTex, vTexCoord).rgb;
            }

            // Chromatic aberration edge punch during Nitro boost
            if (uNitroAmount > 0.05) {
                float ca = uNitroAmount * dist * 0.011;
                float r = texture2D(uSceneTex, clamp(vTexCoord + delta * ca, 0.002, 0.998)).r;
                float b = texture2D(uSceneTex, clamp(vTexCoord - delta * ca, 0.002, 0.998)).b;
                color.r = mix(color.r, r, 0.65);
                color.b = mix(color.b, b, 0.65);
                // Subtle cyan speed halo along edges
                color += vec3(0.0, 0.25, 0.35) * uNitroAmount * smoothstep(0.32, 0.85, dist) * 0.35;
            }

            // Exposure + ACES filmic tonemapping
            color *= uExposure;
            color = acesToneMap(color);

            // Color grading (tint + saturation + contrast)
            color *= uColorTint;
            float luma = dot(color, vec3(0.299, 0.587, 0.114));
            color = mix(vec3(luma), color, uSaturation);
            color = (color - 0.5) * uContrast + 0.5;

            // Cinematic vignette intensified at high speed
            float vig = smoothstep(0.95, 0.34, dist);
            float vigStrength = mix(0.22, 0.42, clamp(uBlurAmount * 0.8, 0.0, 1.0));
            color *= mix(1.0 - vigStrength, 1.0, vig);

            gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
        }
    """

    fun compileProgram(vertexSrc: String, fragmentSrc: String, name: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc, "$name.VS")
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc, "$name.FS")
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("ApexShaders", "Link error in $name: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, src: String, label: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("ApexShaders", "Compile error in $label: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}
