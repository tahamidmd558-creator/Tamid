package com.example.engine

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.CarSpec
import com.example.model.TimeOfDay
import com.example.model.WeatherType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * OpenGL ES 2.0 High-Performance 3D Renderer for Apex Velocity.
 * Features:
 * - Offscreen FBO post-processing (Velocity radial motion blur + ACES color grading + Nitro chromatic aberration)
 * - Volumetric animated FBM clouds + Rayleigh/Mie atmospheric scattering sky dome
 * - Hydraulic-eroded terrain meshes with strata & slope shading
 * - Dynamic sun/moon lighting, rain wet specular reflections, and car headlight spotlight cones
 * - Pooled rain/snow/drift-smoke/spark/nitro particles
 * - Dual mode: Full 3D Race Mode OR interactive 3D Garage Showcase Turntable
 */
class ApexGlRenderer(
    private val isShowcase: Boolean = false
) : GLSurfaceView.Renderer {

    @Volatile var simulation: RaceSimulation? = null
    @Volatile var onHudTick: ((RaceHudSnapshot) -> Unit)? = null
    @Volatile var onAudioTick: ((rpm: Float, drift: Float, nitro: Boolean, collision: Float, lapChime: Boolean, beep: Int) -> Unit)? = null

    // Showcase parameters
    @Volatile private var showcaseCar: CarSpec? = null
    @Volatile private var showcasePaintHex: String = "#00E5FF"
    @Volatile private var showcaseAccentHex: String = "#FF9F0A"
    @Volatile private var showcaseDirty = false
    @Volatile var showcaseYawOffset = 0f
    @Volatile var showcaseWeather: WeatherType = WeatherType.SUNNY
    @Volatile var showcaseTimeOfDay: TimeOfDay = TimeOfDay.SUNSET

    // Shader programs
    private var skyProgram = 0
    private var worldProgram = 0
    private var carProgram = 0
    private var particleProgram = 0
    private var postProgram = 0

    // Geometry buffers
    private lateinit var skyCube: FloatBuffer
    private lateinit var quadBuffer: FloatBuffer
    private var terrainMesh: GlMesh? = null
    private var trackMesh: GlMesh? = null
    private val carMeshes = mutableMapOf<String, GlMesh>()
    private var showcaseMesh: GlMesh? = null
    private var loadedTrackId: String? = null

    // Post-processing FBO
    private var fboId = 0
    private var fboTexId = 0
    private var fboDepthId = 0
    private var viewportW = 1280
    private var viewportH = 720
    private var useFbo = true

    // Matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewNoTrans = FloatArray(16)
    private val viewProj = FloatArray(16)
    private val viewProjNoTrans = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameNs = System.nanoTime()
    private var globalTime = 0f
    private var hudAccum = 0f
    private val showcaseParticles = ParticleSystem(120)

    fun updateShowcaseCar(spec: CarSpec, paintHex: String, accentHex: String) {
        showcaseCar = spec
        showcasePaintHex = paintHex
        showcaseAccentHex = accentHex
        showcaseDirty = true
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glClearColor(0.03f, 0.06f, 0.12f, 1f)

        skyProgram = ApexShaders.compileProgram(ApexShaders.SKY_VERTEX, ApexShaders.SKY_FRAGMENT, "Sky")
        worldProgram = ApexShaders.compileProgram(ApexShaders.WORLD_VERTEX, ApexShaders.WORLD_FRAGMENT, "World")
        carProgram = ApexShaders.compileProgram(ApexShaders.CAR_VERTEX, ApexShaders.CAR_FRAGMENT, "Car")
        particleProgram = ApexShaders.compileProgram(ApexShaders.PARTICLE_VERTEX, ApexShaders.PARTICLE_FRAGMENT, "Particle")
        postProgram = ApexShaders.compileProgram(ApexShaders.POST_VERTEX, ApexShaders.POST_FRAGMENT, "Post")

        skyCube = MeshBuilders.buildSkyCube()
        // Fullscreen quad: x, y, u, v
        val q = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )
        quadBuffer = ByteBuffer.allocateDirect(q.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(q); position(0)
        }

        loadedTrackId = null
        carMeshes.clear()
        showcaseDirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, if (isShowcase) 46f else 62f, aspect, 0.4f, 650f)
        setupFbo(viewportW, viewportH)
    }

    private fun setupFbo(w: Int, h: Int) {
        // Slightly scaled FBO (0.85x) guarantees silky-smooth 60fps post-processing on mobile GPUs
        val fw = (w * 0.85f).toInt().coerceAtLeast(256)
        val fh = (h * 0.85f).toInt().coerceAtLeast(256)

        if (fboId != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            GLES20.glDeleteTextures(1, intArrayOf(fboTexId), 0)
            GLES20.glDeleteRenderbuffers(1, intArrayOf(fboDepthId), 0)
        }

        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        fboId = fbos[0]

        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        fboTexId = tex[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, fw, fh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val rb = IntArray(1)
        GLES20.glGenRenderbuffers(1, rb, 0)
        fboDepthId = rb[0]
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, fboDepthId)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, fw, fh)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fboTexId, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, fboDepthId)

        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        useFbo = (status == GLES20.GL_FRAMEBUFFER_COMPLETE) && postProgram != 0
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now
        globalTime += dt

        if (isShowcase) {
            renderShowcase(dt)
            return
        }

        val sim = simulation ?: run {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            return
        }

        // Lazy build track & eroded terrain on GL thread
        if (loadedTrackId != sim.config.trackId) {
            terrainMesh = MeshBuilders.buildErodedTerrain(sim.spline)
            trackMesh = MeshBuilders.buildTrackMesh(sim.spline)
            loadedTrackId = sim.config.trackId
            carMeshes.clear()
        }

        val snap = sim.step(dt)
        val p = sim.playerState()
        sim.particles.update(dt, sim.camX, sim.camY, sim.camZ, sim.config.weather)

        hudAccum += dt
        if (hudAccum >= 0.05f) {
            hudAccum = 0f
            onHudTick?.invoke(snap)
        }
        val (lapChime, beep) = sim.consumeAudioTriggers()
        onAudioTick?.invoke(
            snap.rpmNormalized,
            if (snap.drifting) 0.72f else 0f,
            snap.nitroActive,
            sim.consumeCollisionPulse(),
            lapChime,
            beep
        )

        val env = computeAtmosphere(sim.config.timeOfDay, sim.config.weather)
        val blurAmt = (sim.getSpeedNorm() * 0.45f + if (p.nitroActive) 0.65f else 0f).coerceIn(0f, 1.15f)
        val nitroAmt = if (p.nitroActive) 1.0f else 0.0f

        // Render 3D scene into FBO for Motion Blur + Color Grading
        val fw = (viewportW * 0.85f).toInt().coerceAtLeast(256)
        val fh = (viewportH * 0.85f).toInt().coerceAtLeast(256)
        if (useFbo) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
            GLES20.glViewport(0, 0, fw, fh)
        } else {
            GLES20.glViewport(0, 0, viewportW, viewportH)
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        Matrix.setLookAtM(viewMatrix, 0, sim.camX, sim.camY, sim.camZ, sim.lookX, sim.lookY, sim.lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProj, 0, projMatrix, 0, viewMatrix, 0)

        // 1. Volumetric Clouds + Atmospheric Scattering Sky Dome
        drawSky(env)

        // 2. Eroded Terrain + Track Mesh (Dynamic headlights & wet specular)
        val hlDirX = sin(p.headingYaw)
        val hlDirZ = cos(p.headingYaw)
        val hlPower = if (sim.config.timeOfDay.headlightsOn || sim.config.weather == WeatherType.FOG) 1.0f else 0.15f

        terrainMesh?.let { drawWorldMesh(it, env, sim.camX, sim.camY, sim.camZ, p.worldX, p.worldY + 1.0f, p.worldZ, hlDirX, -0.06f, hlDirZ, hlPower) }
        trackMesh?.let { drawWorldMesh(it, env, sim.camX, sim.camY, sim.camZ, p.worldX, p.worldY + 1.0f, p.worldZ, hlDirX, -0.06f, hlDirZ, hlPower) }

        // 3. Sculpted 3D Cars
        sim.racers.forEach { r ->
            if (!r.eliminated) {
                val key = "${r.carSpec.id}_${r.paintHex}_${r.accentHex}"
                val mesh = carMeshes.getOrPut(key) {
                    MeshBuilders.buildCarMesh(r.carSpec, r.paintHex, r.accentHex)
                }
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, r.worldX, r.worldY, r.worldZ)
                Matrix.rotateM(modelMatrix, 0, (r.headingYaw * 180f / PI.toFloat()), 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, (-r.driftAngle * 14f), 0f, 0f, 1f)
                drawCarMesh(mesh, env, sim.camX, sim.camY, sim.camZ, if (r.braking) 1f else 0f, hlPower)
            }
        }

        // 4. Pooled Particles (smoke, dust, sparks, nitro jets, rain streaks, snowflakes)
        GLES20.glDepthMask(false)
        if (sim.particles.activeFxCount > 0) {
            drawParticles(sim.particles.fxBuffer, sim.particles.activeFxCount, streak = false, scale = viewportH * 0.95f)
        }
        if (sim.particles.activeWeatherCount > 0) {
            drawParticles(
                sim.particles.weatherBuffer,
                sim.particles.activeWeatherCount,
                streak = sim.config.weather == WeatherType.RAIN,
                scale = viewportH * 1.15f
            )
        }
        GLES20.glDepthMask(true)

        // 5. Post-process pass: Radial Motion Blur + ACES Color Grading + Nitro Chromatic Aberration
        if (useFbo) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, viewportW, viewportH)
            drawPostProcess(blurAmt, nitroAmt, env)
        }
    }

    private fun renderShowcase(dt: Float) {
        if (showcaseDirty) {
            val car = showcaseCar
            if (car != null) {
                showcaseMesh = MeshBuilders.buildCarMesh(car, showcasePaintHex, showcaseAccentHex)
            }
            showcaseDirty = false
        }

        val env = computeAtmosphere(showcaseTimeOfDay, showcaseWeather)
        showcaseParticles.update(dt, 0f, 2f, 0f, showcaseWeather)

        GLES20.glViewport(0, 0, viewportW, viewportH)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val orbitAngle = globalTime * 0.42f + showcaseYawOffset
        val camX = sin(orbitAngle) * 6.4f
        val camZ = cos(orbitAngle) * 6.4f
        val camY = 2.15f
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, 0.72f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProj, 0, projMatrix, 0, viewMatrix, 0)

        drawSky(env)

        // Draw turntable disc using a flat scaled mesh lazily
        if (trackMesh == null) {
            val list = ArrayList<Float>(1280)
            val segs = 36
            val rad = 3.85f
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                fun v(vx: Float, vy: Float, vz: Float, r: Float, g: Float, b: Float) {
                    list.add(vx); list.add(vy); list.add(vz)
                    list.add(0f); list.add(1f); list.add(0f)
                    list.add(r); list.add(g); list.add(b)
                    list.add(0.18f)
                }
                v(0f, 0f, 0f, 0.08f, 0.13f, 0.22f)
                v(cos(a0) * rad, 0f, sin(a0) * rad, 0.05f, 0.09f, 0.16f)
                v(cos(a1) * rad, 0f, sin(a1) * rad, 0.05f, 0.09f, 0.16f)
                // Glowing cyan perimeter ring
                v(cos(a0) * (rad - 0.14f), 0.02f, sin(a0) * (rad - 0.14f), 0.0f, 0.90f, 1.0f)
                v(cos(a0) * rad, 0.02f, sin(a0) * rad, 0.0f, 0.90f, 1.0f)
                v(cos(a1) * rad, 0.02f, sin(a1) * rad, 0.0f, 0.90f, 1.0f)
            }
            val arr = FloatArray(list.size) { list[it] }
            val buf = ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(arr); position(0)
            }
            trackMesh = GlMesh(buf, list.size / 10, 10)
        }
        trackMesh?.let { drawWorldMesh(it, env, camX, camY, camZ, camX, camY, camZ, -camX, -0.3f, -camZ, 0.65f) }

        showcaseMesh?.let {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, 0.02f, 0f)
            drawCarMesh(it, env, camX, camY, camZ, 0.45f, 0.85f)
        }

        if (showcaseParticles.activeWeatherCount > 0) {
            GLES20.glDepthMask(false)
            drawParticles(showcaseParticles.weatherBuffer, showcaseParticles.activeWeatherCount, streak = showcaseWeather == WeatherType.RAIN, scale = viewportH * 0.9f)
            GLES20.glDepthMask(true)
        }
    }

    private fun drawSky(env: AtmosphereParams) {
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(skyProgram)

        System.arraycopy(viewMatrix, 0, viewNoTrans, 0, 16)
        viewNoTrans[12] = 0f; viewNoTrans[13] = 0f; viewNoTrans[14] = 0f
        Matrix.multiplyMM(viewProjNoTrans, 0, projMatrix, 0, viewNoTrans, 0)

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(skyProgram, "uViewProjNoTrans"), 1, false, viewProjNoTrans, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(skyProgram, "uSunDir"), 1, env.sunDir, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(skyProgram, "uZenithColor"), 1, env.zenith, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(skyProgram, "uHorizonColor"), 1, env.horizon, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(skyProgram, "uSunColor"), 1, env.sunColor, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(skyProgram, "uTime"), globalTime)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(skyProgram, "uCloudCoverage"), env.cloudCoverage)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(skyProgram, "uNightFactor"), env.nightFactor)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(skyProgram, "uFogFactor"), env.fogFactor)

        val posLoc = GLES20.glGetAttribLocation(skyProgram, "aPosition")
        GLES20.glEnableVertexAttribArray(posLoc)
        skyCube.position(0)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 12, skyCube)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDepthMask(true)
    }

    private fun drawWorldMesh(
        mesh: GlMesh,
        env: AtmosphereParams,
        camX: Float, camY: Float, camZ: Float,
        hlX: Float, hlY: Float, hlZ: Float,
        hlDx: Float, hlDy: Float, hlDz: Float,
        hlPower: Float
    ) {
        GLES20.glUseProgram(worldProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, viewProj, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(worldProgram, "uMVP"), 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(worldProgram, "uModel"), 1, false, modelMatrix, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(worldProgram, "uCamPos"), camX, camY, camZ)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(worldProgram, "uSunDir"), 1, env.sunDir, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(worldProgram, "uSunColor"), 1, env.sunColor, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(worldProgram, "uAmbientColor"), 1, env.ambient, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(worldProgram, "uHorizonColor"), 1, env.horizon, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(worldProgram, "uFogDensity"), env.fogDensity)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(worldProgram, "uWetness"), env.wetness)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(worldProgram, "uHeadlightPos"), hlX, hlY, hlZ)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(worldProgram, "uHeadlightDir"), hlDx, hlDy, hlDz)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(worldProgram, "uHeadlightPower"), hlPower)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(worldProgram, "uTime"), globalTime)

        bindInterleaved(worldProgram, mesh.vertexBuffer, mesh.strideFloats, "aRoughness")
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
        unbindInterleaved(worldProgram, "aRoughness")
    }

    private fun drawCarMesh(
        mesh: GlMesh,
        env: AtmosphereParams,
        camX: Float, camY: Float, camZ: Float,
        brakeLight: Float,
        hlPower: Float
    ) {
        GLES20.glUseProgram(carProgram)
        Matrix.multiplyMM(mvpMatrix, 0, viewProj, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(carProgram, "uMVP"), 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(carProgram, "uModel"), 1, false, modelMatrix, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(carProgram, "uCamPos"), camX, camY, camZ)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(carProgram, "uSunDir"), 1, env.sunDir, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(carProgram, "uSunColor"), 1, env.sunColor, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(carProgram, "uAmbientColor"), 1, env.ambient, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(carProgram, "uHorizonColor"), 1, env.horizon, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(carProgram, "uBrakeLight"), brakeLight)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(carProgram, "uHeadlightPower"), hlPower)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(carProgram, "uWetness"), env.wetness)

        bindInterleaved(carProgram, mesh.vertexBuffer, mesh.strideFloats, "aEmissive")
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
        unbindInterleaved(carProgram, "aEmissive")
    }

    private fun drawParticles(buf: FloatBuffer, count: Int, streak: Boolean, scale: Float) {
        GLES20.glUseProgram(particleProgram)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(particleProgram, "uMVP"), 1, false, viewProj, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(particleProgram, "uPointScale"), scale)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(particleProgram, "uStreakMode"), if (streak) 1f else 0f)

        val strideBytes = 8 * 4
        val pos = GLES20.glGetAttribLocation(particleProgram, "aPosition")
        val col = GLES20.glGetAttribLocation(particleProgram, "aColor")
        val sz = GLES20.glGetAttribLocation(particleProgram, "aSize")

        buf.position(0)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, strideBytes, buf)

        buf.position(3)
        GLES20.glEnableVertexAttribArray(col)
        GLES20.glVertexAttribPointer(col, 4, GLES20.GL_FLOAT, false, strideBytes, buf)

        buf.position(7)
        GLES20.glEnableVertexAttribArray(sz)
        GLES20.glVertexAttribPointer(sz, 1, GLES20.GL_FLOAT, false, strideBytes, buf)

        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count)

        GLES20.glDisableVertexAttribArray(pos)
        GLES20.glDisableVertexAttribArray(col)
        GLES20.glDisableVertexAttribArray(sz)
    }

    private fun drawPostProcess(blurAmt: Float, nitroAmt: Float, env: AtmosphereParams) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(postProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(postProgram, "uSceneTex"), 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(postProgram, "uBlurAmount"), blurAmt)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(postProgram, "uNitroAmount"), nitroAmt)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(postProgram, "uColorTint"), 1, env.gradeTint, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(postProgram, "uContrast"), env.gradeContrast)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(postProgram, "uSaturation"), env.gradeSaturation)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(postProgram, "uExposure"), env.gradeExposure)

        val pos = GLES20.glGetAttribLocation(postProgram, "aPosition")
        val uv = GLES20.glGetAttribLocation(postProgram, "aTexCoord")
        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)
        quadBuffer.position(2)
        GLES20.glEnableVertexAttribArray(uv)
        GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(pos)
        GLES20.glDisableVertexAttribArray(uv)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun bindInterleaved(program: Int, buf: FloatBuffer, strideFloats: Int, extraName: String) {
        val sb = strideFloats * 4
        val pos = GLES20.glGetAttribLocation(program, "aPosition")
        val norm = GLES20.glGetAttribLocation(program, "aNormal")
        val col = GLES20.glGetAttribLocation(program, "aColor")
        val ext = GLES20.glGetAttribLocation(program, extraName)
        buf.position(0)
        GLES20.glEnableVertexAttribArray(pos); GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, sb, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(norm); GLES20.glVertexAttribPointer(norm, 3, GLES20.GL_FLOAT, false, sb, buf)
        buf.position(6)
        GLES20.glEnableVertexAttribArray(col); GLES20.glVertexAttribPointer(col, 3, GLES20.GL_FLOAT, false, sb, buf)
        buf.position(9)
        GLES20.glEnableVertexAttribArray(ext); GLES20.glVertexAttribPointer(ext, 1, GLES20.GL_FLOAT, false, sb, buf)
    }

    private fun unbindInterleaved(program: Int, extraName: String) {
        GLES20.glDisableVertexAttribArray(GLES20.glGetAttribLocation(program, "aPosition"))
        GLES20.glDisableVertexAttribArray(GLES20.glGetAttribLocation(program, "aNormal"))
        GLES20.glDisableVertexAttribArray(GLES20.glGetAttribLocation(program, "aColor"))
        GLES20.glDisableVertexAttribArray(GLES20.glGetAttribLocation(program, extraName))
    }

    private data class AtmosphereParams(
        val sunDir: FloatArray,
        val zenith: FloatArray,
        val horizon: FloatArray,
        val sunColor: FloatArray,
        val ambient: FloatArray,
        val fogDensity: Float,
        val fogFactor: Float,
        val cloudCoverage: Float,
        val nightFactor: Float,
        val wetness: Float,
        val gradeTint: FloatArray,
        val gradeContrast: Float,
        val gradeSaturation: Float,
        val gradeExposure: Float
    )

    private data class SkyPalette(
        val zenith: FloatArray,
        val horizon: FloatArray,
        val sunCol: FloatArray,
        val amb: FloatArray,
        val night: Float,
        val tint: FloatArray
    )

    private fun computeAtmosphere(time: TimeOfDay, weather: WeatherType): AtmosphereParams {
        val el = time.sunElevationDeg * PI.toFloat() / 180f
        val az = time.sunAzimuthDeg * PI.toFloat() / 180f
        val sx = cos(el) * sin(az)
        val sy = sin(el).coerceAtLeast(0.08f)
        val sz = cos(el) * cos(az)
        val sunDir = floatArrayOf(sx, sy, sz)

        val palette = when (time) {
            TimeOfDay.DAWN -> SkyPalette(
                floatArrayOf(0.14f, 0.28f, 0.56f),
                floatArrayOf(0.95f, 0.56f, 0.42f),
                floatArrayOf(1.0f, 0.72f, 0.46f),
                floatArrayOf(0.32f, 0.30f, 0.40f),
                0.20f,
                floatArrayOf(1.04f, 0.98f, 0.96f)
            )
            TimeOfDay.NOON -> SkyPalette(
                floatArrayOf(0.10f, 0.42f, 0.85f),
                floatArrayOf(0.68f, 0.84f, 0.98f),
                floatArrayOf(1.0f, 0.96f, 0.88f),
                floatArrayOf(0.45f, 0.52f, 0.62f),
                0.0f,
                floatArrayOf(1.0f, 1.02f, 1.04f)
            )
            TimeOfDay.SUNSET -> SkyPalette(
                floatArrayOf(0.18f, 0.20f, 0.46f),
                floatArrayOf(0.96f, 0.44f, 0.22f),
                floatArrayOf(1.0f, 0.58f, 0.26f),
                floatArrayOf(0.38f, 0.26f, 0.28f),
                0.18f,
                floatArrayOf(1.07f, 0.98f, 0.92f)
            )
            TimeOfDay.DUSK -> SkyPalette(
                floatArrayOf(0.06f, 0.11f, 0.26f),
                floatArrayOf(0.32f, 0.28f, 0.48f),
                floatArrayOf(0.75f, 0.46f, 0.62f),
                floatArrayOf(0.18f, 0.22f, 0.34f),
                0.62f,
                floatArrayOf(0.95f, 0.98f, 1.08f)
            )
            TimeOfDay.NIGHT -> SkyPalette(
                floatArrayOf(0.02f, 0.04f, 0.11f),
                floatArrayOf(0.07f, 0.13f, 0.24f),
                floatArrayOf(0.48f, 0.68f, 0.95f),
                floatArrayOf(0.12f, 0.17f, 0.28f),
                1.0f,
                floatArrayOf(0.92f, 1.00f, 1.12f)
            )
        }
        val zenith = palette.zenith
        val horizon = palette.horizon
        val sunCol = palette.sunCol
        val amb = palette.amb
        val night = palette.night
        val tint = palette.tint

        val weatherFogBoost = when (weather) {
            WeatherType.FOG -> 0.85f
            WeatherType.RAIN -> 0.45f
            WeatherType.SNOW -> 0.55f
            WeatherType.SUNNY -> 0.0f
        }
        val wetness = when (weather) {
            WeatherType.RAIN -> 1.0f
            WeatherType.SNOW -> 0.48f
            WeatherType.FOG -> 0.32f
            WeatherType.SUNNY -> if (time == TimeOfDay.NIGHT) 0.28f else 0.08f
        }
        val hMix = floatArrayOf(
            horizon[0] * (1f - weatherFogBoost * 0.45f) + 0.68f * weatherFogBoost * 0.45f,
            horizon[1] * (1f - weatherFogBoost * 0.45f) + 0.74f * weatherFogBoost * 0.45f,
            horizon[2] * (1f - weatherFogBoost * 0.45f) + 0.84f * weatherFogBoost * 0.45f
        )
        return AtmosphereParams(
            sunDir = sunDir,
            zenith = zenith,
            horizon = hMix,
            sunColor = sunCol,
            ambient = amb,
            fogDensity = weather.fogDensity,
            fogFactor = weatherFogBoost,
            cloudCoverage = weather.cloudCoverage,
            nightFactor = night,
            wetness = wetness,
            gradeTint = tint,
            gradeContrast = if (weather == WeatherType.FOG) 1.04f else 1.14f,
            gradeSaturation = when (weather) {
                WeatherType.FOG -> 0.88f
                WeatherType.SNOW -> 0.95f
                else -> 1.18f
            },
            gradeExposure = if (time == TimeOfDay.NIGHT) 1.18f else 1.08f
        )
    }
}
