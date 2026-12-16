package com.lifeforms.exchange.ui

import android.app.Activity
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeforms.exchange.MainViewModel
import com.lifeforms.exchange.engine.Tool
import com.lifeforms.exchange.render.LifeformsGLView
import com.lifeforms.exchange.render.WorldRenderer
import com.lifeforms.exchange.sim.Weather
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WorldView(vm: MainViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = remember { LifeformsGLView(ctx, WorldRenderer(vm.host) { vm.graphics.value }, vm.host) }
    DisposableEffect(lifecycle, view) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) view.onResume() else if (e == Lifecycle.Event.ON_PAUSE) view.onPause() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); view.onPause() }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

@Composable
fun SplashScreen(ready: Boolean, onDone: () -> Unit) {
    var started by remember { mutableStateOf(false) }
    val a by animateFloatAsState(if (started) 1f else 0f, tween(900), label = "splash")
    LaunchedEffect(Unit) { started = true }
    LaunchedEffect(ready) { if (ready) { delay(1500); onDone() } }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF03121A), Color(0xFF0C3B38)))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(a)) {
            AndroidView(factory = { c -> android.widget.ImageView(c).apply { setImageResource(com.lifeforms.exchange.R.mipmap.ic_launcher) } }, modifier = Modifier.size(132.dp).clip(RoundedCornerShape(30.dp)))
            Spacer(Modifier.height(20.dp))
            Text("Lifeforms", style = MaterialTheme.typography.headlineMedium, color = Lf.text)
            Text("Species Exchange", style = MaterialTheme.typography.labelLarge, color = Lf.mint)
        }
    }
}

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pages = listOf(
        "A living world" to "Your own miniature planet: terrain, weather, water and plants that change with the time of day, all simulated on your device.",
        "Create species" to "Shape the body, colours and behaviour of an organism. The same seed always grows the same creature.",
        "Watch them evolve" to "Traits are inherited with small mutations. Climate and food decide which traits help, using clear rules you can follow.",
        "Exchange freely" to "Share species as passport files or QR codes. Everything works offline, with no accounts and no cloud."
    )
    val state = rememberPagerState { pages.size }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF07161B), Lf.bg)))
        .windowInsetsPadding(WindowInsets.safeDrawing)) {
        HorizontalPager(state, Modifier.weight(1f)) { i ->
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${i + 1} / ${pages.size}", color = Lf.mint, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(16.dp))
                Text(pages[i].first, style = MaterialTheme.typography.headlineMedium, color = Lf.text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Text(pages[i].second, style = MaterialTheme.typography.bodyLarge, color = Lf.textDim, textAlign = TextAlign.Center)
            }
        }
        val last = state.currentPage == pages.size - 1
        val scope = rememberCoroutineScope()
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row { repeat(pages.size) { Box(Modifier.padding(4.dp).size(if (it == state.currentPage) 10.dp else 7.dp).clip(RoundedCornerShape(50)).background(if (it == state.currentPage) Lf.mint else Lf.hairline)) } }
            LfButton(if (last) (if (busy) "Preparing…" else "Begin") else "Next", {
                if (last) { busy = true; onFinish() } else scope.launch { state.animateScrollToPage(state.currentPage + 1) }
            }, enabled = !busy)
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Lf.glass).border(1.dp, Lf.hairline, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Lf.textDim)
        Text(value, style = MaterialTheme.typography.titleMedium, color = Lf.text)
    }
}

fun clock(day: Float): String { val m = (day * 24 * 60).toInt(); return "%02d:%02d".format(m / 60, m % 60) }

@Composable
fun HomeScreen(vm: MainViewModel, onExplore: () -> Unit, onControls: () -> Unit, onHistory: () -> Unit, onStats: () -> Unit,
               onPassport: (String) -> Unit, onLab: () -> Unit) {
    val hud by vm.hud.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        WorldView(vm, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(12.dp)) {
            Panel(Modifier.widthIn(max = 460.dp)) {
                Text(hud.ecoName.ifBlank { "Loading…" }, style = MaterialTheme.typography.titleLarge, color = Lf.text, maxLines = 1)
                Text("${hud.biome.label} · ${hud.weather.label} · ${clock(hud.day)}", color = Lf.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                hud.challenge?.let {
                    Spacer(Modifier.height(6.dp)); Text(it.text, color = if (it.done) Lf.amber else Lf.textDim, style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(progress = { it.progress }, Modifier.fillMaxWidth(), color = Lf.mint, trackColor = Lf.surfaceHi)
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Metric("Population", "${hud.pop}") }
                item { Metric("Generation", "${hud.generation}") }
                item { Metric("Temperature", "%.0f°C".format(hud.temp)) }
                item { Metric("Humidity", "${(hud.humidity * 100).toInt()}%") }
                item { Metric("Water", "${(hud.water * 100).toInt()}%") }
                item { Metric("Vegetation", "${(hud.vegetation * 100).toInt()}%") }
                item { Metric("Stability", "${(hud.stability * 100).toInt()}%") }
            }
            hud.ground?.let { g ->
                Spacer(Modifier.height(8.dp))
                Panel(Modifier.widthIn(max = 460.dp)) {
                    Text("Ground", color = Lf.mint, style = MaterialTheme.typography.labelMedium)
                    Text("Height %.1f · %s water · vegetation %d%%".format(g.height, if (g.aboveWater < 0) "below" else "%.1f above".format(g.aboveWater), (g.vegetation * 100).toInt()), color = Lf.text)
                }
            }
            Spacer(Modifier.weight(1f))
            hud.selected?.let { s ->
                Panel(Modifier.widthIn(max = 460.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium, color = Lf.text)
                            Text("Gen ${s.generation} · age ${s.age.toInt()}s", color = Lf.textDim, style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton({ vm.host.follow = !vm.host.follow }) { Text("Follow") }
                        TextButton({ vm.host.select(-1) }) { Text("Close") }
                    }
                    Bar("Energy", s.energy, Lf.amber)
                    Spacer(Modifier.height(6.dp))
                    TextButton({ onPassport(s.speciesId) }) { Text("Open passport") }
                }
                Spacer(Modifier.height(8.dp))
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Tool.values().toList()) { t ->
                    FilterChip(hud.tool == t, { vm.host.setTool(t); vm.click() }, { Text(t.label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Lf.mint, selectedLabelColor = Color(0xFF00201C), labelColor = Lf.text, containerColor = Lf.glass))
                }
                item { AssistChip({ onControls() }, { Text("Controls") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text)) }
                item { AssistChip({ onExplore() }, { Text("Explore") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text)) }
                item { AssistChip({ onHistory() }, { Text("History") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text)) }
                item { AssistChip({ onStats() }, { Text("Statistics") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text)) }
                item { AssistChip({ onLab() }, { Text("Laboratory") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text)) }
            }
        }
    }
}

@Composable
fun ExplorerScreen(vm: MainViewModel, onBack: () -> Unit) {
    val hud by vm.hud.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        val w = (ctx as? Activity)?.window
        val c = w?.let { WindowCompat.getInsetsController(it, it.decorView) }
        c?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { c?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    var showUi by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize()) {
        WorldView(vm, Modifier.fillMaxSize())
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(onBack, { Text("Back") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text))
            AssistChip({ showUi = !showUi }, { Text(if (showUi) "Hide info" else "Show info") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text))
            AssistChip({ vm.setSpeed(if (hud.speed == 0) 1 else 0) }, { Text(if (hud.speed == 0) "Resume" else "Pause") }, colors = AssistChipDefaults.assistChipColors(containerColor = Lf.glass, labelColor = Lf.text))
        }
        if (showUi) Box(Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(12.dp)) {
            Panel { Text("${hud.ecoName} · ${hud.pop} organisms · ${clock(hud.day)}", color = Lf.text, style = MaterialTheme.typography.bodyMedium)
                hud.selected?.let { Text("Selected: ${it.name}  (gen ${it.generation})", color = Lf.mint, style = MaterialTheme.typography.labelMedium) } }
        }
    }
}

@Composable
fun SimControlsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val hud by vm.hud.collectAsStateWithLifecycle()
    val items by vm.species.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    ScreenFrame("Simulation controls", onBack) {
        SectionTitle("Time")
        ChipRow(listOf(0, 1, 2, 4, 8), hud.speed, { if (it == 0) "Paused" else "${it}x" }) { vm.setSpeed(it) }
        SliderRow("Time of day", hud.day, 0f..0.999f, { vm.host.setDay(it) }, clock(hud.day))
        SectionTitle("Weather")
        ChipRow(listOf<Weather?>(null) + Weather.values().toList(), if (hud.weatherLocked) hud.weather else null, { it?.label ?: "Automatic" }) { vm.host.setWeather(it) }
        SliderRow("Temperature offset", hud.tempOffset, -10f..10f, { vm.host.setTempOffset(it) }, "%+.0f°C".format(hud.tempOffset))
        SectionTitle("Intervene")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LfButton("Add rain", { vm.host.setTool(Tool.WATER); vm.host.groundTap(0f, 0f) }, Modifier.weight(1f), primary = false)
            LfButton("Nurture centre", { vm.host.setTool(Tool.NURTURE); vm.host.groundTap(0f, 0f); vm.host.setTool(Tool.INSPECT) }, Modifier.weight(1f), primary = false)
        }
        SectionTitle("Introduce a species")
        if (items.isEmpty()) Dim("Your collection is empty.")
        items.take(12).forEach { it2 ->
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Swatch(it2.species, 36.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) { Text(it2.species.name, color = Lf.text, maxLines = 1); Dim("Gen ${it2.species.generation}") }
                    TextButton({ vm.place(it2.species, 4) }) { Text("Place 4") }
                }
            }
        }
        SectionTitle("Danger zone")
        LfButton("Reset this ecosystem", { confirm = true }, Modifier.fillMaxWidth(), primary = false)
        Dim("Restarts the simulation from its original seed with the current founder species.")
    }
    if (confirm) ConfirmDialog("Reset ecosystem?", "All organisms and progress in this ecosystem will be reset.", "Reset", { vm.host.resetEcosystem(); confirm = false }, { confirm = false })
}
