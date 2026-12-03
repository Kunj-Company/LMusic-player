package com.twilighty.lmusic.data.crash

import kotlinx.serialization.Serializable

/**
 * One distinct non-fatal problem the app noticed (an error log with an exception, a skipped
 * song, an uncaught coroutine exception). Repeats of the same problem only raise [count].
 * Every text field is already redacted when the entry is made.
 */
@Serializable
data class ProblemEntry(
    /** Dedupe key: exception class + top app frame. */
    val key: String,
    /** Where it happened, e.g. "Playback", a log tag or "Coroutine". */
    val area: String,
    /** Fully qualified exception class. */
    val type: String,
    val message: String = "",
    val frames: List<String> = emptyList(),
    val extra: Map<String, String> = emptyMap(),
    val appVersion: String = "",
    val count: Int = 1,
    val firstSeen: Long,
    val lastSeen: Long,
) {
    val shortType: String get() = type.substringAfterLast('.')

    /** One line for lists and reports. */
    fun summaryLine(): String = buildString {
        if (count > 1) append(count).append("× ")
        append(shortType)
        if (area.isNotBlank()) append(" in ").append(area)
        if (message.isNotBlank()) append(": ").append(message.take(160))
    }
}

/** The pure part of [ErrorReporter]: building entries from throwables and merging repeats. */
object ProblemLog {
    const val MAX_ENTRIES = 30
    private const val MAX_FRAMES = 6
    private const val MAX_MESSAGE = 300
    private const val MAX_EXTRA_VALUE = 120
    private const val MAX_AREA = 40

    /** An entry for [throwable], redacted. Never throws. */
    fun entryFor(
        throwable: Throwable,
        area: String,
        extra: Map<String, String> = emptyMap(),
        appVersion: String = "",
        now: Long = System.currentTimeMillis(),
        appPackage: String = CrashReport.APP_PACKAGE,
    ): ProblemEntry {
        val type = throwable.javaClass.name
        val frames = appFrames(throwable, appPackage)
        val root = rootCause(throwable)
        val message = buildString {
            append(throwable.message.orEmpty())
            if (root !== throwable) {
                if (isNotEmpty()) append(" ")
                append("(caused by ").append(root.javaClass.simpleName)
                root.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
                append(")")
            }
        }
        return ProblemEntry(
            key = keyFor(type, frames.firstOrNull()),
            area = Redactor.redact(area).take(MAX_AREA).ifBlank { "App" },
            type = type,
            message = Redactor.redact(message).take(MAX_MESSAGE),
            frames = frames.map { Redactor.redact(it) },
            extra = extra.entries.take(8).associate { (k, v) ->
                Redactor.redact(k).take(40) to Redactor.redact(v).take(MAX_EXTRA_VALUE)
            },
            appVersion = appVersion,
            firstSeen = now,
            lastSeen = now,
        )
    }

    fun keyFor(type: String, topFrame: String?): String = type + "|" + (topFrame ?: "")

    /**
     * [entries] with [entry] added: a repeat of a known problem raises its count and moves it to
     * the front, a new one is added at the front. Keeps the [max] most recently seen.
     */
    fun merge(entries: List<ProblemEntry>, entry: ProblemEntry, max: Int = MAX_ENTRIES): List<ProblemEntry> {
        val existing = entries.firstOrNull { it.key == entry.key }
        val merged = if (existing != null) {
            existing.copy(
                count = existing.count + entry.count,
                lastSeen = maxOf(existing.lastSeen, entry.lastSeen),
                firstSeen = minOf(existing.firstSeen, entry.firstSeen),
                message = entry.message.ifBlank { existing.message },
                area = entry.area,
                extra = entry.extra.ifEmpty { existing.extra },
                appVersion = entry.appVersion.ifBlank { existing.appVersion },
            )
        } else {
            entry
        }
        return (listOf(merged) + entries.filter { it.key != entry.key })
            .sortedByDescending { it.lastSeen }
            .take(max)
    }

    /** Up to [MAX_FRAMES] frames from the app's own code across the cause chain, else the top frames. */
    fun appFrames(throwable: Throwable, appPackage: String = CrashReport.APP_PACKAGE): List<String> {
        val chain = causeChain(throwable)
        val own = chain.asSequence()
            .flatMap { it.stackTrace.asSequence() }
            .filter { it.className.startsWith(appPackage) }
            .map { formatFrame(it, appPackage) }
            .distinct()
            .take(MAX_FRAMES)
            .toList()
        if (own.isNotEmpty()) return own
        return throwable.stackTrace.take(3).map { formatFrame(it, appPackage) }
    }

    private fun formatFrame(e: StackTraceElement, appPackage: String): String =
        "${e.className.removePrefix("$appPackage.")}.${e.methodName}(${e.fileName ?: "?"}:${e.lineNumber})"

    private fun causeChain(throwable: Throwable): List<Throwable> {
        val out = ArrayList<Throwable>(4)
        var next: Throwable? = throwable
        while (out.size < 8) {
            val current = next ?: break
            if (out.any { it === current }) break
            out += current
            next = current.cause
        }
        return out
    }

    private fun rootCause(throwable: Throwable): Throwable = causeChain(throwable).last()
}
