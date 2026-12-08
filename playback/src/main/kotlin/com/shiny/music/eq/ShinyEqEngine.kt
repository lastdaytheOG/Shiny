package com.shiny.music.eq

import android.content.Context
import androidx.core.content.edit
import com.shiny.music.eq.audio.BiquadFilter
import com.shiny.music.eq.data.EQProfileRepository
import com.shiny.music.eq.data.FilterType
import com.shiny.music.eq.data.ParametricEQ
import com.shiny.music.eq.data.ParametricEQBand
import com.shiny.music.eq.fx.SoundFxEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

fun ParametricEQBand.isAudible(): Boolean = enabled && when (filterType) {
    FilterType.LPQ, FilterType.HPQ -> true
    else -> abs(gain) >= 0.05
}

/**
 * Evaluates RBJ biquad transfer curves on a logarithmic frequency grid and computes safe headroom
 * accounting for the downstream soft-knee limiter.
 */
class EqResponseCurve(
    val frequencies: DoubleArray,
    private val sampleRate: Int = 48_000,
) {
    fun accumulate(band: ParametricEQBand, outDb: DoubleArray) {
        if (!band.enabled || band.frequency >= sampleRate * 0.49) return
        val filter = BiquadFilter(
            sampleRate = sampleRate,
            frequency = band.frequency,
            gain = band.gain,
            q = band.q.coerceIn(0.2, 12.0),
            filterType = band.filterType,
        )
        for (i in frequencies.indices) {
            outDb[i] += filter.magnitudeDb(frequencies[i])
        }
    }

    fun response(bands: List<ParametricEQBand>): DoubleArray {
        val out = DoubleArray(frequencies.size)
        for (band in bands) accumulate(band, out)
        return out
    }

    companion object {
        fun logSpaced(count: Int, minHz: Double = 20.0, maxHz: Double = 20_000.0): DoubleArray {
            if (count <= 1) return doubleArrayOf(minHz)
            val lo = log10(minHz)
            val hi = log10(maxHz)
            return DoubleArray(count) { i -> 10.0.pow(lo + (hi - lo) * i / (count - 1)) }
        }

        /**
         * Headroom room absorbed cleanly by the downstream soft-knee limiter: sub/low-bass boosts
         * retain punch while upper-mid/treble peaks clamp strictly.
         */
        fun boostRoomDb(hz: Double): Double = when {
            hz <= 90.0 -> 5.5
            hz <= 250.0 -> {
                val t = (ln(hz / 90.0) / ln(250.0 / 90.0)).coerceIn(0.0, 1.0)
                5.5 - 3.5 * t
            }
            else -> 2.0
        }
    }
}

@Serializable
data class ShinyEqPreset(
    val id: String,
    val name: String,
    val nodes: List<ParametricEQBand>,
    val preamp: Double = 0.0,
)

@Serializable
data class ShinyEqSettings(
    val enabled: Boolean = false,
    val nodes: List<ParametricEQBand> = ShinyEqPresets.flatNodes(),
    val preamp: Double = 0.0,
    val autoPreamp: Boolean = true,
    val presetId: String? = ShinyEqPresets.FlatId,
) {
    val isFlat: Boolean
        get() = nodes.none { it.isAudible() } && abs(preamp) < 0.05
}

object ShinyEqPresets {
    const val FlatId = "flat"
    val Frequencies = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
    private const val OctaveQ = 1.41

    class Preset(val id: String, val name: String, val gains: DoubleArray) {
        val nodes: List<ParametricEQBand> get() = nodesFor(gains)
    }

    fun nodesFor(gains: DoubleArray): List<ParametricEQBand> = Frequencies.mapIndexed { i, f ->
        ParametricEQBand(
            frequency = f,
            gain = gains.getOrElse(i) { 0.0 },
            q = OctaveQ,
            filterType = FilterType.PK,
            enabled = true,
        )
    }

    fun flatNodes(): List<ParametricEQBand> = nodesFor(DoubleArray(Frequencies.size))

    val BuiltIn = listOf(
        Preset(FlatId, "Flat", doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("acoustic", "Acoustic", doubleArrayOf(4.5, 4.5, 3.5, 1.0, 1.5, 1.5, 3.0, 3.5, 3.0, 1.5)),
        Preset("bass_boost", "Bass Booster", doubleArrayOf(5.5, 4.5, 3.5, 2.5, 1.2, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("bass_cut", "Bass Reducer", doubleArrayOf(-5.5, -4.5, -3.5, -2.5, -1.2, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("classical", "Classical", doubleArrayOf(4.5, 3.5, 3.0, 2.5, -1.5, -1.5, 0.0, 2.0, 3.0, 3.5)),
        Preset("dance", "Dance", doubleArrayOf(3.5, 6.5, 5.0, 0.0, 2.0, 3.5, 5.0, 4.5, 3.5, 0.0)),
        Preset("deep", "Deep", doubleArrayOf(5.0, 3.5, 1.5, 1.0, 3.0, 2.5, 1.5, -2.0, -3.5, -4.5)),
        Preset("electronic", "Electronic", doubleArrayOf(4.5, 4.0, 1.5, 0.0, -2.0, 2.0, 1.0, 1.5, 4.5, 5.0)),
        Preset("hiphop", "Hip-Hop", doubleArrayOf(5.0, 4.0, 1.5, 3.0, -1.0, -1.0, 1.5, -0.5, 2.0, 3.0)),
        Preset("jazz", "Jazz", doubleArrayOf(4.0, 3.0, 1.5, 2.0, -1.5, -1.5, 0.0, 1.5, 3.0, 3.5)),
        Preset("loudness", "Loudness", doubleArrayOf(6.0, 4.0, 0.0, 0.0, -2.0, 0.0, -1.0, -5.0, 5.0, 1.0)),
        Preset("lounge", "Lounge", doubleArrayOf(-3.0, -1.5, -0.5, 1.5, 4.0, 2.5, 0.0, -1.5, 2.0, 1.0)),
        Preset("piano", "Piano", doubleArrayOf(3.0, 2.0, 0.0, 2.5, 3.0, 1.5, 3.5, 4.5, 3.0, 3.5)),
        Preset("pop", "Pop", doubleArrayOf(-1.5, -1.0, 0.0, 2.0, 4.0, 4.0, 2.0, 0.0, -1.0, -1.5)),
        Preset("rnb", "R&B", doubleArrayOf(2.5, 7.0, 5.5, 1.5, -2.5, -1.5, 2.5, 3.0, 3.0, 3.5)),
        Preset("rock", "Rock", doubleArrayOf(5.0, 4.0, 3.0, 1.5, -0.5, -1.0, 0.5, 2.5, 3.5, 4.5)),
        Preset("small_speakers", "Small Speakers", doubleArrayOf(5.5, 4.0, 3.5, 2.5, 1.0, 0.0, -1.0, -2.0, -3.5, -4.0)),
        Preset("spoken", "Spoken Word", doubleArrayOf(-3.5, -0.5, 0.0, 0.5, 3.5, 4.5, 5.0, 4.0, 2.5, 0.0)),
        Preset("treble_boost", "Treble Booster", doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.5, 3.5, 4.5, 5.5)),
        Preset("treble_cut", "Treble Reducer", doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, -1.0, -2.5, -3.5, -4.5, -5.5)),
        Preset("vocal", "Vocal Booster", doubleArrayOf(-1.5, -3.0, -3.0, 1.5, 3.5, 3.5, 3.0, 1.5, 0.0, -1.5)),
    )
}

@Singleton
class ShinyEqStore @Inject constructor(
    @ApplicationContext context: Context,
    private val equalizerService: EqualizerService,
    private val legacyProfiles: EQProfileRepository,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null

    private val headroomCurve = EqResponseCurve(EqResponseCurve.logSpaced(160))
    private val boostRoom = headroomCurve.frequencies.map(EqResponseCurve::boostRoomDb).toDoubleArray()

    private val _eq = MutableStateFlow(load("eq") ?: ShinyEqSettings())
    val eq: StateFlow<ShinyEqSettings> = _eq.asStateFlow()

    private val _presets = MutableStateFlow(load<List<ShinyEqPreset>>("presets") ?: emptyList())
    val presets: StateFlow<List<ShinyEqPreset>> = _presets.asStateFlow()

    init {
        migrateLegacy()
        push()
    }

    fun setEnabled(enabled: Boolean) {
        updateEq { it.copy(enabled = enabled) }
    }

    fun applyPreset(id: String) {
        val builtIn = ShinyEqPresets.BuiltIn.firstOrNull { it.id == id }
        val custom = if (builtIn == null) _presets.value.firstOrNull { it.id == id } else null
        when {
            builtIn != null -> updateEq {
                it.copy(enabled = true, nodes = builtIn.nodes, presetId = builtIn.id)
            }
            custom != null -> updateEq {
                it.copy(enabled = true, nodes = custom.nodes, preamp = custom.preamp, presetId = custom.id)
            }
        }
    }

    fun reset() {
        updateEq {
            it.copy(
                nodes = ShinyEqPresets.flatNodes(),
                preamp = 0.0,
                presetId = ShinyEqPresets.FlatId,
            )
        }
    }

    fun updateNode(index: Int, transform: (ParametricEQBand) -> ParametricEQBand) {
        editCurve { s ->
            if (index !in s.nodes.indices) return@editCurve s
            val updated = s.nodes.toMutableList()
            updated[index] = transform(updated[index]).let { b ->
                b.copy(
                    frequency = b.frequency.coerceIn(20.0, 20_000.0),
                    gain = b.gain.coerceIn(-12.0, 12.0),
                    q = b.q.coerceIn(0.3, 10.0),
                )
            }
            s.copy(enabled = true, nodes = updated)
        }
    }

    fun addNode(frequency: Double, gain: Double): Int {
        var addedIndex = -1
        editCurve { s ->
            if (s.nodes.size >= MaxNodes) return@editCurve s
            val band = ParametricEQBand(
                frequency = frequency.coerceIn(20.0, 20_000.0),
                gain = gain.coerceIn(-12.0, 12.0),
                q = 1.41,
                filterType = FilterType.PK,
                enabled = true,
            )
            addedIndex = s.nodes.size
            s.copy(enabled = true, nodes = s.nodes + band)
        }
        return addedIndex
    }

    fun removeNode(index: Int) {
        editCurve { s ->
            if (s.nodes.size <= 1 || index !in s.nodes.indices) return@editCurve s
            s.copy(nodes = s.nodes.filterIndexed { i, _ -> i != index })
        }
    }

    fun setPreamp(db: Double) {
        updateEq { it.copy(preamp = db.coerceIn(-12.0, 6.0)) }
        saveIntoPreset()
    }

    fun setAutoPreamp(enabled: Boolean) {
        updateEq { it.copy(autoPreamp = enabled) }
    }

    fun savePreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val cur = _eq.value
        val preset = ShinyEqPreset(
            id = "user_${System.currentTimeMillis()}",
            name = clean,
            nodes = cur.nodes,
            preamp = cur.preamp,
        )
        _presets.update { it + preset }
        updateEq { it.copy(presetId = preset.id) }
    }

    fun renamePreset(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        _presets.update { list -> list.map { if (it.id == id) it.copy(name = clean) else it } }
        scheduleSave()
    }

    fun deletePreset(id: String) {
        _presets.update { list -> list.filterNot { it.id == id } }
        if (_eq.value.presetId == id) updateEq { it.copy(presetId = null) } else scheduleSave()
    }

    fun autoHeadroom(settings: ShinyEqSettings = _eq.value): Double = synchronized(headroomCurve) {
        val audible = settings.nodes.filter { it.isAudible() }
        if (audible.isEmpty()) return 0.0
        val response = headroomCurve.response(audible)
        var over = 0.0
        for (i in response.indices) over = max(over, response[i] - boostRoom[i])
        -over
    }

    fun design(settings: ShinyEqSettings): ParametricEQ? {
        if (!settings.enabled) return null
        val audible = settings.nodes.filter { it.isAudible() }
        val headroom = if (settings.autoPreamp) autoHeadroom(settings) else 0.0
        val totalPreamp = settings.preamp + headroom
        if (audible.isEmpty() && abs(totalPreamp) < 0.05) return null
        return ParametricEQ(preamp = totalPreamp, bands = audible)
    }

    private fun updateEq(transform: (ShinyEqSettings) -> ShinyEqSettings) {
        _eq.update(transform)
        push()
        scheduleSave()
    }

    private fun editCurve(transform: (ShinyEqSettings) -> ShinyEqSettings) {
        updateEq { s ->
            val next = transform(s)
            if (next == s) s
            else next.copy(presetId = s.presetId?.takeIf { id -> _presets.value.any { it.id == id } })
        }
        saveIntoPreset()
    }

    private fun saveIntoPreset() {
        val cur = _eq.value
        val id = cur.presetId ?: return
        _presets.update { list ->
            list.map { if (it.id == id) it.copy(nodes = cur.nodes, preamp = cur.preamp) else it }
        }
    }

    private fun push() {
        val cur = _eq.value
        val parametric = design(cur)
        SoundFxEngine.setEqActive(parametric != null)
        equalizerService.applyParametric(parametric)
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(300)
            prefs.edit {
                putString("eq", json.encodeToString(ShinyEqSettings.serializer(), _eq.value))
                putString("presets", json.encodeToString(ListSerializer(ShinyEqPreset.serializer()), _presets.value))
            }
        }
    }

    private inline fun <reified T> load(key: String): T? = prefs.getString(key, null)?.let { raw ->
        runCatching { json.decodeFromString<T>(raw) }
            .onFailure { Timber.tag(TAG).w(it, "Failed reading $key") }
            .getOrNull()
    }

    private fun migrateLegacy() {
        if (prefs.getBoolean("migrated_legacy_eq", false)) return
        runCatching {
            val active = legacyProfiles.getActiveProfile()
            if (prefs.getString("eq", null) == null && active != null && active.bands.isNotEmpty()) {
                val fixed = active.bands.mapIndexed { i, band ->
                    // Legacy UI divided slider value by 50; if all tiny values, preserve cleanly.
                    band
                }
                _eq.value = ShinyEqSettings(
                    enabled = active.bands.any { it.isAudible() },
                    nodes = fixed,
                    preamp = active.preamp,
                    presetId = null,
                )
            }
            val saved = legacyProfiles.getSortedProfiles().filter { it.isCustom && it.bands.isNotEmpty() }
            if (saved.isNotEmpty()) {
                _presets.update { existing ->
                    existing + saved.map { p -> ShinyEqPreset("legacy_${p.id}", p.name, p.bands, p.preamp) }
                }
            }
        }.onFailure { Timber.tag(TAG).w(it, "Legacy EQ migration skipped") }
        prefs.edit { putBoolean("migrated_legacy_eq", true) }
        scheduleSave()
    }

    companion object {
        const val MaxNodes = 16
        private const val PREFS_NAME = "shiny_audio_eq"
        private const val TAG = "ShinyEqStore"
    }
}
