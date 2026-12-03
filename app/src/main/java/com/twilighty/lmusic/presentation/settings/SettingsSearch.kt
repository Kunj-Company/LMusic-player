package com.twilighty.lmusic.presentation.settings

import java.text.Normalizer

/**
 * One searchable settings row. Plain Kotlin, English only (like the rest of the new settings
 * labels), so the index can be tested on the JVM.
 *
 * @property rowId the id the row is tagged with on its page (`SettingsRow(ctx, rowId)`), so the
 *   result can scroll to and highlight it. Empty for an entry that only opens the page.
 * @property pageId the [SettingsPage.id] the row lives on.
 * @property title the row's label exactly as shown.
 * @property keywords other words people may type: old names of the row, synonyms, the values
 *   it offers ("dark", "320 kbps"). Each keyword may be several words.
 * @property section the section header the row sits under on its page, e.g. "Transitions".
 *   Used to build [path]; leave null for rows at the top of a page.
 * @property path where the row is, e.g. "Playback › Transitions". Leave empty: the registry
 *   fills it from the page title and [section] ([SettingsSearch.withPaths]).
 * @property route when set, tapping the result opens this route (a screen that is not a
 *   settings page, e.g. the Equalizer) instead of [pageId].
 */
data class SettingsSearchEntry(
    val rowId: String,
    val pageId: String,
    val title: String,
    val keywords: List<String> = emptyList(),
    val section: String? = null,
    val path: String = "",
    val route: String? = null,
)

/** Matching and ranking for the settings search. No Android dependencies. */
object SettingsSearch {

    const val PATH_SEPARATOR = " › "

    /** Scores, highest first. 0 means "no match". */
    const val SCORE_TITLE_PREFIX = 400
    const val SCORE_TITLE_WORD = 300
    const val SCORE_KEYWORD = 200
    const val SCORE_SUBSTRING = 100
    private const val EXACT_TITLE_BONUS = 50

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val NOT_ALPHANUMERIC = Regex("[^\\p{L}\\p{Nd}]+")

    /**
     * Lower-cases, strips accents and turns every run of punctuation or spaces into one space,
     * so "Hi-Fi", "hi fi" and "HI‑FI " all become "hi fi".
     */
    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return COMBINING_MARKS.replace(decomposed, "")
            .lowercase()
            .replace(NOT_ALPHANUMERIC, " ")
            .trim()
    }

    /**
     * How well [entry] matches an already [normalize]d query:
     * the title starts with the query > every query word starts a word of the title >
     * every query word starts a word of the title or of a keyword > every query word appears
     * somewhere in the title or keywords. Anything else is 0.
     */
    fun score(entry: SettingsSearchEntry, normalizedQuery: String): Int {
        if (normalizedQuery.isEmpty()) return 0
        val tokens = normalizedQuery.split(' ')
        val title = normalize(entry.title)
        val titleWords = title.split(' ')
        val keywords = entry.keywords.map(::normalize).filter { it.isNotEmpty() }

        if (title.startsWith(normalizedQuery)) {
            return SCORE_TITLE_PREFIX + if (title == normalizedQuery) EXACT_TITLE_BONUS else 0
        }
        if (tokens.all { token -> titleWords.any { it.startsWith(token) } }) {
            return SCORE_TITLE_WORD
        }
        val keywordWords = keywords.flatMap { it.split(' ') }
        val allWords = titleWords + keywordWords
        if (keywords.any { it.startsWith(normalizedQuery) } ||
            tokens.all { token -> allWords.any { it.startsWith(token) } }
        ) {
            return SCORE_KEYWORD
        }
        val haystack = (listOf(title) + keywords).joinToString(" ")
        if (tokens.all { haystack.contains(it) }) {
            return SCORE_SUBSTRING
        }
        return 0
    }

    /**
     * The entries matching [query], best first. Ties keep shorter titles first, then the
     * order of [entries]. A blank query matches nothing.
     */
    fun search(
        entries: List<SettingsSearchEntry>,
        query: String,
        limit: Int = 40,
    ): List<SettingsSearchEntry> {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.isEmpty()) return emptyList()
        return entries
            .mapIndexedNotNull { index, entry ->
                val score = score(entry, normalizedQuery)
                if (score > 0) Triple(entry, score, index) else null
            }
            .sortedWith(
                compareByDescending<Triple<SettingsSearchEntry, Int, Int>> { it.second }
                    .thenBy { it.first.title.length }
                    .thenBy { it.third }
            )
            .take(limit)
            .map { it.first }
    }

    /** "Playback › Transitions", or just "Playback" without a section. */
    fun buildPath(pagePath: String, section: String?): String = when {
        section.isNullOrBlank() -> pagePath
        pagePath.isBlank() -> section
        else -> pagePath + PATH_SEPARATOR + section
    }

    /**
     * Fills in every empty [SettingsSearchEntry.path] from [pagePaths] (page id → the page's
     * own path, e.g. "appearance_player" → "Appearance › Now playing") and the entry's section.
     * Entries that already carry a path are left alone.
     */
    fun withPaths(
        entries: List<SettingsSearchEntry>,
        pagePaths: Map<String, String>,
    ): List<SettingsSearchEntry> = entries.map { entry ->
        if (entry.path.isNotEmpty()) {
            entry
        } else {
            entry.copy(path = buildPath(pagePaths[entry.pageId].orEmpty(), entry.section))
        }
    }
}
