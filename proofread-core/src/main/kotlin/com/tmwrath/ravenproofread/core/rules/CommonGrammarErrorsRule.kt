package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** High-confidence grammar errors that do not require a full syntactic parser. */
class CommonGrammarErrorsRule : GrammarRule {
    override val ruleId = "common-grammar-errors"
    override val severity = Severity.WARNING
    override val displayName = "Common grammar error"

    private val baseAfterDid = mapOf("went" to "go", "took" to "take", "wrote" to "write",
        "chose" to "choose", "spoke" to "speak", "drove" to "drive")
    private val didPast = Regex("""(?i)\bdid(?:n['’]t|[ \t]+not)[ \t]+(${baseAfterDid.keys.joinToString("|")})\b""")
    private val modalPerfect = Regex(
        """(?i)\b(could|should|would|might|must)[ \t]+of\b(?=[ \t]+(?:[a-z]+ed|been|done|gone|got|gotten|""" +
            """seen|said|had|made|taken|given|come|run|sworn|known|left|felt|found|lost|won|told|written)\b)"""
    )
    private val invertedHave = Regex("""(?i)\b(?:have|had)(?:n['’]t)?[ \t]+$""")
    private val pastAndSeen = Regex(
        """(?i)\bI[ \t]+(?:[a-z]+ed|went|ran|came|sat|stood)""" +
            """(?:[ \t]+(?:it|one|up|down|out|in|over|there|back)){0,3}[ \t]+and[ \t]+seen\b"""
    )

    override fun check(text: String): List<Finding> = buildList {
        for (match in didPast.findAll(text)) {
            val verb = match.groups[1]!!
            val base = baseAfterDid.getValue(verb.value.lowercase())
            val replacement = if (verb.value.all(Char::isUpperCase)) base.uppercase() else base
            add(Finding("base-after-did", verb.range, verb.value, listOf(replacement),
                "Use the base form after “did.”", severity))
        }
        addMatches(
            text,
            modalPerfect,
            "modal-perfect",
            { match -> match.value.replace(Regex("""(?i)\bof\b"""), "have") },
            "Use “have,” not “of,” after a modal verb."
        )
        addMatches(
            text,
            Regex("""(?i)\bneither\b[^.!?;]{0,60}\bor\b"""),
            "neither-nor",
            { match -> match.value.replace(Regex("""(?i)\bor\b"""), "nor") },
            "Use “nor” with “neither.”"
        )
        addMatches(
            text,
            Regex("""(?i)\bmore\s+(tighter|looser|faster|slower|higher|lower|bigger|smaller|better|worse|easier|harder)\b"""),
            "double-comparative",
            { match -> match.groupValues[1] },
            "Avoid a double comparative."
        )
        addMatches(
            text,
            Regex("""(?i)\b(?:newspapers?|books?|papers?|clothes?|objects?)\s+laid\b"""),
            "lay-lie-confusion",
            { match -> match.value.replace(Regex("""(?i)\blaid\b"""), "lay") },
            "Use “lay” for the past tense of “lie” (recline/remain)."
        )
        addMatches(
            text,
            Regex("""(?i)\bI\s+seen\b"""),
            "irregular-past",
            { match -> match.value.replace(Regex("""(?i)\bseen\b"""), "saw") },
            "Use “saw” for the simple past; “seen” needs a helping verb.",
            skip = { match -> invertedHave.containsMatchIn(text.take(match.range.first)) }
        )
        addMatches(
            text,
            pastAndSeen,
            "irregular-past",
            { match -> match.value.replace(Regex("""(?i)\bseen\b"""), "saw") },
            "Use “saw” for the simple past; “seen” needs a helping verb."
        )
    }

    private fun MutableList<Finding>.addMatches(
        text: String,
        regex: Regex,
        findingRuleId: String,
        replacement: (MatchResult) -> String,
        message: String,
        skip: (MatchResult) -> Boolean = { false }
    ) {
        regex.findAll(text).forEach { match ->
            if (skip(match)) return@forEach
            add(
                Finding(
                    ruleId = findingRuleId,
                    range = match.range,
                    original = match.value,
                    suggestions = listOf(replacement(match)),
                    message = message,
                    severity = severity
                )
            )
        }
    }
}
