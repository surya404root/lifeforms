package com.lifeforms.exchange.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeforms.exchange.MainViewModel
import com.lifeforms.exchange.SpeciesItem
import com.lifeforms.exchange.data.EvolutionEntity
import com.lifeforms.exchange.exchange.Passport
import com.lifeforms.exchange.exchange.QrCodec
import com.lifeforms.exchange.sim.*
import com.lifeforms.exchange.species.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

// ---------- IO helpers ----------
fun readText(ctx: Context, uri: Uri): String? = try {
    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { r ->
        val cb = CharArray(Passport.MAX_CHARS + 1); var n = 0
        while (n < cb.size) { val k = r.read(cb, n, cb.size - n); if (k < 0) break; n += k }
        String(cb, 0, n)
    }
} catch (e: Exception) { null }

fun writeText(ctx: Context, uri: Uri, text: String): Boolean = try {
    ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
} catch (e: Exception) { false }

fun decodeBitmap(ctx: Context, uri: Uri): Bitmap? = try {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var s = 1
    while (o.outWidth / s > 2000 || o.outHeight / s > 2000) s *= 2
    val o2 = BitmapFactory.Options().apply { inSampleSize = s }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
} catch (e: Exception) { null }

fun shareText(ctx: Context, title: String, text: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text); putExtra(Intent.EXTRA_SUBJECT, title) }
    ctx.startActivity(Intent.createChooser(i, "Share species passport"))
}

fun fileNameFor(sp: Species) = sp.name.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifEmpty { "species" } + "-" + sp.id + ".lifeform.json"

private fun fmtDate(t: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t))

// ---------- Species Creator ----------
@Composable
fun CreatorScreen(vm: MainViewModel, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val hud by vm.hud.collectAsStateWithLifecycle()
    var seedText by remember { mutableStateOf((System.nanoTime() and 0xFFFFFFFFL).toString()) }
    val init = remember { SpeciesFactory.fromSeed(seedText.toLong()) }
    var name by remember { mutableStateOf(init.first) }
    var plan by remember { mutableStateOf(init.second) }
    val genome = remember { mutableStateListOf<Float>().also { l -> init.third.toArray().forEach { l.add(it) } } }
    val seed = seedText.toLongOrNull() ?: SpeciesFactory.fnv64(seedText)
    val species = SpeciesFactory.build(name, seed, plan, Genome.of(genome.toFloatArray()), 0, emptyList(), hud.ecoName.ifBlank { "Laboratory" }, 0L)

    fun applySeed(s: Long) {
        val (n, p, g) = SpeciesFactory.fromSeed(s)
        name = n; plan = p; genome.clear(); g.toArray().forEach { genome.add(it) }
    }

    ScreenFrame("Species creator", onBack) {
        SpeciesPreview(species, Modifier.fillMaxWidth().height(240.dp))
        Dim("Drag the preview to rotate. Appearance is generated deterministically from the seed and your choices.")
        OutlinedTextField(name, { name = it.take(32) }, label = { Text("Species name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(seedText, { seedText = it.filter { c -> c.isDigit() }.take(18) }, label = { Text("Seed") }, singleLine = true, modifier = Modifier.weight(1f))
            LfButton("Apply", { applySeed(seed) }, primary = false)
            LfButton("Roll", { seedText = (System.nanoTime() and 0xFFFFFFFFL).toString(); applySeed(seedText.toLong()) }, primary = false)
        }
        SectionTitle("Body")
        ChipRow(BodyShape.values().toList(), plan.shape, { it.label }) { plan = plan.copy(shape = it) }
        SliderRow("Length", plan.length, 0.5f..1.6f, { plan = plan.copy(length = it) })
        SliderRow("Width", plan.width, 0.5f..1.6f, { plan = plan.copy(width = it) })
        SliderRow("Height", plan.height, 0.5f..1.6f, { plan = plan.copy(height = it) })
        SliderRow("Limbs", plan.limbs.toFloat(), 0f..8f, { plan = plan.copy(limbs = it.toInt()) }, "${plan.limbs}")
        SectionTitle("Surface")
        SliderRow("Primary colour", plan.hue, 0f..1f, { plan = plan.copy(hue = it) }, "")
        SliderRow("Secondary colour", plan.hue2, 0f..1f, { plan = plan.copy(hue2 = it) }, "")
        ChipRow(Pattern.values().toList(), plan.pattern, { it.label }) { plan = plan.copy(pattern = it) }
        SliderRow("Pattern scale", plan.patternScale, 0.4f..3.5f, { plan = plan.copy(patternScale = it) })
        SliderRow("Gloss", plan.gloss, 0f..1f, { plan = plan.copy(gloss = it) })
        SectionTitle("Movement and behaviour")
        ChipRow(Movement.values().toList(), plan.movement, { it.label }) { plan = plan.copy(movement = it) }
        ChipRow(Behavior.values().toList(), plan.behavior, { it.label }) { plan = plan.copy(behavior = it) }
        SectionTitle("Preferred environment")
        ChipRow(Biome.values().toList(), plan.habitat, { it.label }) { b ->
            plan = plan.copy(habitat = b)
            val d = SpeciesFactory.defaultGenome(b, seed)
            genome[G.TEMP] = d.tempPref; genome[G.WATER] = d.waterDep
        }
        SectionTitle("Genetic traits")
        for (i in 0 until 8) SliderRow(Genome.NAMES[i], genome[i], 0f..1f, { genome[i] = it },
            if (i == G.TEMP) "%.0f°C".format(Rules.prefTempC(genome[i])) else "%.2f".format(genome[i]))
        Dim("Faster, higher-energy bodies find food more easily but burn it quickly. Thirsty species suffer in dry climates.")
        Bar("Comfort in ${plan.habitat.label}", Rules.comfort(species.genome, plan.habitat), Lf.amber)
        LfButton("Save species", { vm.saveSpecies(SpeciesFactory.build(name, seed, plan, Genome.of(genome.toFloatArray()), 0, emptyList(), hud.ecoName.ifBlank { "Laboratory" }, System.currentTimeMillis())) { }
            onSaved(species.id) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}

// ---------- Species Laboratory ----------
@Composable
fun LabScreen(vm: MainViewModel, onBack: () -> Unit, onPassport: (String) -> Unit) {
    val items by vm.species.collectAsStateWithLifecycle()
    val hud by vm.hud.collectAsStateWithLifecycle()
    var selId by remember { mutableStateOf<String?>(null) }
    var cmpId by remember { mutableStateOf<String?>(null) }
    var biome by remember { mutableStateOf(Biome.VERDANT_BASIN) }
    var result by remember { mutableStateOf<TrialResult?>(null) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val sel = items.firstOrNull { it.species.id == selId }?.species ?: items.firstOrNull()?.species
    val cmp = items.firstOrNull { it.species.id == cmpId }?.species

    ScreenFrame("Species laboratory", onBack) {
        if (sel == null) { Dim("Create or import a species first."); return@ScreenFrame }
        SectionTitle("Subject")
        ChipRow(items.map { it.species }, sel, { it.name }) { selId = it.id; result = null }
        SpeciesPreview(sel, Modifier.fillMaxWidth().height(200.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text("${sel.name} · gen ${sel.generation}", color = Lf.text, style = MaterialTheme.typography.titleMedium)
            Dim("${sel.body.shape.label} body, ${sel.body.limbs} limbs, ${sel.body.movement.label.lowercase()}, ${sel.body.behavior.label.lowercase()}")
            Spacer(Modifier.height(8.dp)); TraitBars(sel.genome.toArray(), cmp?.genome?.toArray())
            if (cmp != null) Dim("Mint: ${sel.name}   Amber: ${cmp.name}")
        }
        SectionTitle("Compare with")
        ChipRow(listOf<Species?>(null) + items.map { it.species }.filter { it.id != sel.id }, cmp, { it?.name ?: "None" }) { cmpId = it?.id }
        SectionTitle("Habitat trial")
        Dim("Runs a deterministic 5-minute simulation with 6 founders in the chosen biome.")
        ChipRow(Biome.values().toList(), biome, { it.label }) { biome = it; result = null }
        LfButton(if (running) "Running… ${(progress * 100).toInt()}%" else "Run trial", {
            scope.launch { running = true; progress = 0f; result = vm.runTrial(sel, biome) { progress = it }; running = false }
        }, Modifier.fillMaxWidth(), enabled = !running)
        result?.let { r ->
            Panel(Modifier.fillMaxWidth()) {
                Text(r.verdict, color = Lf.text)
                Spacer(Modifier.height(8.dp))
                LineChart(listOf(r.population.map { it.toFloat() }), listOf(Lf.mint))
                Dim("Peak ${r.peakPop} · final ${r.finalPop} · generations ${r.maxGeneration}" + (r.extinctAtSec?.let { " · extinct after ${it.toInt()}s" } ?: ""))
                r.endGenome?.let { end ->
                    Spacer(Modifier.height(8.dp)); Text("Trait drift (start → end)", color = Lf.mint, style = MaterialTheme.typography.labelMedium)
                    for (i in 0 until 8) Dim("${Genome.NAMES[i]}: %.2f → %.2f".format(r.startGenome[i], end[i]))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LfButton("Place in ${hud.ecoName.ifBlank { "ecosystem" }}", { vm.place(sel, 4) }, Modifier.weight(1f))
            LfButton("Passport", { onPassport(sel.id) }, Modifier.weight(1f), primary = false)
        }
        val kids = items.filter { sel.id in it.species.parentIds }
        if (kids.isNotEmpty()) {
            SectionTitle("Descendants")
            kids.forEach { k -> Row(verticalAlignment = Alignment.CenterVertically) { Swatch(k.species, 32.dp); Spacer(Modifier.width(10.dp)); Text("${k.species.name} (gen ${k.species.generation})", color = Lf.text, modifier = Modifier.weight(1f)); TextButton({ onPassport(k.species.id) }) { Text("Open") } } }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------- Evolution history ----------
@Composable
fun EvolutionScreen(vm: MainViewModel, onBack: () -> Unit, onPassport: (String) -> Unit) {
    val records by vm.evolution.collectAsStateWithLifecycle()
    val items by vm.species.collectAsStateWithLifecycle()
    val hud by vm.hud.collectAsStateWithLifecycle()
    ScreenFrame("Evolution history", onBack) {
        Dim("${hud.ecoName} · highest generation ${hud.generation} · ${hud.born} births · ${hud.died} deaths")
        SectionTitle("Lineages")
        val lineage = items.filter { it.species.parentIds.isNotEmpty() }
        if (lineage.isEmpty()) Dim("No descendant lineages yet. When a population's traits drift far enough, a new lineage is recorded automatically.")
        lineage.forEach { c ->
            val parent = items.firstOrNull { it.species.id == c.species.parentIds.first() }?.species
            Panel(Modifier.fillMaxWidth().clickable { onPassport(c.species.id) }) {
                Text("${parent?.name ?: c.species.parentIds.first()}  →  ${c.species.name}", color = Lf.text)
                Dim("Generation ${c.species.generation} · ${c.species.origin}")
            }
        }
        SectionTitle("Events")
        if (records.isEmpty()) Dim("Nothing recorded yet. Let the ecosystem run.")
        records.forEach { r -> EventCard(r, items) }
    }
}

@Composable
private fun EventCard(r: EvolutionEntity, items: List<SpeciesItem>) {
    val name = items.firstOrNull { it.species.id == r.speciesId }?.species?.name ?: r.speciesId
    Panel(Modifier.fillMaxWidth()) {
        Row { Text(r.kind.lowercase().replaceFirstChar { it.uppercase() }, color = if (r.kind == "EXTINCTION") Lf.danger else Lf.mint, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text("%d:%02d".format((r.simTime / 60).toInt(), (r.simTime % 60).toInt()), color = Lf.textDim, style = MaterialTheme.typography.labelMedium) }
        Text(name, color = Lf.text, style = MaterialTheme.typography.titleMedium)
        Dim(r.note)
        if (r.kind == "DIVERGENCE") {
            val g = r.genome.split(",").mapNotNull { it.toFloatOrNull() }
            if (g.size == 8) { Spacer(Modifier.height(6.dp)); TraitBars(g.toFloatArray()) }
            Dim("Generation ${r.generation} · population ${r.population}")
        }
    }
}

// ---------- Species passport ----------
@Composable
fun PassportScreen(vm: MainViewModel, id: String, onBack: () -> Unit, onOpen: (String) -> Unit, onLab: () -> Unit) {
    val items by vm.species.collectAsStateWithLifecycle()
    val sp = items.firstOrNull { it.species.id == id }?.species
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val json = remember(sp) { sp?.let { Passport.toJson(it) } ?: "" }
    val qr = remember(json) { if (json.isNotEmpty()) QrCodec.encode(json) else null }
    var note by remember { mutableStateOf<String?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && sp != null) { val ok = writeText(ctx, uri, Passport.toJson(sp, true)); note = if (ok) "Saved passport file." else "Could not write the file."; if (ok) vm.logExport(sp, "FILE", fileNameFor(sp)) }
    }
    ScreenFrame("Species passport", onBack) {
        if (sp == null) { Dim("This species is no longer in your collection."); return@ScreenFrame }
        SpeciesPreview(sp, Modifier.fillMaxWidth().height(220.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text(sp.name, style = MaterialTheme.typography.headlineMedium, color = Lf.text)
            Text(sp.id, color = Lf.mint, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Dim("Generation ${sp.generation} · created ${fmtDate(sp.createdAt)}")
            Dim("Origin: ${sp.origin.ifBlank { "Unknown" }} · seed ${sp.seed}")
            Dim("${sp.body.shape.label} body · ${sp.body.limbs} limbs · ${sp.body.pattern.label.lowercase()} · ${sp.body.movement.label.lowercase()} · ${sp.body.behavior.label.lowercase()}")
            Dim("Native to ${sp.body.habitat.label}")
        }
        Panel(Modifier.fillMaxWidth()) { Text("Genetic traits", color = Lf.mint, style = MaterialTheme.typography.labelMedium); Spacer(Modifier.height(6.dp)); TraitBars(sp.genome.toArray()) }
        val parents = sp.parentIds; val children = items.filter { sp.id in it.species.parentIds }
        if (parents.isNotEmpty() || children.isNotEmpty()) Panel(Modifier.fillMaxWidth()) {
            Text("Lineage", color = Lf.mint, style = MaterialTheme.typography.labelMedium)
            parents.forEach { p -> val ps = items.firstOrNull { it.species.id == p }?.species
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Parent: ${ps?.name ?: p}", color = Lf.text, modifier = Modifier.weight(1f)); if (ps != null) TextButton({ onOpen(p) }) { Text("Open") } } }
            children.forEach { c -> Row(verticalAlignment = Alignment.CenterVertically) { Text("Descendant: ${c.species.name}", color = Lf.text, modifier = Modifier.weight(1f)); TextButton({ onOpen(c.species.id) }) { Text("Open") } } }
        }
        qr?.let {
            Panel(Modifier.fillMaxWidth()) {
                Text("QR code", color = Lf.mint, style = MaterialTheme.typography.labelMedium)
                Image(it.asImageBitmap(), "QR code of this passport", Modifier.fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(12.dp)).background(Color.White), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                Dim("Another device can scan an image of this code from Species Exchange.")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LfButton("Share", { shareText(ctx, sp.name, Passport.toJson(sp, true)); vm.logExport(sp, "TEXT", "Shared as text") }, Modifier.weight(1f))
            LfButton("Save file", { saver.launch(fileNameFor(sp)) }, Modifier.weight(1f), primary = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LfButton("Place in ecosystem", { vm.place(sp, 4); note = "Four individuals placed." }, Modifier.weight(1f), primary = false)
            LfButton("Laboratory", onLab, Modifier.weight(1f), primary = false)
        }
        note?.let { Text(it, color = Lf.amber) }
        TextButton({ confirm = true }) { Text("Remove from collection", color = Lf.danger) }
        Spacer(Modifier.height(24.dp))
    }
    if (confirm && sp != null) ConfirmDialog("Remove ${sp.name}?", "The species leaves your collection. Existing passport files keep working.", "Remove", { vm.deleteSpecies(sp.id); confirm = false; onBack() }, { confirm = false })
}

// ---------- Species exchange ----------
@Composable
fun ExchangeScreen(vm: MainViewModel, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val items by vm.species.collectAsStateWithLifecycle()
    val history by vm.exports.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<com.lifeforms.exchange.ImportPreview?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var exportId by remember { mutableStateOf<String?>(null) }
    fun check(t: String) { text = t; preview = vm.preview(t); message = null }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) check(readText(ctx, u) ?: "") }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) { val bmp = decodeBitmap(ctx, u); val t = bmp?.let { QrCodec.decode(it) }
            if (t == null) message = "No QR code could be read from that image." else check(t) }
    }
    val exp = items.firstOrNull { it.species.id == exportId }?.species ?: items.firstOrNull()?.species
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && exp != null) { val ok = writeText(ctx, uri, Passport.toJson(exp, true)); message = if (ok) "Saved passport file." else "Could not write the file."; if (ok) vm.logExport(exp, "FILE", fileNameFor(exp)) }
    }
    ScreenFrame("Species exchange") {
        TabRow(tab, containerColor = Color.Transparent, contentColor = Lf.mint) {
            listOf("Import", "Export", "History").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
        }
        when (tab) {
            0 -> {
                Dim("Import a species from a passport file, pasted text, or an image of its QR code. Everything is checked before it is added.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LfButton("Choose file", { openFile.launch(arrayOf("*/*")) }, Modifier.weight(1f))
                    LfButton("Scan QR image", { pickImage.launch("image/*") }, Modifier.weight(1f), primary = false)
                }
                OutlinedTextField(text, { check(it) }, label = { Text("Or paste passport text") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp), maxLines = 6)
                message?.let { Text(it, color = Lf.amber) }
                preview?.let { p ->
                    val sp = p.species
                    if (sp == null) Panel(Modifier.fillMaxWidth()) { Text("Cannot import", color = Lf.danger, style = MaterialTheme.typography.titleMedium); p.errors.forEach { Dim("• $it") } }
                    else Panel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Swatch(sp); Spacer(Modifier.width(12.dp)); Column { Text(sp.name, color = Lf.text, style = MaterialTheme.typography.titleMedium); Text(sp.id, color = Lf.mint, style = MaterialTheme.typography.labelMedium) } }
                        Dim("Generation ${sp.generation} · from ${sp.origin.ifBlank { "unknown" }} · created ${fmtDate(sp.createdAt)}")
                        Text("Valid passport (schema ${Passport.VERSION}).", color = Lf.mint)
                        if (p.duplicate) Text("Already in your collection.", color = Lf.amber)
                        if (p.sameName && !p.duplicate) Text("A different species with this name exists.", color = Lf.amber)
                        p.compat?.let { c -> Spacer(Modifier.height(6.dp)); Bar("Fit for this ecosystem", c.score, Lf.amber); c.notes.forEach { Dim(it) } }
                        Spacer(Modifier.height(8.dp)); TraitBars(sp.genome.toArray())
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LfButton("Add to collection", { vm.commitImport(sp, false); message = "Added ${sp.name}."; preview = null; text = "" }, Modifier.weight(1f), enabled = !p.duplicate)
                            LfButton("Add and place", { vm.commitImport(sp, true); message = "Added ${sp.name} and placed it in your ecosystem."; preview = null; text = "" }, Modifier.weight(1f), primary = false, enabled = !p.duplicate)
                        }
                        if (p.duplicate) LfButton("Place existing copy", { vm.place(sp, 4); message = "Placed in your ecosystem." }, Modifier.fillMaxWidth(), primary = false)
                    }
                }
            }
            1 -> {
                if (exp == null) Dim("Your collection is empty.") else {
                    Dim("Choose a species to share.")
                    ChipRow(items.map { it.species }, exp, { it.name }) { exportId = it.id }
                    Panel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Swatch(exp); Spacer(Modifier.width(12.dp)); Column { Text(exp.name, color = Lf.text, style = MaterialTheme.typography.titleMedium); Text(exp.id, color = Lf.mint, style = MaterialTheme.typography.labelMedium) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LfButton("Save file", { saver.launch(fileNameFor(exp)) }, Modifier.weight(1f))
                        LfButton("Share text", { shareText(ctx, exp.name, Passport.toJson(exp, true)); vm.logExport(exp, "TEXT", "Shared as text") }, Modifier.weight(1f), primary = false)
                    }
                    LfButton("Open passport with QR code", { onOpen(exp.id) }, Modifier.fillMaxWidth(), primary = false)
                    message?.let { Text(it, color = Lf.amber) }
                }
            }
            else -> {
                if (history.isEmpty()) Dim("No exchanges yet.")
                history.forEach { h -> Panel(Modifier.fillMaxWidth()) {
                    Text("${h.kind.lowercase().replaceFirstChar { it.uppercase() }} · ${h.speciesName}", color = Lf.text)
                    Dim("${h.speciesId} · ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(h.createdAt))}")
                    if (h.detail.isNotBlank()) Dim(h.detail)
                } }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
