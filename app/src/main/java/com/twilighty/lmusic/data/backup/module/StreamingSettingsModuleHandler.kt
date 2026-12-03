package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.jiosaavn.JioSaavnAudioQuality
import com.twilighty.lmusic.data.jiosaavn.JioSaavnRepository
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicAudioQuality
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicRepository
import com.twilighty.lmusic.di.BackupGson
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The streaming settings a backup carries. Null = not in the backup, leave the current value. */
data class StreamingSettingsValues(
    val youTubeStreamQuality: String? = null,
    val youTubeDownloadQuality: String? = null,
    val youTubeSearchSuggestions: Boolean? = null,
    val jioSaavnStreamQuality: String? = null,
    val jioSaavnDownloadQuality: String? = null,
)

/**
 * Converts streaming settings to [StoreBackupEntry] rows (store = the plain SharedPreferences name).
 * Only these whitelisted keys are ever written; the cookie/session stores (`ytmusic_prefs`,
 * `jiosaavn_prefs`) are never read, so sign-ins and tokens stay out of backups.
 */
object StreamingSettingsCodec {
    const val YT_STORE = "ytmusic_settings"
    const val JS_STORE = "jiosaavn_settings"
    private const val STREAM = "stream_quality"
    private const val DOWNLOAD = "download_quality"
    private const val SUGGESTIONS = "search_suggestions"

    fun toEntries(values: StreamingSettingsValues): List<StoreBackupEntry> = listOfNotNull(
        values.youTubeStreamQuality?.let { StoreBackupEntry(YT_STORE, STREAM, "string", stringValue = it) },
        values.youTubeDownloadQuality?.let { StoreBackupEntry(YT_STORE, DOWNLOAD, "string", stringValue = it) },
        values.youTubeSearchSuggestions?.let { StoreBackupEntry(YT_STORE, SUGGESTIONS, "boolean", booleanValue = it) },
        values.jioSaavnStreamQuality?.let { StoreBackupEntry(JS_STORE, STREAM, "string", stringValue = it) },
        values.jioSaavnDownloadQuality?.let { StoreBackupEntry(JS_STORE, DOWNLOAD, "string", stringValue = it) },
    )

    fun fromEntries(entries: List<StoreBackupEntry>): StreamingSettingsValues {
        fun string(store: String, key: String) =
            entries.firstOrNull { it.store == store && it.key == key }?.stringValue
        fun boolean(store: String, key: String) =
            entries.firstOrNull { it.store == store && it.key == key }?.booleanValue
        return StreamingSettingsValues(
            youTubeStreamQuality = string(YT_STORE, STREAM),
            youTubeDownloadQuality = string(YT_STORE, DOWNLOAD),
            youTubeSearchSuggestions = boolean(YT_STORE, SUGGESTIONS),
            jioSaavnStreamQuality = string(JS_STORE, STREAM),
            jioSaavnDownloadQuality = string(JS_STORE, DOWNLOAD),
        )
    }
}

@Singleton
class StreamingSettingsModuleHandler @Inject constructor(
    // Lazy: these repositories build HTTP clients and read the session store, which a backup
    // that skips this section should not pay for.
    private val youTubeMusic: Lazy<YouTubeMusicRepository>,
    private val jioSaavn: Lazy<JioSaavnRepository>,
    @BackupGson private val gson: Gson,
) : BackupModuleHandler {

    override val section = BackupSection.STREAMING_SETTINGS

    private fun current(): StreamingSettingsValues {
        val yt = youTubeMusic.get()
        val js = jioSaavn.get()
        return StreamingSettingsValues(
            youTubeStreamQuality = yt.streamQuality.value.name,
            youTubeDownloadQuality = yt.downloadQuality.value.name,
            youTubeSearchSuggestions = yt.searchSuggestionsEnabled.value,
            jioSaavnStreamQuality = js.streamQuality.value.name,
            jioSaavnDownloadQuality = js.downloadQuality.value.name,
        )
    }

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(StreamingSettingsCodec.toEntries(current()))
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        StreamingSettingsCodec.toEntries(current()).size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, StoreBackupEntry::class.java).type
        val entries: List<StoreBackupEntry> = gson.fromJson<List<StoreBackupEntry>>(payload, type).orEmpty()
        apply(StreamingSettingsCodec.fromEntries(entries))
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    // Through the repositories' setters, so the running app sees the change at once.
    private fun apply(values: StreamingSettingsValues) {
        val yt = youTubeMusic.get()
        val js = jioSaavn.get()
        ytQuality(values.youTubeStreamQuality)?.let(yt::setStreamQuality)
        ytQuality(values.youTubeDownloadQuality)?.let(yt::setDownloadQuality)
        values.youTubeSearchSuggestions?.let(yt::setSearchSuggestionsEnabled)
        jsQuality(values.jioSaavnStreamQuality)?.let(js::setStreamQuality)
        jsQuality(values.jioSaavnDownloadQuality)?.let(js::setDownloadQuality)
    }

    private fun ytQuality(name: String?) = YouTubeMusicAudioQuality.entries.firstOrNull { it.name == name }
    private fun jsQuality(name: String?) = JioSaavnAudioQuality.entries.firstOrNull { it.name == name }
}
