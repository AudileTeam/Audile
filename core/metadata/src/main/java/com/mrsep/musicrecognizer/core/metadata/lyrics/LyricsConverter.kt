package com.mrsep.musicrecognizer.core.metadata.lyrics

import com.mrsep.musicrecognizer.core.domain.track.model.SyncedLyrics
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LyricsConverter {

    fun parseFromString(input: String, parseMetadata: Boolean): SyncedLyricsWithMetadata? {
        val parsedLines = mutableListOf<SyncedLyrics.Line>()
        val metadata = mutableMapOf<String, String>()
        val seenTimestamps = hashSetOf<Duration>()

        for (rawLine in input.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val tags = readLeadingTimeTags(line)
            if (tags != null) {
                val content = line.substring(tags.last().endIndex).stripWordTimeTags().trim()
                for ((timestamp) in tags) {
                    if (!seenTimestamps.add(timestamp)) return null
                    parsedLines.add(SyncedLyrics.Line(timestamp, content))
                }
            } else if (parseMetadata) {
                readMetadataEntry(line)?.let { (key, value) -> metadata[key] = value }
            }
        }

        if (parsedLines.none { it.content.isNotBlank() }) return null
        parsedLines.sortBy { it.timestamp }
        return SyncedLyricsWithMetadata(metadata, parsedLines)
    }

    fun formatToString(lyrics: SyncedLyricsWithMetadata, formatMetadata: Boolean): String {
        val output = StringBuilder()
        if (formatMetadata) {
            for ((tag, value) in lyrics.metadata) {
                output.append('[').append(tag).append(':').append(value).appendLine("]")
            }
        }
        val lines = lyrics.lines
            .filter { it.timestamp in Duration.ZERO..5_999_999.milliseconds }
            .sortedBy { it.timestamp }
            .groupBy { it.content }
        for ((content, group) in lines) {
            for ((timestamp) in group) output.appendLrcTimeTag(timestamp)
            output.appendLine(content)
        }
        return output.toString().trim()
    }

    private fun readLeadingTimeTags(line: String): List<ParsedTime>? {
        val tags = mutableListOf<ParsedTime>()
        var index = 0
        while (true) {
            val tag = readLineTimeTag(line, index) ?: break
            tags += tag
            index = tag.endIndex
        }
        return tags.takeIf { it.isNotEmpty() }
    }

    private fun readLineTimeTag(text: String, start: Int): ParsedTime? {
        if (start >= text.length || text[start] != '[') return null
        val time = readTime(text, start + 1) ?: return null
        if (time.endIndex >= text.length || text[time.endIndex] != ']') return null
        return ParsedTime(time.timestamp, time.endIndex + 1)
    }

    // We can add support for enhanced LRC if we find a reliable source. Drop word timestamps for now.
    private fun String.stripWordTimeTags(): String {
        if (indexOf('<') < 0) return this
        val stripped = StringBuilder(length)
        var index = 0
        var removedAny = false
        while (index < length) {
            val tagEnd = endOfWordTimeTag(index)
            if (tagEnd != null) {
                stripped.append(' ')
                index = tagEnd
                removedAny = true
            } else {
                stripped.append(this[index])
                index++
            }
        }
        if (!removedAny) return this
        return stripped.collapseWhitespaceRuns()
    }

    private fun String.endOfWordTimeTag(start: Int): Int? {
        if (start >= length || this[start] != '<') return null
        val time = readTime(this, start + 1) ?: return null
        if (time.endIndex >= length || this[time.endIndex] != '>') return null
        return time.endIndex + 1
    }

    private fun readTime(text: String, start: Int): ParsedTime? {
        val minutes = readTwoDigits(text, start) ?: return null
        var index = start + 2
        if (index >= text.length || text[index] != ':') return null
        val seconds = readTwoDigits(text, index + 1) ?: return null
        index += 3
        var fractionMillis = 0
        if (index < text.length && (text[index] == '.' || text[index] == ':')) {
            index++
            val fractionStart = index
            var value = 0
            while (index < text.length && index - fractionStart < 3 && text[index] in '0'..'9') {
                value = value * 10 + (text[index] - '0')
                index++
            }
            val digits = index - fractionStart
            if (digits == 0) return null
            // One more digit means the tag does not match, do not keep the first three.
            if (index < text.length && text[index] in '0'..'9') return null
            // 1 digit is tenths, 2 is centiseconds, 3 is milliseconds.
            fractionMillis = when (digits) {
                1 -> value * 100
                2 -> value * 10
                else -> value
            }
        }
        val timestamp = (minutes * 60_000L + seconds * 1_000L + fractionMillis).milliseconds
        return ParsedTime(timestamp, index)
    }

    private fun readTwoDigits(text: String, start: Int): Int? {
        if (start + 1 >= text.length) return null
        val tens = text[start]
        val ones = text[start + 1]
        if (tens !in '0'..'9' || ones !in '0'..'9') return null
        return (tens - '0') * 10 + (ones - '0')
    }

    private fun readMetadataEntry(line: String): Pair<String, String>? {
        if (line.length < 4 || line.first() != '[' || line.last() != ']') return null
        val colon = line.indexOf(':', startIndex = 1)
        if (colon <= 1 || colon >= line.lastIndex) return null
        val key = line.substring(1, colon).trim().lowercase()
        val value = line.substring(colon + 1, line.lastIndex).trim()
        if (key.isEmpty() || value.isEmpty()) return null
        return key to value
    }

    private fun StringBuilder.collapseWhitespaceRuns(): String {
        val collapsed = StringBuilder(length)
        var index = 0
        while (index < length) {
            val character = this[index]
            if (!character.isWhitespace()) {
                collapsed.append(character)
                index++
                continue
            }
            var end = index + 1
            while (end < length && this[end].isWhitespace()) end++
            if (end - index == 1) collapsed.append(character) else collapsed.append(' ')
            index = end
        }
        return collapsed.toString()
    }

    private fun StringBuilder.appendLrcTimeTag(timestamp: Duration) {
        val millis = timestamp.inWholeMilliseconds
        append('[')
        appendTwoDigits((millis / 60_000).toInt())
        append(':')
        appendTwoDigits(((millis / 1_000) % 60).toInt())
        append('.')
        val fractionMillis = (millis % 1_000).toInt()
        if (fractionMillis % 10 == 0) {
            appendTwoDigits(fractionMillis / 10)
        } else {
            appendThreeDigits(fractionMillis)
        }
        append(']')
    }

    private fun StringBuilder.appendTwoDigits(value: Int) {
        append('0' + value / 10)
        append('0' + value % 10)
    }

    private fun StringBuilder.appendThreeDigits(value: Int) {
        append('0' + value / 100)
        append('0' + (value / 10) % 10)
        append('0' + value % 10)
    }

    private data class ParsedTime(val timestamp: Duration, val endIndex: Int)
}

data class SyncedLyricsWithMetadata(
    val metadata: Map<String, String>,
    val lines: List<SyncedLyrics.Line>,
) {
    val title: String? get() = metadata[TAG_TITLE]
    val artist: String? get() = metadata[TAG_ARTIST]
    val album: String? get() = metadata[TAG_ALBUM]
    val author: String? get() = metadata[TAG_AUTHOR]

    val length: Duration? get() = metadata[TAG_LENGTH]
        ?.split(":", limit = 2)
        ?.mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        ?.takeIf { it.size == 2 }
        ?.let { it[0].minutes + it[1].seconds }

    val offset: Duration get() = metadata[TAG_OFFSET]
        ?.toIntOrNull()?.milliseconds
        ?: Duration.ZERO

    fun copyAndShiftByOffset(shift: Duration): SyncedLyricsWithMetadata? {
        if (shift == Duration.ZERO) return copy()
        if ((lines.first().timestamp + shift).isNegative()) return null
        val newMetadataOffset = (this.offset - shift).inWholeMilliseconds.toString()
        return copy(
            metadata = metadata + (TAG_OFFSET to newMetadataOffset),
            lines = lines.map { it.copy(timestamp = it.timestamp + shift) }
        )
    }

    companion object {
        const val TAG_TITLE = "ti"
        const val TAG_ARTIST = "ar"
        const val TAG_ALBUM = "al"
        const val TAG_AUTHOR = "au"
        const val TAG_LENGTH = "length"
        const val TAG_OFFSET = "offset"
    }
}
