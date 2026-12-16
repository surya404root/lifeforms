package com.lifeforms.exchange.render

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.lifeforms.exchange.engine.SimulationHost
import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.Species
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.hypot
import kotlin.math.sin

/** Interactive 3D ecosystem view with orbit, pinch-zoom and two-finger pan. */
class LifeformsGLView(ctx: Context, val renderer: WorldRenderer, private val host: SimulationHost) : GLSurfaceView(ctx) {
    private var lastX = 0f; private var lastY = 0f; private var downX = 0f; private var downY = 0f
    private var moved = false; private var pinch = 0f; private var mx = 0f; private var my = 0f; private var downTime = 0L
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 24, 0)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    private fun dist(e: MotionEvent) = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val cam = renderer.camera
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y; downX = e.x; downY = e.y; moved = false; downTime = e.eventTime
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2) { pinch = dist(e); mx = (e.getX(0) + e.getX(1)) / 2; my = (e.getY(0) + e.getY(1)) / 2; moved = true }
            MotionEvent.ACTION_MOVE -> if (e.pointerCount >= 2) {
                val d = dist(e); if (pinch > 0f) cam.zoom(d / pinch); pinch = d
                val cx = (e.getX(0) + e.getX(1)) / 2; val cy = (e.getY(0) + e.getY(1)) / 2
                cam.pan(cx - mx, cy - my); mx = cx; my = cy; host.follow = false
            } else {
                if (!moved && hypot(e.x - downX, e.y - downY) > slop) moved = true
                if (moved) cam.rotate(e.x - lastX, e.y - lastY)
                lastX = e.x; lastY = e.y
            }
            MotionEvent.ACTION_POINTER_UP -> { val i = if (e.actionIndex == 0) 1 else 0; lastX = e.getX(i); lastY = e.getY(i); pinch = 0f }
            MotionEvent.ACTION_UP -> if (!moved && e.eventTime - downTime < 350) { val x = e.x; val y = e.y; queueEvent { renderer.pick(x, y) } }
        }
        return true
    }
}

/** Small rotating 3D preview of one species for the creator and passport screens. */
class PreviewRenderer : GLSurfaceView.Renderer {
    @Volatile var species: Species? = null
    @Volatile var dragYaw = 0f
    private var prog: ShaderProgram? = null
    private var mesh: GlMesh? = null; private var disc: GlMesh? = null
    private var builtId = ""; private var builtKey = ""
    private var w = 1; private var h = 1; private var t0 = System.nanoTime()
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        prog = ShaderProgram(Shaders.SCENE_VS, Shaders.SCENE_FS)
        val d = MeshData(512)
        d.ellipsoid(0f, -0.04f, 0f, 1.7f, 0.04f, 1.7f, 32, 4, solid(floatArrayOf(0.02f, 0.05f, 0.05f)), 0.4f, 0.3f, 0f, 0f)
        disc = GlMesh(d, 1).also { it.uploadSingle() }
        mesh = null; builtKey = ""
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { w = width.coerceAtLeast(1); h = height.coerceAtLeast(1); GLES30.glViewport(0, 0, w, h) }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClearColor(0.02f, 0.06f, 0.07f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        val sp = species ?: return; val p = prog ?: return
        val key = sp.id + sp.body.canonical()
        if (key != builtKey) {
            mesh?.release(); mesh = GlMesh(CreatureBuilder.build(sp.body, sp.seed, 0), 1).also { it.uploadSingle() }; builtKey = key
        }
        val t = (System.nanoTime() - t0) / 1e9f
        Matrix.perspectiveM(proj, 0, 40f, w.toFloat() / h, 0.1f, 50f)
        Matrix.setLookAtM(view, 0, 0f, 1.5f, 3.6f, 0f, 0.5f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        p.use(); p.m4("uVP", vp); p.m4("uLightVP", vp); p.f1("uTime", t); p.f3("uWind", 0f, 0f, 0f)
        p.f3("uCam", 0f, 1.5f, 3.6f); p.f3("uKeyDir", 0.4f, 0.8f, 0.5f); p.f3("uKeyCol", 3.0f, 2.9f, 2.7f)
        p.f3("uSkyAmb", 0.35f, 0.45f, 0.5f); p.f3("uGndAmb", 0.08f, 0.1f, 0.09f); p.f3("uFogCol", 0f, 0f, 0f); p.f1("uFog", 0f)
        p.f1("uSea", -5f); p.i1("uDetail", 0); p.f1("uExposure", 1f); p.i1("uShadowMode", 0); p.f1("uTexel", 0.001f); p.i1("uShadow", 1)
        p.i1("uTerrain", 0); p.i1("uAnim", 0); disc?.draw(1)
        // animate legs gently using a moving flag via speed in instance data
        val m = mesh ?: return
        val b = InstanceBatch(1); b.add(0f, 0f, 0f, t * 0.6f + dragYaw, 1.5f, 0f, 3f, 0f); m.upload(b)
        p.i1("uAnim", 1); m.draw(1)
    }
}

class PreviewGLView(ctx: Context) : GLSurfaceView(ctx) {
    val renderer = PreviewRenderer()
    private var lastX = 0f
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 24, 0)
        setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = e.x; parent?.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_MOVE -> { renderer.dragYaw += (e.x - lastX) * 0.01f; lastX = e.x }
        }
        return true
    }
}
