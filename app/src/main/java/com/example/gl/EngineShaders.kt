package com.example.gl

import android.opengl.GLES20

/**
 * Enhanced engineering-studio GLSL shaders:
 *  - Dual-lobe Blinn-Phong metallic specular with subtle brushed-metal procedural grain
 *  - Hemisphere sky/ground studio bounce lighting for crisp 3D depth separation
 *  - Crisp Fresnel rim lighting + selection/power-flow pulse glow
 *  - Radial studio backdrop gradient shader
 */
class StudioShaderProgram {
    val programId: Int

    val uMvpMatrix: Int
    val uModelMatrix: Int
    val uColor: Int
    val uAlpha: Int
    val uSpecular: Int
    val uShininess: Int
    val uEmissive: Int
    val uHighlight: Int
    val uMetalness: Int
    val uCameraPos: Int

    val aPosition: Int
    val aNormal: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
            val status = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES20.glGetProgramInfoLog(prog)
                GLES20.glDeleteProgram(prog)
                throw RuntimeException("Shader link failed: $log")
            }
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        uMvpMatrix = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        uModelMatrix = GLES20.glGetUniformLocation(programId, "uModelMatrix")
        uColor = GLES20.glGetUniformLocation(programId, "uColor")
        uAlpha = GLES20.glGetUniformLocation(programId, "uAlpha")
        uSpecular = GLES20.glGetUniformLocation(programId, "uSpecular")
        uShininess = GLES20.glGetUniformLocation(programId, "uShininess")
        uEmissive = GLES20.glGetUniformLocation(programId, "uEmissive")
        uHighlight = GLES20.glGetUniformLocation(programId, "uHighlight")
        uMetalness = GLES20.glGetUniformLocation(programId, "uMetalness")
        uCameraPos = GLES20.glGetUniformLocation(programId, "uCameraPos")

        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal")
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("Shader compile failed: $log")
        }
        return shader
    }

    fun release() {
        GLES20.glDeleteProgram(programId)
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vLocalPos;
            void main() {
                vLocalPos = aPosition;
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize(mat3(uModelMatrix) * aNormal);
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uColor;
            uniform float uAlpha;
            uniform float uSpecular;
            uniform float uShininess;
            uniform float uEmissive;
            uniform float uHighlight;
            uniform float uMetalness;
            uniform vec3 uCameraPos;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vLocalPos;

            void main() {
                vec3 N = normalize(vWorldNormal);
                vec3 V = normalize(uCameraPos - vWorldPos);

                // Two-sided lighting so inside walls of cutaway cylinders shine cleanly
                if (dot(N, V) < 0.0) {
                    N = -N;
                }

                // Subtle procedural brushed-metal grain
                float grain = 0.96 + 0.04 * sin(vLocalPos.y * 55.0 + vLocalPos.x * 9.0);
                vec3 baseColor = uColor * mix(1.0, grain, uMetalness);

                // Hemisphere studio bounce (cool studio ceiling, slate warm floor)
                float hemi = N.y * 0.5 + 0.5;
                vec3 skyBounce = vec3(0.76, 0.86, 1.0);
                vec3 groundBounce = vec3(0.24, 0.28, 0.36);
                vec3 ambient = baseColor * mix(groundBounce, skyBounce, hemi) * 0.58;

                // 3-point CAD studio lighting
                vec3 keyDir = normalize(vec3(0.52, 0.82, 0.68));
                vec3 fillDir = normalize(vec3(-0.78, 0.35, 0.52));
                vec3 rimDir = normalize(vec3(-0.35, 0.62, -0.82));

                float keyDiff = max(dot(N, keyDir), 0.0);
                float fillDiff = max(dot(N, fillDir), 0.0);
                float rimDiff = max(dot(N, rimDir), 0.0);

                // Tight specular highlight + soft metallic sheen
                vec3 H1 = normalize(keyDir + V);
                float specSharp = pow(max(dot(N, H1), 0.0), uShininess) * uSpecular;
                float specBroad = pow(max(dot(N, H1), 0.0), max(6.0, uShininess * 0.22)) * (uSpecular * 0.32);

                vec3 H2 = normalize(fillDir + V);
                float specFill = pow(max(dot(N, H2), 0.0), max(8.0, uShininess * 0.45)) * (uSpecular * 0.28);

                // Pseudo studio environment reflection band (gives chrome & steel real pop!)
                vec3 R = reflect(-V, N);
                float envHorizon = smoothstep(-0.25, 0.45, R.y) * smoothstep(0.95, 0.35, R.y);
                vec3 envSpec = vec3(0.78, 0.88, 1.0) * envHorizon * uMetalness * 0.26;

                // Crisp Fresnel rim light
                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 2.8);

                vec3 diffuse = baseColor * (
                    keyDiff * 0.90 * vec3(1.0, 0.98, 0.94) +
                    fillDiff * 0.38 * vec3(0.70, 0.86, 1.0) +
                    rimDiff * 0.34 * vec3(0.62, 0.80, 1.0)
                );

                vec3 specColor = mix(vec3(1.0), baseColor * 1.25 + vec3(0.25), uMetalness * 0.45);
                vec3 specular = specColor * (specSharp + specBroad) + vec3(0.62, 0.86, 1.0) * specFill + envSpec;
                vec3 rimGlow = mix(vec3(0.35, 0.72, 1.0), vec3(1.0, 0.78, 0.25), uHighlight) * fresnel * (0.18 + uHighlight * 0.72);

                vec3 finalColor = ambient + diffuse + specular + rimGlow;
                finalColor += baseColor * (uEmissive + uHighlight * 0.38);

                gl_FragColor = vec4(clamp(finalColor, 0.0, 1.0), uAlpha);
            }
        """
    }
}

/** Smooth radial studio vignette backdrop so the metallic 3D engine pops sharply */
class BackdropShaderProgram {
    val programId: Int
    val aPos: Int
    val uAspect: Int

    init {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VS)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FS)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        aPos = GLES20.glGetAttribLocation(programId, "aPos")
        uAspect = GLES20.glGetUniformLocation(programId, "uAspect")
    }

    private fun compile(type: Int, src: String): Int = GLES20.glCreateShader(type).also {
        GLES20.glShaderSource(it, src)
        GLES20.glCompileShader(it)
    }

    fun release() {
        GLES20.glDeleteProgram(programId)
    }

    companion object {
        private const val VS = """
            attribute vec2 aPos;
            varying vec2 vUv;
            void main() {
                vUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.999, 1.0);
            }
        """
        private const val FS = """
            precision mediump float;
            uniform float uAspect;
            varying vec2 vUv;
            void main() {
                vec2 p = (vUv - vec2(0.5, 0.54));
                p.x *= min(uAspect, 1.4);
                float d = length(p);
                vec3 center = vec3(0.145, 0.215, 0.335); // rich CAD studio slate-blue
                vec3 mid    = vec3(0.075, 0.115, 0.195);
                vec3 edge   = vec3(0.032, 0.048, 0.090);
                vec3 col = mix(center, mid, smoothstep(0.0, 0.55, d));
                col = mix(col, edge, smoothstep(0.45, 1.05, d));
                gl_FragColor = vec4(col, 1.0);
            }
        """
    }
}
