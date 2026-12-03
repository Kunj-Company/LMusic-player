package com.twilighty.lmusic.data.backup.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BackupSectionTest {

    @Test
    fun `all sections have unique keys`() {
        val keys = BackupSection.entries.map { it.key }
        assertEquals(keys.size, keys.distinct().size, "BackupSection keys must be unique")
    }

    @Test
    fun `all sections have unique labels`() {
        val labels = BackupSection.entries.map { it.label }
        assertEquals(labels.size, labels.distinct().size, "BackupSection labels must be unique")
    }

    @Test
    fun `fromKey returns correct section for known keys`() {
        assertEquals(BackupSection.PLAYLISTS, BackupSection.fromKey("playlists"))
        assertEquals(BackupSection.GLOBAL_SETTINGS, BackupSection.fromKey("global_settings"))
        assertEquals(BackupSection.FAVORITES, BackupSection.fromKey("favorites"))
        assertEquals(BackupSection.LYRICS, BackupSection.fromKey("lyrics"))
        assertEquals(BackupSection.SEARCH_HISTORY, BackupSection.fromKey("search_history"))
        assertEquals(BackupSection.TRANSITIONS, BackupSection.fromKey("transitions"))
        assertEquals(BackupSection.ENGAGEMENT_STATS, BackupSection.fromKey("engagement_stats"))
        assertEquals(BackupSection.PLAYBACK_HISTORY, BackupSection.fromKey("playback_history"))
        assertEquals(BackupSection.QUICK_FILL, BackupSection.fromKey("quick_fill"))
        assertEquals(BackupSection.ARTIST_IMAGES, BackupSection.fromKey("artist_images"))
        assertEquals(BackupSection.EQUALIZER, BackupSection.fromKey("equalizer"))
        assertEquals(BackupSection.FEATURE_SETTINGS, BackupSection.fromKey("feature_settings"))
        assertEquals(BackupSection.ACTIVITY_HISTORY, BackupSection.fromKey("activity_history"))
    }

    @Test
    fun `feature data store sections have sinceVersion 5`() {
        assertEquals(5, BackupSection.FEATURE_SETTINGS.sinceVersion)
        assertEquals(5, BackupSection.ACTIVITY_HISTORY.sinceVersion)
    }

    @Test
    fun `fromKey returns null for unknown key`() {
        assertNull(BackupSection.fromKey("nonexistent"))
        assertNull(BackupSection.fromKey(""))
    }

    @Test
    fun `defaultSelection contains all sections`() {
        assertEquals(BackupSection.entries.toSet(), BackupSection.defaultSelection)
    }

    @Test
    fun `there are exactly 17 backup sections`() {
        assertEquals(17, BackupSection.entries.size)
    }

    @Test
    fun `schema v6 sections are optional additions`() {
        listOf(BackupSection.SONG_LIBRARY, BackupSection.SKIP_HISTORY, BackupSection.STREAMING_SETTINGS).forEach {
            assertEquals(6, it.sinceVersion)
            assertEquals(it, BackupSection.fromKey(it.key))
        }
        assertTrue(BackupManifest.CURRENT_SCHEMA_VERSION >= 6)
    }

    @Test
    fun `song library is restored before the sections that use song ids`() {
        val order = BackupSection.restoreOrder(
            setOf(BackupSection.FAVORITES, BackupSection.ENGAGEMENT_STATS, BackupSection.SONG_LIBRARY, BackupSection.PLAYLISTS)
        )
        assertEquals(BackupSection.SONG_LIBRARY, order.first())
        assertEquals(listOf(BackupSection.ENGAGEMENT_STATS, BackupSection.FAVORITES, BackupSection.PLAYLISTS), order.drop(1))
    }

    @Test
    fun `new sections have sinceVersion 3`() {
        assertEquals(3, BackupSection.QUICK_FILL.sinceVersion)
        assertEquals(3, BackupSection.ARTIST_IMAGES.sinceVersion)
        assertEquals(3, BackupSection.EQUALIZER.sinceVersion)
    }

    @Test
    fun `original sections have sinceVersion 1`() {
        val originalSections = listOf(
            BackupSection.PLAYLISTS,
            BackupSection.GLOBAL_SETTINGS,
            BackupSection.FAVORITES,
            BackupSection.LYRICS,
            BackupSection.SEARCH_HISTORY,
            BackupSection.TRANSITIONS,
            BackupSection.ENGAGEMENT_STATS,
            BackupSection.PLAYBACK_HISTORY
        )
        originalSections.forEach { section ->
            assertEquals(1, section.sinceVersion, "${section.label} should have sinceVersion 1")
        }
    }

    @Test
    fun `all sections have non-empty labels and descriptions`() {
        BackupSection.entries.forEach { section ->
            assertTrue(section.label.isNotBlank(), "${section.key} should have a non-empty label")
            assertTrue(section.description.isNotBlank(), "${section.key} should have a non-empty description")
        }
    }
}
