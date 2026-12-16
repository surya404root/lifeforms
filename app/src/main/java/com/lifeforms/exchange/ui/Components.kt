package com.lifeforms.exchange.ui

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lifeforms.exchange.render.PreviewGLView
import com.lifeforms.exchange.species.Genome
import com.lifeforms.exchange.species.Species

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.clip(shape).background(Lf.glass).border(1.dp, Lf.hairline, shape).padding(14.dp), content = content)
}

@Composable
fun ScreenFrame(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {},
                scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF07161B), Lf.bg)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Lf.text) }
            else Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Lf.text, modifier = Modifier.weight(1f), maxLines = 1)
            actions()
        }
        val m = Modifier.weight(1f).fillMaxWidth().let { if (scroll) it.verticalScroll(rememberScrollState()) else it }.padding(horizontal = 16.dp, vertical = 8.dp)
        Column(m, verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable fun SectionTitle(t: String) = Text(t.uppercase(), style = MaterialTheme.typography.labelMedium, color = Lf.mint, modifier = Modifier.padding(top = 6.dp))
@Composable fun Dim(t: String, modifier: Modifier = Modifier) = Text(t, style = MaterialTheme.typography.bodyMedium, color = Lf.textDim, modifier = modifier)

@Composable
fun LfButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = true) {
    if (primary) Button(onClick, modifier, enabled, colors = ButtonDefaults.buttonColors(containerColor = Lf.mint, contentColor = Color(0xFF00201C))) { Text(text, maxLines = 1) }
    else OutlinedButton(onClick, modifier, enabled, border = BorderStroke(1.dp, Lf.hairline)) { Text(text, color = Lf.text, maxLines = 1) }
}

@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, valueText: String = "%.2f".format(value)) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = Lf.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(valueText, color = Lf.textDim, style = MaterialTheme.typography.bodyMedium)
        }
        Slider(value, onChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = Lf.mint, activeTrackColor = Lf.mint, inactiveTrackColor = Lf.surfaceHi))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (o in options) FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Lf.mint, selectedLabelColor = Color(0xFF00201C), labelColor = Lf.text))
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, sub: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, color = Lf.text); if (sub != null) Dim(sub) }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Lf.mint, checkedThumbColor = Color(0xFF00201C)))
    }
}

@Composable
fun Bar(label: String, value: Float, color: Color = Lf.mint, valueText: String = "${(value * 100).toInt()}%") {
    Column(Modifier.fillMaxWidth()) {
        Row { Text(label, color = Lf.textDim, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f)); Text(valueText, color = Lf.text, style = MaterialTheme.typography.labelMedium) }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Lf.surfaceHi)) {
            Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().background(color))
        }
    }
}

@Composable
fun TraitBars(g: FloatArray, other: FloatArray? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until 8) {
            Bar(Genome.NAMES[i], g[i], Lf.mint)
            if (other != null) Bar("", other[i], Lf.amber)
        }
    }
}

fun speciesColor(hue: Float, s: Float = 0.65f, v: Float = 0.9f) = Color.hsv(((hue % 1f) * 360f).coerceIn(0f, 359.9f), s, v)

@Composable
fun Swatch(sp: Species, size: Dp = 44.dp) {
    val c1 = speciesColor(sp.body.hue); val c2 = speciesColor(sp.body.hue2, 0.55f, 0.95f)
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(c1, c2))).border(1.dp, Lf.hairline, CircleShape), contentAlignment = Alignment.Center) {
        Text(sp.name.take(1).uppercase(), color = readableOn(c1), fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LineChart(series: List<List<Float>>, colors: List<Color>, modifier: Modifier = Modifier, maxY: Float? = null) {
    Canvas(modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp)).background(Lf.surface)) {
        val top = maxY ?: (series.flatten().maxOrNull() ?: 1f).coerceAtLeast(1e-3f)
        for (g in 1..3) drawLine(Color(0x22FFFFFF), Offset(0f, size.height * g / 4f), Offset(size.width, size.height * g / 4f), 1f)
        series.forEachIndexed { si, s ->
            if (s.size < 2) return@forEachIndexed
            val p = Path()
            s.forEachIndexed { i, v ->
                val x = size.width * i / (s.size - 1); val y = size.height - (v / top).coerceIn(0f, 1f) * (size.height - 8f) - 4f
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            drawPath(p, colors[si % colors.size], style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
    }
}

/** Live 3D preview of a species. */
@Composable
fun SpeciesPreview(sp: Species, modifier: Modifier = Modifier) {
    val ctx: Context = LocalContext.current
    val view = remember { PreviewGLView(ctx) }
    DisposableEffect(view) { view.onResume(); onDispose { view.onPause() } }
    AndroidView(factory = { view }, modifier = modifier.clip(RoundedCornerShape(20.dp)), update = { it.renderer.species = sp })
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onConfirm) { Text(confirm, color = Lf.danger) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        containerColor = Lf.surfaceHi, titleContentColor = Lf.text, textContentColor = Lf.textDim)
}
