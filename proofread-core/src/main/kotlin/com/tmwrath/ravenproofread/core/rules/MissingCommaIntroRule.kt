package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Detects high-confidence missing commas after introductory material. */
class MissingCommaIntroRule : GrammarRule {
    override val ruleId = "missing-comma-intro"
    override val severity = Severity.ERROR
    override val displayName = "Missing comma after intro"

    private val transitions = setOf("however", "therefore", "moreover", "furthermore", "consequently", "nevertheless", "nonetheless", "meanwhile", "otherwise", "instead")
    private val subordinators = setOf("although", "while", "because", "since", "unless", "whenever", "whereas")
    private val timeAdverbs = setOf("yesterday", "today", "tomorrow", "later", "earlier", "recently")
    private val conversationalInterjections = setOf("hey", "hi", "hello", "oh", "well")
    private val clauseStarters = setOf(
        "i", "we", "you", "he", "she", "it", "they", "are", "is", "am", "was", "were", "do", "does", "did",
        "can", "could", "would", "will", "have", "has", "had", "where", "how", "what", "why", "when", "who"
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        val starts = mutableListOf(0)
        Regex("""(?:[.!?:][\"'\u201d\u2019]*\s+|\n\s*)(?=[A-Za-z])""").findAll(text)
            .forEach { starts += it.range.last + 1 }
        for (start in starts.distinct()) checkSentence(text, start)?.let(findings::add)
        return findings
    }

    private fun checkSentence(text: String, start: Int): Finding? {
        val sentence = text.substring(start)
        val first = Regex("""^\s*([A-Za-z]+)""").find(sentence) ?: return null
        val word = first.groupValues[1]
        val lower = word.lowercase()
        val rest = sentence.substring(first.range.last + 1)
        if (rest.trimStart().startsWith(",")) return null
        // Here "however" modifies the following adjective/adverb rather than acting
        // as a sentence transition: "However hard it rained, ..."
        if (lower == "however" && Regex("""^\s+(?:hard|long|much|many|far|fast|slowly|carefully|difficult)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rest)) return null
        if (lower in timeAdverbs && Regex("""^\s+(morning|afternoon|evening)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rest)) return null

        val nextWord = Regex("""^\s+([A-Za-z]+)""").find(rest)?.groupValues?.get(1)?.lowercase()
        val end = when {
            lower in conversationalInterjections && nextWord in clauseStarters -> first.range.last
            lower in transitions -> first.range.last
            lower in timeAdverbs && word.first().isUpperCase() && rest.trimStart().firstOrNull()?.isLetter() == true -> first.range.last
            lower in subordinators -> {
                val clause = Regex("""^\s*[A-Za-z]+(?:\s+[A-Za-z]+){1,3}?(?=\s+(?:I|we|you|he|she|it|they|[Tt]he)\s+)""").find(sentence)
                clause?.range?.last ?: return null
            }
            word.lowercase().endsWith("ing") -> {
                // Participial opener: Running fast he caught the bus.
                val phrase = Regex("""^\s*[A-Za-z]+ing(?:\s+[A-Za-z]+){0,2}?(?=\s+(?:I|we|you|he|she|it|they)\s+)""").find(sentence)
                phrase?.range?.last ?: return null
            }
            lower == "in" -> {
                // Locked long-prepositional opener: In the morning the sun...
                Regex("""^\s*In\s+the\s+[A-Za-z]+(?=\s+the\s+)""").find(sentence)?.range?.last ?: return null
            }
            else -> return null
        }
        val absoluteStart = start + first.range.first
        val absoluteEnd = start + end
        if (text.substring(absoluteStart, absoluteEnd + 1).contains(',')) return null
        return Finding(ruleId, absoluteStart..absoluteEnd, text.substring(absoluteStart, absoluteEnd + 1), listOf(text.substring(absoluteStart, absoluteEnd + 1) + ","), "Missing comma after introductory phrase.", severity)
    }
}
