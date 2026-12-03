package com.twilighty.lmusic.data.crossfade

import android.content.Context
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import androidx.media3.common.MediaItem
import com.twilighty.lmusic.utils.MediaItemBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Smart crossfade for songs that are files on the phone. It learns each song's intro and ending
 * once ([EdgeDecoder] + [EdgeAnalyzer], remembered in [SongEdgeStore]) and plans every
 * transition from what it knows about the two songs ([CrossfadePlanner]). Streamed songs, and
 * files that cannot be analysed, keep the fixed crossfade.
 */
@Singleton
class SmartCrossfade @Inject constructor(
    @param:ApplicationContext private val context: Context,
    preferences: SmartCrossfadePreferences,
) {
    /** The Smart crossfade switch. */
    val enabled: Flow<Boolean> = preferences.enabled

    /** A queue item that is a file on the phone. */
    class Track internal constructor(
        val mediaId: String,
        internal val path: String?,
        internal val uriSource: String?,
        val durationHintMs: Long,
    )

    class TrackPair internal constructor(
        val outgoing: Track,
        val incoming: Track,
        /** The next song continues the same album: no crossfade at all. */
        val sameAlbumInOrder: Boolean,
    ) {
        /** Already clear from the tags that these two are not crossfaded. */
        val noCrossfadeExpected: Boolean
            get() = sameAlbumInOrder ||
                outgoing.durationHintMs in 1 until CrossfadePlanner.SHORT_TRACK_MS ||
                incoming.durationHintMs in 1 until CrossfadePlanner.SHORT_TRACK_MS
    }

    class Edges internal constructor(
        val outgoing: SongEdgeRecord?,
        val incoming: SongEdgeRecord?,
        /** Something is still unlearned and could be analysed now. */
        val pending: Boolean,
    ) {
        /** Where the incoming song should start: after its leading silence. */
        val incomingStartMs: Long get() = incoming?.intro?.silenceMs?.toLong() ?: 0L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = SongEdgeStore(File(File(context.filesDir, "smart_crossfade"), "edges.jsonl"))
    private val decoder = EdgeDecoder(context)

    // One low-priority thread that goes away when idle: analysis never competes with playback.
    private val analysisDispatcher = ThreadPoolExecutor(1, 1, 30L, TimeUnit.SECONDS, LinkedBlockingQueue()) { task ->
        Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            task.run()
        }, "smart-crossfade-analysis")
    }.apply { allowCoreThreadTimeOut(true) }.asCoroutineDispatcher()

    /** The pair when both songs are files on the phone, else null (fixed crossfade). No file access. */
    fun pairFor(current: MediaItem, next: MediaItem): TrackPair? {
        val outgoing = localTrack(current) ?: return null
        val incoming = localTrack(next) ?: return null
        val sameAlbum = CrossfadePlanner.isNextAlbumTrack(
            currentAlbum = current.mediaMetadata.albumTitle?.toString(),
            currentTrack = current.mediaMetadata.extras?.getInt(MediaItemBuilder.EXTERNAL_EXTRA_TRACK, 0) ?: 0,
            currentFolder = outgoing.path?.let { File(it).parent },
            nextAlbum = next.mediaMetadata.albumTitle?.toString(),
            nextTrack = next.mediaMetadata.extras?.getInt(MediaItemBuilder.EXTERNAL_EXTRA_TRACK, 0) ?: 0,
            nextFolder = incoming.path?.let { File(it).parent },
        )
        return TrackPair(outgoing, incoming, sameAlbum)
    }

    /**
     * What is known about the pair. With [analyse], songs not yet learned are decoded first
     * (a few seconds after being asked, never while the battery saver is on); cancelling the
     * caller cancels the decode and nothing is stored.
     */
    suspend fun edges(pair: TrackPair, analyse: Boolean): Edges = withContext(Dispatchers.IO) {
        val sameSong = pair.incoming.mediaId == pair.outgoing.mediaId
        val outgoingFile = locate(pair.outgoing)
        val incomingFile = if (sameSong) outgoingFile else locate(pair.incoming)
        var outgoing = outgoingFile?.let { store.get(it.key) }
        var incoming = incomingFile?.let { store.get(it.key) }
        val missing = (outgoingFile != null && outgoing == null) || (incomingFile != null && incoming == null)
        val pending = missing && !isBatterySaverOn()
        if (!analyse || !pending) return@withContext Edges(outgoing, incoming, pending)

        delay(SETTLE_MS)
        if (outgoing == null && outgoingFile != null) {
            outgoing = analyseFile(outgoingFile, pair.outgoing.durationHintMs)
            if (sameSong) incoming = outgoing
        }
        if (incoming == null && incomingFile != null) {
            incoming = analyseFile(incomingFile, pair.incoming.durationHintMs)
        }
        Edges(outgoing, incoming, pending = false)
    }

    fun plan(pair: TrackPair, edges: Edges, outgoingDurationMs: Long, userDurationMs: Int): CrossfadePlan =
        CrossfadePlanner.plan(
            CrossfadePlanner.Input(
                outgoingDurationMs = outgoingDurationMs,
                userDurationMs = userDurationMs,
                outro = edges.outgoing?.outro,
                intro = edges.incoming?.intro,
                sameAlbumInOrder = pair.sameAlbumInOrder,
                incomingDurationMs = pair.incoming.durationHintMs,
                overlapScale = edges.outgoing?.overlapScale ?: 1f,
            )
        )

    /**
     * The listener went straight back to [outgoing] after a smart transition out of it:
     * its overlap gets a little shorter from now on ([EdgeFeedback]).
     */
    fun onWentBackAfterTransition(outgoing: MediaItem) {
        val track = localTrack(outgoing) ?: return
        scope.launch {
            runCatching {
                val file = locate(track) ?: return@launch
                store.update(file.key) { EdgeFeedback.afterGoingBack(it) }
            }
        }
    }

    private class LocatedFile(val key: EdgeKey, val source: String)

    private fun localTrack(item: MediaItem): Track? {
        val uri = item.localConfiguration?.uri ?: return null
        val extras = item.mediaMetadata.extras
        val uriSource = when (uri.scheme?.lowercase()) {
            "content" -> uri.toString()
            "file" -> uri.path
            null, "" -> uri.toString().takeIf { it.startsWith("/") }
            else -> return null // streamed
        }
        val path = extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_FILE_PATH)?.takeIf { it.startsWith("/") }
            ?: uriSource?.takeIf { it.startsWith("/") }
        if (path == null && uriSource == null) return null
        return Track(
            mediaId = item.mediaId,
            path = path,
            uriSource = uriSource,
            durationHintMs = extras?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L) ?: 0L,
        )
    }

    /** The file behind [track] and its identity; null when it cannot be read. */
    private fun locate(track: Track): LocatedFile? {
        track.path?.let { path ->
            val file = File(path)
            if (file.isFile && file.canRead()) {
                return LocatedFile(EdgeKey(track.mediaId, file.length(), file.lastModified()), path)
            }
        }
        val uriSource = track.uriSource?.takeIf { it.startsWith("content://") } ?: return null
        val size = runCatching {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uriSource), "r")?.use { it.length }
        }.getOrNull() ?: return null
        return LocatedFile(EdgeKey(track.mediaId, size, 0L), uriSource)
    }

    private suspend fun analyseFile(file: LocatedFile, durationHintMs: Long): SongEdgeRecord =
        withContext(analysisDispatcher) {
            val job = coroutineContext[Job]
            val record = try {
                val envelopes = decoder.decode(file.source, durationHintMs) { job?.isActive == false }
                SongEdgeRecord(
                    id = file.key.songId,
                    size = file.key.fileSize,
                    modified = file.key.lastModified,
                    intro = envelopes.headDb?.let { EdgeAnalyzer.analyzeIntro(it) },
                    outro = envelopes.tailDb?.let { EdgeAnalyzer.analyzeOutro(it) },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // DRM, unsupported codec, missing file: remembered as unknown, fixed crossfade.
                Timber.tag(TAG).w(e, "Could not analyse %s", file.key.songId)
                SongEdgeRecord(id = file.key.songId, size = file.key.fileSize, modified = file.key.lastModified)
            }
            // A cancelled decode is incomplete: store nothing, so the song is tried again.
            ensureActive()
            store.put(record)
            Timber.tag(TAG).d("Learned %s: intro=%s outro=%s", record.id, record.intro, record.outro)
            record
        }

    private fun isBatterySaverOn(): Boolean = runCatching {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    }.getOrDefault(false)

    private companion object {
        const val TAG = "SmartCrossfade"
        /** Wait this long after being asked, so a song that is skipped at once is not decoded. */
        const val SETTLE_MS = 3_000L
    }
}
