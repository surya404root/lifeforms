package com.lifeforms.exchange

import android.app.Application
import com.lifeforms.exchange.audio.AudioEngine
import com.lifeforms.exchange.data.AppDatabase
import com.lifeforms.exchange.data.Prefs
import com.lifeforms.exchange.data.Repository
import com.lifeforms.exchange.engine.SimulationHost
import com.lifeforms.exchange.sim.Weather
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.sin

class LifeformsApp : Application() {
    lateinit var repo: Repository
    lateinit var prefs: Prefs
    lateinit var host: SimulationHost
    val audio = AudioEngine()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        repo = Repository(AppDatabase.build(this))
        prefs = Prefs(this)
        host = SimulationHost(repo)
        scope.launch {
            host.hud.collectLatest { h ->
                audio.wind = when (h.weather) { Weather.WINDY -> 0.85f; Weather.RAIN -> 0.45f; else -> 0.18f }
                audio.rain = if (h.weather == Weather.RAIN) 0.8f else 0f
                audio.water = (0.15f + 0.35f * h.water)
                audio.life = (h.pop / 60f).coerceIn(0f, 1f)
                audio.night = if (sin(6.2831853f * (h.day - 0.25f)) < -0.05f) 1f else 0f
            }
        }
    }
}
