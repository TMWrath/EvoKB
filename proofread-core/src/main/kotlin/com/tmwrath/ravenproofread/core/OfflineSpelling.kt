package com.tmwrath.ravenproofread.core

/** Token and typo policy shared by the bundled lexicon and the dictionary-free fallback. */
internal object OfflineSpelling {
    // Consume URLs, email addresses and apostrophe words whole rather than offering to edit a fragment.
    private val token = Regex(
        """(?i:(?:[a-z][a-z0-9+.-]*://|www\.)\S+)|[\w.%+-]+@[\w.-]+|""" +
            """[\p{L}\p{M}\p{N}_]+(?:['’][\p{L}\p{M}\p{N}_]+)*"""
    )

    fun words(text: String): Sequence<MatchResult> = token.findAll(text).filter { match ->
        match.value.all { it in 'a'..'z' || it in 'A'..'Z' } &&
            (match.value.drop(1).none(Char::isUpperCase) || match.value.all(Char::isUpperCase))
    }

    val corrections = mapOf(
        "juat" to "just", "teh" to "the", "recieved" to "received", "recieve" to "receive",
        "mesage" to "message", "cleer" to "clear", "definately" to "definitely",
        "diference" to "difference", "beutiful" to "beautiful", "flowre" to "flower"
    )

    fun preserveCase(source: String, suggestion: String): String = when {
        source.all(Char::isUpperCase) -> suggestion.uppercase()
        source.first().isUpperCase() -> suggestion.replaceFirstChar(Char::uppercaseChar)
        else -> suggestion
    }
}
