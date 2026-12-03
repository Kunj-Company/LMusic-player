package com.twilighty.lmusic.presentation.settings

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class SettingsSearchTest {

    private val crossfade = SettingsSearchEntry(
        rowId = "is_crossfade_enabled",
        pageId = "playback",
        title = "Crossfade",
        keywords = listOf("fade", "blend songs", "transition"),
        section = "Transitions",
    )
    private val crossfadeLength = SettingsSearchEntry(
        rowId = "crossfade_duration",
        pageId = "playback",
        title = "Crossfade length",
        keywords = listOf("crossfade duration", "seconds"),
        section = "Transitions",
    )
    private val smartCrossfade = SettingsSearchEntry(
        rowId = "smart_crossfade",
        pageId = "playback",
        title = "Smart crossfade",
        section = "Transitions",
    )
    private val hiFi = SettingsSearchEntry(
        rowId = "hi_fi_mode_enabled",
        pageId = "audio",
        title = "Hi-Fi output",
        keywords = listOf("Hi-Fi Mode", "32-bit float"),
        section = "Output",
    )
    private val navBarStyle = SettingsSearchEntry(
        rowId = "nav_bar_style",
        pageId = "appearance_navbar",
        title = "Style",
        keywords = listOf("NavBar Style", "navbar", "navigation bar"),
    )
    private val theme = SettingsSearchEntry(
        rowId = "app_theme_mode",
        pageId = "appearance",
        title = "Theme",
        keywords = listOf("dark mode", "light", "night", "crossfade colours"),
    )
    private val equalizer = SettingsSearchEntry(
        rowId = "",
        pageId = "audio",
        title = "Equalizer",
        keywords = listOf("eq", "bass", "treble"),
        route = "equalizer",
    )
    private val entries =
        listOf(theme, smartCrossfade, crossfadeLength, crossfade, hiFi, navBarStyle, equalizer)

    @Test
    fun normalize_lowercasesStripsAccentsAndPunctuation() {
        assertThat(SettingsSearch.normalize("  Hi-Fi   Output ")).isEqualTo("hi fi output")
        assertThat(SettingsSearch.normalize("Español › Colours")).isEqualTo("espanol colours")
        assertThat(SettingsSearch.normalize("NavBar_Style")).isEqualTo("navbar style")
        assertThat(SettingsSearch.normalize(" ›  ")).isEmpty()
    }

    @Test
    fun blankQuery_matchesNothing() {
        assertThat(SettingsSearch.search(entries, "")).isEmpty()
        assertThat(SettingsSearch.search(entries, "   ")).isEmpty()
        assertThat(SettingsSearch.search(entries, "-")).isEmpty()
    }

    @Test
    fun score_followsTheFourTiers() {
        // Title prefix.
        assertThat(SettingsSearch.score(crossfadeLength, "cross"))
            .isEqualTo(SettingsSearch.SCORE_TITLE_PREFIX)
        // A later word of the title.
        assertThat(SettingsSearch.score(crossfadeLength, "len"))
            .isEqualTo(SettingsSearch.SCORE_TITLE_WORD)
        assertThat(SettingsSearch.score(smartCrossfade, "cross"))
            .isEqualTo(SettingsSearch.SCORE_TITLE_WORD)
        // Only a keyword.
        assertThat(SettingsSearch.score(crossfadeLength, "dur"))
            .isEqualTo(SettingsSearch.SCORE_KEYWORD)
        assertThat(SettingsSearch.score(theme, "dark"))
            .isEqualTo(SettingsSearch.SCORE_KEYWORD)
        // Only inside a word.
        assertThat(SettingsSearch.score(smartCrossfade, "fade"))
            .isEqualTo(SettingsSearch.SCORE_SUBSTRING)
        // Nothing.
        assertThat(SettingsSearch.score(smartCrossfade, "lyrics")).isEqualTo(0)
    }

    @Test
    fun exactTitle_beatsLongerTitlesWithTheSamePrefix() {
        val results = SettingsSearch.search(entries, "crossfade")
        assertThat(results.map { it.rowId }).containsExactly(
            "is_crossfade_enabled", // exact title
            "crossfade_duration",   // title prefix
            "smart_crossfade",      // title word
            "app_theme_mode",       // keyword word
        ).inOrder()
    }

    @Test
    fun titleMatches_rankAboveKeywordAndSubstringMatches() {
        val results = SettingsSearch.search(entries, "fade")
        // "fade" is a keyword of Crossfade; the others only contain it.
        assertThat(results.first().rowId).isEqualTo("is_crossfade_enabled")
        assertThat(results.map { it.rowId })
            .containsAtLeast("crossfade_duration", "smart_crossfade")
    }

    @Test
    fun oldNames_areFoundThroughKeywords() {
        assertThat(SettingsSearch.search(entries, "navbar").map { it.rowId })
            .containsExactly("nav_bar_style")
        assertThat(SettingsSearch.search(entries, "Hi-Fi Mode").first().rowId)
            .isEqualTo("hi_fi_mode_enabled")
        assertThat(SettingsSearch.search(entries, "hifi")).isEmpty()
    }

    @Test
    fun everyQueryWord_mustMatch() {
        assertThat(SettingsSearch.search(entries, "crossfade leng").map { it.rowId })
            .containsExactly("crossfade_duration")
        assertThat(SettingsSearch.search(entries, "crossfade lyrics")).isEmpty()
        // Words may come from the title and the keywords together, in any order.
        assertThat(SettingsSearch.search(entries, "seconds crossfade").map { it.rowId })
            .containsExactly("crossfade_duration")
    }

    @Test
    fun ties_keepShorterTitlesThenIndexOrder() {
        val a = SettingsSearchEntry(rowId = "a", pageId = "p", title = "Show queue history")
        val b = SettingsSearchEntry(rowId = "b", pageId = "p", title = "Show file info")
        val c = SettingsSearchEntry(rowId = "c", pageId = "p", title = "Show file data")
        assertThat(SettingsSearch.search(listOf(a, b, c), "show").map { it.rowId })
            .containsExactly("b", "c", "a").inOrder()
    }

    @Test
    fun limit_capsTheResults() {
        val many = (1..60).map {
            SettingsSearchEntry(rowId = "row$it", pageId = "p", title = "Row number $it")
        }
        assertThat(SettingsSearch.search(many, "row", limit = 5)).hasSize(5)
    }

    @Test
    fun withPaths_buildsPagePathAndSection() {
        val pagePaths = mapOf(
            "playback" to "Playback",
            "appearance_navbar" to "Appearance › Navigation bar",
            "audio" to "Sound",
        )
        val withPaths = SettingsSearch.withPaths(
            listOf(crossfade, navBarStyle, equalizer.copy(path = "Sound › Equalizer screen")),
            pagePaths,
        )
        assertThat(withPaths.map { it.path }).containsExactly(
            "Playback › Transitions",
            "Appearance › Navigation bar",
            "Sound › Equalizer screen",
        ).inOrder()
    }

    @Test
    fun withPaths_unknownPage_fallsBackToTheSection() {
        val entry = SettingsSearchEntry(rowId = "x", pageId = "nope", title = "X", section = "Misc")
        assertThat(SettingsSearch.withPaths(listOf(entry), emptyMap()).single().path)
            .isEqualTo("Misc")
        assertThat(SettingsSearch.buildPath("", null)).isEmpty()
    }
}
