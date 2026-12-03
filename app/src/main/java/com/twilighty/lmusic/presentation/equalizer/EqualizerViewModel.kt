package com.twilighty.lmusic.presentation.equalizer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.data.dsp.ApoEq
import com.twilighty.lmusic.data.dsp.ApoImport
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.data.dsp.EqPresets
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.EqResponse
import com.twilighty.lmusic.data.dsp.OutputRoute
import com.twilighty.lmusic.data.dsp.audibleBands
import com.twilighty.lmusic.data.dsp.effectivePreampDb
import com.twilighty.lmusic.data.equalizer.EqualizerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/** Everything the equalizer screen shows. */
data class EqualizerUiState(
    /** False until the saved state has been read; the screen shows a placeholder until then. */
    val loaded: Boolean = false,
    val enabled: Boolean = false,
    val perOutput: Boolean = false,
    val profile: EqProfile = EqProfile(),
    val route: OutputRoute = OutputRoute.SPEAKER,
    val sampleRate: Int = EqLimits.DEFAULT_SAMPLE_RATE,
    val unavailable: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** Summed response of the audible bands, preamp not included. */
    val curve: EqCurve = EqCurve.EMPTY,
    /** The preamp in use: worked out from the curve, or the manual value. */
    val effectivePreampDb: Float = 0f,
    /** Built-in presets, then the user's. */
    val presets: List<EqPreset> = emptyList(),
    /** The preset the curve came from, or null for "Custom". */
    val selectedPreset: EqPreset? = null,
)

/** One-shot messages for the snackbar. */
sealed interface EqualizerEvent {
    data class ImportSucceeded(val presetName: String, val skippedLines: Int) : EqualizerEvent
    data class ImportFailed(val reason: String?) : EqualizerEvent
    data class PresetSaved(val presetName: String) : EqualizerEvent
    data object Exported : EqualizerEvent
    data object ExportFailed : EqualizerEvent
}

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    private val controller: EqualizerController,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val curveFrequencies = EqResponse.logFrequencies(CURVE_POINTS)

    private class Derived(
        val profile: EqProfile,
        val sampleRate: Int,
        val curve: EqCurve,
        val preampDb: Float,
    )

    // The curve only depends on the profile and the sample rate, so undo/route/etc. changes reuse it.
    @Volatile
    private var lastDerived: Derived? = null

    private data class Playback(val route: OutputRoute, val sampleRate: Int, val unavailable: Boolean)

    val uiState: StateFlow<EqualizerUiState> = combine(
        controller.state,
        controller.profile,
        controller.loaded,
        combine(controller.route, controller.sampleRate, controller.unavailable) { route, rate, unavailable ->
            Playback(route, rate, unavailable)
        },
        combine(controller.canUndo, controller.canRedo) { undo, redo -> undo to redo },
    ) { state, profile, loaded, playback, history ->
        val derived = derive(profile, playback.sampleRate)
        EqualizerUiState(
            loaded = loaded,
            enabled = state.enabled,
            perOutput = state.perOutput,
            profile = profile,
            route = playback.route,
            sampleRate = playback.sampleRate,
            unavailable = playback.unavailable,
            canUndo = history.first,
            canRedo = history.second,
            curve = derived.curve,
            effectivePreampDb = derived.preampDb,
            presets = EqPresets.builtIn + state.userPresets,
            selectedPreset = EqPresets.find(profile.presetId, state.userPresets),
        )
    }
        // The curve maths runs off the main thread; drags stay smooth with 31 bands.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EqualizerUiState())

    // How the screen is laid out on this device. Not part of the equalizer state, so it is not backed up.
    private val uiPrefs = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    private val _graphCollapsed = MutableStateFlow(uiPrefs.getBoolean(KEY_GRAPH_COLLAPSED, false))

    /** True when the graph card is folded to its compact strip. */
    val graphCollapsed: StateFlow<Boolean> = _graphCollapsed.asStateFlow()

    private val eventChannel = Channel<EqualizerEvent>(Channel.BUFFERED)
    val events: Flow<EqualizerEvent> = eventChannel.receiveAsFlow()

    private fun derive(profile: EqProfile, sampleRate: Int): Derived {
        lastDerived?.let { if (it.sampleRate == sampleRate && it.profile == profile) return it }
        val gains = EqResponse.curveDb(profile.audibleBands(), curveFrequencies, sampleRate)
        return Derived(
            profile = profile,
            sampleRate = sampleRate,
            curve = EqCurve(curveFrequencies, gains),
            preampDb = profile.effectivePreampDb(sampleRate),
        ).also { lastDerived = it }
    }

    fun setEnabled(enabled: Boolean) = controller.setEnabled(enabled)
    fun setPerOutput(enabled: Boolean) = controller.setPerOutput(enabled)

    /** Live edit while a finger is down. Follow with [commit] when the gesture ends. */
    fun update(transform: (EqProfile) -> EqProfile) = controller.updateProfile(transform)
    fun commit() = controller.commitEdit()

    /** A whole edit in one step, for taps. */
    fun edit(transform: (EqProfile) -> EqProfile) = controller.editProfile(transform)

    fun undo() = controller.undo()
    fun redo() = controller.redo()
    fun reset() = controller.resetProfile()

    fun applyPreset(preset: EqPreset) = controller.applyPreset(preset)
    fun renamePreset(id: String, name: String) = controller.renameUserPreset(id, name.trim())
    fun deletePreset(id: String) = controller.deleteUserPreset(id)

    fun savePreset(name: String) {
        val preset = controller.saveUserPreset(name.trim())
        eventChannel.trySend(EqualizerEvent.PresetSaved(preset.name))
    }

    fun setCompare(bypass: Boolean) = controller.setCompareBypass(bypass)

    fun setGraphCollapsed(collapsed: Boolean) {
        _graphCollapsed.value = collapsed
        uiPrefs.edit().putBoolean(KEY_GRAPH_COLLAPSED, collapsed).apply()
    }

    /** Imports an EqualizerAPO / AutoEq file the user picked. */
    fun importFromUri(uri: Uri, fallbackName: String) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { runCatching { readTextFile(uri) }.getOrNull() }
            if (file == null) {
                eventChannel.send(EqualizerEvent.ImportFailed(null))
            } else {
                import(file.second, file.first ?: fallbackName)
            }
        }
    }

    /** Imports EqualizerAPO / AutoEq text, e.g. from the clipboard. */
    fun importText(text: String, name: String) {
        viewModelScope.launch { import(text, name) }
    }

    private suspend fun import(text: String, name: String) {
        val userPresets = controller.state.value.userPresets
        val presetName = uniqueName(name.trim().ifEmpty { "EQ" }, userPresets.map { it.name })
        var skippedLines = 0
        var failure: String? = null
        val preset = withContext(Dispatchers.Default) {
            when (val parsed = ApoEq.parse(text)) {
                is ApoImport.Failed -> {
                    failure = parsed.reason
                    null
                }
                is ApoImport.Parametric -> {
                    skippedLines = parsed.skippedLines
                    ApoEq.toPreset(parsed, newPresetId(), presetName)
                }
                is ApoImport.Graphic -> ApoEq.toPreset(parsed, newPresetId(), presetName)
            }
        }
        if (preset == null) {
            eventChannel.send(EqualizerEvent.ImportFailed(failure))
            return
        }
        controller.addUserPreset(preset)
        controller.applyPreset(preset)
        eventChannel.send(EqualizerEvent.ImportSucceeded(preset.name, skippedLines))
    }

    /** Writes the current profile as EqualizerAPO text to a file the user picked. */
    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val text = ApoEq.export(controller.profile.value)
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openOutputStream(uri) ?: error("No stream for $uri")
                    stream.use { it.write(text.toByteArray()) }
                }.isSuccess
            }
            eventChannel.send(if (written) EqualizerEvent.Exported else EqualizerEvent.ExportFailed)
        }
    }

    /** File name without its extension (or null) and the text, capped so a wrong pick cannot fill memory. */
    private fun readTextFile(uri: Uri): Pair<String?, String> {
        val resolver = context.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
        val stream = resolver.openInputStream(uri) ?: error("No stream for $uri")
        val text = stream.bufferedReader().use { reader ->
            val buffer = CharArray(MAX_IMPORT_CHARS)
            var length = 0
            while (length < buffer.size) {
                val read = reader.read(buffer, length, buffer.size - length)
                if (read < 0) break
                length += read
            }
            String(buffer, 0, length)
        }
        val name = displayName?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
        return name to text
    }

    override fun onCleared() {
        // Never leave the sound bypassed because the screen went away mid-press.
        controller.setCompareBypass(false)
    }

    private fun newPresetId(): String = "user_${UUID.randomUUID()}"

    private fun uniqueName(name: String, taken: List<String>): String {
        if (taken.none { it.equals(name, ignoreCase = true) }) return name
        var n = 2
        while (taken.any { it.equals("$name ($n)", ignoreCase = true) }) n++
        return "$name ($n)"
    }

    private companion object {
        const val CURVE_POINTS = 160
        const val MAX_IMPORT_CHARS = 256 * 1024
        const val UI_PREFS = "lmusic_equalizer_ui"
        const val KEY_GRAPH_COLLAPSED = "graph_collapsed"
    }
}
