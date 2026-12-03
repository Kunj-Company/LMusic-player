package com.twilighty.lmusic.presentation.haptics

import android.content.Context
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.twilighty.lmusic.data.preferences.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicReferenceArray
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * How much haptic feedback the app gives.
 *
 * - [OFF]: nothing.
 * - [SUBTLE]: lighter, only key moments (no taps, ticks or sheet feedback).
 * - [FULL]: crisp feedback everywhere (about 1.35x the old intensity).
 * - [STRONG]: the default for new installs. Punchy, richer multi-primitive patterns (about 1.7x).
 */
enum class HapticsLevel { OFF, SUBTLE, FULL, STRONG }

/** Semantic haptic events. Call sites say *what happened*, the engine decides how it feels. */
enum class HapticEvent {
    PlayPause,
    Skip,
    SeekTick,
    SeekEdge,
    ScrubStart,
    ScrubEnd,
    VolumeStep,
    ToggleOn,
    ToggleOff,
    LongPress,
    Like,
    Unlike,
    DragLift,
    DragSlot,
    DragDrop,
    SwipeThreshold,
    RefreshTrigger,
    Success,
    Error,
    Selection,
    SheetSnap,
    /** Very light tick for plain buttons. Full and Strong only. */
    Tap,
    /** A bottom sheet / dialog-like surface finished opening. Full and Strong only. */
    SheetOpen,
    /** A bottom sheet finished closing (dismissed or swiped away). Full and Strong only. */
    SheetClose,
    /** A pager settled on a new page (recap, onboarding, tabs). Full and Strong only. */
    PageChange,
    /** A short joyful pattern for milestones, achievements, the garden. */
    Celebration,
    /** A very soft double tick for timers (focus timer end / phase change). */
    Chime,
    /** A lub-dub "heartbeat" for double-tap like on artwork. */
    Heartbeat,
}

/**
 * The app-wide haptics API. Use [LocalLMusicHaptics] in Compose, or [LMusicHaptics.get] elsewhere.
 *
 * Pick the event that describes what happened:
 * - [playPause], [skip]: transport controls.
 * - [tap]: plain button / menu item taps (YuyuButton, YuyuIconButton already call it — don't double fire).
 * - [selection]: chips, segmented controls, tabs, list choices (YuyuChip, YuyuSegmented already call it).
 * - [toggle]/[toggleOn]/[toggleOff]: switches (YuyuSwitch already calls it).
 * - [success]: a confirm dialog's positive action, playlist created, saved. [successLight] for small
 *   positive actions such as "add to queue" / "play next".
 * - [error]: something failed / was rejected.
 * - [longPress]: long-press menus.
 * - [like] / [heartbeat]: favourite toggles; heartbeat for double-tap-to-like on artwork.
 * - [dragLift]/[dragSlot]/[dragDrop] (aliases [reorderPick]/[reorderDrop]): reorderable lists.
 * - [sheetOpen]/[sheetClose]/[sheetSnap]: bottom sheets. Prefer `HapticBottomSheetEffect(sheetState)`.
 * - [pageChange]: a pager settled on a new page.
 * - [celebration]: milestones, streaks, garden growth, recap reveals.
 * - [chime]: very soft, for timers (focus timer, sleep timer end).
 * - [seekTick], [seekEdge], [scrubStart], [scrubEnd], [volumeStep]: sliders.
 *
 * All calls are cheap, thread-safe, synchronous and rate limited; they never throw. Call them at the moment of
 * the touch or commit, *before* starting the action or its animation, so the feedback is not late.
 */
interface LMusicHaptics {
    fun perform(event: HapticEvent)

    fun playPause() = perform(HapticEvent.PlayPause)
    fun skip() = perform(HapticEvent.Skip)
    fun seekTick() = perform(HapticEvent.SeekTick)
    fun seekEdge() = perform(HapticEvent.SeekEdge)
    fun scrubStart() = perform(HapticEvent.ScrubStart)
    fun scrubEnd() = perform(HapticEvent.ScrubEnd)
    fun volumeStep() = perform(HapticEvent.VolumeStep)
    fun toggle(on: Boolean) = perform(if (on) HapticEvent.ToggleOn else HapticEvent.ToggleOff)
    fun toggleOn() = perform(HapticEvent.ToggleOn)
    fun toggleOff() = perform(HapticEvent.ToggleOff)
    fun longPress() = perform(HapticEvent.LongPress)
    fun like(liked: Boolean) = perform(if (liked) HapticEvent.Like else HapticEvent.Unlike)
    fun dragLift() = perform(HapticEvent.DragLift)
    fun dragSlot() = perform(HapticEvent.DragSlot)
    fun dragDrop() = perform(HapticEvent.DragDrop)
    fun swipeThreshold() = perform(HapticEvent.SwipeThreshold)
    fun refreshTrigger() = perform(HapticEvent.RefreshTrigger)
    fun success() = perform(HapticEvent.Success)
    /** A lighter positive confirmation (add to queue, play next). Same feel as a toggle-on. */
    fun successLight() = perform(HapticEvent.ToggleOn)
    fun error() = perform(HapticEvent.Error)
    fun selection() = perform(HapticEvent.Selection)
    fun sheetSnap() = perform(HapticEvent.SheetSnap)
    fun tap() = perform(HapticEvent.Tap)
    fun sheetOpen() = perform(HapticEvent.SheetOpen)
    fun sheetClose() = perform(HapticEvent.SheetClose)
    fun pageChange() = perform(HapticEvent.PageChange)
    /** Alias of [dragLift] for reorderable lists. */
    fun reorderPick() = perform(HapticEvent.DragLift)
    /** Alias of [dragDrop] for reorderable lists. */
    fun reorderDrop() = perform(HapticEvent.DragDrop)
    fun celebration() = perform(HapticEvent.Celebration)
    fun chime() = perform(HapticEvent.Chime)
    fun heartbeat() = perform(HapticEvent.Heartbeat)

    companion object {
        /** Non-Compose accessor (services, view models, receivers). No-op until the engine is created. */
        fun get(): LMusicHaptics = Delegating

        internal object Delegating : LMusicHaptics {
            override fun perform(event: HapticEvent) {
                LMusicHapticsEngine.instance?.perform(event)
            }
        }
    }
}

/** Provided at the root of MainActivity. Falls back to the singleton engine when not provided. */
val LocalLMusicHaptics = staticCompositionLocalOf<LMusicHaptics> { LMusicHaptics.get() }

/** Shorthand for `LocalLMusicHaptics.current`. */
val lmusicHaptics: LMusicHaptics
    @Composable
    @ReadOnlyComposable
    get() = LocalLMusicHaptics.current

// ---------------------------------------------------------------- Preferences

private val Context.hapticsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lmusic_haptics")

@Singleton
class HapticsPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val LEVEL = stringPreferencesKey("level")
        val SEEK_TICKS = booleanPreferencesKey("seek_ticks")
    }

    val level: Flow<HapticsLevel> = context.hapticsDataStore.data
        .map { prefs ->
            // No stored level = new install (or never changed) -> Strong. A stored "FULL" stays Full.
            prefs[Keys.LEVEL]?.let { raw -> HapticsLevel.entries.firstOrNull { it.name == raw } }
                ?: HapticsLevel.STRONG
        }
        .distinctUntilChanged()

    val seekTicks: Flow<Boolean> = context.hapticsDataStore.data
        .map { it[Keys.SEEK_TICKS] ?: true }
        .distinctUntilChanged()

    suspend fun setLevel(level: HapticsLevel) {
        context.hapticsDataStore.edit { it[Keys.LEVEL] = level.name }
    }

    suspend fun setSeekTicks(enabled: Boolean) {
        context.hapticsDataStore.edit { it[Keys.SEEK_TICKS] = enabled }
    }
}

// ---------------------------------------------------------------- Engine

/**
 * Central haptics engine.
 *
 * Every call is synchronous on the calling thread: the level and settings are read from in-memory
 * `StateFlow.value`s, the rate limiter only drops (never postpones), and the `VibrationEffect` for each
 * event and level is built once and reused, so [perform] is a table lookup plus `Vibrator.vibrate`.
 *
 * Order of preference for every event:
 * 1. `VibrationEffect.Composition` primitives, chosen per level ([HapticPatterns]). Every pattern starts with
 *    a crisp primitive and no delay. Primitives the device does not support are dropped (their delay is kept
 *    between the remaining ones) so a partly supported pattern still plays,
 * 2. a predefined effect (`EFFECT_TICK/CLICK/HEAVY_CLICK/DOUBLE_CLICK`; Strong uses HEAVY_CLICK for big events),
 * 3. `View.performHapticFeedback` with a matching constant on the attached root view.
 *
 * Vibrations use `USAGE_TOUCH`, so the system "Touch feedback" setting and intensity still apply.
 * Light ticks are rate limited so drags never turn into a buzz, and long patterns can't overlap themselves.
 */
@Singleton
class LMusicHapticsEngine @Inject constructor(
    @ApplicationContext context: Context,
    private val preferences: HapticsPreferences,
    private val userPreferencesRepository: UserPreferencesRepository,
) : LMusicHaptics {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val vibrator: Vibrator? = runCatching {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    }.getOrNull()?.takeIf { it.hasVibrator() }

    private val touchAttributes: VibrationAttributes =
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

    @Volatile
    private var viewRef: WeakReference<View>? = null

    /** Effective level: the legacy master switch (hapticsEnabled) wins when it is off. */
    val level: StateFlow<HapticsLevel> = combine(
        userPreferencesRepository.hapticsEnabledFlow,
        preferences.level
    ) { enabled, level -> if (!enabled) HapticsLevel.OFF else level }
        .stateIn(scope, SharingStarted.Eagerly, HapticsLevel.STRONG)

    val seekTicksEnabled: StateFlow<Boolean> = preferences.seekTicks
        .stateIn(scope, SharingStarted.Eagerly, true)

    private val rateLimiter = HapticRateLimiter { SystemClock.uptimeMillis() }

    private val eventCount = HapticEvent.entries.size

    /**
     * One slot per (level, event): the ready-to-play [VibrationEffect], or [NO_EFFECT] when the vibrator can
     * play neither primitives nor a predefined effect for it. Filled off the main thread at start-up; a slot
     * that is still empty is built on first use.
     */
    private val effects = AtomicReferenceArray<Any?>(HapticsLevel.entries.size * eventCount)

    /** Which composition primitives the vibrator supports. Asked once, in one call. */
    private val primitiveSupport: Map<Int, Boolean> by lazy {
        val vib = vibrator ?: return@lazy emptyMap()
        val ids = HapticEvent.entries
            .flatMap { event -> HapticPatterns.base(event) + HapticPatterns.strong(event).orEmpty() }
            .map { it.id }
            .distinct()
            .toIntArray()
        runCatching {
            val supported = vib.arePrimitivesSupported(*ids)
            ids.indices.associate { ids[it] to supported[it] }
        }.getOrDefault(emptyMap())
    }

    /** Which predefined effects the vibrator supports. Asked once, in one call. */
    private val predefinedSupport: Map<Int, Boolean> by lazy {
        val vib = vibrator ?: return@lazy emptyMap()
        val ids = intArrayOf(
            VibrationEffect.EFFECT_TICK,
            VibrationEffect.EFFECT_CLICK,
            VibrationEffect.EFFECT_HEAVY_CLICK,
            VibrationEffect.EFFECT_DOUBLE_CLICK
        )
        runCatching {
            val supported = vib.areEffectsSupported(*ids)
            // "Unknown" still plays (the system falls back to its own waveform); only a clear "no" is skipped.
            ids.indices.associate { ids[it] to (supported[it] != Vibrator.VIBRATION_EFFECT_SUPPORT_NO) }
        }.getOrDefault(emptyMap())
    }

    init {
        instance = this
        // Build every effect ahead of the first touch, off the main thread.
        scope.launch {
            runCatching {
                for (level in HapticsLevel.entries) {
                    if (level == HapticsLevel.OFF) continue
                    for (event in HapticEvent.entries) effectFor(event, level)
                }
            }
        }
    }

    fun attachView(view: View) {
        viewRef = WeakReference(view)
    }

    fun setLevel(newLevel: HapticsLevel) {
        scope.launch {
            if (newLevel != HapticsLevel.OFF) preferences.setLevel(newLevel)
            userPreferencesRepository.setHapticsEnabled(newLevel != HapticsLevel.OFF)
        }
    }

    fun setSeekTicks(enabled: Boolean) {
        scope.launch { preferences.setSeekTicks(enabled) }
    }

    /**
     * Plays [event] at an explicit [previewLevel], ignoring the saved level and rate limits.
     * Used by the settings screen so a level change is felt at the NEW level straight away.
     */
    fun preview(previewLevel: HapticsLevel, event: HapticEvent = HapticEvent.ToggleOn) {
        if (previewLevel == HapticsLevel.OFF) {
            runCatching { vibrator?.cancel() }
            return
        }
        play(event, previewLevel)
    }

    override fun perform(event: HapticEvent) {
        val currentLevel = level.value
        if (currentLevel == HapticsLevel.OFF) return
        if (!isAllowed(event, currentLevel)) return
        if (!rateLimiter.tryAcquire(event)) return
        play(event, currentLevel)
    }

    private fun play(event: HapticEvent, level: HapticsLevel) {
        try {
            val vib = vibrator
            val effect = if (vib != null) effectFor(event, level) else null
            if (vib != null && effect != null) {
                vib.vibrate(effect, touchAttributes)
            } else {
                playViewFallback(event)
            }
        } catch (_: Throwable) {
            // Haptics must never crash the app.
        }
    }

    private fun isAllowed(event: HapticEvent, level: HapticsLevel): Boolean {
        val rich = level == HapticsLevel.FULL || level == HapticsLevel.STRONG
        return when (event) {
            HapticEvent.SeekTick -> rich && seekTicksEnabled.value
            HapticEvent.Tap, HapticEvent.SheetSnap, HapticEvent.DragSlot, HapticEvent.VolumeStep,
            HapticEvent.SheetOpen, HapticEvent.SheetClose, HapticEvent.PageChange -> rich
            else -> true
        }
    }

    /** The prebuilt effect for [event] at [level], or null when only the view fallback can play it. */
    private fun effectFor(event: HapticEvent, level: HapticsLevel): VibrationEffect? {
        val slot = level.ordinal * eventCount + event.ordinal
        val cached = effects.get(slot)
        if (cached != null) return cached as? VibrationEffect
        // Two threads may build the same slot once at start-up; both results are identical.
        val built: Any = buildComposition(event, level) ?: buildPredefined(event, level) ?: NO_EFFECT
        effects.compareAndSet(slot, null, built)
        return effects.get(slot) as? VibrationEffect
    }

    private fun buildComposition(event: HapticEvent, level: HapticsLevel): VibrationEffect? {
        if (vibrator == null) return null
        val support = primitiveSupport
        val composition = VibrationEffect.startComposition()
        var carriedDelay = 0
        var added = 0
        HapticPatterns.primitivesFor(event, level).forEach { p ->
            if (support[p.id] == true) {
                // Never start with a pause: a leading delay is pure latency.
                val delay = if (added == 0) 0 else p.delayMs + carriedDelay
                composition.addPrimitive(p.id, p.scale, delay)
                carriedDelay = 0
                added++
            } else {
                carriedDelay += p.delayMs
            }
        }
        return if (added == 0) null else composition.compose()
    }

    private fun predefinedFor(event: HapticEvent, level: HapticsLevel): Int {
        val strong = level == HapticsLevel.STRONG
        return when (event) {
            HapticEvent.SeekTick, HapticEvent.VolumeStep, HapticEvent.DragSlot, HapticEvent.Selection,
            HapticEvent.SheetSnap, HapticEvent.Tap, HapticEvent.ScrubStart, HapticEvent.ToggleOff,
            HapticEvent.Unlike, HapticEvent.PageChange, HapticEvent.Chime, HapticEvent.SheetClose ->
                VibrationEffect.EFFECT_TICK
            HapticEvent.LongPress, HapticEvent.SeekEdge -> VibrationEffect.EFFECT_HEAVY_CLICK
            HapticEvent.Like, HapticEvent.Success, HapticEvent.Error, HapticEvent.Celebration,
            HapticEvent.Heartbeat -> VibrationEffect.EFFECT_DOUBLE_CLICK
            else -> if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
        }
    }

    private fun buildPredefined(event: HapticEvent, level: HapticsLevel): VibrationEffect? {
        if (vibrator == null) return null
        val effect = predefinedFor(event, level)
        if (predefinedSupport[effect] == false) return null
        return VibrationEffect.createPredefined(effect)
    }

    private fun viewConstantFor(event: HapticEvent): Int = when (event) {
        HapticEvent.SeekTick, HapticEvent.VolumeStep, HapticEvent.Tap, HapticEvent.Chime ->
            HapticFeedbackConstants.CLOCK_TICK
        HapticEvent.Selection, HapticEvent.DragSlot, HapticEvent.SheetSnap, HapticEvent.PageChange ->
            HapticFeedbackConstants.SEGMENT_TICK
        HapticEvent.ToggleOn, HapticEvent.Like, HapticEvent.Heartbeat -> HapticFeedbackConstants.TOGGLE_ON
        HapticEvent.ToggleOff, HapticEvent.Unlike -> HapticFeedbackConstants.TOGGLE_OFF
        HapticEvent.ScrubStart, HapticEvent.DragLift, HapticEvent.SheetOpen -> HapticFeedbackConstants.GESTURE_START
        HapticEvent.ScrubEnd, HapticEvent.DragDrop, HapticEvent.SheetClose -> HapticFeedbackConstants.GESTURE_END
        HapticEvent.Success, HapticEvent.RefreshTrigger, HapticEvent.SwipeThreshold,
        HapticEvent.Celebration -> HapticFeedbackConstants.CONFIRM
        HapticEvent.Error -> HapticFeedbackConstants.REJECT
        HapticEvent.LongPress, HapticEvent.SeekEdge -> HapticFeedbackConstants.LONG_PRESS
        HapticEvent.PlayPause, HapticEvent.Skip -> HapticFeedbackConstants.CONTEXT_CLICK
    }

    /** Last resort only (no usable vibrator effect). A view must be touched on the main thread. */
    private fun playViewFallback(event: HapticEvent) {
        val view = viewRef?.get() ?: return
        val constant = viewConstantFor(event)
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            view.performHapticFeedback(constant)
        } else {
            view.post { view.performHapticFeedback(constant) }
        }
    }

    companion object {
        /** Marks a slot as "built, nothing playable" so it is not rebuilt on every call. */
        private val NO_EFFECT = Any()

        @Volatile
        internal var instance: LMusicHapticsEngine? = null
            private set

        /** The engine once Hilt has created it, else null. */
        fun current(): LMusicHapticsEngine? = instance
    }
}

/** Same DataStore for the backup module (data/backup/module/FeatureDataStores.kt). */
internal val Context.backupHapticsDataStore: DataStore<Preferences> get() = hapticsDataStore
