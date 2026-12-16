package com.lifeforms.exchange.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.lifeforms.exchange.config.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("lifeforms_prefs")

data class AppPrefs(
    val onboarded: Boolean = false, val activeEco: Long = -1L, val graphics: GraphicsSettings = GraphicsSettings(),
    val sound: SoundSettings = SoundSettings(), val batteryAware: Boolean = true, val gpu: String = "", val simSpeed: Int = 1
)

class Prefs(private val ctx: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded"); val eco = longPreferencesKey("eco")
        val gAuto = booleanPreferencesKey("g_auto"); val gPreset = stringPreferencesKey("g_preset")
        val gScale = floatPreferencesKey("g_scale"); val gShadow = intPreferencesKey("g_shadow")
        val gSoft = booleanPreferencesKey("g_soft"); val gBloom = booleanPreferencesKey("g_bloom")
        val gDof = booleanPreferencesKey("g_dof"); val gRings = intPreferencesKey("g_rings")
        val gVeg = floatPreferencesKey("g_veg"); val gDist = floatPreferencesKey("g_dist")
        val gPart = floatPreferencesKey("g_part"); val gWater = intPreferencesKey("g_water")
        val gCloud = intPreferencesKey("g_cloud"); val gDetail = booleanPreferencesKey("g_detail")
        val gDome = booleanPreferencesKey("g_dome"); val gFps = intPreferencesKey("g_fps")
        val gDyn = booleanPreferencesKey("g_dyn")
        val sOn = booleanPreferencesKey("s_on"); val sMaster = floatPreferencesKey("s_master")
        val sAmb = floatPreferencesKey("s_amb"); val sCre = floatPreferencesKey("s_cre"); val sUi = floatPreferencesKey("s_ui")
        val battery = booleanPreferencesKey("battery"); val gpu = stringPreferencesKey("gpu")
        val speed = intPreferencesKey("speed")
    }

    val flow: Flow<AppPrefs> = ctx.store.data.map { p ->
        val gpu = p[K.gpu] ?: ""
        val auto = p[K.gAuto] ?: true
        val preset = runCatching { GraphicsPreset.valueOf(p[K.gPreset] ?: "") }.getOrDefault(GraphicsPreset.BALANCED)
        val d = GraphicsSettings.forPreset(preset)
        val g = if (auto) GraphicsSettings.forPreset(DeviceProfiler.recommend(ctx, gpu), true) else GraphicsSettings(
            preset, false, p[K.gScale] ?: d.renderScale, p[K.gShadow] ?: d.shadowSize, p[K.gSoft] ?: d.softShadows,
            p[K.gBloom] ?: d.bloom, p[K.gDof] ?: d.depthOfField, p[K.gRings] ?: d.terrainRings, p[K.gVeg] ?: d.vegetation,
            p[K.gDist] ?: d.drawDistance, p[K.gPart] ?: d.particles, p[K.gWater] ?: d.waterQuality,
            p[K.gCloud] ?: d.cloudOctaves, p[K.gDetail] ?: d.surfaceDetail, p[K.gDome] ?: d.glassDome,
            p[K.gFps] ?: d.targetFps, p[K.gDyn] ?: d.dynamicResolution)
        AppPrefs(p[K.onboarded] ?: false, p[K.eco] ?: -1L, g,
            SoundSettings(p[K.sOn] ?: true, p[K.sMaster] ?: 0.7f, p[K.sAmb] ?: 0.7f, p[K.sCre] ?: 0.6f, p[K.sUi] ?: 0.6f),
            p[K.battery] ?: true, gpu, p[K.speed] ?: 1)
    }

    suspend fun setOnboarded(v: Boolean) { ctx.store.edit { it[K.onboarded] = v } }
    suspend fun setActiveEco(id: Long) { ctx.store.edit { it[K.eco] = id } }
    suspend fun setBatteryAware(v: Boolean) { ctx.store.edit { it[K.battery] = v } }
    suspend fun setGpu(s: String) { ctx.store.edit { it[K.gpu] = s } }
    suspend fun setSpeed(v: Int) { ctx.store.edit { it[K.speed] = v } }
    suspend fun setSound(s: SoundSettings) {
        ctx.store.edit { it[K.sOn] = s.enabled; it[K.sMaster] = s.master; it[K.sAmb] = s.ambience; it[K.sCre] = s.creatures; it[K.sUi] = s.ui }
    }
    suspend fun setGraphics(g: GraphicsSettings) {
        ctx.store.edit {
            it[K.gAuto] = g.auto; it[K.gPreset] = g.preset.name; it[K.gScale] = g.renderScale; it[K.gShadow] = g.shadowSize
            it[K.gSoft] = g.softShadows; it[K.gBloom] = g.bloom; it[K.gDof] = g.depthOfField; it[K.gRings] = g.terrainRings
            it[K.gVeg] = g.vegetation; it[K.gDist] = g.drawDistance; it[K.gPart] = g.particles; it[K.gWater] = g.waterQuality
            it[K.gCloud] = g.cloudOctaves; it[K.gDetail] = g.surfaceDetail; it[K.gDome] = g.glassDome
            it[K.gFps] = g.targetFps; it[K.gDyn] = g.dynamicResolution
        }
    }
    suspend fun clear() { ctx.store.edit { it.clear() } }
}
