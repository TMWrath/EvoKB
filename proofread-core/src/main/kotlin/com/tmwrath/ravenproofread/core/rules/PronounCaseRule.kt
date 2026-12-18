package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. Pronoun case errors.
 * - "me and him went" → "he and I went"
 * - "between you and I" → "between you and me"
 * - "her and I are" → "she and I are"
 * - "give it to John and I" → "give it to John and me"
 */
class PronounCaseRule : GrammarRule {
    override val ruleId = "pronoun-case"
    override val severity = Severity.WARNING
    override val displayName = "Pronoun case"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // "me and him/her" before verb → flag both
        val pattern1 = Regex("""(?i)\b(me\s+and\s+(?:him|her))\s+([a-z]+)""")
        for (m in pattern1.findAll(text)) {
            val phrase = m.groupValues[1]
            val verb = m.groupValues[2].lowercase()
            // After this phrase should be a verb — flag the wrong-case phrase
            val newPhrase = phrase
                .replace("me and him", "he and I", ignoreCase = true)
                .replace("me and her", "she and I", ignoreCase = true)
            val start = m.range.first
            findings += Finding(
                ruleId = ruleId,
                range = start..start + phrase.length - 1,
                original = text.substring(start..start + phrase.length - 1),
                suggestions = listOf(newPhrase),
                message = "Use subject case \"$newPhrase\" before a verb.",
                severity = severity
            )
        }
        // "me and Mara went/was" -> "Mara and I went/was".
        val meAndName = Regex("""\b(?i:me\s+and\s+)([A-Z][a-z]+)\s+(?i:am|is|are|was|were|went|walked|ran|saw|heard|noticed|wanted|felt|stood|waited)\b""")
        for (m in meAndName.findAll(text)) {
            val phraseEnd = m.range.first + "me and ".length + m.groupValues[1].length - 1
            val original = text.substring(m.range.first..phraseEnd)
            findings += Finding(ruleId, m.range.first..phraseEnd, original, listOf("${m.groupValues[1]} and I"), "Use subject case and place the other person first.", severity)
        }
        // "you and I" after preposition → flag → "you and me"
        val pattern2 = Regex("""(?i)\b(to|for|with|from|by|at|on|in|of|about|against|between|among|through|during|before|after|under|over|above|below|behind|beside|near|around)\s+you\s+and\s+I\b""")
        for (m in pattern2.findAll(text)) {
            val start = m.range.first + m.groupValues[1].length + 1
            findings += Finding(
                ruleId = ruleId,
                range = start..m.range.last,
                original = text.substring(start..m.range.last),
                suggestions = listOf(text.substring(start..m.range.last).replace("you and I", "you and me", ignoreCase = true)),
                message = "Use object case \"you and me\" after a preposition.",
                severity = severity
            )
        }
        // "her and I" before verb → flag → "she and I"
        val pattern3 = Regex("""(?i)\b(her\s+and\s+I)\s+([a-z]+)""")
        for (m in pattern3.findAll(text)) {
            val start = m.range.first
            findings += Finding(
                ruleId = ruleId,
                range = start..m.range.last,
                original = text.substring(start..m.range.last),
                suggestions = listOf(text.substring(start..m.range.last).replace("her and I", "she and I", ignoreCase = true)),
                message = "Use subject case \"she and I\".",
                severity = severity
            )
        }
        // "I" as last token in "X and I" + verb-after → flag if "and I" at subject position
        // (He and I went = OK; give it to me and I = wrong)
        val pattern4 = Regex("""(?i)\b(me|him|her)\s+and\s+I\s+([a-z]+)""")
        for (m in pattern4.findAll(text)) {
            // "Me and I went" → "We went" or similar. Heuristic: this is wrong regardless.
            // Skip if preceded by a verb (then it's already subject)
            val preText = text.substring(0, m.range.first).trimEnd()
            if (preText.isNotEmpty() && preText.last().isLetter()) {
                val preWord = preText.split(Regex("""\s+""")).last().lowercase()
                if (preWord in setOf("to", "for", "with", "from", "by", "at", "on", "in", "of", "about",
                    "between", "among", "through", "during", "before", "after", "under", "over",
                    "above", "below", "behind", "beside", "near", "around")) continue
            }
            val start = m.range.first
            findings += Finding(
                ruleId = ruleId,
                range = start..m.range.last,
                original = text.substring(start..m.range.last),
                suggestions = listOf(text.substring(start..m.range.last).replace(Regex("""(?i)(\w+)\s+and\s+I"""), "$1 and me")),
                message = "Use object case before a verb.",
                severity = severity
            )
        }
        val compoundObject = Regex("""(?i)\bto\s+([A-Z][a-z]+)\s+and\s+I\b""")
        for (m in compoundObject.findAll(text)) {
            val iStart = m.range.last
            findings += Finding(ruleId, iStart..iStart, text.substring(iStart..iStart), listOf("me"), "Use object case \"me\" after a preposition.", severity)
        }
        return findings
    }
}
