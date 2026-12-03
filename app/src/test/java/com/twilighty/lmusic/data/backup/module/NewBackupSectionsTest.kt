package com.twilighty.lmusic.data.backup.module

import com.google.gson.GsonBuilder
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.backup.validation.ContentSanitizer
import com.twilighty.lmusic.data.backup.validation.ModuleSchemaValidator
import com.twilighty.lmusic.data.stats.PlaybackStatsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NewBackupSectionsTest {

    private val gson = GsonBuilder().serializeNulls().create()
    private val validator = ModuleSchemaValidator(ContentSanitizer())

    @Test
    fun `skip history round trip remaps ids and drops bad rows`() = runTest {
        val stats: PlaybackStatsRepository = mockk(relaxed = true)
        val remapper = RestoreSongIdRemapper().apply { set(mapOf("1" to "100", "2" to null)) }
        val handler = SkipHistoryModuleHandler(stats, gson, remapper)
        coEvery { stats.loadSkipEvents() } returns listOf(
            PlaybackStatsRepository.SkipEvent("1", 10L),
            PlaybackStatsRepository.SkipEvent("2", 20L),
            PlaybackStatsRepository.SkipEvent("3", 30L)
        )

        val payload = handler.export()
        assertTrue(validator.validate(BackupSection.SKIP_HISTORY, payload).isValid())
        handler.restore(payload.replaceFirst("[", """[{"timestamp": 5},"""))

        coVerify {
            stats.importSkipsFromBackup(
                listOf(PlaybackStatsRepository.SkipEvent("100", 10L), PlaybackStatsRepository.SkipEvent("3", 30L))
            )
        }
    }

    @Test
    fun `streaming settings codec round trips and holds no sign-in data`() {
        val values = StreamingSettingsValues("HIGH", "NORMAL", true, "HIGH", "LOW")
        val entries = StreamingSettingsCodec.toEntries(values)
        val json = gson.toJson(entries)

        assertEquals(values, StreamingSettingsCodec.fromEntries(entries))
        assertTrue(validator.validate(BackupSection.STREAMING_SETTINGS, json).isValid())
        assertFalse(json.contains("cookie") || json.contains("token"))
        assertTrue(entries.all { it.store == "ytmusic_settings" || it.store == "jiosaavn_settings" })
    }

    @Test
    fun `streaming settings missing from a backup are left unchanged`() {
        assertEquals(StreamingSettingsValues(), StreamingSettingsCodec.fromEntries(emptyList()))
    }

    @Test
    fun `song library payload validates, and old-style or malformed payloads are handled`() {
        val payload = gson.toJson(
            SongLibraryBackupPayload(
                streamedSongs = listOf(StreamedSongBackupEntry(id = -7L, contentUriString = "jiosaavn://track/x", sourceType = 8)),
                localSongKeys = mapOf("42" to BackupSongKey("t", "a", "b", 1L, "/p"))
            )
        )
        assertTrue(validator.validate(BackupSection.SONG_LIBRARY, payload).isValid())
        assertTrue(validator.validate(BackupSection.SONG_LIBRARY, "{}").isValid())
        assertFalse(validator.validate(BackupSection.SONG_LIBRARY, "[]").isValid())
    }

    @Test
    fun `AI API keys are never backed up`() {
        assertTrue(GlobalSettingsModuleHandler.isSecretKey("gemini_api_key"))
        assertTrue(GlobalSettingsModuleHandler.isSecretKey("openrouter_api_key"))
        assertFalse(GlobalSettingsModuleHandler.isBackedUp("openai_api_key"))
        assertTrue(GlobalSettingsModuleHandler.isBackedUp("app_theme_mode"))
    }

    @Test
    fun `automatic backup keeps the newest files only`() {
        val names = listOf(
            "LMusic_auto_20261101_100000.pxpl", "LMusic_auto_20261108_100000.pxpl",
            "LMusic_auto_20261115_100000.pxpl", "LMusic_auto_20261122_100000.pxpl",
            "LMusic_auto_20261129_100000.pxpl", "my_manual_backup.pxpl"
        )
        assertEquals(
            listOf("LMusic_auto_20261101_100000.pxpl"),
            com.twilighty.lmusic.data.backup.auto.AutoBackupRepository.filesToPrune(names, keep = 4)
        )
    }

    @Test
    fun `pre-v6 module payloads still validate`() {
        // Shapes written by schema v3-v5 backups; the remapping changes nothing about them.
        assertTrue(validator.validate(BackupSection.ENGAGEMENT_STATS, """[{"songId":"5","playCount":2,"totalPlayDurationMs":1,"lastPlayedTimestamp":1}]""").isValid())
        assertTrue(validator.validate(BackupSection.PLAYBACK_HISTORY, """[{"songId":"5","timestamp":1700000000000,"durationMs":1000}]""").isValid())
        assertTrue(validator.validate(BackupSection.FAVORITES, """[{"songId":5,"isFavorite":true,"timestamp":1700000000000}]""").isValid())
    }
}
