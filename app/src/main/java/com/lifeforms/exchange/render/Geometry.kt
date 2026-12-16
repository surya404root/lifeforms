package com.lifeforms.exchange.render

import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.*
import kotlin.math.*

fun interface Colorer {
    fun color(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, out: FloatArray)
}

class MeshData(cap: Int = 2048) {
    var v = FloatArray(cap * STRIDE); var vc = 0
    var idx = IntArray(cap * 3); var ic = 0

    fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float,
             ro: Float, me: Float, aw: Float, ap: Float): Int {
        if ((vc + 1) * STRIDE > v.size) v = v.copyOf(v.size * 2)
        val o = vc * STRIDE
        v[o] = x; v[o + 1] = y; v[o + 2] = z; v[o + 3] = nx; v[o + 4] = ny; v[o + 5] = nz
        v[o + 6] = r; v[o + 7] = g; v[o + 8] = b; v[o + 9] = ro; v[o + 10] = me; v[o + 11] = aw; v[o + 12] = ap
        return vc++
    }

    fun tri(a: Int, b: Int, c: Int) {
        if (ic + 3 > idx.size) idx = idx.copyOf(idx.size * 2)
        idx[ic++] = a; idx[ic++] = b; idx[ic++] = c
    }

    companion object { const val STRIDE = 13 }
}

fun solid(c: FloatArray, k: Float = 1f) = Colorer { _, _, _, _, _, _, out -> out[0] = c[0] * k; out[1] = c[1] * k; out[2] = c[2] * k }

fun MeshData.ellipsoid(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, lon: Int, lat: Int,
                       col: Colorer, rough: Float, metal: Float, aw: Float, ap: Float, thMax: Float = PIF) {
    val tmp = FloatArray(3); val base = vc
    for (i in 0..lat) {
        val th = thMax * i / lat; val st = sin(th); val ct = cos(th)
        for (j in 0..lon) {
            val ph = TWO_PI * j / lon
            val ux = st * cos(ph); val uz = st * sin(ph); val uy = ct
            val px = cx + ux * rx; val py = cy + uy * ry; val pz = cz + uz * rz
            var nx = ux / rx; var ny = uy / ry; var nz = uz / rz
            val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            nx /= l; ny /= l; nz /= l
            col.color(px, py, pz, nx, ny, nz, tmp)
            vert(px, py, pz, nx, ny, nz, tmp[0], tmp[1], tmp[2], rough, metal, aw, ap)
        }
    }
    for (i in 0 until lat) for (j in 0 until lon) {
        val a = base + i * (lon + 1) + j; val b = a + lon + 1
        tri(a, a + 1, b); tri(a + 1, b + 1, b)
    }
}

fun MeshData.tube(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float,
                  seg: Int, stacks: Int, col: Colorer, rough: Float, metal: Float, w0: Float, w1: Float, ap: Float) {
    var dx = bx - ax; var dy = by - ay; var dz = bz - az
    val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
    dx /= len; dy /= len; dz /= len
    var ux: Float; var uy: Float; var uz: Float
    if (abs(dy) > 0.95f) { ux = 1f; uy = 0f; uz = 0f } else { ux = 0f; uy = 1f; uz = 0f }
    // u = normalize(cross(axis, up))
    var cx = dy * uz - dz * uy; var cy = dz * ux - dx * uz; var cz = dx * uy - dy * ux
    val cl = sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-6f); cx /= cl; cy /= cl; cz /= cl
    ux = cx; uy = cy; uz = cz
    val vx = dy * uz - dz * uy; val vy = dz * ux - dx * uz; val vz = dx * uy - dy * ux
    val tmp = FloatArray(3); val base = vc
    for (s in 0..stacks) {
        val t = s.toFloat() / stacks
        val px = ax + (bx - ax) * t; val py = ay + (by - ay) * t; val pz = az + (bz - az) * t
        val rad = r0 + (r1 - r0) * t; val w = w0 + (w1 - w0) * t
        for (j in 0..seg) {
            val ph = TWO_PI * j / seg
            val ex = ux * cos(ph) + vx * sin(ph); val ey = uy * cos(ph) + vy * sin(ph); val ez = uz * cos(ph) + vz * sin(ph)
            val x = px + ex * rad; val y = py + ey * rad; val z = pz + ez * rad
            col.color(x, y, z, ex, ey, ez, tmp)
            vert(x, y, z, ex, ey, ez, tmp[0], tmp[1], tmp[2], rough, metal, w, ap)
        }
    }
    for (s in 0 until stacks) for (j in 0 until seg) {
        val a = base + s * (seg + 1) + j; val b = a + seg + 1
        tri(a, b, a + 1); tri(a + 1, b, b + 1)
    }
}

fun hash3(x: Int, y: Int, z: Int, s: Int = 0): Float {
    var h = x * 374761393 + y * 668265263 + z * 2147483647 + s * 1442695041
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777215f
}

fun hsvToLinear(h: Float, s: Float, v: Float, out: FloatArray) {
    val hh = ((h % 1f) + 1f) % 1f * 6f
    val i = hh.toInt(); val f = hh - i
    val p = v * (1 - s); val q = v * (1 - s * f); val t = v * (1 - s * (1 - f))
    val rgb = when (i % 6) { 0 -> floatArrayOf(v, t, p); 1 -> floatArrayOf(q, v, p); 2 -> floatArrayOf(p, v, t)
        3 -> floatArrayOf(p, q, v); 4 -> floatArrayOf(t, p, v); else -> floatArrayOf(v, p, q) }
    for (k in 0..2) out[k] = rgb[k].toDouble().pow(2.2).toFloat()
}

class SkinColorer(private val pattern: Pattern, private val scale: Float, private val c1: FloatArray,
                  private val c2: FloatArray, seed: Long) : Colorer {
    private val s = (seed and 0x7fff).toInt()
    override fun color(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, out: FloatArray) {
        val m = when (pattern) {
            Pattern.SOLID -> 0f
            Pattern.STRIPES -> if (sin(z * scale * 7f) > 0.35f) 1f else 0f
            Pattern.BANDS -> if (sin(atan2(x, y) * scale * 2.5f) > 0.2f) 1f else 0f
            Pattern.SPOTS -> {
                val px = x * scale * 4f; val py = y * scale * 4f; val pz = z * scale * 4f
                val ix = floor(px).toInt(); val iy = floor(py).toInt(); val iz = floor(pz).toInt()
                val fx = px - ix - (0.25f + 0.5f * hash3(ix, iy, iz, s)); val fy = py - iy - (0.25f + 0.5f * hash3(ix, iy, iz, s + 1))
                val fz = pz - iz - (0.25f + 0.5f * hash3(ix, iy, iz, s + 2))
                if (fx * fx + fy * fy + fz * fz < 0.07f) 1f else 0f
            }
            Pattern.GRADIENT -> 1f - smooth(-0.2f, 0.6f, ny)
            Pattern.SPECKLE -> if (hash3(floor(x * scale * 18f).toInt(), floor(y * scale * 18f).toInt(), floor(z * scale * 18f).toInt(), s) > 0.82f) 1f else 0f
        }
        val belly = smooth(-0.2f, -0.8f, ny)
        val n = 0.92f + 0.16f * hash3(floor(x * 40f).toInt(), floor(y * 40f).toInt(), floor(z * 40f).toInt(), s + 9)
        for (k in 0..2) out[k] = (c1[k] + (c2[k] - c1[k]) * m) * n * (1f + 0.25f * belly)
    }
}

object CreatureBuilder {
    fun build(plan: BodyPlan, seed: Long, lod: Int): MeshData {
        val m = MeshData(1024)
        val rng = SplitMix64(seed xor 0x3C6EF372FE94F82BL)
        val lon = if (lod == 0) 16 else 9; val lat = if (lod == 0) 11 else 6
        val c1 = FloatArray(3); val c2 = FloatArray(3)
        hsvToLinear(plan.hue, 0.65f, 0.85f, c1); hsvToLinear(plan.hue2, 0.55f, 0.95f, c2)
        val skin = SkinColorer(plan.pattern, plan.patternScale, c1, c2, seed)
        val limbCol = solid(c1, 0.7f); val wingCol = solid(c2, 0.9f)
        val rough = 0.8f - 0.65f * plan.gloss; val metal = 0.1f * plan.gloss
        val L = plan.length; val W = plan.width; val H = plan.height
        val rz = 0.42f * L; val rx = 0.30f * W; val ry = 0.28f * H
        val legH = when (plan.movement) { Movement.WALK -> 0.22f * H + 0.1f; Movement.HOP -> 0.16f; else -> 0f }
        val y0 = ry + legH
        var frontZ = rz; var eyeY = y0 + ry * 0.35f; var eyeX = rx * 0.45f
        when (plan.shape) {
            BodyShape.BLOB -> {
                m.ellipsoid(0f, y0, 0f, rx * 1.15f, ry * 1.2f, rz * 0.95f, lon, lat, skin, rough, metal, 0f, 0f)
                m.ellipsoid(0f, y0 + ry * 0.2f, rz * 0.8f, rx * 0.6f, ry * 0.6f, rz * 0.35f, lon, lat, skin, rough, metal, 0f, 0f)
                frontZ = rz * 1.05f
            }
            BodyShape.CAPSULE -> {
                m.ellipsoid(0f, y0, 0f, rx * 0.85f, ry * 0.85f, rz * 1.25f, lon, lat, skin, rough, metal, 0f, 0f)
                m.ellipsoid(0f, y0 + ry * 0.15f, rz * 1.1f, rx * 0.6f, ry * 0.6f, rz * 0.35f, lon, lat, skin, rough, metal, 0f, 0f)
                frontZ = rz * 1.4f
            }
            BodyShape.SEGMENTED -> {
                val n = if (lod == 0) 4 else 3
                for (k in 0 until n) {
                    val t = k.toFloat() / (n - 1); val sc = 1f - 0.4f * t
                    m.ellipsoid(0f, y0, rz * (1.0f - 2.0f * t), rx * sc, ry * sc, rz * 0.42f, lon, lat, skin, rough, metal, -0.35f, k * 0.9f)
                }
                frontZ = rz * 1.4f
            }
            BodyShape.DISC -> {
                m.ellipsoid(0f, y0, 0f, rx * 1.6f, ry * 0.45f, rz * 1.2f, lon, lat, skin, rough, metal, 0f, 0f)
                frontZ = rz * 1.2f; eyeY = y0 + ry * 0.2f; eyeX = rx * 0.7f
            }
            BodyShape.SPINDLE -> {
                m.ellipsoid(0f, y0, 0f, rx * 0.7f, ry * 0.8f, rz * 1.45f, lon, lat, skin, rough, metal, 0f, 0f)
                m.tube(0f, y0, -rz * 1.3f, 0f, y0 + ry * 0.4f, -rz * 2.0f, 0.09f, 0.0f, 6, 1, skin, rough, metal, -0.3f, -0.8f, 0f)
                if (lod == 0) for (k in 0 until 3) m.tube(0f, y0 + ry * 0.7f, rz * (0.6f - k * 0.6f), 0f, y0 + ry * 1.5f, rz * (0.4f - k * 0.6f), 0.06f, 0f, 5, 1, wingCol, rough, metal, 0f, 0f, 0f)
                frontZ = rz * 1.4f; eyeX = rx * 0.35f
            }
        }
        // eyes
        val white = floatArrayOf(0.85f, 0.85f, 0.85f); val dark = floatArrayOf(0.01f, 0.01f, 0.012f)
        for (s in intArrayOf(-1, 1)) {
            m.ellipsoid(s * eyeX, eyeY, frontZ - 0.03f, 0.075f, 0.075f, 0.075f, 8, 5, solid(white), 0.25f, 0f, 0f, 0f)
            m.ellipsoid(s * eyeX, eyeY, frontZ + 0.02f, 0.042f, 0.042f, 0.042f, 6, 4, solid(dark), 0.15f, 0f, 0f, 0f)
        }
        // limbs
        val pairs = (plan.limbs + 1) / 2
        for (i in 0 until plan.limbs) {
            val side = if (i % 2 == 0) 1f else -1f
            val pi = i / 2
            val z = if (pairs == 1) 0.15f * rz else rz * (0.55f - 1.1f * pi / (pairs - 1))
            val ap = ((pi + (if (side > 0) 0 else 1)) % 2) * PIF
            val seg = if (lod == 0) 7 else 4
            when (plan.movement) {
                Movement.WALK, Movement.HOP -> {
                    val hop = plan.movement == Movement.HOP
                    val phase = if (hop) 0f else ap
                    val kx = side * (rx + 0.1f * W); val ky = y0 - ry - legH * 0.35f
                    m.tube(side * rx * 0.8f, y0 - ry * 0.3f, z, kx, ky, z, 0.055f, 0.045f, seg, 1, limbCol, 0.7f, 0f, 0.2f, 0.6f, phase)
                    m.tube(kx, ky, z, side * (rx + 0.08f), 0.03f, z + 0.04f, 0.045f, 0.035f, seg, 1, limbCol, 0.7f, 0f, 0.6f, 1f, phase)
                    m.ellipsoid(side * (rx + 0.08f), 0.03f, z + 0.07f, 0.07f, 0.03f, 0.1f, 6, 4, limbCol, 0.7f, 0f, 1f, phase)
                }
                Movement.SLITHER -> m.tube(side * rx * 0.8f, y0 - ry * 0.3f, z, side * (rx + 0.18f), y0 - ry * 0.7f, z, 0.04f, 0.012f, 5, 1, limbCol, 0.7f, 0f, -0.8f, -0.8f, pi * 0.7f)
                Movement.GLIDE -> {
                    val k = 1f - 0.18f * pi
                    m.tube(side * rx * 0.8f, y0 + ry * 0.3f, z * 0.5f, side * (rx + 0.7f * W * k), y0 + ry * 0.6f, z * 0.5f - 0.1f, 0.05f, 0.012f, 5, 2, limbCol, 0.6f, 0f, -1f, -1f, 0f)
                    m.ellipsoid(side * (rx + 0.35f * W * k), y0 + ry * 0.5f, z * 0.5f - 0.05f, 0.35f * k, 0.025f, 0.22f * k, 10, 4, wingCol, rough, metal, -1f, 0f)
                }
            }
        }
        if ((plan.shape == BodyShape.BLOB || plan.shape == BodyShape.CAPSULE) && rng.nextFloat() < 0.6f)
            m.tube(0f, y0, -rz * 0.9f, 0f, y0 + 0.1f, -rz - 0.45f * L, 0.08f, 0.01f, 6, 2, skin, rough, metal, -0.4f, -0.9f, 0f)
        return m
    }
}

object PlantBuilder {
    private fun lin(c: Int): FloatArray { val o = FloatArray(3); srgbToLinear(c, o); return o }

    fun tree(b: Biome, lod: Int): MeshData {
        val m = MeshData(1024)
        val seg = if (lod == 0) 8 else 5; val lon = if (lod == 0) 10 else 6; val lat = if (lod == 0) 7 else 4
        val trunk = solid(lin(b.trunk)); val fc = lin(b.foliage)
        val fol = Colorer { _, y, _, _, _, _, out -> val t = (0.7f + 0.4f * (y / 2.2f)).coerceIn(0.6f, 1.2f); out[0] = fc[0] * t; out[1] = fc[1] * t; out[2] = fc[2] * t }
        when (b.trees) {
            TreeStyle.ROUND -> {
                m.tube(0f, 0f, 0f, 0f, 1.15f, 0f, 0.11f, 0.06f, seg, 2, trunk, 0.9f, 0f, 0f, 0.35f, 0f)
                m.ellipsoid(0f, 1.65f, 0f, 0.85f, 0.65f, 0.85f, lon, lat, fol, 0.85f, 0f, 0.8f, 0f)
                if (lod == 0) {
                    m.ellipsoid(0.45f, 1.35f, 0.2f, 0.55f, 0.45f, 0.55f, lon, lat, fol, 0.85f, 0f, 0.8f, 0f)
                    m.ellipsoid(-0.4f, 1.45f, -0.3f, 0.5f, 0.42f, 0.5f, lon, lat, fol, 0.85f, 0f, 0.8f, 0f)
                }
            }
            TreeStyle.CONIFER -> {
                m.tube(0f, 0f, 0f, 0f, 0.6f, 0f, 0.09f, 0.06f, seg, 1, trunk, 0.9f, 0f, 0f, 0.2f, 0f)
                m.tube(0f, 0.35f, 0f, 0f, 1.2f, 0f, 0.75f, 0.02f, 10, 1, fol, 0.85f, 0f, 0.3f, 0.9f, 0f)
                m.tube(0f, 0.9f, 0f, 0f, 1.7f, 0f, 0.58f, 0.02f, 10, 1, fol, 0.85f, 0f, 0.5f, 1f, 0f)
                m.tube(0f, 1.4f, 0f, 0f, 2.2f, 0f, 0.4f, 0.02f, 10, 1, fol, 0.85f, 0f, 0.7f, 1f, 0f)
            }
            TreeStyle.PALM -> {
                m.tube(0f, 0f, 0f, 0.25f, 1.9f, 0.1f, 0.1f, 0.06f, seg, 3, trunk, 0.9f, 0f, 0f, 0.5f, 0f)
                val n = if (lod == 0) 7 else 5
                for (k in 0 until n) {
                    val a = k * TWO_PI / n
                    m.tube(0.25f, 1.9f, 0.1f, 0.25f + cos(a) * 1.0f, 1.55f, 0.1f + sin(a) * 1.0f, 0.07f, 0.01f, 5, 2, fol, 0.8f, 0f, 0.8f, 1f, 0f)
                }
            }
            TreeStyle.CACTUS -> {
                m.tube(0f, 0f, 0f, 0f, 1.3f, 0f, 0.17f, 0.15f, seg, 2, fol, 0.8f, 0f, 0f, 0.3f, 0f)
                m.ellipsoid(0f, 1.3f, 0f, 0.15f, 0.12f, 0.15f, lon, lat, fol, 0.8f, 0f, 0.3f, 0f)
                m.tube(0.12f, 0.55f, 0f, 0.5f, 0.6f, 0f, 0.09f, 0.09f, seg, 1, fol, 0.8f, 0f, 0.1f, 0.3f, 0f)
                m.tube(0.5f, 0.6f, 0f, 0.5f, 1.0f, 0f, 0.09f, 0.08f, seg, 1, fol, 0.8f, 0f, 0.3f, 0.5f, 0f)
                if (lod == 0) m.tube(-0.12f, 0.8f, 0f, -0.45f, 0.85f, 0f, 0.08f, 0.08f, seg, 1, fol, 0.8f, 0f, 0.1f, 0.3f, 0f)
            }
            TreeStyle.MUSHROOM -> {
                m.tube(0f, 0f, 0f, 0f, 1.0f, 0f, 0.13f, 0.09f, seg, 2, solid(lin(b.sand)), 0.7f, 0f, 0f, 0.3f, 0f)
                val ac = lin(b.accent)
                val cap = Colorer { x, y, z, _, _, _, out ->
                    val spot = hash3(floor(x * 6f).toInt(), floor(y * 6f).toInt(), floor(z * 6f).toInt()) > 0.86f
                    val k = if (spot) 1.8f else 0.8f
                    out[0] = (ac[0] * 0.6f + fc[0] * 0.4f) * k; out[1] = (ac[1] * 0.6f + fc[1] * 0.4f) * k; out[2] = (ac[2] * 0.6f + fc[2] * 0.4f) * k
                }
                m.ellipsoid(0f, 1.05f, 0f, 0.85f, 0.42f, 0.85f, lon + 4, lat, cap, 0.5f, 0f, 0.7f, 0f)
            }
        }
        return m
    }

    fun grass(b: Biome, lod: Int): MeshData {
        val m = MeshData(128); val r = SplitMix64(7)
        val c = lin(b.grass)
        val col = Colorer { _, y, _, _, _, _, out -> val t = 0.55f + 0.8f * (y / 0.46f).coerceIn(0f, 1f); out[0] = c[0] * t; out[1] = c[1] * t; out[2] = c[2] * t }
        val blades = if (lod == 0) 6 else 3
        for (k in 0 until blades) {
            val a = k * TWO_PI / blades + r.signed() * 0.3f; val r0 = 0.04f + 0.06f * r.nextFloat()
            val bx = cos(a) * r0; val bz = sin(a) * r0; val h = 0.28f + 0.18f * r.nextFloat(); val lean = 0.12f + 0.15f * r.nextFloat()
            m.tube(bx, 0f, bz, bx + cos(a) * lean, h, bz + sin(a) * lean, 0.028f, 0.003f, 3, 2, col, 0.9f, 0f, 0f, 1f, 0f)
        }
        return m
    }

    fun flower(b: Biome): MeshData {
        val m = MeshData(128)
        m.tube(0f, 0f, 0f, 0f, 0.5f, 0f, 0.012f, 0.012f, 4, 1, solid(lin(b.grass), 0.8f), 0.8f, 0f, 0f, 1f, 0f)
        m.ellipsoid(0f, 0.52f, 0f, 0.09f, 0.05f, 0.09f, 8, 5, solid(lin(b.accent), 1.2f), 0.6f, 0f, 1f, 0f)
        return m
    }

    fun bush(b: Biome): MeshData {
        val m = MeshData(256); val c = lin(b.foliage)
        val col = Colorer { _, y, _, _, _, _, out -> val t = 0.55f + 0.7f * (y / 0.6f).coerceIn(0f, 1f); out[0] = c[0] * t; out[1] = c[1] * t; out[2] = c[2] * t }
        m.ellipsoid(0f, 0.28f, 0f, 0.5f, 0.3f, 0.5f, 10, 6, col, 0.85f, 0f, 0.8f, 0f)
        m.ellipsoid(0.3f, 0.22f, 0.15f, 0.3f, 0.2f, 0.3f, 8, 5, col, 0.85f, 0f, 0.8f, 0f)
        return m
    }

    fun rock(b: Biome): MeshData {
        val m = MeshData(128); val c = lin(b.rock)
        val col = Colorer { x, y, z, _, _, _, out -> val t = 0.75f + 0.5f * hash3(floor(x * 5f).toInt(), floor(y * 5f).toInt(), floor(z * 5f).toInt()); out[0] = c[0] * t; out[1] = c[1] * t; out[2] = c[2] * t }
        m.ellipsoid(0f, 0.2f, 0f, 0.5f, 0.32f, 0.42f, 9, 6, col, 0.95f, 0f, 0f, 0f)
        for (i in 0 until m.vc) {
            val o = i * MeshData.STRIDE
            val d = 1f + 0.22f * (hash3((m.v[o] * 9f).roundToInt(), (m.v[o + 1] * 9f).roundToInt(), (m.v[o + 2] * 9f).roundToInt()) - 0.5f)
            m.v[o] *= d; m.v[o + 1] = (m.v[o + 1] - 0.2f) * d + 0.2f; m.v[o + 2] *= d
        }
        return m
    }
}

class PlantField(val n: Int) {
    val x = FloatArray(n); val y = FloatArray(n); val z = FloatArray(n)
    val scale = FloatArray(n); val yaw = FloatArray(n); val phase = FloatArray(n)
    val cell = IntArray(n); val r = FloatArray(n)
    var count = 0
}

class WaterData(val v: FloatArray, val idx: IntArray)

object SceneBuilder {
    private const val R = Terrain.RADIUS

    fun field(t: Terrain, seed: Long, salt: Int, maxN: Int, sMin: Float, sMax: Float, radius: Float,
              useFert: Boolean, slopeLimit: Float): PlantField {
        val f = PlantField(maxN)
        val rng = SplitMix64(seed xor (salt * 0x9E3779B97F4A7C15UL.toLong()))
        var tries = 0
        while (f.count < maxN && tries < maxN * 30) {
            tries++
            val r = R * 0.92f * sqrt(rng.nextFloat()); val th = rng.nextFloat() * TWO_PI
            val x = r * cos(th); val z = r * sin(th)
            val fert = if (useFert) t.fertility(x, z) else (if (t.height(x, z) > t.seaY - 0.2f) 0.6f else 0f)
            if (fert < 0.05f || rng.nextFloat() > fert * 1.3f) continue
            val h = t.height(x, z)
            if (slopeLimit < 9f) {
                val sl = (abs(t.height(x + 0.4f, z) - t.height(x - 0.4f, z)) + abs(t.height(x, z + 0.4f) - t.height(x, z - 0.4f))) / 0.8f
                if (sl > slopeLimit) continue
            }
            val i = f.count++
            f.x[i] = x; f.y[i] = h - 0.02f; f.z[i] = z
            f.scale[i] = sMin + (sMax - sMin) * rng.nextFloat(); f.yaw[i] = rng.nextFloat() * TWO_PI; f.phase[i] = rng.nextFloat()
            f.cell[i] = Terrain.cellOf(z) * Terrain.GRID + Terrain.cellOf(x); f.r[i] = radius * f.scale[i]
        }
        return f
    }

    fun terrainMesh(t: Terrain, rings: Int): MeshData {
        val seg = rings * 2
        val m = MeshData((rings + 1) * (seg + 1) + 4000)
        val grass = FloatArray(3); val dry = FloatArray(3); val sand = FloatArray(3); val rock = FloatArray(3); val peak = FloatArray(3)
        srgbToLinear(t.biome.grass, grass); srgbToLinear(t.biome.grassDry, dry); srgbToLinear(t.biome.sand, sand)
        srgbToLinear(t.biome.rock, rock); srgbToLinear(t.biome.peak, peak)
        val e = 0.12f
        for (i in 0..rings) {
            val r = R * i / rings
            for (j in 0..seg) {
                val th = TWO_PI * j / seg
                val x = r * cos(th); val z = r * sin(th)
                val h = t.height(x, z)
                var nx = t.height(x - e, z) - t.height(x + e, z); var nz = t.height(x, z - e) - t.height(x, z + e); var ny = 2f * e
                val nl = sqrt(nx * nx + ny * ny + nz * nz); nx /= nl; ny /= nl; nz /= nl
                val avg = (t.height(x + 0.6f, z) + t.height(x - 0.6f, z) + t.height(x, z + 0.6f) + t.height(x, z - 0.6f)) / 4f
                val ao = 1f - ((avg - h) * 0.7f).coerceIn(0f, 0.45f)
                val rel = h - t.seaY
                val sandK = 1f - smooth(0f, 0.45f, rel)
                val rockK = smooth(0.25f, 0.5f, 1f - ny)
                val peakK = smooth(2.2f, 3.0f, h)
                val dryK = smooth(0.35f, 0.75f, t.patch(x, z))
                val col = FloatArray(3)
                for (k in 0..2) {
                    var c = grass[k] + (dry[k] - grass[k]) * dryK
                    c += (sand[k] - c) * sandK; c += (rock[k] - c) * rockK; c += (peak[k] - c) * peakK
                    col[k] = c * ao
                }
                m.vert(x, h, z, nx, ny, nz, col[0], col[1], col[2], if (peakK > 0.5f) 0.55f else 0.92f, 0f, 0f, 0f)
            }
        }
        for (i in 0 until rings) for (j in 0 until seg) {
            val a = i * (seg + 1) + j; val b = a + seg + 1
            m.tri(a, a + 1, b); m.tri(a + 1, b + 1, b)
        }
        // rocky skirt and underside cone
        val base = m.vc
        for (j in 0..seg) {
            val th = TWO_PI * j / seg; val x = R * cos(th); val z = R * sin(th)
            val tone = 0.7f + 0.5f * hash3(j / 3, 3, 3)
            m.vert(x, t.height(x, z), z, cos(th), 0f, sin(th), rock[0] * tone, rock[1] * tone, rock[2] * tone, 0.95f, 0f, 0f, 0f)
        }
        for (j in 0..seg) {
            val th = TWO_PI * j / seg
            m.vert(R * 0.985f * cos(th), -4.2f, R * 0.985f * sin(th), cos(th), -0.2f, sin(th), rock[0] * 0.35f, rock[1] * 0.35f, rock[2] * 0.35f, 0.95f, 0f, 0f, 0f)
        }
        val tip = m.vert(0f, -10f, 0f, 0f, -1f, 0f, rock[0] * 0.2f, rock[1] * 0.2f, rock[2] * 0.2f, 0.95f, 0f, 0f, 0f)
        for (j in 0 until seg) {
            val a = base + j; val b = base + seg + 1 + j
            m.tri(a, a + 1, b); m.tri(a + 1, b + 1, b); m.tri(b, b + 1, tip)
        }
        return m
    }

    fun water(t: Terrain, rings: Int): WaterData {
        val seg = rings * 2
        val v = FloatArray((rings + 1) * (seg + 1) * 4)
        var o = 0
        for (i in 0..rings) for (j in 0..seg) {
            val r = R * i / rings; val th = TWO_PI * j / seg
            val x = r * cos(th); val z = r * sin(th)
            v[o++] = x; v[o++] = 0f; v[o++] = z; v[o++] = t.seaY - t.height(x, z)
        }
        val idx = IntArray(rings * seg * 6); var k = 0
        for (i in 0 until rings) for (j in 0 until seg) {
            val a = i * (seg + 1) + j; val b = a + seg + 1
            idx[k++] = a; idx[k++] = a + 1; idx[k++] = b; idx[k++] = a + 1; idx[k++] = b + 1; idx[k++] = b
        }
        return WaterData(v, idx)
    }

    /** Glass terrarium: cylinder wall plus hemispherical dome. */
    fun dome(): MeshData {
        val m = MeshData(4096); val rg = R + 0.12f; val white = solid(floatArrayOf(1f, 1f, 1f))
        m.tube(0f, -4.4f, 0f, 0f, 2.4f, 0f, rg, rg, 64, 1, white, 0.05f, 0f, 0f, 0f, 0f)
        m.ellipsoid(0f, 2.4f, 0f, rg, 5.5f, rg, 64, 14, white, 0.05f, 0f, 0f, 0f, PIF / 2f)
        return m
    }
}
