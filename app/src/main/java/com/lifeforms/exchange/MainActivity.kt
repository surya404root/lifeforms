package com.lifeforms.exchange

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.lifeforms.exchange.ui.AppNav
import com.lifeforms.exchange.ui.LifeformsTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { refreshPower() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        setContent { LifeformsTheme { AppNav(vm) } }
    }

    private fun refreshPower() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val bat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 100
        val charging = (bat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        vm.setPowerSave(pm.isPowerSaveMode || (level < 15 && !charging))
    }

    override fun onStart() {
        super.onStart()
        val app = application as LifeformsApp
        app.host.onForeground(); app.audio.start()
        refreshPower()
        val f = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED); f.addAction(Intent.ACTION_BATTERY_LOW); f.addAction(Intent.ACTION_BATTERY_OKAY)
        registerReceiver(powerReceiver, f)
    }

    override fun onStop() {
        super.onStop()
        try { unregisterReceiver(powerReceiver) } catch (e: Exception) {}
        val app = application as LifeformsApp
        app.host.onBackground(); app.audio.stop()
    }
}
