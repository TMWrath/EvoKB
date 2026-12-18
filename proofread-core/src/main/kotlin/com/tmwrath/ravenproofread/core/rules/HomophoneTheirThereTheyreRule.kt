package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. their/there/they're confusion.
 * - "theyre" (no apostrophe) → always flag → "they're"
 * - "there" + noun without determiner → flag → "their" ("there house")
 * - "their" before verb → flag → "there" or "they're"
 */
class HomophoneTheirThereTheyreRule : GrammarRule {
    override val ruleId = "homophone-their-there-theyre"
    override val severity = Severity.WARNING
    override val displayName = "their / there / they're"

    private val deicticVerbs = setOf(
        "goes", "went", "comes", "came", "sits", "sat", "lies", "lay", "stands",
        "stood", "is", "was", "are", "were", "will", "would", "should", "could",
        "might", "may", "can", "shall", "has", "have", "had", "do", "does", "did",
        "exists", "existed", "remains", "remained", "appears", "appeared",
        "seems", "seemed"
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // 1. "theyre" without apostrophe → always flag
        val theyre = Regex("""(?i)\b(Theyre|THEYRE)\b""")
        for (m in theyre.findAll(text)) {
            findings += Finding(
                ruleId = ruleId,
                range = m.range.first..m.range.last,
                original = text.substring(m.range.first..m.range.last),
                suggestions = listOf("They're"),
                message = "Missing apostrophe: \"they're\" = \"they are\".",
                severity = severity
            )
        }
        // 2. "there" + noun without determiner → flag (lowercase "there")
        // Pattern: "There house" / "There cat" → possessive should be "their"
        val thereNoun = Regex("""\b(There|THERE)\s+([a-z]+)\b""")
        for (m in thereNoun.findAll(text)) {
            val after = m.groupValues[2].lowercase()
            if (after in deicticVerbs) continue
            // If next word is a determiner ("the house"), "there the house" is wrong too
            // but more common is "there house" with noun → flag
            findings += Finding(
                ruleId = ruleId,
                range = m.range.first..m.range.first + 4,
                original = text.substring(m.range.first..m.range.first + 4),
                suggestions = listOf("Their"),
                message = "Did you mean \"their\" (possessive)?",
                severity = severity
            )
        }
        // 3. "their" before verb → flag
        // Pattern: "Their is/are/was/were" → should be "There is/are..."
        val theirBeforeVerb = Regex("""(?i)\b(Their|THEIR)\s+(is|are|was|were|will|would|has|have|had|goes|comes|sits|stands|lies|exists|remains|appears|seems|may|might|can|could|should|shall|does|do|did|going|it)\b""")
        for (m in theirBeforeVerb.findAll(text)) {
            findings += Finding(
                ruleId = ruleId,
                range = m.range.first..m.range.first + 4,
                original = text.substring(m.range.first..m.range.first + 4),
                suggestions = if (m.groupValues[2].equals("going", ignoreCase = true)) listOf("They're") else listOf("There"),
                message = "Did you mean \"there\" or \"they're\"?",
                severity = severity
            )
        }
        return findings
    }
}
