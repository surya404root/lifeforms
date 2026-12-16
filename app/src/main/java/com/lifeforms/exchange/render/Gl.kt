package com.lifeforms.exchange.render

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

class ShaderProgram(vs: String, fs: String) {
    val id: Int
    private val locs = HashMap<String, Int>()

    init {
        val v = compile(GLES30.GL_VERTEX_SHADER, vs)
        val f = compile(GLES30.GL_FRAGMENT_SHADER, fs)
        id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, v); GLES30.glAttachShader(id, f)
        GLES30.glLinkProgram(id)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) { val log = GLES30.glGetProgramInfoLog(id); GLES30.glDeleteProgram(id); throw IllegalStateException("link: $log") }
        GLES30.glDeleteShader(v); GLES30.glDeleteShader(f)
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src); GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(s); GLES30.glDeleteShader(s); throw IllegalStateException("shader: $log") }
        return s
    }

    fun use() = GLES30.glUseProgram(id)
    fun loc(n: String): Int = locs.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
    fun f1(n: String, v: Float) = GLES30.glUniform1f(loc(n), v)
    fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(loc(n), a, b)
    fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(loc(n), a, b, c)
    fun f3(n: String, v: FloatArray) = GLES30.glUniform3f(loc(n), v[0], v[1], v[2])
    fun i1(n: String, v: Int) = GLES30.glUniform1i(loc(n), v)
    fun m4(n: String, m: FloatArray) = GLES30.glUniformMatrix4fv(loc(n), 1, false, m, 0)
    fun release() = GLES30.glDeleteProgram(id)
}

/** Colour render target, optionally with a depth renderbuffer. */
class Target(val w: Int, val h: Int, withDepth: Boolean) {
    val fbo: Int; val tex: Int; private val depth: Int
    init {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); tex = t[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val f = IntArray(1); GLES30.glGenFramebuffers(1, f, 0); fbo = f[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0)
        if (withDepth) {
            val r = IntArray(1); GLES30.glGenRenderbuffers(1, r, 0); depth = r[0]
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, depth)
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, w, h)
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, depth)
        } else depth = 0
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }
    fun bind() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h) }
    fun release() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0); GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
        if (depth != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(depth), 0)
    }
}

/** Depth-only shadow map with hardware comparison. */
class ShadowTarget(val size: Int) {
    val fbo: Int; val tex: Int
    init {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); tex = t[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, size, size, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        val f = IntArray(1); GLES30.glGenFramebuffers(1, f, 0); fbo = f[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, tex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }
    fun bind() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, size, size) }
    fun release() { GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0); GLES30.glDeleteTextures(1, intArrayOf(tex), 0) }
}

class InstanceBatch(val cap: Int) {
    val data = FloatArray(cap * 8)
    var count = 0
    fun add(x: Float, y: Float, z: Float, yaw: Float, scale: Float, phase: Float, speed: Float, flag: Float) {
        if (count >= cap) return
        val o = count * 8
        data[o] = x; data[o + 1] = y; data[o + 2] = z; data[o + 3] = yaw
        data[o + 4] = scale; data[o + 5] = phase; data[o + 6] = speed; data[o + 7] = flag
        count++
    }
}

/** Vertex layout: pos3 nrm3 col3 mat4, instance: posYaw4 data4. */
class GlMesh(data: MeshData, val maxInstances: Int) {
    private val vao: Int; private val vbo: Int; private val ibo: Int; private val inst: Int
    val indexCount = data.ic
    private val buf: FloatBuffer = ByteBuffer.allocateDirect(maxInstances * 32).order(ByteOrder.nativeOrder()).asFloatBuffer()

    init {
        val a = IntArray(4)
        GLES30.glGenVertexArrays(1, a, 0); vao = a[0]
        GLES30.glGenBuffers(3, a, 1); vbo = a[1]; ibo = a[2]; inst = a[3]
        GLES30.glBindVertexArray(vao)
        val vb = ByteBuffer.allocateDirect(data.vc * MeshData.STRIDE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vb.put(data.v, 0, data.vc * MeshData.STRIDE).flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, GLES30.GL_STATIC_DRAW)
        val stride = MeshData.STRIDE * 4
        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2); GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glEnableVertexAttribArray(3); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 36)
        val ib: IntBuffer = ByteBuffer.allocateDirect(data.ic * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        ib.put(data.idx, 0, data.ic).flip()
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, data.ic * 4, ib, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, inst)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, maxInstances * 32, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(4); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribDivisor(4, 1)
        GLES30.glEnableVertexAttribArray(5); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, 32, 16); GLES30.glVertexAttribDivisor(5, 1)
        GLES30.glBindVertexArray(0)
    }

    fun upload(b: InstanceBatch) {
        if (b.count == 0) return
        buf.clear(); buf.put(b.data, 0, b.count * 8); buf.flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, inst)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, b.count * 32, buf)
    }

    fun uploadSingle() { val b = InstanceBatch(1); b.add(0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f); upload(b) }

    fun draw(count: Int) {
        if (count <= 0) return
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0, count)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteBuffers(3, intArrayOf(vbo, ibo, inst), 0)
    }
}

/** Water surface: pos3 + depth1 per vertex. */
class GlWater(v: FloatArray, idx: IntArray) {
    private val vao: Int; private val vbo: Int; private val ibo: Int; private val n = idx.size
    init {
        val a = IntArray(3)
        GLES30.glGenVertexArrays(1, a, 0); vao = a[0]
        GLES30.glGenBuffers(2, a, 1); vbo = a[1]; ibo = a[2]
        GLES30.glBindVertexArray(vao)
        val vb = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); vb.put(v).flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, v.size * 4, vb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, 16, 12)
        val ib = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asIntBuffer(); ib.put(idx).flip()
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, n * 4, ib, GLES30.GL_STATIC_DRAW)
        GLES30.glBindVertexArray(0)
    }
    fun draw() { GLES30.glBindVertexArray(vao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, n, GLES30.GL_UNSIGNED_INT, 0) }
    fun release() { GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0); GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0) }
}
