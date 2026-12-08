package com.shiny.music.ui.liquid.settings.audio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.shiny.music.eq.EqResponseCurve
import com.shiny.music.eq.ShinyEqPreset
import com.shiny.music.eq.ShinyEqPresets
import com.shiny.music.eq.ShinyEqSettings
import com.shiny.music.eq.ShinyEqStore
import com.shiny.music.eq.data.FilterType
import com.shiny.music.eq.data.ParametricEQBand
import com.shiny.music.eq.fx.SoundFxEngine
import com.shiny.music.ui.liquid.InterText
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val GraphRangeDb = 12.0
private const val MinLog = 1.30103 // log10(20)
private const val MaxLog = 4.30103 // log10(20000)
private val GraphFrequencies: DoubleArray = EqResponseCurve.logSpaced(200)
private val GridFrequencies = listOf(20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10_000.0, 20_000.0)
private val GridLabels = listOf("20", "50", "100", "200", "500", "1k", "2k", "5k", "10k", "20k")

private class EqPlot(
    val left: Float,
    val top: Float,
    right: Float,
    bottom: Float,
    val rangeDb: Double = GraphRangeDb,
) {
    val right: Float = right.coerceAtLeast(left + 1f)
    val bottom: Float = bottom.coerceAtLeast(top + 1f)
    fun x(f: Double): Float = left + ((log10(f.coerceIn(20.0, 20_000.0)) - MinLog) / (MaxLog - MinLog)).toFloat() * (this.right - left)
    fun frequencyAt(x: Float): Double = 10.0.pow(MinLog + ((x - left) / (this.right - left)).coerceIn(0f, 1f) * (MaxLog - MinLog))
    fun y(db: Double): Float = top + ((rangeDb - db) / (2 * rangeDb)).toFloat() * (this.bottom - top)
    fun gainAt(y: Float): Double = rangeDb - ((y - top) / (this.bottom - top)).coerceIn(0f, 1f) * 2 * rangeDb
}

@Composable
fun ShinyEqualizerScreen(
    navController: NavController,
    viewModel: ShinyEqViewModel = hiltViewModel(),
) {
    val eq by viewModel.eq.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val original by SoundFxEngine.original.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedNode by rememberSaveable { mutableIntStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<ShinyEqPreset?>(null) }

    DisposableEffect(Unit) {
        onDispose { SoundFxEngine.setOriginal(false) }
    }

    val statusText = remember(eq, presets) { statusSummary(eq, presets) }

    AudioGlassPage(
        title = "Equaliser",
        subtitle = "Parametric curve & graphic tone shaping",
        navController = navController,
    ) {
        AudioGlassCard(highlighted = eq.enabled, padding = 16.dp) {
            AudioGlassToggleRow(
                title = "Equaliser",
                subtitle = statusText,
                checked = eq.enabled,
                onCheckedChange = viewModel::setEnabled,
                leadingDot = true,
            )
            AudioGlassCollapsible(expanded = eq.enabled) {
                Spacer(Modifier.height(12.dp))
                AudioGlassSegmented(
                    options = listOf("A · Original", "B · Processed"),
                    selectedIndex = if (original) 0 else 1,
                    onSelect = { SoundFxEngine.setOriginal(it == 0) },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        AudioGlassSegmented(
            options = listOf("Graph", "10-Band"),
            selectedIndex = tab,
            onSelect = { tab = it },
        )

        Spacer(Modifier.height(16.dp))

        val dim by animateFloatAsState(if (eq.enabled) 1f else 0.56f, tween(220), label = "eqDim")
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }) {
            val ownPicked = eq.presetId?.let { id -> presets.firstOrNull { it.id == id } }
            AudioGlassSectionHeader("PRESETS") {
                AudioGlassActionPill("Reset", onClick = viewModel::reset)
                if (ownPicked != null) {
                    AudioGlassActionPill("Edit", onClick = { editingPreset = ownPicked })
                }
                AudioGlassActionPill("Save", emphasized = true, onClick = { showSaveDialog = true })
            }

            val chips = buildList {
                if (eq.presetId == null) add(GlassChipItem("custom", "Custom"))
                presets.forEach { add(GlassChipItem(it.id, it.name, dot = AudioGlassTokens.CyanGlow)) }
                ShinyEqPresets.BuiltIn.forEach { add(GlassChipItem(it.id, it.name)) }
            }
            AudioGlassChipRow(
                chips = chips,
                selectedKey = eq.presetId ?: "custom",
                onSelect = { key -> if (key != "custom") viewModel.applyPreset(key) },
                onLongPress = { key -> presets.firstOrNull { it.id == key }?.let { editingPreset = it } },
            )

            Spacer(Modifier.height(16.dp))

            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(220, 40)) + slideInHorizontally(spring(dampingRatio = 0.88f, stiffness = 420f)) { it / 8 * dir }) togetherWith
                        fadeOut(tween(120))
                },
                label = "eqTabBody",
            ) { page ->
                if (page == 0) {
                    EqGraphSection(
                        nodes = eq.nodes,
                        selected = selectedNode,
                        onSelect = { selectedNode = it },
                        onMove = { i, f, g -> viewModel.updateNode(i) { it.copy(frequency = f, gain = g) } },
                        onAdd = { f, g ->
                            val added = viewModel.addNode(f, g)
                            if (added >= 0) selectedNode = added
                        },
                        onUpdate = viewModel::updateNode,
                        onRemove = { i ->
                            viewModel.removeNode(i)
                            selectedNode = (i - 1).coerceAtLeast(0)
                        },
                        canAdd = eq.nodes.size < ShinyEqStore.MaxNodes,
                    )
                } else {
                    EqBandsSection(
                        nodes = eq.nodes,
                        onGain = { i, g -> viewModel.updateNode(i) { it.copy(gain = g) } },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            OutputSection(
                eq = eq,
                headroom = viewModel.autoHeadroom(eq),
                onPreampChange = viewModel::setPreamp,
                onAutoPreampChange = viewModel::setAutoPreamp,
            )
        }
    }

    if (showSaveDialog) {
        PresetNameDialog(
            title = "Save Equaliser preset",
            confirmLabel = "Save",
            onConfirm = viewModel::savePreset,
            onDismiss = { showSaveDialog = false },
        )
    }

    editingPreset?.let { preset ->
        PresetNameDialog(
            title = "Edit preset",
            initial = preset.name,
            confirmLabel = "Rename",
            onConfirm = { newName -> viewModel.renamePreset(preset.id, newName) },
            onDelete = { viewModel.deletePreset(preset.id) },
            onDismiss = { editingPreset = null },
        )
    }
}

@Composable
private fun EqGraphSection(
    nodes: List<ParametricEQBand>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, frequency: Double, gain: Double) -> Unit,
    onAdd: (frequency: Double, gain: Double) -> Unit,
    onUpdate: (index: Int, transform: (ParametricEQBand) -> ParametricEQBand) -> Unit,
    onRemove: (Int) -> Unit,
    canAdd: Boolean,
) {
    val index = selected.coerceIn(0, (nodes.size - 1).coerceAtLeast(0))
    val selectedNode = nodes.getOrNull(index)

    Column(Modifier.fillMaxWidth()) {
        AudioGlassSectionHeader("FREQUENCY RESPONSE") {
            if (selectedNode != null) {
                Text(
                    text = "${frequencyLabel(selectedNode.frequency)} · ${gainLabel(selectedNode.nodeGain())}",
                    fontFamily = InterText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = AudioGlassTokens.bandColor(index),
                )
            }
        }

        AudioGlassCard(padding = 12.dp) {
            ParametricGraphCanvas(
                nodes = nodes,
                selected = index,
                onSelect = onSelect,
                onMove = onMove,
                onAdd = onAdd,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Drag any node to sculpt frequency & gain · Double-tap canvas to add band",
                fontFamily = InterText,
                fontSize = 11.5.sp,
                color = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        val order = nodes.indices.sortedBy { nodes[it].frequency }
        AudioGlassChipRow(
            chips = order.map { i -> GlassChipItem(i.toString(), frequencyLabel(nodes[i].frequency), AudioGlassTokens.bandColor(i)) },
            selectedKey = index.toString(),
            onSelect = { onSelect(it.toInt()) },
            trailing = {
                if (canAdd) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable { onAdd(freeFrequency(nodes), 0.0) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add band",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )

        Spacer(Modifier.height(12.dp))

        if (selectedNode != null) {
            NodeInspectorCard(
                node = selectedNode,
                accent = AudioGlassTokens.bandColor(index),
                canRemove = nodes.size > 1,
                onUpdate = { onUpdate(index, it) },
                onRemove = { onRemove(index) },
            )
        }
    }
}

@Composable
private fun ParametricGraphCanvas(
    nodes: List<ParametricEQBand>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, frequency: Double, gain: Double) -> Unit,
    onAdd: (frequency: Double, gain: Double) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val curve = remember { EqResponseCurve(GraphFrequencies) }
    val perNode = remember(nodes) {
        nodes.map { band -> DoubleArray(GraphFrequencies.size).also { if (band.enabled) curve.accumulate(band, it) } }
    }
    val total = remember(perNode) {
        DoubleArray(GraphFrequencies.size).also { sum ->
            perNode.forEach { response ->
                for (i in sum.indices) sum[i] += response[i]
            }
        }
    }
    val pulse = rememberAcousticPulse()

    val currentNodes by rememberUpdatedState(nodes)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnAdd by rememberUpdatedState(onAdd)
    var dragging by remember { mutableIntStateOf(-1) }
    val dragPulse by animateFloatAsState(if (dragging >= 0) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "nodeDrag")
    val labelStyle = remember { TextStyle(fontFamily = InterText, fontSize = 10.sp, color = Color.White.copy(alpha = 0.42f)) }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(276.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.52f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        val plot = EqPlot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 22.dp.toPx())
                        val hit = nearestNode(currentNodes, plot, pos, 44.dp.toPx())
                        if (hit >= 0) currentOnSelect(hit)
                    },
                    onDoubleTap = { pos ->
                        val plot = EqPlot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 22.dp.toPx())
                        if (nearestNode(currentNodes, plot, pos, 30.dp.toPx()) < 0) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnAdd(plot.frequencyAt(pos.x).roundToInt().toDouble(), snapDb(plot.gainAt(pos.y)))
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val plot = EqPlot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 22.dp.toPx())
                    val hit = nearestNode(currentNodes, plot, down.position, 30.dp.toPx())
                    if (hit < 0) return@awaitEachGesture
                    down.consume()
                    currentOnSelect(hit)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    dragging = hit
                    val grabbed = currentNodes[hit]
                    val dx = down.position.x - plot.x(grabbed.frequency)
                    val dy = down.position.y - plot.y(grabbed.nodeGain())
                    var wasZero = abs(grabbed.nodeGain()) < 0.05
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val f = plot.frequencyAt(change.position.x - dx).roundToInt().toDouble()
                            val g = snapDb(plot.gainAt(change.position.y - dy))
                            val isZero = g == 0.0
                            if (isZero && !wasZero) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            wasZero = isZero
                            currentOnMove(hit, f, g)
                        }
                    } finally {
                        dragging = -1
                    }
                }
            },
    ) {
        val plot = EqPlot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 22.dp.toPx())
        drawGrid(plot, measurer, labelStyle)
        drawAmbientFloor(plot, pulse, SoundFxEngine.liveLevel)

        clipRect(plot.left, plot.top, plot.right, plot.bottom) {
            val zeroY = plot.y(0.0)
            perNode.forEachIndexed { i, response ->
                if (!nodes[i].enabled) return@forEachIndexed
                val color = AudioGlassTokens.bandColor(i)
                val emphasis = if (i == selected) 1f else 0.50f
                val path = curvePath(plot, response)
                val fill = Path().apply {
                    addPath(path)
                    lineTo(plot.right, zeroY)
                    lineTo(plot.left, zeroY)
                    close()
                }
                drawPath(fill, color.copy(alpha = 0.14f * emphasis))
                drawPath(path, color.copy(alpha = 0.72f * emphasis), style = Stroke(width = 1.2.dp.toPx()))
            }

            // Combined frequency response curve.
            drawPath(
                curvePath(plot, total),
                Color.White,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        nodes.forEachIndexed { i, band ->
            val center = Offset(plot.x(band.frequency), plot.y(band.nodeGain().coerceIn(-GraphRangeDb, GraphRangeDb)))
            val color = if (band.enabled) AudioGlassTokens.bandColor(i) else Color.White.copy(alpha = 0.25f)
            val isSelected = i == selected
            val r = (if (isSelected) 8.dp else 6.dp).toPx() + if (isSelected) 3.dp.toPx() * dragPulse else 0f
            if (isSelected) {
                drawCircle(color.copy(alpha = 0.22f + 0.12f * dragPulse), r * 2.1f, center)
            }
            drawCircle(Color.Black, r + 2.dp.toPx(), center)
            drawCircle(color, r, center)
            if (isSelected) drawCircle(Color.White, r + 2.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
        }
    }
}

@Composable
private fun NodeInspectorCard(
    node: ParametricEQBand,
    accent: Color,
    canRemove: Boolean,
    onUpdate: ((ParametricEQBand) -> ParametricEQBand) -> Unit,
    onRemove: () -> Unit,
) {
    AudioGlassCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Band · ${frequencyLabel(node.frequency)}",
                    fontFamily = InterText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White,
                )
                Text(
                    text = "${filterTypeLabel(node.filterType)} · Q ${String.format("%.1f", node.q)}" +
                        if (node.filterType == FilterType.LPQ || node.filterType == FilterType.HPQ) ""
                        else " · ${gainLabel(node.gain)}",
                    fontFamily = InterText,
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = 0.58f),
                )
            }
            if (canRemove) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onRemove() },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove band",
                        tint = AudioGlassTokens.CoralRose,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            AudioGlassSwitch(checked = node.enabled, onCheckedChange = { on -> onUpdate { it.copy(enabled = on) } })
        }

        Spacer(Modifier.height(12.dp))

        AudioGlassChipRow(
            chips = listOf(
                GlassChipItem("LSC", "Low Shelf"),
                GlassChipItem("PK", "Peak"),
                GlassChipItem("HSC", "High Shelf"),
                GlassChipItem("HPQ", "High Pass"),
                GlassChipItem("LPQ", "Low Pass"),
            ),
            selectedKey = node.filterType.name,
            onSelect = { key ->
                val type = FilterType.valueOf(key)
                onUpdate {
                    it.copy(
                        filterType = type,
                        q = if (type == FilterType.PK) it.q else 0.71,
                    )
                }
            },
        )

        Spacer(Modifier.height(10.dp))

        val logPos = ((log10(node.frequency.coerceIn(20.0, 20_000.0)) - MinLog) / (MaxLog - MinLog)).toFloat()
        AudioGlassSlider(
            label = "Frequency",
            valueText = frequencyLabel(node.frequency),
            value = logPos,
            onValueChange = { f ->
                val hz = 10.0.pow(MinLog + f * (MaxLog - MinLog)).roundToInt().toDouble()
                onUpdate { it.copy(frequency = hz) }
            },
            valueRange = 0f..1f,
            accentColor = accent,
        )

        if (node.filterType != FilterType.LPQ && node.filterType != FilterType.HPQ) {
            AudioGlassSlider(
                label = "Gain",
                valueText = gainLabel(node.gain),
                value = node.gain.toFloat(),
                onValueChange = { g -> onUpdate { it.copy(gain = (g * 10).roundToInt() / 10.0) } },
                valueRange = -12f..12f,
                centerZero = true,
                accentColor = accent,
            )
        }

        AudioGlassSlider(
            label = "Q Factor",
            valueText = String.format("%.2f", node.q),
            value = node.q.toFloat(),
            onValueChange = { q -> onUpdate { it.copy(q = (q * 20).roundToInt() / 20.0) } },
            valueRange = 0.3f..10f,
            accentColor = accent,
        )
    }
}

@Composable
private fun EqBandsSection(
    nodes: List<ParametricEQBand>,
    onGain: (Int, Double) -> Unit,
) {
    val ordered = remember(nodes) { nodes.indices.sortedBy { nodes[it].frequency } }
    AudioGlassSectionHeader("10-BAND GRAPHIC")
    AudioGlassCard(padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ordered.forEach { i ->
                val band = nodes[i]
                val isPass = band.filterType == FilterType.LPQ || band.filterType == FilterType.HPQ
                AudioGlassSlider(
                    label = frequencyLabel(band.frequency) + if (isPass) " (${filterTypeLabel(band.filterType)})" else "",
                    valueText = if (isPass) "Pass" else gainLabel(band.gain),
                    value = if (isPass) 0f else band.gain.toFloat(),
                    onValueChange = { g -> if (!isPass) onGain(i, (g * 10).roundToInt() / 10.0) },
                    valueRange = -12f..12f,
                    centerZero = true,
                    accentColor = AudioGlassTokens.bandColor(i),
                    enabled = !isPass,
                )
            }
        }
    }
}

@Composable
private fun OutputSection(
    eq: ShinyEqSettings,
    headroom: Double,
    onPreampChange: (Double) -> Unit,
    onAutoPreampChange: (Boolean) -> Unit,
) {
    AudioGlassSectionHeader("OUTPUT & HEADROOM")
    AudioGlassCard(padding = 16.dp) {
        AudioGlassSlider(
            label = "Preamp",
            valueText = (if (eq.preamp > 0.04) "+" else "") + String.format("%.1f dB", eq.preamp),
            value = eq.preamp.toFloat(),
            onValueChange = { v -> onPreampChange((v * 2).roundToInt() / 2.0) },
            valueRange = -12f..6f,
            centerZero = true,
        )
        Spacer(Modifier.height(8.dp))
        AudioGlassToggleRow(
            title = "Auto-headroom protection",
            subtitle = when {
                !eq.autoPreamp -> "Off: boost peaks run directly into the limiter"
                headroom < -0.05 -> "Lowering ${String.format("%.1f", -headroom)} dB automatically to prevent clipping"
                else -> "Active: peaks stay cleanly within headroom"
            },
            checked = eq.autoPreamp,
            onCheckedChange = onAutoPreampChange,
        )
    }
}

private fun DrawScope.drawGrid(
    plot: EqPlot,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val line = Color.White.copy(alpha = 0.06f)
    listOf(12.0 to "+12", 6.0 to "+6", 0.0 to "0", -6.0 to "-6", -12.0 to "-12").forEach { (db, label) ->
        val y = plot.y(db)
        drawLine(if (db == 0.0) Color.White.copy(alpha = 0.16f) else line, Offset(plot.left, y), Offset(plot.right, y), 1.dp.toPx())
        val layout = measurer.measure(label, style)
        drawText(layout, topLeft = Offset(plot.left - layout.size.width - 5.dp.toPx(), y - layout.size.height / 2f))
    }
    GridFrequencies.forEachIndexed { i, f ->
        val x = plot.x(f)
        drawLine(line, Offset(x, plot.top), Offset(x, plot.bottom), 1.dp.toPx())
        val layout = measurer.measure(GridLabels[i], style)
        val lx = (x - layout.size.width / 2f).coerceIn(plot.left - 2.dp.toPx(), plot.right - layout.size.width.toFloat())
        drawText(layout, topLeft = Offset(lx, plot.bottom + 5.dp.toPx()))
    }
}

private fun DrawScope.drawAmbientFloor(plot: EqPlot, phase: Float, level: Float) {
    if (level <= 0.01f) return
    val amp = (level * 1.4f).coerceIn(0f, 1f) * (plot.bottom - plot.top) * 0.24f
    val path = Path()
    val cols = 48
    for (i in 0..cols) {
        val t = i.toFloat() / cols
        val x = plot.left + (plot.right - plot.left) * t
        val env = (0.35f + 0.65f * sin(phase + t * 8.2f) * sin(t * Math.PI.toFloat()))
            .coerceIn(0.05f, 1f)
        val y = plot.bottom - env * amp
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.lineTo(plot.right, plot.bottom)
    path.lineTo(plot.left, plot.bottom)
    path.close()
    drawPath(
        path,
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
            startY = plot.bottom - amp,
            endY = plot.bottom,
        ),
    )
}

private fun curvePath(plot: EqPlot, response: DoubleArray): Path {
    val path = Path()
    for (i in GraphFrequencies.indices) {
        val x = plot.x(GraphFrequencies[i])
        val y = plot.y(response[i])
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

private fun snapDb(db: Double): Double {
    val g = (db * 10).roundToInt() / 10.0
    return if (abs(g) < 0.35) 0.0 else g.coerceIn(-GraphRangeDb, GraphRangeDb)
}

private fun nearestNode(nodes: List<ParametricEQBand>, plot: EqPlot, pos: Offset, radius: Float): Int {
    var best = -1
    var bestDist = radius
    nodes.forEachIndexed { i, n ->
        val d = hypot(pos.x - plot.x(n.frequency), pos.y - plot.y(n.nodeGain().coerceIn(-GraphRangeDb, GraphRangeDb)))
        if (d < bestDist) {
            bestDist = d
            best = i
        }
    }
    return best
}

private fun freeFrequency(nodes: List<ParametricEQBand>): Double {
    val logs = (nodes.map { log10(it.frequency) } + MinLog + MaxLog).sorted()
    var best = 3.0
    var widest = -1.0
    for (i in 0 until logs.size - 1) {
        val gap = logs[i + 1] - logs[i]
        if (gap > widest) {
            widest = gap
            best = (logs[i] + logs[i + 1]) / 2.0
        }
    }
    return 10.0.pow(best).roundToInt().toDouble()
}

private fun ParametricEQBand.nodeGain(): Double = when (filterType) {
    FilterType.LPQ, FilterType.HPQ -> 0.0
    else -> gain
}

private fun statusSummary(eq: ShinyEqSettings, presets: List<ShinyEqPreset>): String {
    if (!eq.enabled) return "Off · Audio passes unchanged"
    if (eq.isFlat) return "On · Flat"
    val name = eq.presetId?.let { id ->
        ShinyEqPresets.BuiltIn.firstOrNull { it.id == id }?.name ?: presets.firstOrNull { it.id == id }?.name
    } ?: "Custom"
    return "On · $name"
}

private fun frequencyLabel(hz: Double): String = when {
    hz >= 10_000 -> "${(hz / 1000).toInt()}k"
    hz >= 1_000 -> String.format("%.1fk", hz / 1000)
    else -> "${hz.toInt()}Hz"
}

private fun gainLabel(db: Double): String =
    (if (db > 0.04) "+" else if (db < -0.04) "−" else "") + String.format("%.1f dB", abs(db))

private fun filterTypeLabel(type: FilterType): String = when (type) {
    FilterType.PK -> "Peak"
    FilterType.LSC -> "Low shelf"
    FilterType.HSC -> "High shelf"
    FilterType.LPQ -> "Low pass"
    FilterType.HPQ -> "High pass"
}
