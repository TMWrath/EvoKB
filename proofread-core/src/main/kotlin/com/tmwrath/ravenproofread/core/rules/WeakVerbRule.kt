package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 3 HINT. PASSIVE VOICE only — was/were + past participle.
 * Skips past continuous ("was walking" is allowed, not passive).
 */
class WeakVerbRule(
    private val threshold: Int = 3
) : GrammarRule {
    override val ruleId = "weak-verb"
    override val severity = Severity.HINT
    override val displayName = "Weak verb / passive voice"

    // Common past participles (imperfect)
    private val pastParticiples = setOf(
        "broken", "eaten", "given", "taken", "made", "done", "seen", "known",
        "spoken", "written", "driven", "ridden", "hidden", "stolen", "chosen",
        "forgotten", "frozen", "beaten", "bitten", "drawn", "grown", "flown",
        "thrown", "blown", "known", "shown", "worn", "torn", "sworn",
        "brought", "bought", "fought", "caught", "taught", "thought",
        "told", "sold", "held", "built", "sent", "spent", "kept", "slept",
        "left", "wept", "felt", "dealt", "meant", "dreamt",
        "cut", "put", "set", "let", "hit", "shut", "quit", "split", "spread",
        "found", "said", "told", "paid", "laid", "led", "fed", "fled", "bled",
        "read", "met", "had", "made", "lost", "cost",
        "started", "stopped", "opened", "closed", "ended", "decided", "changed",
        "moved", "shown", "called", "asked", "told", "liked", "loved", "wanted",
        "tried", "needed", "hoped", "helped", "showed", "watched", "played",
        "looked", "worked", "lived", "walked", "talked", "turned", "stayed",
        "brought", "bought", "fought", "sought"
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        val pattern = Regex("""(?i)\b(was|were|is\s+being|are\s+being)\s+([a-z]+)\b""")
        for (m in pattern.findAll(text)) {
            val verb = m.groupValues[2].lowercase()
            // Skip continuous (verb.ing) — that's past continuous, not passive
            if (verb.endsWith("ing")) continue
            // Check past participle
            if (verb !in pastParticiples) continue
            if ((m.groupValues[1].equals("was", true) || m.groupValues[1].equals("were", true)) && !text.substring(m.range.last + 1).contains(Regex("""(?i)\bby\b"""))) continue
            val wasStart = m.range.first
            findings += Finding(
                ruleId = ruleId,
                range = wasStart..m.range.last,
                original = text.substring(wasStart..m.range.last),
                suggestions = emptyList(),
                message = "Consider active voice instead of passive.",
                severity = severity
            )
        }
        return findings
    }
}
