package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. loose/loose vs lose confusion.
 * - "don't loose" / "won't loose" / "to loose" / "loose weight" → "lose"
 * - "loose clothing" / "loose tooth" → correct
 */
class HomophoneLooseLoseRule : GrammarRule {
    override val ruleId = "homophone-loose-lose"
    override val severity = Severity.WARNING
    override val displayName = "loose / lose"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // "don't loose" / "won't loose" / "will loose" / "to loose" / "we'll loose"
        val loseContext = Regex("""(?i)\b(don't|won't|will|would|to|we'll|you'll|they'll|i'll|he'll|she'll|it'll|let's|don't|can|could|might|may|must|should)\s+loose\b""")
        for (m in loseContext.findAll(text)) {
            val looseStart = m.range.last - 4
            findings += Finding(
                ruleId = ruleId,
                range = looseStart..m.range.last,
                original = text.substring(looseStart..m.range.last),
                suggestions = listOf("lose"),
                message = "Did you mean \"lose\" (verb)?",
                severity = severity
            )
        }
        // "loose weight" / "loose my job" / "loose the game" → lose
        val looseWeight = Regex("""(?i)\b(Loose|loose)\s+(?:my\s+)?(weight|job|game|match|race|contest|battle|war|money|time|track|control|faith|hope|courage|patience|temper|mind|head|balance|footing|ground|sight|focus|keys)\b""")
        for (m in looseWeight.findAll(text)) {
            val looseStart = text.indexOf(m.groupValues[1], m.range.first, ignoreCase = true)
            findings += Finding(
                ruleId = ruleId,
                range = looseStart..looseStart + 4,
                original = text.substring(looseStart..looseStart + 4),
                suggestions = listOf("lose"),
                message = "Did you mean \"lose\"?",
                severity = severity
            )
        }
        return findings
    }
}
