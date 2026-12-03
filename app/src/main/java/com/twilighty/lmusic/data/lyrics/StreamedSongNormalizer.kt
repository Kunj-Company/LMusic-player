package com.twilighty.lmusic.data.lyrics

import java.text.Normalizer
import java.util.Locale

/** A title and artist to ask a lyrics service for. [artist] is blank when only the title is known. */
data class SongNameCandidate(val title: String, val artist: String)

/**
 * What a streamed song's title and uploader boil down to.
 *
 * @property candidates title/artist pairs to look up, most likely first.
 * @property artists every artist name seen (uploader, its split names, featured artists, the
 * artist part of an "Artist - Title" title), used to recognise a result's artist.
 */
data class StreamedSongNames(
    val candidates: List<SongNameCandidate>,
    val artists: List<String>,
)

/**
 * Turns the title and uploader of a streamed song into clean names for a lyrics lookup.
 *
 * YouTube titles carry upload noise ("(Official Video)", "[4K]", "| Lyrical | T-Series"), put the
 * artist in the title ("Artist - Song") and name a channel instead of an artist ("Artist - Topic",
 * "ArtistVEVO", a label). Lyrics databases index the plain song title and artist, so the raw
 * strings rarely match. Pure Kotlin: no Android classes, so it runs in JVM tests.
 */
object StreamedSongNormalizer {

    fun normalize(title: String, artist: String): StreamedSongNames {
        val uploader = cleanArtist(artist)
        val uploaderNames = splitArtists(uploader)
        val featured = featuredArtists(title)
        val cleaned = cleanTitle(title)
        var parts = DASH_SEPARATOR.split(cleaned).map { it.trim() }.filter { it.isNotBlank() }
        // "Artist: Song" is rarer than a colon inside a title, so the whole title is tried first.
        val splitOnColon = parts.size == 1 && COLON_SEPARATOR.containsMatchIn(cleaned)
        if (splitOnColon) parts = COLON_SEPARATOR.split(cleaned, 2).map { it.trim() }.filter { it.isNotBlank() }

        val candidates = LinkedHashSet<SongNameCandidate>()
        val artists = LinkedHashSet<String>()
        fun add(candidateTitle: String, candidateArtist: String) {
            val t = tidy(candidateTitle)
            if (t.isNotBlank()) candidates += SongNameCandidate(t, candidateArtist.trim())
        }
        fun addWithUploader(candidateTitle: String) {
            add(candidateTitle, uploader)
            uploaderNames.firstOrNull()?.let { add(candidateTitle, it) }
        }

        if (uploader.isNotBlank()) artists += uploader
        artists += uploaderNames

        // "Song - Remastered 2011", "Song - Live at Wembley": the last part describes the version.
        val qualifier = parts.lastOrNull()?.takeIf { parts.size >= 2 && isDashQualifier(it) }
        val nameParts = if (qualifier != null) parts.dropLast(1) else parts
        fun withQualifier(name: String): String =
            if (qualifier != null && hardVersionTags(qualifier).isNotEmpty()) "$name ($qualifier)" else name

        if (nameParts.size >= 2) {
            val artistIndex = nameParts.indexOfFirst { part -> namesArtist(part, uploader, uploaderNames) }
            if (artistIndex >= 0) {
                // "Artist - Title" or "Title - Artist" on the artist's own channel.
                val songTitle = nameParts.filterIndexed { index, _ -> index != artistIndex }.first()
                addWithUploader(withQualifier(songTitle))
                val written = nameParts[artistIndex]
                artists += written
                artists += splitArtists(written)
                if (matchKey(written) != matchKey(uploader)) add(withQualifier(songTitle), written)
            } else {
                // The uploader is a label, a film channel or a fan: the artist is most often on the left.
                val left = nameParts[0]
                val right = nameParts[1]
                val whole = withQualifier(nameParts.joinToString(if (splitOnColon) ": " else " - "))
                if (splitOnColon && uploader.isNotBlank()) addWithUploader(whole)
                add(withQualifier(right), left)
                if (uploader.isNotBlank()) addWithUploader(withQualifier(left))
                add(withQualifier(left), right)
                if (!splitOnColon && uploader.isNotBlank()) add(whole, uploader)
                artists += left
                artists += splitArtists(left)
                artists += right
            }
        } else {
            val songTitle = withQualifier(nameParts.firstOrNull() ?: cleaned)
            if (uploader.isNotBlank()) addWithUploader(songTitle) else add(songTitle, "")
        }
        artists += featured
        artists += creditedArtists(title)

        return StreamedSongNames(
            candidates = candidates.toList(),
            artists = artists.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { matchKey(it) },
        )
    }

    /**
     * The title without upload noise. Version brackets ("(Acoustic)", "(X Remix)") stay because they
     * name a different recording; an "Artist - " prefix stays too, [normalize] deals with it.
     */
    fun cleanTitle(title: String): String {
        var text = title.replace(HASHTAG, " ")
        // "Artist「Song」MV": the corner quotes hold the song.
        text = CORNER_QUOTED.replace(text) { match -> " - ${match.groupValues[1]} - " }
        text = BRACKET_GROUP.replace(text) { match ->
            val inner = match.groupValues[1].trim()
            when {
                inner.isBlank() -> " "
                FEATURE_PREFIX.containsMatchIn(inner) -> " "
                FROM_PREFIX.containsMatchIn(inner) -> " "
                hardVersionTags(inner).isNotEmpty() -> {
                    val kept = tidy(NOISE_WORD.replace(inner, " "))
                    if (kept.isBlank()) " " else " ($kept) "
                }
                NOISE_WORD.containsMatchIn(inner) -> " "
                else -> " ($inner) "
            }
        }
        // "Song | Film | Singer | Label": the song is the first segment that is not just a label.
        val segments = PIPE_SEPARATOR.split(text).map { tidy(it) }.filter { it.isNotBlank() }
        text = segments.firstOrNull { !isNoiseOnly(it) } ?: segments.firstOrNull().orEmpty()
        text = INLINE_FEATURE.replace(text, " ")
        var previous: String
        do {
            previous = text
            text = tidy(LEADING_NOISE.replace(text, ""))
            val stripped = tidy(TRAILING_NOISE.replace(text, ""))
            if (stripped.isNotBlank()) text = stripped
        } while (text != previous)
        return unquote(text)
    }

    /** The uploader as an artist name: "Artist - Topic", "ArtistVEVO" and "Artist Official" lose the suffix. */
    fun cleanArtist(artist: String): String {
        var text = artist.trim()
        text = TOPIC_SUFFIX.replace(text, "")
        val vevo = VEVO_SUFFIX.find(text)
        if (vevo != null) {
            text = text.substring(0, vevo.range.first)
            if (!text.contains(' ')) text = CAMEL_BOUNDARY.replace(text, " ")
        }
        text = OFFICIAL_SUFFIX.replace(text, "").trim()
        return if (matchKey(text) in UNKNOWN_ARTISTS) "" else text
    }

    /** "A, B & C feat. D" as separate names, first one first. A single name comes back alone. */
    fun splitArtists(artist: String): List<String> =
        ARTIST_SEPARATOR.split(artist).map { it.trim() }.filter { it.isNotBlank() }

    /** Artists named in "(feat. X & Y)" or "ft. X" inside a title. */
    fun featuredArtists(title: String): List<String> {
        val found = mutableListOf<String>()
        BRACKET_GROUP.findAll(title).forEach { match ->
            FEATURE_PREFIX.find(match.groupValues[1].trim())?.let { prefix ->
                found += splitArtists(match.groupValues[1].trim().substring(prefix.range.last + 1))
            }
        }
        INLINE_FEATURE.find(BRACKET_GROUP.replace(title, " "))?.let { match ->
            found += splitArtists(PIPE_SEPARATOR.split(match.groupValues[1]).first())
        }
        return found.map { tidy(it) }.filter { it.isNotBlank() }
    }

    /**
     * Names after the first "|" of a title ("Song | Film | Singer | Composer"). Some are films or
     * actors, so they only help recognise a result's artist and are never searched for.
     */
    fun creditedArtists(title: String): List<String> =
        PIPE_SEPARATOR.split(BRACKET_GROUP.replace(title.replace(HASHTAG, " "), " "))
            .drop(1)
            .filterNot { isNoiseOnly(it) }
            .flatMap { splitArtists(it) }
            .map { tidy(it) }
            .filter { it.length >= 2 }
            .take(MAX_CREDITED_ARTISTS)

    /**
     * Words that name a different recording with different timing (remix, live, slowed…). Lyrics for
     * one must not be used for another, so a wanted title and a result must agree on them.
     */
    fun hardVersionTags(text: String): Set<String> {
        val key = matchKey(text)
        if (key.isBlank()) return emptySet()
        val tags = key.split(' ').filter { it in HARD_VERSION_WORDS }.toMutableSet()
        if (MASH_UP.containsMatchIn(key)) tags += "mashup"
        if ("sped" in tags && !SPED_UP.containsMatchIn(key)) tags -= "sped"
        return tags
    }

    /**
     * The title reduced to what identifies the song: no noise, no version or "from the film"
     * brackets, no trailing "- Remastered" part. With [dropAllBrackets] every bracket goes.
     */
    fun baseTitle(title: String, dropAllBrackets: Boolean = false): String {
        var text = cleanTitle(title)
        text = BRACKET_GROUP.replace(text) { match ->
            val inner = match.groupValues[1]
            if (dropAllBrackets || isQualifier(inner)) " " else " $inner "
        }
        var parts = DASH_SEPARATOR.split(text).map { it.trim() }.filter { it.isNotBlank() }
        while (parts.size > 1 && isDashQualifier(parts.last())) parts = parts.dropLast(1)
        return tidy(parts.joinToString(" - "))
    }

    /**
     * Lowercase letters and digits only, Latin accents removed, "&" read as "and": for comparing
     * names. Marks that are part of a letter in other scripts (Devanagari vowel signs, Japanese
     * voicing marks) are kept.
     */
    fun matchKey(value: String): String =
        Normalizer.normalize(
            Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(LATIN_ACCENTS, ""),
            Normalizer.Form.NFC,
        )
            .replace("&", " and ")
            .replace(APOSTROPHES, "")
            .replace(NON_ALPHANUMERIC, " ")
            .trim()
            .replace(WHITESPACE, " ")

    /** A bracket's contents describe the version or the upload rather than name the song. */
    private fun isQualifier(text: String): Boolean {
        val key = matchKey(text)
        if (key.isBlank()) return true
        return hardVersionTags(text).isNotEmpty() ||
            NOISE_WORD.containsMatchIn(text) ||
            FEATURE_PREFIX.containsMatchIn(text.trim()) ||
            FROM_PREFIX.containsMatchIn(text.trim()) ||
            key.split(' ').any { it in SOFT_VERSION_WORDS }
    }

    /**
     * The same for the part after a dash, where one plain word is more often a song or an artist
     * ("Taylor Swift - Clean", "Lana Del Rey - Radio"): soft words only count in a longer phrase.
     */
    private fun isDashQualifier(text: String): Boolean {
        val key = matchKey(BRACKET_GROUP.replace(text, " "))
        if (key.isBlank()) return false
        if (DASH_VERSION_START.containsMatchIn(key) || DASH_VERSION_END.containsMatchIn(key)) return true
        if (FROM_PREFIX.containsMatchIn(text.trim()) || FEATURE_PREFIX.containsMatchIn(text.trim())) return true
        return key.contains(' ') && NOISE_WORD.containsMatchIn(text)
    }

    private fun isNoiseOnly(segment: String): Boolean =
        matchKey(NOISE_WORD.replace(segment, " ")).isBlank()

    private fun namesArtist(part: String, uploader: String, uploaderNames: List<String>): Boolean {
        val key = matchKey(part)
        if (key.isBlank() || uploader.isBlank()) return false
        if (key == matchKey(uploader) || key.replace(" ", "") == matchKey(uploader).replace(" ", "")) return true
        val partNames = splitArtists(part).map { matchKey(it) }.filter { it.isNotBlank() }
        val known = uploaderNames.map { matchKey(it) }.filter { it.isNotBlank() }
        return partNames.isNotEmpty() && partNames.any { it in known }
    }

    private fun tidy(text: String): String =
        text.replace(WHITESPACE, " ").trim().trim('-', '–', '—', '|', ':', ',', '.', ' ').trim()

    private fun unquote(text: String): String {
        if (text.length < 3) return text
        val pairs = mapOf('"' to '"', '“' to '”', '‘' to '’', '「' to '」', '『' to '』')
        val close = pairs[text.first()] ?: return text
        val inner = text.substring(1, text.length - 1)
        return if (text.last() == close && inner.none { it == text.first() || it == close }) inner.trim() else text
    }

    private val WHITESPACE = Regex("""\s+""")
    private val LATIN_ACCENTS = Regex("""[\u0300-\u036F]+""")
    private val APOSTROPHES = Regex("""[’'`]""")
    private val NON_ALPHANUMERIC = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val HASHTAG = Regex("""#[\p{L}\p{N}_]+""")
    private val BRACKET_GROUP = Regex("""[(\[{【]([^()\[\]{}【】]*)[)\]}】]""")
    private val PIPE_SEPARATOR = Regex("""\s*(?:[|｜]|\s//\s|\s•\s)\s*""")
    private val DASH_SEPARATOR = Regex("""\s+[-–—]\s+""")
    private val ARTIST_SEPARATOR = Regex(
        """\s*(?:[,;/&×]|\s(?:feat\.?|ft\.?|featuring)\s|\sx\s)\s*""",
    )
    private val FEATURE_PREFIX = Regex("""^(?:feat\.?|ft\.?|featuring|with)\s""", RegexOption.IGNORE_CASE)
    private val FROM_PREFIX = Regex("""^from\s""", RegexOption.IGNORE_CASE)
    private val INLINE_FEATURE = Regex("""\s(?:feat\.?|ft\.?|featuring)\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val TOPIC_SUFFIX = Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE)
    private val VEVO_SUFFIX = Regex("""\s*VEVO$""", RegexOption.IGNORE_CASE)
    private val OFFICIAL_SUFFIX = Regex("""\s+official(?:\s+(?:youtube\s+)?channel)?$""", RegexOption.IGNORE_CASE)
    private val CAMEL_BOUNDARY = Regex("""(?<=\p{Ll})(?=\p{Lu})""")
    private val COLON_SEPARATOR = Regex(""":\s+""")
    private val CORNER_QUOTED = Regex("""[「『]([^「」『』]+)[」』]""")
    private const val MAX_CREDITED_ARTISTS = 10

    /** "Live", "Live at Wembley", "Acoustic Version", "Slowed + Reverb": matched on normalised text. */
    private val DASH_VERSION_START = Regex(
        """^(?:live|acoustic|unplugged|instrumental|karaoke|demo|slowed|sped up|nightcore|lofi|extended|reprise)""" +
            """(?:\z| (?:at|in|from|on|version|session|sessions|mix|edit|performance|and|reverb)\b)""",
    )

    /** "Radio Edit", "Single Version", "David Guetta Remix", "2011 Remaster", "Remastered 2009". */
    private val DASH_VERSION_END = Regex(
        """\b(?:remix|version|mix|edit|cover|mashup|bootleg|rework|flip|refix|remaster|remastered)(?: \d{4})?\z""",
    )
    private val MASH_UP = Regex("""\bmash\s+up\b""")
    private val SPED_UP = Regex("""\bsped\s+up\b""")

    /** Words that only describe the upload, never the song. */
    private val NOISE_WORD = Regex(
        """(?<![\p{L}\p{N}])(?:official|video|audio|lyrics?|lyrical|visuali[sz]er|hd|hq|uhd|4k|8k|\d{3,4}p|""" +
            """m/?v|full\s+song|explicit|clean|remaster(?:ed)?|colou?r\s+coded|soundtrack|ost|prod\.?|""" +
            """directed|dir\.?|out\s+now|teaser|trailer|premiere|bonus\s+track)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )
    private const val NOISE_PHRASE =
        """official\s+(?:music\s+|lyrics?\s+|lyrical\s+|hd\s+|4k\s+|full\s+)?(?:video|audio|visuali[sz]er|mv)""" +
            """|(?:full\s+)?(?:lyrical\s+|lyrics?\s+|music\s+)?video(?:\s+song)?|full\s+(?:video\s+|audio\s+)?song|full\s+(?:audio|video)""" +
            """|lyrical|with\s+lyrics|lyrics?|audio(?:\s+song)?|hd|hq|uhd|4k|8k|\d{3,4}p|m/?v|visuali[sz]er"""
    private val TRAILING_NOISE = Regex(
        """[\s\-–—:,]*(?<![\p{L}\p{N}])(?:$NOISE_PHRASE)\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val LEADING_NOISE = Regex(
        """^(?:$NOISE_PHRASE|new\s+song|latest\s+song)\s*[:\-–—]\s*""",
        RegexOption.IGNORE_CASE,
    )

    private val HARD_VERSION_WORDS = setOf(
        "remix", "mashup", "bootleg", "live", "acoustic", "unplugged", "sped", "slowed", "nightcore",
        "instrumental", "karaoke", "cover", "demo", "rework", "flip", "refix", "lofi", "extended", "reprise",
    )

    /** Describe a release without changing the timing much; the duration check covers the rest. */
    private val SOFT_VERSION_WORDS = setOf(
        "version", "edit", "mix", "radio", "single", "album", "mono", "stereo", "deluxe", "anniversary", "edition",
    )
    private val UNKNOWN_ARTISTS = setOf(
        "", "unknown", "unknown artist", "various artists", "various", "youtube music", "youtube", "jiosaavn",
    )
}
