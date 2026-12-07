package ir.imana.messenger.ui.screens

import ir.imana.messenger.sms.GsmUtils

data class MessageStats(
    val characters: Int,
    val charactersWithoutSpaces: Int,
    val words: Int,
    val lines: Int,
    val segments: Int,
    val encodingLabel: String,
    val perSegment: Int,
    val remainingInLastSegment: Int,
)

fun messageStats(body: String): MessageStats {
    val segments = GsmUtils.analyze(body)
    return MessageStats(
        characters = body.length,
        charactersWithoutSpaces = body.count { !it.isWhitespace() },
        words = body.trim().split(WHITESPACE).count { it.isNotEmpty() },
        lines = if (body.isEmpty()) 0 else body.lines().size,
        segments = segments.count,
        encodingLabel = segments.encodingLabel,
        perSegment = segments.perSegment,
        remainingInLastSegment = segments.remainingInLastSegment,
    )
}

private val WHITESPACE = Regex("\\s+")
