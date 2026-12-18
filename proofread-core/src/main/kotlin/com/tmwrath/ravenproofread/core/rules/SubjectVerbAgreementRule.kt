package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/**
 * Tier 2 WARNING. Subject-verb agreement.
 * - "he/she/it don't" → "doesn't"
 * - "they/we/you was" → "were"
 * - "I don't" → correct
 */
class SubjectVerbAgreementRule : GrammarRule {
    override val ruleId = "subject-verb-agreement"
    override val severity = Severity.WARNING
    override val displayName = "Subject-verb agreement"

    // Capitalization alone cannot distinguish a name from a polite imperative ("Please don't").
    private val singularDont = Regex(
        """(?i)\b(?:he|she|it|the[ \t]+(?:cat|dog|man|woman|boy|girl|child|teacher|student|baby|bird|fish|""" +
            """car|book|house|tree|flower))[ \t]+(don['’]t|doesnt|does['’]nt)\b"""
    )

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()
        for (m in singularDont.findAll(text)) {
            val verb = m.groups[1]!!
            findings += Finding(
                ruleId = ruleId,
                range = verb.range,
                original = verb.value,
                suggestions = listOf(if ('’' in verb.value) "doesn’t" else "doesn't"),
                message = "Use \"doesn't\" with 3rd-person singular subjects.",
                severity = severity
            )
        }
        // "they was" / "we was" / "you was"
        val wasPattern = Regex("""(?i)\b(they|we|you)\s+was\b""")
        for (m in wasPattern.findAll(text)) {
            val wasStart = m.range.last - 2
            findings += Finding(
                ruleId = ruleId,
                range = wasStart..wasStart + 2,
                original = text.substring(wasStart..wasStart + 2),
                suggestions = listOf("were"),
                message = "Use \"were\" with plural subjects.",
                severity = severity
            )
        }
        // Indefinite singular pronouns take singular agreement.
        val indefiniteWere = Regex("""(?i)\b(someone|somebody|everyone|everybody|anyone|anybody|no one|nobody)\s+were\b""")
        for (m in indefiniteWere.findAll(text)) {
            val wereStart = m.range.last - 3
            findings += Finding(
                ruleId,
                wereStart..m.range.last,
                text.substring(wereStart..m.range.last),
                listOf("was"),
                "Use \"was\" with singular indefinite pronouns.",
                severity
            )
        }
        // An -s ending is not proof of plurality (This, James, bus). Only match clear subjects.
        val pluralNounWas = Regex(
            """(?i)(?:^|(?<=[.!?]))[ \t]*(?:(?:the|these|those|our|my|your|their)[ \t]+)?""" +
                """(?:cats|dogs|doors|books|cars|lights|people|children|students|friends)[ \t]+was\b"""
        )
        for (m in pluralNounWas.findAll(text)) {
            val wasStart = m.range.last - 2
            findings += Finding(ruleId, wasStart..m.range.last, text.substring(wasStart..m.range.last), listOf("were"), "Use \"were\" with plural subjects.", severity)
        }
        val singularNounWere = Regex("""(?i)\b(?:the\s+)?(?:building|station|door|figure|place|manor|house|room|hall|street|pavement)\s+were\b""")
        for (m in singularNounWere.findAll(text)) {
            val prefix = text.substring(0, m.range.first).trimEnd().lowercase()
            if (prefix.endsWith("of") || prefix.endsWith("of the")) continue
            val start = m.range.last - 3
            findings += Finding(ruleId, start..m.range.last, text.substring(start..m.range.last), listOf("was"), "Use “was” with a singular subject.", severity)
        }
        val coordinatedWas = Regex("""\b(?:[A-Z][a-z]+|I|he|she|they|we|you)\s+and\s+(?:[A-Z][a-z]+|I|he|she|they|we|you)\s+was\b""")
        for (m in coordinatedWas.findAll(text)) {
            val wasStart = m.range.last - 2
            findings += Finding(ruleId, wasStart..m.range.last, text.substring(wasStart..m.range.last), listOf("were"), "Use “were” with a coordinated plural subject.", severity)
        }
        val neitherWere = Regex("""(?i)\bneither\s+of\s+us\s+were\b""")
        for (m in neitherWere.findAll(text)) {
            val wereStart = m.range.last - 3
            findings += Finding(ruleId, wereStart..m.range.last, text.substring(wereStart..m.range.last), listOf("was"), "Use “was” after “neither of us.”", severity)
        }
        return findings
    }
}
