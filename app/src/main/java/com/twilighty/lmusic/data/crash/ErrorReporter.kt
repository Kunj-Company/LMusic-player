package com.twilighty.lmusic.data.crash

import android.content.Context
import android.util.Log
import com.twilighty.lmusic.BuildConfig
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Records non-fatal problems so a bug report can include them. Crashes are saved separately by
 * [com.twilighty.lmusic.utils.CrashHandler] / [CrashReportStore].
 *
 * Sources:
 * - `Timber.e(throwable, …)` / `Timber.wtf(throwable, …)` anywhere ([ErrorReportingTree], both builds)
 * - explicit calls: `ErrorReporter.report(e, "Playback", mapOf("scheme" to "ytmusic"))`
 * - uncaught exceptions in the app coroutine scope ([coroutineExceptionHandler])
 *
 * Keeps the last [ProblemLog.MAX_ENTRIES] distinct problems (deduped by exception class + top app
 * frame) in `filesDir/crash/problems.json`. Nothing is sent anywhere: the list is only read by the
 * "Report a problem" screen. Works without DI, never throws, and does its file I/O on its own
 * background thread.
 */
object ErrorReporter {
    private const val TAG = "ErrorReporter"
    private const val DIR = "crash"
    private const val FILE = "problems.json"
    private const val WRITE_DELAY_MS = 2_000L

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(ProblemEntry.serializer())
    private val lock = Any()

    @Volatile
    private var file: File? = null
    private val writeScheduled = AtomicBoolean(false)

    private val io: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "lmusic-error-reporter").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
        }
    }

    private val _problems = MutableStateFlow<List<ProblemEntry>>(emptyList())

    /** Most recently seen first. */
    val problems: StateFlow<List<ProblemEntry>> = _problems.asStateFlow()

    /** Reports uncaught coroutine exceptions as non-fatal problems instead of crashing. */
    val coroutineExceptionHandler: CoroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        runCatching { Log.e(TAG, "Uncaught coroutine exception", throwable) }
        report(throwable, "Coroutine")
    }

    private val appVersion: String
        get() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    /** Call once from Application.onCreate. Loads the saved list off the main thread. */
    fun init(context: Context) {
        try {
            val target = File(File(context.applicationContext.filesDir, DIR), FILE)
            file = target
            io.execute {
                try {
                    val saved = if (target.isFile) {
                        json.decodeFromString(serializer, target.readText(Charsets.UTF_8))
                    } else {
                        emptyList()
                    }
                    synchronized(lock) {
                        // Merge anything reported before the file was read.
                        var merged = saved.sortedByDescending { it.lastSeen }.take(ProblemLog.MAX_ENTRIES)
                        _problems.value.asReversed().forEach { merged = ProblemLog.merge(merged, it) }
                        val hadUnsaved = _problems.value.isNotEmpty()
                        _problems.value = merged
                        if (hadUnsaved) scheduleWrite()
                    }
                } catch (t: Throwable) {
                    runCatching { target.delete() } // unreadable (e.g. an older format): start over
                    Log.w(TAG, "Could not read saved problems: ${t.javaClass.simpleName}")
                }
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Records [throwable] as a non-fatal problem in [area] (e.g. "Playback"). [extra] values must
     * not hold personal data; they are redacted anyway. Safe from any thread. Never throws.
     */
    @JvmStatic
    @JvmOverloads
    fun report(throwable: Throwable, area: String = "App", extra: Map<String, String> = emptyMap()) {
        try {
            if (throwable is kotlinx.coroutines.CancellationException) return
            val entry = ProblemLog.entryFor(throwable, area, extra, appVersion)
            synchronized(lock) {
                _problems.value = ProblemLog.merge(_problems.value, entry)
            }
            scheduleWrite()
        } catch (_: Throwable) {
            // The reporter must never cause a problem of its own.
        }
    }

    /** Recent problems, most recent first. */
    fun recent(limit: Int = ProblemLog.MAX_ENTRIES): List<ProblemEntry> = _problems.value.take(limit)

    fun clear() {
        try {
            synchronized(lock) { _problems.value = emptyList() }
            scheduleWrite()
        } catch (_: Throwable) {
        }
    }

    private fun scheduleWrite() {
        if (file == null) return // written once init() runs and merges
        if (!writeScheduled.compareAndSet(false, true)) return
        try {
            io.schedule(Runnable {
                writeScheduled.set(false)
                write()
            }, WRITE_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
            writeScheduled.set(false)
        }
    }

    private fun write() {
        val target = file ?: return
        try {
            val text = json.encodeToString(serializer, _problems.value)
            val dir = target.parentFile
            if (dir != null && !dir.isDirectory) dir.mkdirs()
            val tmp = File(dir, "$FILE.tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not save problems: ${t.javaClass.simpleName}")
        }
    }
}

/**
 * Timber tree planted in every build: an ERROR / ASSERT log that carries a throwable is recorded
 * by [ErrorReporter] (area = the log tag). Logs without a throwable are ignored.
 */
object ErrorReportingTree : Timber.Tree() {
    override fun isLoggable(tag: String?, priority: Int): Boolean = priority >= Log.ERROR

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (t == null || priority < Log.ERROR) return
        // Timber appends the stack trace to the message: keep only the first line.
        val line = message.substringBefore('\n').trim().take(120)
        ErrorReporter.report(
            t,
            tag?.takeIf { it.isNotBlank() } ?: "Log",
            if (line.isNotEmpty()) mapOf("log" to line) else emptyMap(),
        )
    }
}
