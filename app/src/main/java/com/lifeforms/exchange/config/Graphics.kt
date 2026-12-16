package com.lifeforms.exchange.config

import android.app.ActivityManager
import android.content.Context
import android.os.Build

enum class GraphicsPreset(val label: String) {
    ULTRA("Ultra"), HIGH("High"), BALANCED("Balanced"), BATTERY_SAVER("Battery Saver")
}

data class GraphicsSettings(
    val preset: GraphicsPreset = GraphicsPreset.BALANCED,
    val auto: Boolean = true,
    val renderScale: Float = 0.8f,
    val shadowSize: Int = 512,
    val softShadows: Boolean = false,
    val bloom: Boolean = true,
    val depthOfField: Boolean = false,
    val terrainRings: Int = 96,
    val vegetation: Float = 0.55f,
    val drawDistance: Float = 38f,
    val particles: Float = 0.5f,
    val waterQuality: Int = 1,
    val cloudOctaves: Int = 3,
    val surfaceDetail: Boolean = false,
    val glassDome: Boolean = true,
    val targetFps: Int = 60,
    val dynamicResolution: Boolean = true
) {
    companion object {
        fun forPreset(p: GraphicsPreset, auto: Boolean = false): GraphicsSettings = when (p) {
            GraphicsPreset.ULTRA -> GraphicsSettings(p, auto, 1.0f, 2048, true, true, true, 160, 1.0f, 60f, 1.0f, 2, 5, true, true, 60, true)
            GraphicsPreset.HIGH -> GraphicsSettings(p, auto, 0.92f, 1024, true, true, false, 128, 0.8f, 48f, 0.8f, 2, 4, true, true, 60, true)
            GraphicsPreset.BALANCED -> GraphicsSettings(p, auto, 0.8f, 512, false, true, false, 96, 0.55f, 38f, 0.5f, 1, 3, false, true, 60, true)
            GraphicsPreset.BATTERY_SAVER -> GraphicsSettings(p, auto, 0.62f, 0, false, false, false, 64, 0.3f, 28f, 0.2f, 0, 2, false, false, 30, true)
        }
    }
}

/** Filled in by the renderer once a GL context exists. */
object GpuInfo {
    @Volatile var renderer: String = ""
    @Volatile var version: String = ""
}

/** Live render statistics for the graphics settings screen. */
object GraphicsStats {
    @Volatile var fps = 0f
    @Volatile var scale = 1f
}

object DeviceProfiler {
    fun recommend(ctx: Context, gpu: String): GraphicsPreset {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (am.isLowRamDevice) return GraphicsPreset.BATTERY_SAVER
        val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        val gb = mi.totalMem / 1073741824.0
        val cores = Runtime.getRuntime().availableProcessors()
        var tier = when {
            gb >= 10 && cores >= 8 -> 3
            gb >= 6 && cores >= 6 -> 2
            gb >= 3 -> 1
            else -> 0
        }
        val g = gpu.lowercase()
        val weak = listOf("mali-4", "mali-t", "adreno (tm) 3", "adreno (tm) 4", "powervr", "videocore", "swiftshader", "llvmpipe")
        if (weak.any { g.contains(it) }) tier = minOf(tier, 1)
        if (Build.VERSION.SDK_INT < 28) tier = minOf(tier, 2)
        return when (tier) { 3 -> GraphicsPreset.ULTRA; 2 -> GraphicsPreset.HIGH; 1 -> GraphicsPreset.BALANCED; else -> GraphicsPreset.BATTERY_SAVER }
    }

    fun describe(ctx: Context): String {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        return "%.1f GB RAM · %d cores · Android %d".format(mi.totalMem / 1073741824.0, Runtime.getRuntime().availableProcessors(), Build.VERSION.SDK_INT)
    }
}

data class SoundSettings(val enabled: Boolean = true, val master: Float = 0.7f, val ambience: Float = 0.7f,
                         val creatures: Float = 0.6f, val ui: Float = 0.6f)
