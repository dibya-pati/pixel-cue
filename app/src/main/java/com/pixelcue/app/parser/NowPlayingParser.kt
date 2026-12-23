package com.pixelcue.app.parser

data class ParsedTrack(
    val title: String,
    val artist: String,
    val rawText: String = ""
)

/**
 * Parses song title and artist metadata from Pixel Now Playing notifications,
 * Android System Intelligence / Ambient Music Mod notifications, and shared text.
 */
object NowPlayingParser {

    val SUPPORTED_PACKAGES = setOf(
        "com.google.android.as",
        "com.google.intelligence.sense",
        "com.google.android.apps.pixel.nowplaying",
        "com.kieronquinn.app.ambientmusicmod"
    )

    private val DEDICATED_PACKAGES = setOf(
        "com.google.intelligence.sense",
        "com.google.android.apps.pixel.nowplaying",
        "com.kieronquinn.app.ambientmusicmod"
    )

    private val DEDICATED_REJECT_CHANNEL_HINTS = listOf(
        "download", "database", "update", "sync"
    )

    private val AS_REJECT_CHANNEL_HINTS = listOf(
        "caption", "smartspace", "clipboard", "autofill",
        "people", "translate", "attention", "battery",
        "dream", "aicore"
    )

    private val AS_MUSIC_CHANNEL_HINTS = listOf(
        "music", "ambient", "song", "playing",
        "recognized", "history", "sense", "audio"
    )

    private val GENERIC_HEADERS = setOf(
        "now playing",
        "recognized song",
        "song recognized",
        "music recognition",
        "ambient music",
        "ambient music mod"
    )

    private val GENERIC_SUBTEXT_PROMPTS = listOf(
        "tap to see song history",
        "tap to see history",
        "tap for more info",
        "tap to view",
        "tap to open",
        "tap to listen",
        "see song history",
        "now playing"
    )

    private val GARBAGE_PHRASES = listOf(
        "identifying song",
        "identifying music",
        "listening for music",
        "listening...",
        "downloading music database",
        "downloading database",
        "updating music database",
        "updating database",
        "now playing is on",
        "now playing is off",
        "now playing history",
        "no song recognized",
        "couldn't recognize",
        "could not recognize",
        "searching for music",
        "database update",
        "turn on now playing"
    )

    private val SYMBOL_SEPARATORS = listOf(" • ", " — ", " – ", " | ", " - ")
    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val HASHTAG_REGEX = Regex("""(?:^|\s)#[\p{L}\p{N}_]+""")
    private val PREFIX_REGEX = Regex(
        """^(?:now playing|recognized song|shazam)\s*[:\-–—]?\s+""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Checks whether a posted notification belongs to a supported Now Playing provider
     * and passes channel-level filtering.
     */
    fun isNowPlayingNotification(packageName: String, channelId: String?): Boolean {
        if (packageName !in SUPPORTED_PACKAGES) return false

        val normalizedChannel = channelId?.trim()?.lowercase().orEmpty()

        if (packageName in DEDICATED_PACKAGES) {
            if (normalizedChannel.isNotEmpty() &&
                DEDICATED_REJECT_CHANNEL_HINTS.any { it in normalizedChannel }
            ) {
                return false
            }
            return true
        }

        // com.google.android.as (Android System Intelligence) hosts many unrelated features.
        if (normalizedChannel.isNotEmpty()) {
            if (AS_REJECT_CHANNEL_HINTS.any { it in normalizedChannel }) {
                return false
            }
            return AS_MUSIC_CHANNEL_HINTS.any { it in normalizedChannel }
        }

        // Null/blank channelId on com.google.android.as falls back to strict text matching.
        return true
    }

    /**
     * Parses a notification's extras into a [ParsedTrack], or returns null if the notification
     * is not a valid Now Playing track recognition event.
     */
    fun parseNotification(
        packageName: String,
        channelId: String?,
        titleExtra: String?,
        textExtra: String?,
        subTextExtra: String? = null
    ): ParsedTrack? {
        if (!isNowPlayingNotification(packageName, channelId)) return null

        val strictMode = packageName == "com.google.android.as" && channelId.isNullOrBlank()

        val rawTitle = titleExtra?.trim().orEmpty()
        val rawText = textExtra?.trim().orEmpty()
        val rawSubText = subTextExtra?.trim().orEmpty()
        val combinedRaw = listOf(rawTitle, rawText, rawSubText)
            .filter { it.isNotBlank() }
            .joinToString(" | ")

        if (isGarbageText(rawTitle) || isGarbageText(rawText)) {
            return null
        }

        // Case 1: titleExtra is empty or a generic header ("Now Playing", "Recognized song")
        if (rawTitle.isBlank() || isGenericHeader(rawTitle)) {
            val candidate = when {
                rawText.isNotBlank() && !isGenericPromptOrHeader(rawText) -> rawText
                rawSubText.isNotBlank() && !isGenericPromptOrHeader(rawSubText) -> rawSubText
                else -> return null
            }
            return parseCombinedText(candidate, combinedRaw, requireSeparator = true)
        }

        // Case 2: Combined single-line format inside titleExtra (e.g. "Midnight City by M83")
        parseCombinedText(rawTitle, combinedRaw, requireSeparator = true)?.let { parsed ->
            return parsed
        }

        // Case 3: Split two-field format: titleExtra = Song Title, textExtra = Artist
        val cleanTitle = cleanField(rawTitle)
        if (cleanTitle.isBlank() || isGenericPromptOrHeader(cleanTitle) || isGarbageText(cleanTitle)) {
            return null
        }

        val validArtist = when {
            rawText.isNotBlank() && !isGenericPromptOrHeader(rawText) && !isGarbageText(rawText) -> {
                cleanField(rawText)
            }
            rawSubText.isNotBlank() && !isGenericPromptOrHeader(rawSubText) && !isGarbageText(rawSubText) -> {
                cleanField(rawSubText)
            }
            else -> ""
        }

        if (validArtist.isNotBlank()) {
            return ParsedTrack(title = cleanTitle, artist = validArtist, rawText = combinedRaw)
        }

        // Strict fallback rejects title-only notifications without an artist or separator.
        if (strictMode) {
            return null
        }

        return ParsedTrack(title = cleanTitle, artist = "", rawText = combinedRaw)
    }

    /**
     * Parses shared text from Pixel Now Playing's share sheet, voice search, or plain text queries.
     */
    fun parseSharedText(rawInput: String?): ParsedTrack? {
        if (rawInput.isNullOrBlank()) return null

        val cleanLines = cleanSharedLines(rawInput)
        if (cleanLines.isEmpty()) return null

        if (cleanLines.size >= 2) {
            // Check if the first line itself already has a separator; otherwise treat line 1 / line 2 as title / artist.
            parseCombinedText(cleanLines[0], rawInput, requireSeparator = true)?.let { return it }
            val title = cleanField(cleanLines[0])
            val artist = cleanField(cleanLines[1])
            if (title.isNotBlank() && artist.isNotBlank()) {
                return ParsedTrack(title = title, artist = artist, rawText = rawInput)
            }
        }

        val singleLine = cleanLines.joinToString(" ").trim()
        parseCombinedText(singleLine, rawInput, requireSeparator = true)?.let { return it }

        val fallbackTitle = cleanField(singleLine)
        if (fallbackTitle.isBlank() || isGenericPromptOrHeader(fallbackTitle) || isGarbageText(fallbackTitle)) {
            return null
        }

        return ParsedTrack(title = fallbackTitle, artist = "", rawText = rawInput)
    }

    /**
     * Parses shared text that may contain multiple tracks (e.g., multi-select Share from
     * Pixel Now Playing History) or falls back to a single shared track (including two-line
     * Title\nArtist shares).
     */
    fun parseBatchSharedTracks(rawInput: String?): List<ParsedTrack> {
        if (rawInput.isNullOrBlank()) return emptyList()

        val cleanLines = cleanSharedLines(rawInput)
        if (cleanLines.isEmpty()) return emptyList()

        val separatedTracks = cleanLines.mapNotNull { line ->
            parseCombinedText(line, line, requireSeparator = true)
        }
        if (separatedTracks.size >= 2) {
            return separatedTracks
        }

        return listOfNotNull(parseSharedText(rawInput))
    }

    private fun cleanSharedLines(rawInput: String): List<String> {
        val withoutUrls = URL_REGEX.replace(rawInput, " ")
        val withoutHashtags = HASHTAG_REGEX.replace(withoutUrls, " ")

        return withoutHashtags
            .lines()
            .map { stripPrefix(it).trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !isGenericPromptOrHeader(line) &&
                    !isGarbageText(line)
            }
    }

    private fun parseCombinedText(
        text: String,
        rawText: String,
        requireSeparator: Boolean
    ): ParsedTrack? {
        var normalized = stripPrefix(text.replace('\u00A0', ' ')).trim()
        if (normalized.isBlank() || isGarbageText(normalized) || isGenericPromptOrHeader(normalized)) {
            return null
        }

        normalized = unwrapWholeStringQuotes(normalized)

        // Check multiline input inside a single notification field.
        val lines = normalized.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size >= 2) {
            val lineTitle = cleanField(lines[0])
            val lineArtist = cleanField(lines[1])
            if (lineTitle.isNotBlank() && lineArtist.isNotBlank() &&
                !isGarbageText(lineTitle) && !isGarbageText(lineArtist) &&
                !isGenericPromptOrHeader(lineArtist)
            ) {
                return ParsedTrack(title = lineTitle, artist = lineArtist, rawText = rawText)
            }
        }

        // Check unambiguous symbol separators before " by " so titles like "Stand by Me — Ben E. King" parse cleanly.
        for (separator in SYMBOL_SEPARATORS) {
            val splitIndex = normalized.lastIndexOf(separator)
            if (splitIndex > 0) {
                val left = cleanField(normalized.substring(0, splitIndex))
                val right = cleanField(normalized.substring(splitIndex + separator.length))
                if (left.isNotBlank() && right.isNotBlank() &&
                    !isGarbageText(left) && !isGarbageText(right) &&
                    !isGenericPromptOrHeader(right)
                ) {
                    return ParsedTrack(title = left, artist = right, rawText = rawText)
                }
            }
        }

        // Split on the LAST " by " (case-insensitive) to preserve titles like "Stand by Me by Ben E. King".
        val byIndex = normalized.lastIndexOf(" by ", ignoreCase = true)
        if (byIndex > 0) {
            val left = cleanField(normalized.substring(0, byIndex))
            val right = cleanField(normalized.substring(byIndex + 4))
            if (left.isNotBlank() && right.isNotBlank() &&
                !isGarbageText(left) && !isGarbageText(right) &&
                !isGenericPromptOrHeader(right)
            ) {
                return ParsedTrack(title = left, artist = right, rawText = rawText)
            }
        }

        if (requireSeparator) return null

        val cleaned = cleanField(normalized)
        if (cleaned.isBlank() || isGarbageText(cleaned) || isGenericPromptOrHeader(cleaned)) {
            return null
        }
        return ParsedTrack(title = cleaned, artist = "", rawText = rawText)
    }

    private fun stripPrefix(text: String): String {
        return PREFIX_REGEX.replace(text.trim(), "").trim()
    }

    private fun cleanField(text: String): String {
        val collapsed = text.replace(Regex("""\s+"""), " ").trim()
        return stripMatchingOuterQuotes(collapsed)
    }

    private fun unwrapWholeStringQuotes(text: String): String {
        var s = text.trim()
        val pairs = listOf('"' to '"', '“' to '”', '\'' to '\'', '‘' to '’')
        for ((open, close) in pairs) {
            if (s.length >= 2 && s.first() == open && s.last() == close) {
                val inner = s.substring(1, s.length - 1)
                if (open !in inner && close !in inner) {
                    s = inner.trim()
                    break
                }
            }
        }
        return s
    }

    private fun stripMatchingOuterQuotes(text: String): String {
        var s = text.trim()
        val pairs = listOf('"' to '"', '“' to '”', '\'' to '\'', '‘' to '’')
        var changed = true
        while (changed && s.length >= 2) {
            changed = false
            for ((open, close) in pairs) {
                if (s.first() == open && s.last() == close) {
                    s = s.substring(1, s.length - 1).trim()
                    changed = true
                    break
                }
            }
        }
        return s
    }

    private fun isGenericHeader(text: String): Boolean {
        return text.trim().lowercase() in GENERIC_HEADERS
    }

    private fun isGenericPromptOrHeader(text: String): Boolean {
        val lower = text.trim().lowercase()
        if (lower in GENERIC_HEADERS) return true
        return GENERIC_SUBTEXT_PROMPTS.any { lower == it || lower.startsWith(it) }
    }

    private fun isGarbageText(text: String): Boolean {
        val lower = text.trim().lowercase()
        if (lower.isEmpty()) return false
        if (lower.length > 200) return true
        return GARBAGE_PHRASES.any { it in lower }
    }
}
