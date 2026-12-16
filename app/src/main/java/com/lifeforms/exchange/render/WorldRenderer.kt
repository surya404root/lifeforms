package com.lifeforms.exchange.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.lifeforms.exchange.config.GpuInfo
import com.lifeforms.exchange.config.GraphicsSettings
import com.lifeforms.exchange.config.GraphicsStats
import com.lifeforms.exchange.engine.SimulationHost
import com.lifeforms.exchange.engine.Tool
import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.Movement
import com.lifeforms.exchange.species.Species
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

private class PlantSet(val field: PlantField, val lod0: GlMesh, val lod1: GlMesh?, val dynamic: Boolean, val anim: Int, val shadow: Boolean) {
    val b0 = InstanceBatch(field.count.coerceAtLeast(1)); val b1 = InstanceBatch(field.count.coerceAtLeast(1))
}

private class CreatureGl(val lod0: GlMesh, val lod1: GlMesh) {
    val b0 = InstanceBatch(Rules.MAX_POP + 8); val b1 = InstanceBatch(Rules.MAX_POP + 8)
}

private class GlScene(val key: String, val terrain: Terrain, val biome: Biome, g: GraphicsSettings) {
    val terrainMesh = GlMesh(SceneBuilder.terrainMesh(terrain, g.terrainRings), 1).also { it.uploadSingle() }
    val water = SceneBuilder.water(terrain, min(g.terrainRings, 96)).let { GlWater(it.v, it.idx) }
    val dome = GlMesh(SceneBuilder.dome(), 1).also { it.uploadSingle() }
    val sets = ArrayList<PlantSet>()
    val rocks: PlantSet
    val builtRings = g.terrainRings

    init {
        val flora = biome.flora
        val seed = terrain.seed
        fun mk(salt: Int, n: Int, a: Float, b: Float, r: Float, fert: Boolean, slope: Float) = SceneBuilder.field(terrain, seed, salt, n, a, b, r, fert, slope)
        sets.add(PlantSet(mk(1, (170 * flora).toInt() + 8, 0.75f, 1.5f, 1.6f, true, 0.9f),
            GlMesh(PlantBuilder.tree(biome, 0), 400), GlMesh(PlantBuilder.tree(biome, 1), 400), false, 2, true))
        sets.add(PlantSet(mk(2, (240 * flora).toInt() + 8, 0.7f, 1.3f, 0.5f, true, 9f),
            GlMesh(PlantBuilder.bush(biome), 400), null, true, 2, false))
        sets.add(PlantSet(mk(3, (2800 * flora).toInt() + 50, 0.8f, 1.5f, 0.35f, true, 9f),
            GlMesh(PlantBuilder.grass(biome, 0), 3000), GlMesh(PlantBuilder.grass(biome, 1), 3000), true, 2, false))
        sets.add(PlantSet(mk(4, (300 * flora).toInt() + 10, 0.8f, 1.4f, 0.3f, true, 9f),
            GlMesh(PlantBuilder.flower(biome), 400), null, true, 2, false))
        rocks = PlantSet(mk(5, 55, 0.6f, 1.6f, 0.6f, false, 9f), GlMesh(PlantBuilder.rock(biome), 80), null, false, 0, true)
    }

    fun release() {
        terrainMesh.release(); water.release(); dome.release()
        for (s in sets + rocks) { s.lod0.release(); s.lod1?.release() }
    }
}

class WorldRenderer(private val host: SimulationHost, private val gfx: () -> GraphicsSettings) : GLSurfaceView.Renderer {
    val camera = OrbitCamera()
    private val frustum = Frustum()
    private val atmo = Atmosphere()
    private var width = 1; private var height = 1
    private var pScene: ShaderProgram? = null; private var pDepth: ShaderProgram? = null; private var pWater: ShaderProgram? = null
    private var pSky: ShaderProgram? = null; private var pDome: ShaderProgram? = null; private var pRain: ShaderProgram? = null
    private var pMote: ShaderProgram? = null; private var pBlur: ShaderProgram? = null; private var pComp: ShaderProgram? = null
    private var emptyVao = 0
    private var scene: GlScene? = null
    private var sceneTarget: Target? = null; private var blurA: Target? = null; private var blurB: Target? = null
    private var shadow: ShadowTarget? = null
    private val creatures = HashMap<String, CreatureGl>()
    private val lightVP = FloatArray(16); private val lightV = FloatArray(16); private val lightP = FloatArray(16)
    private var lastFrame = 0L; private var time = 0f
    private var rainS = 0f; private var cloudS = 0.25f; private var windS = 0.2f
    private var scale = 1f; private var frameAcc = 0f; private var frameN = 0; private var lastScaleChange = 0L
    private var postKey = ""

    // picking snapshot
    private var pickN = 0
    private val pickX = FloatArray(Rules.MAX_POP + 8); private val pickY = FloatArray(Rules.MAX_POP + 8)
    private val pickZ = FloatArray(Rules.MAX_POP + 8); private val pickR = FloatArray(Rules.MAX_POP + 8)
    private val pickId = IntArray(Rules.MAX_POP + 8)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GpuInfo.renderer = GLES30.glGetString(GLES30.GL_RENDERER) ?: ""
        GpuInfo.version = GLES30.glGetString(GLES30.GL_VERSION) ?: ""
        pScene = ShaderProgram(Shaders.SCENE_VS, Shaders.SCENE_FS); pDepth = ShaderProgram(Shaders.SCENE_VS, Shaders.DEPTH_FS)
        pWater = ShaderProgram(Shaders.WATER_VS, Shaders.WATER_FS); pSky = ShaderProgram(Shaders.FULLSCREEN_VS, Shaders.SKY_FS)
        pDome = ShaderProgram(Shaders.DOME_VS, Shaders.DOME_FS); pRain = ShaderProgram(Shaders.RAIN_VS, Shaders.RAIN_FS)
        pMote = ShaderProgram(Shaders.MOTE_VS, Shaders.MOTE_FS); pBlur = ShaderProgram(Shaders.FULLSCREEN_VS, Shaders.BLUR_FS)
        pComp = ShaderProgram(Shaders.FULLSCREEN_VS, Shaders.COMPOSITE_FS)
        val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); emptyVao = a[0]
        scene = null; sceneTarget = null; blurA = null; blurB = null; shadow = null; creatures.clear(); postKey = ""; lastFrame = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = max(1, w); height = max(1, h); postKey = "" }

    private fun ensureTargets(g: GraphicsSettings) {
        val usePost = g.bloom || g.depthOfField || scale < 0.995f
        val sw = (width * scale).toInt().coerceAtLeast(16); val sh = (height * scale).toInt().coerceAtLeast(16)
        val key = "$usePost:$sw:$sh:${g.bloom}:${g.depthOfField}:${g.shadowSize}"
        if (key == postKey) return
        postKey = key
        sceneTarget?.release(); blurA?.release(); blurB?.release(); shadow?.release()
        sceneTarget = null; blurA = null; blurB = null; shadow = null
        if (usePost) {
            sceneTarget = Target(sw, sh, true)
            if (g.bloom || g.depthOfField) { blurA = Target(max(16, sw / 4), max(16, sh / 4), false); blurB = Target(max(16, sw / 4), max(16, sh / 4), false) }
        }
        if (g.shadowSize > 0) shadow = ShadowTarget(g.shadowSize)
    }

    private fun speciesMesh(sp: Species): CreatureGl = creatures.getOrPut(sp.id) {
        CreatureGl(GlMesh(CreatureBuilder.build(sp.body, sp.seed, 0), Rules.MAX_POP + 8), GlMesh(CreatureBuilder.build(sp.body, sp.seed, 1), Rules.MAX_POP + 8))
    }

    override fun onDrawFrame(gl: GL10?) {
        val g = gfx()
        val now = System.nanoTime()
        val budget = 1_000_000_000L / g.targetFps.coerceIn(15, 144)
        if (lastFrame != 0L && now - lastFrame < budget - 2_000_000L) {
            try { Thread.sleep((budget - (now - lastFrame)) / 1_000_000L) } catch (e: InterruptedException) {}
        }
        val t = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((t - lastFrame) / 1e9f).coerceIn(0.001f, 0.1f)
        lastFrame = t; time += dt
        adaptResolution(dt, g, budget)
        ensureTargets(g)

        val key = host.sceneKey
        if (key.isNotEmpty() && (scene?.key != key || scene?.builtRings != g.terrainRings)) {
            scene?.release(); creatures.values.forEach { it.lod0.release(); it.lod1.release() }; creatures.clear()
            scene = try { GlScene(key, Terrain(host.sceneSeed, host.sceneBiome), host.sceneBiome, g) } catch (e: Exception) { null }
        }
        val sc = scene; val fr = host.frame
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (sc == null || fr == null) { GLES30.glViewport(0, 0, width, height); GLES30.glClearColor(0.02f, 0.05f, 0.06f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }

        // state smoothing
        val k = 1f - exp(-dt * 0.8f)
        rainS += ((if (fr.weather == Weather.RAIN) 1f else 0f) - rainS) * k
        cloudS += ((when (fr.weather) { Weather.CLEAR -> 0.22f; Weather.CLOUDY -> 0.65f; Weather.RAIN -> 0.85f; Weather.WINDY -> 0.4f }) - cloudS) * k
        windS += (fr.wind - windS) * k
        atmo.update(fr.day, sc.biome, cloudS, rainS)

        // camera
        val sel = host.selectedId
        if (host.follow && sel >= 0) for (i in 0 until pickN) if (pickId[i] == sel) { camera.goalTx = pickX[i]; camera.goalTz = pickZ[i]; camera.goalTy = pickY[i] }
        camera.update(dt, width.toFloat() / height)
        frustum.update(camera.vp)

        val alpha = (((t - fr.stampNanos) / 1e6f) / fr.tickMs).coerceIn(0f, 1f)
        val sea = sc.terrain.seaY + fr.seaOffset
        buildInstances(sc, fr, g, alpha, sel)
        for (s in sc.sets + sc.rocks) { s.lod0.upload(s.b0); s.lod1?.upload(s.b1) }
        for (c in creatures.values) { c.lod0.upload(c.b0); c.lod1.upload(c.b1) }

        val wind = floatArrayOf(cos(time * 0.05f) * windS * 0.35f, 0f, sin(time * 0.05f) * windS * 0.35f)
        val keyOk = atmo.keyDir[1] > 0.18f && (atmo.keyCol[0] + atmo.keyCol[1] + atmo.keyCol[2]) > 0.05f
        val shadowOn = g.shadowSize > 0 && shadow != null && keyOk
        if (shadowOn) drawShadow(sc, wind)

        // ---- main pass ----
        val tgt = sceneTarget
        if (tgt != null) tgt.bind() else { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, width, height) }
        GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_BLEND)
        drawSky(g)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true)
        drawScene(sc, g, wind, sea, shadowOn)
        drawWater(sc, g, fr.seaOffset, sea)
        if (g.glassDome) drawDome()
        drawParticles(g, wind)

        if (tgt != null) composite(g)
        // stats
        frameAcc += dt; frameN++
        if (frameAcc >= 1f) { GraphicsStats.fps = frameN / frameAcc; GraphicsStats.scale = scale; frameAcc = 0f; frameN = 0 }
    }

    private var accDt = 0f; private var accN = 0
    private fun adaptResolution(dt: Float, g: GraphicsSettings, budget: Long) {
        if (!g.dynamicResolution) { scale = g.renderScale; return }
        if (scale > g.renderScale || scale == 0f) scale = g.renderScale
        accDt += dt; accN++
        if (accDt < 2f) return
        val avg = accDt / accN; accDt = 0f; accN = 0
        val b = budget / 1e9f; val now = System.nanoTime()
        if (now - lastScaleChange < 4_000_000_000L) return
        if (avg > b * 1.25f && scale > 0.5f) { scale = (scale - 0.07f).coerceAtLeast(0.5f); lastScaleChange = now }
        else if (avg < b * 1.08f && scale < g.renderScale - 0.01f) { scale = min(g.renderScale, scale + 0.05f); lastScaleChange = now }
    }

    private fun buildInstances(sc: GlScene, fr: WorldFrame, g: GraphicsSettings, alpha: Float, sel: Int) {
        val cx = camera.eye[0]; val cy = camera.eye[1]; val cz = camera.eye[2]
        val maxD = camera.dist + g.drawDistance
        for (s in sc.sets + sc.rocks) {
            val f = s.field
            val n = if (s === sc.rocks) f.count else min(f.count, (f.count * g.vegetation).toInt() + 1)
            s.b0.count = 0; s.b1.count = 0
            val md2 = maxD * maxD; val lod2 = (maxD * 0.5f) * (maxD * 0.5f)
            for (i in 0 until n) {
                val dx = f.x[i] - cx; val dy = f.y[i] - cy; val dz = f.z[i] - cz
                val d2 = dx * dx + dy * dy + dz * dz
                if (d2 > md2 || !frustum.visible(f.x[i], f.y[i] + f.r[i] * 0.5f, f.z[i], f.r[i] + 1f)) continue
                var sc2 = f.scale[i]
                if (s.dynamic) sc2 *= 0.12f + 0.88f * fr.biomass[f.cell[i]]
                val b = if (s.lod1 != null && d2 > lod2) s.b1 else s.b0
                b.add(f.x[i], f.y[i], f.z[i], f.yaw[i], sc2, f.phase[i], 0f, 0f)
            }
        }
        for (c in creatures.values) { c.b0.count = 0; c.b1.count = 0 }
        pickN = 0
        val sea = sc.terrain.seaY + fr.seaOffset
        for (i in 0 until fr.count) {
            val spId = fr.speciesIds.getOrNull(fr.aSp[i]) ?: continue
            val sp = host.species[spId] ?: continue
            val c = speciesMesh(sp)
            val x = fr.apx[i] + (fr.ax[i] - fr.apx[i]) * alpha; val z = fr.apz[i] + (fr.az[i] - fr.apz[i]) * alpha
            var dh = fr.ah[i] - fr.aph[i]
            while (dh > PIF) dh -= TWO_PI; while (dh < -PIF) dh += TWO_PI
            val h = fr.aph[i] + dh * alpha
            var y = max(sc.terrain.height(x, z), sea - 0.1f)
            val ph = fr.aPhase[i]
            when (sp.body.movement) {
                Movement.HOP -> if (fr.aMoving[i]) y += abs(sin(ph * 3.2f)) * 0.3f
                Movement.GLIDE -> y += 0.5f + 0.08f * sin(time * 2f + i)
                else -> {}
            }
            val dx = x - cx; val dy = y - cy; val dz = z - cz
            val d2 = dx * dx + dy * dy + dz * dz
            val scl = fr.aScale[i]
            if (frustum.visible(x, y + 0.4f, z, 1.6f * scl)) {
                val b = if (d2 > 28f * 28f) c.b1 else c.b0
                b.add(x, y, z, h, scl, ph * 0.37f, if (fr.aMoving[i]) fr.aSpeed[i] * 2.4f else 0f, if (fr.aId[i] == sel) 1f else 0f)
            }
            if (pickN < pickX.size) { pickX[pickN] = x; pickY[pickN] = y + 0.35f * scl; pickZ[pickN] = z; pickR[pickN] = 0.7f * scl + 0.15f; pickId[pickN] = fr.aId[i]; pickN++ }
        }
    }

    private fun setSceneUniforms(p: ShaderProgram, vp: FloatArray, sea: Float, shadowOn: Boolean, g: GraphicsSettings, wind: FloatArray) {
        p.m4("uVP", vp); p.m4("uLightVP", lightVP); p.f1("uTime", time)
        p.f3("uWind", wind[0], wind[1], wind[2])
        p.f3("uCam", camera.eye[0], camera.eye[1], camera.eye[2]); p.f3("uKeyDir", atmo.keyDir); p.f3("uKeyCol", atmo.keyCol)
        p.f3("uSkyAmb", atmo.skyAmb); p.f3("uGndAmb", atmo.gndAmb); p.f3("uFogCol", atmo.fogCol); p.f1("uFog", atmo.fog)
        p.f1("uSea", sea); p.i1("uDetail", if (g.surfaceDetail) 1 else 0); p.f1("uExposure", atmo.exposure)
        p.i1("uShadowMode", if (!shadowOn) 0 else if (g.softShadows) 2 else 1)
        p.f1("uTexel", 1f / max(1, g.shadowSize)); p.i1("uShadow", 1)
    }

    private fun drawScene(sc: GlScene, g: GraphicsSettings, wind: FloatArray, sea: Float, shadowOn: Boolean) {
        val p = pScene ?: return
        p.use(); setSceneUniforms(p, camera.vp, sea, shadowOn, g, wind)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (shadowOn) shadow!!.tex else 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        p.i1("uTerrain", 1); p.i1("uAnim", 0); sc.terrainMesh.draw(1)
        p.i1("uTerrain", 0)
        drawSets(p, sc)
    }

    private fun drawSets(p: ShaderProgram, sc: GlScene, shadowPass: Boolean = false) {
        for (s in sc.sets + sc.rocks) {
            if (shadowPass && !s.shadow) continue
            p.i1("uAnim", s.anim); s.lod0.draw(s.b0.count); s.lod1?.draw(s.b1.count)
        }
        p.i1("uAnim", 1)
        for (c in creatures.values) { c.lod0.draw(c.b0.count); c.lod1.draw(c.b1.count) }
    }

    private fun drawShadow(sc: GlScene, wind: FloatArray) {
        val s = shadow ?: return; val p = pDepth ?: return
        val kd = atmo.keyDir
        Matrix.setLookAtM(lightV, 0, kd[0] * 45f, kd[1] * 45f + 0.5f, kd[2] * 45f, 0f, 0.5f, 0f, 0f, 1f, 0f)
        Matrix.orthoM(lightP, 0, -24f, 24f, -24f, 24f, 1f, 100f)
        Matrix.multiplyMM(lightVP, 0, lightP, 0, lightV, 0)
        s.bind(); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(2f, 4f)
        p.use(); p.m4("uVP", lightVP); p.f1("uTime", time); p.f3("uWind", wind[0], wind[1], wind[2])
        p.i1("uAnim", 0); sc.terrainMesh.draw(1)
        drawSets(p, sc, true)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }

    private fun drawSky(g: GraphicsSettings) {
        val p = pSky ?: return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(false)
        p.use(); p.m4("uInvVP", camera.invVp); p.f3("uCam", camera.eye[0], camera.eye[1], camera.eye[2])
        p.f3("uSunDir", atmo.sunDir); p.f3("uHorizon", atmo.horizon); p.f3("uZenith", atmo.zenith); p.f3("uSunCol", atmo.sunCol)
        p.f1("uTime", time); p.f1("uCloud", atmo.cloud); p.f1("uNight", atmo.night); p.i1("uOct", g.cloudOctaves)
        p.f3("uCloudTint", atmo.cloudTint)
        GLES30.glBindVertexArray(emptyVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun drawWater(sc: GlScene, g: GraphicsSettings, off: Float, sea: Float) {
        val p = pWater ?: return
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        p.use(); p.m4("uVP", camera.vp); p.f1("uTime", time); p.f1("uSea", sc.terrain.seaY); p.f1("uSeaOff", off); p.i1("uQuality", g.waterQuality)
        p.f3("uCam", camera.eye[0], camera.eye[1], camera.eye[2]); p.f3("uKeyDir", atmo.keyDir); p.f3("uKeyCol", atmo.keyCol)
        p.f3("uHorizon", atmo.horizon); p.f3("uZenith", atmo.zenith); p.f3("uShallow", atmo.shallow); p.f3("uDeep", atmo.deep)
        p.f3("uFogCol", atmo.fogCol); p.f1("uFog", atmo.fog); p.f1("uRain", rainS)
        sc.water.draw()
    }

    private fun drawDome() {
        val p = pDome ?: return; val sc = scene ?: return
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        p.use(); p.m4("uVP", camera.vp); p.f3("uCam", camera.eye[0], camera.eye[1], camera.eye[2])
        p.f3("uKeyDir", atmo.keyDir); p.f3("uKeyCol", atmo.keyCol); p.f3("uHorizon", atmo.horizon); p.f3("uZenith", atmo.zenith)
        sc.dome.draw(1)
    }

    private fun drawParticles(g: GraphicsSettings, wind: FloatArray) {
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glDepthMask(false)
        GLES30.glBindVertexArray(emptyVao)
        if (rainS > 0.03f && g.particles > 0f) {
            val p = pRain ?: return
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            p.use(); p.m4("uVP", camera.vp); p.f1("uTime", time); p.f3("uWind", wind[0] * 3f, 0f, wind[2] * 3f)
            p.f1("uFrac", 0.3f + 0.7f * g.particles); p.f1("uRadius", 22f); p.f1("uIntensity", rainS)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, 3000)
        }
        if (g.particles > 0.05f) {
            val p = pMote ?: return
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            p.use(); p.m4("uVP", camera.vp); p.f1("uTime", time); p.f1("uCount", 260f * g.particles)
            p.f3("uWind", wind[0] * 4f, 0f, wind[2] * 4f); p.f1("uSize", 90f * (0.8f + 0.4f * width / 1080f))
            if (atmo.night > 0.5f) { p.f3("uColor", 0.7f, 1f, 0.35f); p.f1("uAlpha", 1.0f) } else { p.f3("uColor", 1f, 0.96f, 0.8f); p.f1("uAlpha", 0.35f * (1f - rainS)) }
            GLES30.glDrawArrays(GLES30.GL_POINTS, 0, 300)
        }
        GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun composite(g: GraphicsSettings) {
        val st = sceneTarget ?: return
        val a = blurA; val b = blurB
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(emptyVao)
        val pb = pBlur ?: return
        if (a != null && b != null) {
            pb.use(); pb.i1("uTex", 0); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            a.bind(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, st.tex)
            pb.i1("uMode", 0); pb.f2("uDir", 1f / st.w, 1f / st.h); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
            val iters = if (g.depthOfField) 2 else 1
            for (i in 0 until iters) {
                b.bind(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a.tex)
                pb.i1("uMode", 1); pb.f2("uDir", 1f / a.w, 0f); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
                a.bind(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, b.tex)
                pb.f2("uDir", 0f, 1f / a.h); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
            }
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, width, height)
        val pc = pComp ?: return
        pc.use(); pc.i1("uScene", 0); pc.i1("uBlur", 1)
        pc.i1("uBloom", if (g.bloom && a != null) 1 else 0); pc.i1("uDof", if (g.depthOfField && a != null) 1 else 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, st.tex)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, a?.tex ?: st.tex)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    /** Called on the GL thread after a tap: selects an organism or acts on the ground. */
    fun pick(sx: Float, sy: Float) {
        val r = FloatArray(6); camera.ray(sx, sy, width, height, r)
        var best = -1; var bt = Float.MAX_VALUE
        for (i in 0 until pickN) {
            val ox = pickX[i] - r[0]; val oy = pickY[i] - r[1]; val oz = pickZ[i] - r[2]
            val tca = ox * r[3] + oy * r[4] + oz * r[5]
            if (tca < 0) continue
            val d2 = ox * ox + oy * oy + oz * oz - tca * tca
            val rad = pickR[i] * 1.5f
            if (d2 < rad * rad && tca < bt) { bt = tca; best = pickId[i] }
        }
        if (best >= 0) { host.select(best); return }
        host.select(-1)
        val sc = scene ?: return
        var tt = 0f
        while (tt < 140f) {
            val x = r[0] + r[3] * tt; val y = r[1] + r[4] * tt; val z = r[2] + r[5] * tt
            if (x * x + z * z < (Terrain.RADIUS + 1f).pow(2) && y < sc.terrain.height(x, z)) { host.groundTap(x, z); return }
            tt += 0.3f
        }
    }
}
