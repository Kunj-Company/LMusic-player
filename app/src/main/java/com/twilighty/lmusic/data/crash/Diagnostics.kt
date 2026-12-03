package com.twilighty.lmusic.data.crash

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import com.twilighty.lmusic.BuildConfig
import com.twilighty.lmusic.data.equalizer.EqualizerController
import com.twilighty.lmusic.data.jiosaavn.JioSaavnRepository
import com.twilighty.lmusic.data.preferences.UserPreferencesRepository
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Technical facts for a bug report. No personal data: no account names, no file names, no
 * library contents. Feature flags are null when unknown (e.g. from the crash screen, which has
 * no DI).
 */
data class Diagnostics(
    val appVersionName: String,
    val appVersionCode: Long,
    val buildType: String,
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val abis: List<String>,
    val locale: String,
    val memory: String? = null,
    val storage: String? = null,
    val safeMode: Boolean = false,
    val equalizerOn: Boolean? = null,
    val crossfadeOn: Boolean? = null,
    val youTubeSignedIn: Boolean? = null,
    val jioSaavnSignedIn: Boolean? = null,
) {
    val appVersion: String get() = "$appVersionName ($appVersionCode)"
    val device: String get() = "$manufacturer $model, Android $androidRelease (API $sdkInt)"

    /** "key: value" lines, redacted. */
    fun toText(): String = Redactor.redact(
        buildString {
            appendLine("LMusic: $appVersion $buildType")
            appendLine("Device: $manufacturer $model")
            appendLine("Android: $androidRelease (API $sdkInt)")
            appendLine("ABI: ${abis.joinToString(", ").ifBlank { "unknown" }}")
            appendLine("Locale: $locale")
            memory?.let { appendLine("Memory: $it") }
            storage?.let { appendLine("Storage: $it") }
            if (safeMode) appendLine("Safe mode: on")
            equalizerOn?.let { appendLine("Equalizer: ${onOff(it)}") }
            crossfadeOn?.let { appendLine("Crossfade: ${onOff(it)}") }
            youTubeSignedIn?.let { appendLine("Signed in to YouTube Music: ${yesNo(it)}") }
            jioSaavnSignedIn?.let { appendLine("Signed in to JioSaavn: ${yesNo(it)}") }
        }.trimEnd()
    )

    private fun onOff(v: Boolean) = if (v) "on" else "off"
    private fun yesNo(v: Boolean) = if (v) "yes" else "no"

    companion object {
        /** What can be read without DI or I/O worth mentioning. Never throws. */
        fun basic(context: Context): Diagnostics {
            val app = context.applicationContext ?: context
            return Diagnostics(
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE.toLong(),
                buildType = BuildConfig.BUILD_TYPE,
                manufacturer = Build.MANUFACTURER.orEmpty(),
                model = Build.MODEL.orEmpty(),
                androidRelease = Build.VERSION.RELEASE.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                abis = runCatching { Build.SUPPORTED_ABIS.toList() }.getOrDefault(emptyList()),
                locale = runCatching { Locale.getDefault().toLanguageTag() }.getOrDefault("unknown"),
                memory = runCatching { memorySummary(app) }.getOrNull(),
                storage = runCatching { storageSummary(app) }.getOrNull(),
                safeMode = runCatching { SafeMode.isActive(app) }.getOrDefault(false),
            )
        }

        private fun memorySummary(context: Context): String? {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
            val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val rt = Runtime.getRuntime()
            val heapUsed = (rt.totalMemory() - rt.freeMemory()) / MB
            return "${info.availMem / MB} MB free of ${info.totalMem / MB} MB" +
                (if (info.lowMemory) " (low)" else "") +
                ", app heap $heapUsed/${rt.maxMemory() / MB} MB"
        }

        private fun storageSummary(context: Context): String {
            val stat = StatFs(context.filesDir.absolutePath)
            val free = stat.availableBytes / MB
            val total = stat.totalBytes / MB
            return "$free MB free of $total MB"
        }

        private const val MB = 1024L * 1024L
    }
}

/** Builds [Diagnostics] with the feature flags that matter for bug reports. */
@Singleton
class DiagnosticsCollector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val equalizerController: dagger.Lazy<EqualizerController>,
    private val youTubeMusicRepository: dagger.Lazy<YouTubeMusicRepository>,
    private val jioSaavnRepository: dagger.Lazy<JioSaavnRepository>,
) {
    /**
     * Call from the main thread (the lazy controllers are resolved there); the disk and system
     * reads switch to IO. Each flag that can't be read in time is left out.
     */
    suspend fun collect(): Diagnostics {
        val base = withContext(Dispatchers.IO) { Diagnostics.basic(context) }
        val crossfade = runCatching {
            withTimeoutOrNull(1_000L) { userPreferencesRepository.isCrossfadeEnabledFlow.first() }
        }.getOrNull()
        val eq = runCatching {
            val controller = equalizerController.get()
            if (controller.loaded.value) controller.state.value.enabled else null
        }.getOrNull()
        val yt = runCatching { youTubeMusicRepository.get().session.value.isLoggedIn }.getOrNull()
        val saavn = runCatching { jioSaavnRepository.get().session.value.isLoggedIn }.getOrNull()
        return base.copy(
            equalizerOn = eq,
            crossfadeOn = crossfade,
            youTubeSignedIn = yt,
            jioSaavnSignedIn = saavn,
        )
    }
}
