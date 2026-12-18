package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. to/too/two confusion.
 * - "to much" → "too much"
 * - "me to" → "me too"  (when followed by punctuation, end-of-clause)
 * - "two go" → "to go"
 */
class HomophoneToTooTwoRule : GrammarRule {
    override val ruleId = "homophone-to-too-two"
    override val severity = Severity.WARNING
    override val displayName = "to / too / two"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        // "to much" / "to bad" / "to good" → "too much" etc.
        val toBeforeAdj = Regex("""(?i)\bto\s+(much|bad|good|well|late|early|soon|hard|fast|easy|long|short|big|small|tall|short|old|young|near|far|many|few)\b""")
        for (m in toBeforeAdj.findAll(text)) {
            val start = m.range.first
            findings += Finding(
                ruleId = ruleId,
                range = start..start + 1,
                original = text.substring(start..start + 1),
                suggestions = listOf("too"),
                message = "Did you mean \"too\"?",
                severity = severity
            )
        }
        // "me to" at end of clause → "me too"
        val meTo = Regex("""(?i)\bme\s+to\b""")
        for (m in meTo.findAll(text)) {
            val afterEnd = m.range.last + 1
            // If followed by punctuation, period, end, or "much/bad"
            val after = text.substring(afterEnd.coerceAtMost(text.length)).trimStart().take(20)
            if (after.isEmpty() || after[0] in ".!?,") {
                val toStart = m.range.first + 3 // skip "me "
                findings += Finding(
                    ruleId = ruleId,
                    range = toStart..toStart + 1,
                    original = text.substring(toStart..toStart + 1),
                    suggestions = listOf("too"),
                    message = "Did you mean \"too\"?",
                    severity = severity
                )
            }
        }
        // Repeated infinitive marker at a clause boundary: "want to go to" -> "too".
        val trailingTo = Regex("""(?i)\b(?:want|wanted|like|liked|plan|planned)\s+to\s+[a-z]+\s+to\s+(?=but\b|and\b|[.!?,]|$)""")
        for (m in trailingTo.findAll(text)) {
            val toStart = m.range.first + m.value.lowercase().lastIndexOf("to")
            findings += Finding(ruleId, toStart..toStart + 1, text.substring(toStart..toStart + 1), listOf("too"), "Did you mean \"too\"?", severity)
        }
        // Agreement after a perception statement: "Daniel saw it to, and ..." -> "too".
        // Requiring "it", a clause boundary, and a perception verb keeps ordinary
        // infinitives and prepositional uses such as "saw it to the end" untouched.
        val perceptionAgreementTo = Regex(
            """(?i)\b(?:I|you|he|she|we|they|[A-Z][a-z]+)\s+(?:saw|noticed|heard|felt)\s+it\s+to(?=\s*(?:[,.;!?]|\b(?:and|but)\b|$))"""
        )
        for (m in perceptionAgreementTo.findAll(text)) {
            val toStart = m.range.first + m.value.lowercase().lastIndexOf("to")
            findings += Finding(ruleId, toStart..toStart + 1, text.substring(toStart..toStart + 1), listOf("too"), "Use “too” to mean “also.”", severity)
        }
        // In a “who ... talking too?” question, “to” is the stranded preposition.
        val talkingTooQuestion = Regex("""(?i)\bwho\b[^.!?]{0,60}\btalking\s+too(?=\s*\?)""")
        for (m in talkingTooQuestion.findAll(text)) {
            val tooStart = text.indexOf("too", m.range.first, ignoreCase = true)
            findings += Finding(ruleId, tooStart..tooStart + 2, text.substring(tooStart..tooStart + 2), listOf("to"), "Use “to” as the preposition here.", severity)
        }
        // "want too admit" / "need too leave" -> infinitive marker "to".
        val tooBeforeInfinitive = Regex("""(?i)\b(?:want|wanted|need|needed|try|tried|plan|planned|hope|hoped|refuse|refused)\s+too\s+(?:admit|leave|go|stay|say|tell|ask|see|hear|look|watch|know|think|believe|remember|forget|open|close|enter|return|move|stop|start|continue|help|find|make|take|give|keep|be|have|do)\b""")
        for (m in tooBeforeInfinitive.findAll(text)) {
            val tooStart = text.indexOf("too", m.range.first, ignoreCase = true)
            findings += Finding(ruleId, tooStart..tooStart + 2, text.substring(tooStart..tooStart + 2), listOf("to"), "Use “to” before an infinitive verb.", severity)
        }
        // A number is required before these common plural count nouns.
        val toBeforePluralNoun = Regex("""(?i)\bto\s+(problems|questions|reasons|choices|options|tickets|books|cars|days|hours|people)\b""")
        for (m in toBeforePluralNoun.findAll(text)) {
            findings += Finding(ruleId, m.range.first..m.range.first + 1, text.substring(m.range.first..m.range.first + 1), listOf("two"), "Did you mean \"two\"?", severity)
        }
        // "two go" / "two come" / "two be" / "two see" → "to go"
        val twoBeforeVerb = Regex("""(?i)\btwo\s+(go|come|be|see|do|make|get|have|take|give|tell|know|find|think|want|need|try|leave|run|walk|sit|stand|look|watch|hear|listen|read|write|say|talk|speak|call|ask|use|put|play|work|live|die|stay|move|start|stop|open|close|buy|sell|pay|send|bring|hold|catch|keep|turn)\b""")
        for (m in twoBeforeVerb.findAll(text)) {
            val twoStart = m.range.first
            findings += Finding(
                ruleId = ruleId,
                range = twoStart..twoStart + 2,
                original = text.substring(twoStart..twoStart + 2),
                suggestions = listOf("to"),
                message = "Did you mean \"to\"?",
                severity = severity
            )
        }
        return findings
    }
}
