package com.lifeforms.exchange.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeforms.exchange.MainViewModel
import com.lifeforms.exchange.config.*
import com.lifeforms.exchange.sim.*
import kotlinx.coroutines.delay

@Composable
private fun EstablishDialog(vm: MainViewModel, name: String, biome: Biome, seed: Long, mods: Modifiers, ch: Challenge,
                            onClose: () -> Unit, onDone: () -> Unit) {
    val items by vm.species.collectAsStateWithLifecycle()
    var title by remember { mutableStateOf(name) }
    val chosen = remember { mutableStateListOf<String>().also { l -> items.take(2).forEach { l.add(it.species.id) } } }
    AlertDialog(onDismissRequest = onClose, containerColor = Lf.surfaceHi, titleContentColor = Lf.text, textContentColor = Lf.textDim,
        title = { Text("New ecosystem") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(40) }, label = { Text("Name") }, singleLine = true)
                Text("${biome.label} · ${ch.describe()}", color = Lf.textDim)
                Text("Founder species (6 each)", color = Lf.mint, style = MaterialTheme.typography.labelMedium)
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    if (items.isEmpty()) Text("Your collection is empty; you can add species later.", color = Lf.textDim)
                    items.forEach { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i.species.id in chosen, { c -> if (c) chosen.add(i.species.id) else chosen.remove(i.species.id) })
                            Text(i.species.name, color = Lf.text)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ vm.createEcosystem(title.ifBlank { biome.label }, biome, seed, mods, ch, chosen.toList(), onDone); onClose() }) { Text("Establish", color = Lf.mint) } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } })
}

@Composable
fun DiscoveryScreen(vm: MainViewModel, onCreated: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    var pick by remember { mutableStateOf<DiscoveredEcosystem?>(null) }
    val list = remember(page) { Discovery.page(page) }
    ScreenFrame("Ecosystem discovery") {
        Dim("Procedurally generated worlds. Each page is always the same set, so you can come back to one.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LfButton("Previous", { if (page > 0) page-- }, enabled = page > 0, primary = false)
            Text("Page ${page + 1}", color = Lf.text, modifier = Modifier.weight(1f))
            LfButton("Next", { page++ }, primary = false)
        }
        list.forEach { d ->
            val top = Color(d.biome.horizon or (0xFF shl 24)); val bot = Color(d.biome.grass or (0xFF shl 24))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(top.copy(alpha = 0.35f), bot.copy(alpha = 0.25f)))).border(1.dp, Lf.hairline, RoundedCornerShape(20.dp)).padding(14.dp)) {
                Text(d.title, style = MaterialTheme.typography.titleLarge, color = Lf.text)
                Text(d.biome.label, color = Lf.mint, style = MaterialTheme.typography.labelMedium)
                Text(d.biome.blurb, color = Lf.text, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                Text(d.tags.joinToString(" · "), color = Lf.amber, style = MaterialTheme.typography.labelMedium)
                Text("Challenge: ${d.challenge.describe()}", color = Lf.text, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                LfButton("Explore", { pick = d }, Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    pick?.let { d -> EstablishDialog(vm, d.title, d.biome, d.seed, d.mods, d.challenge, { pick = null }, onCreated) }
}

@Composable
fun BiomeScreen(vm: MainViewModel, onBack: () -> Unit, onCreated: () -> Unit) {
    val ecos by vm.ecosystems.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    var pick by remember { mutableStateOf<Biome?>(null) }
    var del by remember { mutableStateOf<Long?>(null) }
    ScreenFrame("Biome selection", onBack) {
        SectionTitle("Your ecosystems")
        if (ecos.isEmpty()) Dim("None yet.")
        ecos.forEach { e ->
            val active = prefs?.activeEco == e.id
            Panel(Modifier.fillMaxWidth()) {
                Text(e.name, color = Lf.text, style = MaterialTheme.typography.titleMedium)
                Dim("${Biome.parse(e.biome)?.label ?: e.biome} · ${(e.simTime / 60).toInt()} min simulated" + if (e.challengeDone) " · challenge complete" else "")
                Row {
                    TextButton({ vm.switchEcosystem(e.id); onCreated() }, enabled = !active) { Text(if (active) "Active" else "Open") }
                    TextButton({ del = e.id }) { Text("Delete", color = Lf.danger) }
                }
            }
        }
        SectionTitle("Start a new ecosystem")
        Biome.values().forEach { b ->
            Panel(Modifier.fillMaxWidth()) {
                Text(b.label, color = Lf.text, style = MaterialTheme.typography.titleMedium)
                Dim(b.blurb)
                Dim("Average %.0f°C · humidity %d%% · vegetation %d%%".format(b.baseTemp, (b.humidity * 100).toInt(), (b.flora * 100).toInt()))
                LfButton("Create here", { pick = b }, Modifier.fillMaxWidth(), primary = false)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    pick?.let { b -> EstablishDialog(vm, b.label, b, System.nanoTime(), Modifiers(), Challenge(ChallengeType.NONE, 0), { pick = null }, onCreated) }
    del?.let { id -> ConfirmDialog("Delete ecosystem?", "Its simulation state and history will be removed. Species stay in your collection.", "Delete", { vm.deleteEcosystem(id); del = null }, { del = null }) }
}

@Composable
fun CollectionScreen(vm: MainViewModel, onCreate: () -> Unit, onOpen: (String) -> Unit) {
    val items by vm.species.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var src by remember { mutableStateOf<String?>(null) }
    val shown = items.filter { (src == null || it.source == src) && it.species.name.contains(q, true) }
    ScreenFrame("Species collection", actions = { TextButton(onCreate) { Text("+ Create", color = Lf.mint) } }) {
        OutlinedTextField(q, { q = it }, label = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        ChipRow(listOf<String?>(null, "created", "starter", "imported", "evolved"), src, { it?.replaceFirstChar { c -> c.uppercase() } ?: "All" }) { src = it }
        Dim("${shown.size} of ${items.size} species")
        shown.forEach { i ->
            Panel(Modifier.fillMaxWidth().clickable { onOpen(i.species.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Swatch(i.species); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(i.species.name, color = Lf.text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Dim("${i.species.id} · gen ${i.species.generation} · ${i.source}")
                    }
                    TextButton({ vm.place(i.species, 4) }) { Text("Place") }
                }
            }
        }
        if (items.isEmpty()) Dim("Your collection is empty. Create a species or import one from the Exchange tab.")
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun StatsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val hud by vm.hud.collectAsStateWithLifecycle()
    val items by vm.species.collectAsStateWithLifecycle()
    val ecos by vm.ecosystems.collectAsStateWithLifecycle()
    val h = hud.history
    ScreenFrame("Statistics", onBack) {
        Dim("${hud.ecoName} · ${hud.biome.label} · ${(hud.simTime / 60).toInt()} minutes simulated")
        SectionTitle("Population")
        LineChart(listOf(h.map { it.pop.toFloat() }), listOf(Lf.mint))
        SectionTitle("Environment (0–100%)")
        LineChart(listOf(h.map { it.veg }, h.map { it.water }, h.map { it.stability }), listOf(Lf.mint, Color(0xFF58A6FF), Lf.amber), maxY = 1f)
        Dim("Mint: vegetation · Blue: water · Amber: stability")
        SectionTitle("Temperature")
        LineChart(listOf(h.map { it.temp + 20f }), listOf(Color(0xFFFF8A65)))
        Dim("Now %.1f°C".format(hud.temp))
        SectionTitle("Species in this ecosystem")
        if (hud.species.isEmpty()) Dim("No species yet.")
        val top = (hud.species.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
        hud.species.forEach { Bar(it.name, it.count / top.toFloat(), speciesColor(it.hue), "${it.count}") }
        SectionTitle("Totals")
        Panel(Modifier.fillMaxWidth()) {
            Text("Births ${hud.born} · Deaths ${hud.died}", color = Lf.text)
            Text("Highest generation ${hud.generation}", color = Lf.text)
            Text("Energy resources ${(hud.energyRes * 100).toInt()}%", color = Lf.text)
            Text("Species in collection ${items.size} · ecosystems ${ecos.size}", color = Lf.text)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, onGraphics: () -> Unit, onBiomes: () -> Unit, onStats: () -> Unit, onHistory: () -> Unit, onReset: () -> Unit) {
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val p = prefs ?: return
    val s = p.sound
    var confirm by remember { mutableStateOf(false) }
    ScreenFrame("Settings") {
        SectionTitle("Sound")
        SwitchRow("Sound", s.enabled, { vm.setSound(s.copy(enabled = it)) }, "All audio is generated on your device.")
        SliderRow("Master volume", s.master, 0f..1f, { vm.setSound(s.copy(master = it)) })
        SliderRow("Ambience (wind, water, rain)", s.ambience, 0f..1f, { vm.setSound(s.copy(ambience = it)) })
        SliderRow("Creatures", s.creatures, 0f..1f, { vm.setSound(s.copy(creatures = it)) })
        SliderRow("Interface", s.ui, 0f..1f, { vm.setSound(s.copy(ui = it)) })
        SectionTitle("Performance")
        SwitchRow("Battery-aware", p.batteryAware, { vm.setBatteryAware(it) }, "Slows the simulation and lowers graphics in power-saving mode or at low battery.")
        LfButton("Graphics settings", onGraphics, Modifier.fillMaxWidth(), primary = false)
        SectionTitle("More")
        LfButton("Biomes and ecosystems", onBiomes, Modifier.fillMaxWidth(), primary = false)
        LfButton("Statistics", onStats, Modifier.fillMaxWidth(), primary = false)
        LfButton("Evolution history", onHistory, Modifier.fillMaxWidth(), primary = false)
        SectionTitle("Privacy")
        Panel(Modifier.fillMaxWidth()) {
            Text("Lifeforms requests no permissions, has no network access, no accounts, no advertising and no analytics. Species are exchanged only through files, text and QR images that you choose to share.", color = Lf.text)
        }
        SectionTitle("About")
        Row { Text("Version", color = Lf.text, modifier = Modifier.weight(1f)); Text("1", color = Lf.textDim) }
        SectionTitle("Data")
        LfButton("Delete all data", { confirm = true }, Modifier.fillMaxWidth(), primary = false)
        Spacer(Modifier.height(24.dp))
    }
    if (confirm) ConfirmDialog("Delete everything?", "Species, ecosystems, history and settings will be erased from this device.", "Delete", { vm.deleteAllData(); confirm = false; onReset() }, { confirm = false })
}

@Composable
fun GraphicsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val g by vm.graphics.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var fps by remember { mutableStateOf(0f) }; var sc by remember { mutableStateOf(1f) }
    LaunchedEffect(Unit) { while (true) { fps = GraphicsStats.fps; sc = GraphicsStats.scale; delay(1000) } }
    val base = prefs?.graphics ?: g
    val rec = remember(prefs?.gpu) { DeviceProfiler.recommend(ctx, prefs?.gpu ?: "") }
    fun custom(n: GraphicsSettings) = vm.setGraphics(n.copy(auto = false))
    ScreenFrame("Graphics", onBack) {
        Panel(Modifier.fillMaxWidth()) {
            Text("This device", color = Lf.mint, style = MaterialTheme.typography.labelMedium)
            Text(DeviceProfiler.describe(ctx), color = Lf.text)
            if (GpuInfo.renderer.isNotEmpty()) Dim(GpuInfo.renderer)
            Dim("Recommended preset: ${rec.label}")
            Spacer(Modifier.height(6.dp))
            Text("%.0f fps · render scale %d%%".format(fps, (sc * 100).toInt()), color = Lf.amber)
        }
        SwitchRow("Automatic", base.auto, { if (it) vm.setGraphics(GraphicsSettings.forPreset(rec, true)) else vm.setGraphics(base.copy(auto = false)) }, "Chooses a preset for this device and keeps the frame rate steady.")
        SectionTitle("Preset")
        ChipRow(GraphicsPreset.values().toList(), if (base.auto) null else base.preset, { it.label }) { vm.setGraphics(GraphicsSettings.forPreset(it, false)) }
        SectionTitle("Adjust")
        SliderRow("Resolution scale", base.renderScale, 0.5f..1f, { custom(base.copy(renderScale = it)) }, "${(base.renderScale * 100).toInt()}%")
        SwitchRow("Adaptive resolution", base.dynamicResolution, { custom(base.copy(dynamicResolution = it)) }, "Lowers resolution briefly if the frame rate drops.")
        Text("Shadows", color = Lf.text)
        ChipRow(listOf(0, 512, 1024, 2048), base.shadowSize, { if (it == 0) "Off" else "$it" }) { custom(base.copy(shadowSize = it)) }
        SwitchRow("Soft shadows", base.softShadows, { custom(base.copy(softShadows = it)) })
        SwitchRow("Bloom", base.bloom, { custom(base.copy(bloom = it)) })
        SwitchRow("Depth of field", base.depthOfField, { custom(base.copy(depthOfField = it)) }, "Tilt-shift style blur toward the top and bottom of the view.")
        SwitchRow("Surface detail", base.surfaceDetail, { custom(base.copy(surfaceDetail = it)) }, "Procedural normal detail on terrain.")
        SwitchRow("Glass terrarium", base.glassDome, { custom(base.copy(glassDome = it)) })
        Text("Water quality", color = Lf.text)
        ChipRow(listOf(0, 1, 2), base.waterQuality, { listOf("Simple", "Waves", "Waves and foam")[it] }) { custom(base.copy(waterQuality = it)) }
        Text("Terrain detail", color = Lf.text)
        ChipRow(listOf(64, 96, 128, 160), base.terrainRings, { when (it) { 64 -> "Low"; 96 -> "Medium"; 128 -> "High"; else -> "Ultra" } }) { custom(base.copy(terrainRings = it)) }
        SliderRow("Vegetation density", base.vegetation, 0.1f..1f, { custom(base.copy(vegetation = it)) }, "${(base.vegetation * 100).toInt()}%")
        SliderRow("Particles", base.particles, 0f..1f, { custom(base.copy(particles = it)) }, "${(base.particles * 100).toInt()}%")
        SliderRow("Cloud detail", base.cloudOctaves.toFloat(), 1f..5f, { custom(base.copy(cloudOctaves = it.toInt())) }, "${base.cloudOctaves}")
        Text("Frame rate limit", color = Lf.text)
        ChipRow(listOf(30, 60, 90, 120), base.targetFps, { "$it fps" }) { custom(base.copy(targetFps = it)) }
        if (g.preset != base.preset || g.auto != base.auto) Dim("Power saving is currently overriding these settings.")
        Spacer(Modifier.height(24.dp))
    }
}
