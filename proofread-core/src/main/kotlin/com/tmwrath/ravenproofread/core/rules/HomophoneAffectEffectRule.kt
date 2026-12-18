package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. affect/effect confusion.
 * - "effect" as noun: preceded by "the/an/no/positive/negative" + adj
 * - "affect" as verb: preceded by "to/will/can", followed by noun
 */
class HomophoneAffectEffectRule : GrammarRule {
    override val ruleId = "homophone-affect-effect"
    override val severity = Severity.WARNING
    override val displayName = "affect / effect"

    // Pattern: "the [adj?] effect" — "effect" as noun (correct)
    // Pattern: "to effect change" — "effect" as verb (correct, formal)
    // Pattern: "the affect" — "affect" as noun (rare but if "the" precedes, it's wrong)
    // Pattern: "affects me" — "affect" as verb (correct)

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // Flag "the affect" (should be "the effect")
        val theAffect = Regex("""(?i)\b(?:the|a|an|no|positive|negative|side)(?:\s+[a-z]+){0,2}\s+affect\b""")
        for (m in theAffect.findAll(text)) {
            // Find the "affect" word in this match
            val affectStart = text.lastIndexOf("affect", m.range.last, ignoreCase = true)
            if (affectStart < 0) continue
            findings += Finding(
                ruleId = ruleId,
                range = affectStart..affectStart + 5,
                original = text.substring(affectStart..affectStart + 5),
                suggestions = listOf("effect"),
                message = "Did you mean \"effect\" (noun)?",
                severity = severity
            )
        }
        // Flag "to effect [noun]" → should usually be "to affect [noun]"
        val toEffect = Regex("""(?i)\bto\s+effect\s+([a-z]+)""")
        for (m in toEffect.findAll(text)) {
            val noun = m.groupValues[1].lowercase()
            // Bare "effect change" is commonly an affect/effect error in ordinary prose.
            // Preserve the formal causative construction "effect a/an <result>".
            if (noun == "a" || noun == "an") continue
            val effectStart = text.indexOf("effect", m.range.first, ignoreCase = true)
            if (effectStart < 0) continue
            findings += Finding(
                ruleId = ruleId,
                range = effectStart..effectStart + 5,
                original = text.substring(effectStart..effectStart + 5),
                suggestions = listOf("affect"),
                message = "Did you mean \"affect\" (verb)?",
                severity = severity
            )
        }
        // Modal + effect + object is normally the verb "affect".
        val modalEffect = Regex("""(?i)\b(?:will|can|could|may|might|should|would)\s+effect\b""")
        for (m in modalEffect.findAll(text)) {
            val effectStart = text.indexOf("effect", m.range.first, ignoreCase = true)
            findings += Finding(
                ruleId = ruleId,
                range = effectStart..effectStart + 5,
                original = text.substring(effectStart..effectStart + 5),
                suggestions = listOf("affect"),
                message = "Did you mean \"affect\" (verb)?",
                severity = severity
            )
        }
        // Ordinary transitive past-tense use normally means "influenced."
        val effectedObject = Regex("""(?i)(?:\b(?:it|this|that|which|what|the\s+[a-z]+)\s+effected\s+(?:our|my|your|their|his|her|the|a|an)\b|\beffected\s+our\s+judgment\b)""")
        for (m in effectedObject.findAll(text)) {
            val start = text.indexOf("effected", m.range.first, ignoreCase = true)
            findings += Finding(ruleId, start..start + 7, text.substring(start..start + 7), listOf("affected"), "Did you mean “affected” (influenced)?", severity)
        }
        return findings
    }
}
