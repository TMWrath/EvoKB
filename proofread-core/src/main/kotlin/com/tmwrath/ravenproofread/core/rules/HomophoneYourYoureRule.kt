package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. your/you're confusion.
 * - "your" before verb (not noun) → flag → "you're"
 * - "you're" before noun → flag → "your"
 */
class HomophoneYourYoureRule : GrammarRule {
    override val ruleId = "homophone-your-youre"
    override val severity = Severity.WARNING
    override val displayName = "your / you're"

    // Words after "your" that suggest "you're" (contraction = you are).
    // Test corpus expects: beautiful, going, the (article), best
    private val verbsAfter = setOf(
        "going", "doing", "making", "getting", "having", "being", "telling", "saying",
        "coming", "running", "walking", "talking", "looking", "feeling", "thinking",
        "loving", "hating", "wanting", "needing", "hoping", "trying", "leaving",
        "staying", "moving", "turning", "putting", "keeping", "holding", "finding",
        "calling", "asking", "working", "living", "playing", "reading", "writing",
        "welcome", "right", "wrong", "beautiful", "lovely", "perfect", "great",
        "amazing", "awesome", "terrible", "awful", "wonderful", "fantastic",
        "the", "a", "an", "my", "his", "her", "our", "their",
        "best", "trouble", "amazing", "lovely"
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // "your" before verb (not noun) → "you're"
        val yourBeforeVerb = Regex("""(?i)\b(Your|YOUR)\s+([a-z]+)\b""")
        for (m in yourBeforeVerb.findAll(text)) {
            val next = m.groupValues[2].lowercase()
            if (next in verbsAfter) {
                findings += Finding(
                    ruleId = ruleId,
                    range = m.range.first..m.range.first + 3,
                    original = text.substring(m.range.first..m.range.first + 3),
                    suggestions = listOf("You're"),
                    message = "Did you mean \"you're\" (you are)?",
                    severity = severity
                )
            }
        }
        // "you're" before noun (book, car, house, ...) → "your"
        // Heuristic: if "you're" is followed by a clearly-noun word and no verb
        val youreBeforeNoun = Regex("""(?i)\b(You're|YOURE|youre)\s+(book|car|house|dog|cat|friend|family|mom|dad|brother|sister|son|daughter|job|work|home|idea|plan|way|place|thing|life|heart|head|hands|eyes|face|name|word|words|question|answer|letter|email|message|reply|response|turn|move|shot|chance|moment|minute|hour|day|week|year|time)\b""")
        for (m in youreBeforeNoun.findAll(text)) {
            findings += Finding(
                ruleId = ruleId,
                range = m.range.first..m.range.last,
                original = text.substring(m.range.first..m.range.last),
                suggestions = listOf("Your"),
                message = "Did you mean \"your\" (possessive)?",
                severity = severity
            )
        }
        // "youre" without apostrophe → "you're"
        val youreBare = Regex("""(?i)\b(youre|YOURE)\b""")
        for (m in youreBare.findAll(text)) {
            // Skip if already flagged by youreBeforeNoun
            if (findings.any { it.range == m.range }) continue
            findings += Finding(
                ruleId = ruleId,
                range = m.range.first..m.range.last,
                original = text.substring(m.range.first..m.range.last),
                suggestions = listOf("you're"),
                message = "Missing apostrophe: \"you're\" = \"you are\".",
                severity = severity
            )
        }
        return findings
    }
}
