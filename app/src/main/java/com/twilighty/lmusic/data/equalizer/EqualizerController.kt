package com.twilighty.lmusic.data.equalizer

import com.twilighty.lmusic.data.dsp.DspConfig
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.data.dsp.EqPresets
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.EqualizerState
import com.twilighty.lmusic.data.dsp.OutputRoute
import com.twilighty.lmusic.data.dsp.normalized
import com.twilighty.lmusic.data.dsp.toDspConfig
import com.twilighty.lmusic.data.dsp.toPreset
import com.twilighty.lmusic.data.dsp.withPreset
import com.twilighty.lmusic.data.service.player.DspConfigSource
import com.twilighty.lmusic.presentation.viewmodel.CastStateHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The equalizer's state and the only way to change it. The UI edits profiles here; each player's
 * [com.twilighty.lmusic.data.service.player.LMusicDspProcessor] listens for [dspConfig].
 *
 * Call from the main thread ([reportSampleRate] and the listener methods excepted). Nothing is
 * changed until the saved state has loaded ([loaded]); edits before that are ignored.
 */
@Singleton
class EqualizerController internal constructor(
    private val store: EqualizerStateStore,
    routes: StateFlow<OutputRoute>,
    /** True while audio plays on a Cast device, where these processors do not run. */
    casting: StateFlow<Boolean>,
    private val scope: CoroutineScope,
) : DspConfigSource {

    @Inject
    constructor(
        store: EqualizerStore,
        routeMonitor: OutputRouteMonitor,
        castStateHolder: CastStateHolder,
    ) : this(
        store = store,
        routes = routeMonitor.route,
        casting = castStateHolder.isRemotePlaybackActive,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    )

    private val _state = MutableStateFlow(EqualizerState())
    /** Persisted state. Loaded asynchronously at start; [loaded] turns true once it is real. */
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _route = MutableStateFlow(routes.value)
    /** The output audio is playing to right now. */
    val route: StateFlow<OutputRoute> = _route.asStateFlow()

    private val _profile = MutableStateFlow(EqProfile().normalized())
    /** The profile in use: the route's profile when state.perOutput, else state.defaultProfile. */
    val profile: StateFlow<EqProfile> = _profile.asStateFlow()

    private val _dspConfig = MutableStateFlow(DspConfig.BYPASS)
    /** What the audio processors should run right now (BYPASS when disabled or compare is held). */
    val dspConfig: StateFlow<DspConfig> = _dspConfig.asStateFlow()

    private val _sampleRate = MutableStateFlow(EqLimits.DEFAULT_SAMPLE_RATE)
    /** Sample rate of the stream being played, or EqLimits.DEFAULT_SAMPLE_RATE. */
    val sampleRate: StateFlow<Int> = _sampleRate.asStateFlow()

    /** True while audio is going somewhere the equalizer cannot reach (casting). */
    val unavailable: StateFlow<Boolean> = casting

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    // Undo history of the profile in use. [committed] is that profile as of the last commit.
    private val undoStack = ArrayDeque<EqProfile>()
    private val redoStack = ArrayDeque<EqProfile>()
    private var committed: EqProfile = _profile.value

    private var compareBypass = false
    private val dspListeners = CopyOnWriteArrayList<(DspConfig) -> Unit>()

    // One writer that always saves the latest state, so saves cannot land out of order.
    private val saveRequests = Channel<Unit>(Channel.CONFLATED)
    private var debounceJob: Job? = null

    init {
        scope.launch {
            for (request in saveRequests) {
                try {
                    store.save(_state.value)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Keep running on the in-memory state; the next change tries again.
                }
            }
        }
        scope.launch {
            val saved = try {
                store.load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EqualizerState()
            }
            _state.value = sanitized(saved)
            _loaded.value = true
            clearHistory()
            publish()
        }
        scope.launch {
            routes.collect { newRoute ->
                if (newRoute != _route.value) {
                    // Another output has its own profile and its own history.
                    _route.value = newRoute
                    clearHistory()
                    publish()
                }
            }
        }
        scope.launch { casting.collect { publish() } }
    }

    /** Suspends until the saved state has loaded. */
    suspend fun awaitLoaded() {
        loaded.first { it }
    }

    fun setEnabled(enabled: Boolean) {
        if (!_loaded.value || _state.value.enabled == enabled) return
        _state.value = _state.value.copy(enabled = enabled)
        publish()
        saveNow()
    }

    fun setPerOutput(enabled: Boolean) {
        if (!_loaded.value || _state.value.perOutput == enabled) return
        _state.value = _state.value.copy(perOutput = enabled)
        clearHistory()
        publish()
        saveNow()
    }

    /** Live edit (slider drag). Applies at once, saves debounced, does NOT add an undo step. Result is normalized(). */
    fun updateProfile(transform: (EqProfile) -> EqProfile) {
        if (applyEdit(transform, clearPresetWhenCurveChanges = true)) saveSoon()
    }

    /** End of a gesture: makes everything since the last commit one undo step. */
    fun commitEdit() {
        if (!_loaded.value) return
        val changed = commitPending()
        if (changed) publish()
        if (changed || debounceJob?.isActive == true) saveNow()
    }

    /** updateProfile + commitEdit, for taps. */
    fun editProfile(transform: (EqProfile) -> EqProfile) {
        updateProfile(transform)
        commitEdit()
    }

    fun undo() {
        if (!_loaded.value) return
        commitPending()
        val previous = undoStack.removeLastOrNull()
        if (previous != null) {
            redoStack.addLast(committed)
            writeProfile(previous)
            committed = previous
        }
        publish()
        saveNow()
    }

    fun redo() {
        if (!_loaded.value) return
        // An uncommitted edit becomes a step of its own, which drops anything left to redo.
        commitPending()
        val next = redoStack.removeLastOrNull()
        if (next != null) {
            undoStack.addLast(committed)
            writeProfile(next)
            committed = next
        }
        publish()
        saveNow()
    }

    /** Back to a flat default profile (one undo step). The editing mode and layout are kept. */
    fun resetProfile() {
        applyEdit({ EqProfile(mode = it.mode, graphicLayout = it.graphicLayout) }, clearPresetWhenCurveChanges = false)
        commitEdit()
    }

    /** One undo step. */
    fun applyPreset(preset: EqPreset) {
        applyEdit({ it.withPreset(preset) }, clearPresetWhenCurveChanges = false)
        commitEdit()
    }

    /**
     * Saves the current profile as a user preset. A user preset with the same name
     * (case-insensitive) is replaced and keeps its id; the profile's presetId becomes that id.
     */
    fun saveUserPreset(name: String): EqPreset {
        val cleanName = name.trim()
        val existing = _state.value.userPresets.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        val id = existing?.id ?: LegacyEqualizerMigration.newUserPresetId()
        val preset = _profile.value.toPreset(id, cleanName).copy(id = id, name = cleanName, builtIn = false)
        if (!_loaded.value) return preset

        commitPending()
        val current = _state.value
        val presets = if (existing != null) {
            current.userPresets.map { if (it.id == id) preset else it }
        } else {
            current.userPresets + preset
        }
        _state.value = current.copy(userPresets = presets)
        // Naming the curve is not an edit, so it is not an undo step.
        val named = _profile.value.copy(presetId = id)
        writeProfile(named)
        committed = named
        publish()
        saveNow()
        return preset
    }

    /** Adds a ready-made preset, e.g. an import. An id that is already taken is replaced by a new one. */
    fun addUserPreset(preset: EqPreset) {
        if (!_loaded.value) return
        val current = _state.value
        val taken = preset.id.isBlank() ||
            current.userPresets.any { it.id == preset.id } ||
            EqPresets.builtIn.any { it.id == preset.id }
        val added = preset.copy(
            id = if (taken) LegacyEqualizerMigration.newUserPresetId() else preset.id,
            builtIn = false,
        )
        _state.value = current.copy(userPresets = current.userPresets + added)
        saveNow()
    }

    fun renameUserPreset(id: String, name: String) {
        val cleanName = name.trim()
        if (!_loaded.value || cleanName.isEmpty()) return
        val current = _state.value
        if (current.userPresets.none { it.id == id }) return
        _state.value = current.copy(
            userPresets = current.userPresets.map { if (it.id == id) it.copy(name = cleanName) else it }
        )
        saveNow()
    }

    fun deleteUserPreset(id: String) {
        if (!_loaded.value) return
        val current = _state.value
        if (current.userPresets.none { it.id == id }) return
        // Profiles that came from it keep their curve and become "Custom".
        _state.value = current.copy(
            userPresets = current.userPresets.filterNot { it.id == id },
            defaultProfile = current.defaultProfile.withoutPreset(id),
            routeProfiles = current.routeProfiles.mapValues { it.value.withoutPreset(id) },
        )
        committed = committed.withoutPreset(id)
        publish()
        saveNow()
    }

    /** Hold-to-compare: true plays the unprocessed sound. Not persisted. */
    fun setCompareBypass(bypass: Boolean) {
        if (compareBypass == bypass) return
        compareBypass = bypass
        publish()
    }

    /** Replaces everything with [restored] (backup restore). Clears the undo history. */
    fun replaceState(restored: EqualizerState) {
        if (!_loaded.value) return
        _state.value = sanitized(restored)
        clearHistory()
        publish()
        saveNow()
    }

    override fun addDspListener(listener: (DspConfig) -> Unit) {
        dspListeners.add(listener)
        listener(_dspConfig.value)
    }

    override fun removeDspListener(listener: (DspConfig) -> Unit) {
        dspListeners.remove(listener)
    }

    override fun reportSampleRate(sampleRate: Int) {
        if (sampleRate > 0) _sampleRate.value = sampleRate
    }

    /** Applies [transform] to the profile in use. Returns whether anything changed. */
    private fun applyEdit(
        transform: (EqProfile) -> EqProfile,
        clearPresetWhenCurveChanges: Boolean,
    ): Boolean {
        if (!_loaded.value) return false
        val before = _profile.value
        var after = transform(before).normalized()
        // A hand-edited curve is no longer the preset it started from. Edits that set presetId
        // themselves, and moving the same curve to another layout, are left alone.
        if (clearPresetWhenCurveChanges &&
            after.presetId != null && after.presetId == before.presetId &&
            curveChanged(before, after)
        ) {
            after = after.copy(presetId = null)
        }
        if (after == before) return false
        writeProfile(after)
        publish()
        return true
    }

    private fun curveChanged(before: EqProfile, after: EqProfile): Boolean =
        (before.graphicLayout == after.graphicLayout && before.graphicGains != after.graphicGains) ||
            before.parametricBands != after.parametricBands

    private fun EqProfile.withoutPreset(id: String): EqProfile =
        if (presetId == id) copy(presetId = null) else this

    private fun profileFor(state: EqualizerState): EqProfile =
        if (state.perOutput) state.routeProfiles[_route.value.key] ?: state.defaultProfile else state.defaultProfile

    /** With per-output on, the first write for a route is what copies the default into it. */
    private fun writeProfile(profile: EqProfile) {
        val current = _state.value
        _state.value = if (current.perOutput) {
            current.copy(routeProfiles = current.routeProfiles + (_route.value.key to profile))
        } else {
            current.copy(defaultProfile = profile)
        }
    }

    /** Turns edits since the last commit into one undo step. Returns whether there were any. */
    private fun commitPending(): Boolean {
        val now = profileFor(_state.value)
        if (now == committed) return false
        undoStack.addLast(committed)
        if (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
        redoStack.clear()
        committed = now
        return true
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        committed = profileFor(_state.value)
    }

    /** Recomputes everything derived from the state. Call after every change. */
    private fun publish() {
        val state = _state.value
        val profile = profileFor(state)
        _profile.value = profile
        _canUndo.value = undoStack.isNotEmpty() || profile != committed
        _canRedo.value = redoStack.isNotEmpty() && profile == committed

        val active = _loaded.value && state.enabled && !compareBypass && !unavailable.value
        val config = if (active) profile.toDspConfig(active = true) else DspConfig.BYPASS
        if (config != _dspConfig.value) {
            _dspConfig.value = config
            dspListeners.forEach { it(config) }
        }
    }

    private fun sanitized(state: EqualizerState): EqualizerState = state.copy(
        defaultProfile = state.defaultProfile.normalized(),
        routeProfiles = state.routeProfiles.mapValues { it.value.normalized() },
        userPresets = state.userPresets.map { if (it.builtIn) it.copy(builtIn = false) else it },
    )

    private fun saveSoon() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(SAVE_DEBOUNCE_MS)
            saveRequests.trySend(Unit)
        }
    }

    private fun saveNow() {
        debounceJob?.cancel()
        debounceJob = null
        saveRequests.trySend(Unit)
    }

    private companion object {
        const val MAX_UNDO_STEPS = 50
        const val SAVE_DEBOUNCE_MS = 300L
    }
}
