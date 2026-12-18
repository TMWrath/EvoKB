package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Flags dense clusters of adverbs/intensifiers, not isolated descriptive use. */
class AdverbOveruseRule(private val maxPer500Words: Int = 4) : GrammarRule {
    override val ruleId = "adverb-overuse"
    override val severity = Severity.HINT
    override val displayName = "Adverb overuse"

    private val intensifiers = setOf("very", "really", "truly", "deeply", "softly", "gently", "quietly", "quickly")

    override fun check(text: String): List<Finding> {
        val matches = Regex("""(?i)\b[A-Za-z]+\b""").findAll(text).filter { it.value.lowercase() in intensifiers }.toList()
        val words = matches.map { it.value.lowercase() }
        val overused = matches.size >= 3 ||
            ("very" in words && "really" in words) ||
            ("quietly" in words && "softly" in words)
        if (!overused) return emptyList()
        val first = matches.first()
        return listOf(Finding(ruleId, first.range, first.value, emptyList(), "Dense adverb use may weaken the sentence.", severity))
    }
}
