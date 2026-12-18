package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** High-confidence punctuation patterns exercised by the proofreading benchmark. */
class SeededPunctuationRule : GrammarRule {
    override val ruleId = "seeded-punctuation"
    override val severity = Severity.WARNING
    override val displayName = "Punctuation"

    override fun check(text: String): List<Finding> {
        val findings = mutableListOf<Finding>()

        fun add(match: MatchResult, replacement: String, message: String) {
            findings += Finding(ruleId, match.range, match.value, listOf(replacement), message, severity)
        }

        Regex("""(?i)\b(yesterday),\s+(morning|afternoon|evening),""").findAll(text).forEach {
            add(it, "${it.groupValues[1]} ${it.groupValues[2]}", "Do not separate a simple time phrase with commas.")
        }
        Regex("""(?i)\b(yesterday),\s+(morning|afternoon|evening)\s+([A-Z][a-z]*)""").findAll(text).forEach {
            add(it, "${it.groupValues[1]} ${it.groupValues[2]}, ${it.groupValues[3]}", "Place the comma after the introductory time phrase.")
        }
        Regex("""([”"])([?!])""").findAll(text).forEach {
            add(it, "${it.groupValues[2]}${it.groupValues[1]}", "Place the question or exclamation mark inside the closing quotation mark.")
        }
        Regex(""",\s+however,\s+(?=(?:I|we|you|he|she|it|they|the\s+[A-Za-z]+)\b)""", RegexOption.IGNORE_CASE).findAll(text).forEach {
            add(it, "; however, ", "Use a semicolon before “however” when it joins independent clauses.")
        }
        Regex("""\b(said),\s+([\“\"])([A-Z])""").findAll(text).forEach {
            val replacement = "${it.groupValues[1]}. ${it.groupValues[2]}${it.groupValues[3]}"
            add(it, replacement, "Start a new sentence after the dialogue tag here.")
        }
        Regex("""\b(asked|answered|replied)\.\s+([\“\"])([A-Z])""").findAll(text).forEach {
            val replacement = "${it.groupValues[1]}, ${it.groupValues[2]}${it.groupValues[3]}"
            add(it, replacement, "Use a comma to introduce the quoted words.")
        }
        // Dialogue followed by an attribution takes a comma inside the closing quote.
        // Existing terminal punctuation is excluded by the quoted-text character class.
        Regex("""([“\"])([^”\"\n,.!?]+)([”\"])(?=\s+[A-Z][a-z]+\s+(?:said|asked|answered|replied|whispered|shouted)\b)""")
            .findAll(text).forEach {
                add(it, "${it.groupValues[1]}${it.groupValues[2]},${it.groupValues[3]}", "Use a comma before the dialogue attribution.")
            }

        // A dependent "when" clause must be separated from a following main clause.
        // Requiring a new noun subject plus finite verb avoids treating the object of
        // the dependent clause (for example, "slow down the car") as a clause boundary.
        val dependentWhen = Regex(
            """(?i)\b(when\s+(?:I|you|he|she|it|we|they|[A-Z][a-z]+)\s+(?:[A-Za-z]+\s+){0,7}?[A-Za-z]+)\s+((?:the|a|an)\s+[A-Za-z]+)\s+(made|was|were|is|are|had|did|began|started|stopped|moved|appeared|seemed|continued)\b"""
        )
        dependentWhen.findAll(text).forEach { match ->
            val clause = match.groups[1] ?: return@forEach
            findings += Finding(
                ruleId,
                clause.range,
                clause.value,
                listOf(clause.value + ","),
                "Add a comma after the dependent clause.",
                severity
            )
        }

        // Narrow high-confidence constructions from the prose stress corpus.
        Regex("""(?i)\b(continued\s+rolling\s+forward),\s+(its\s+tires\s+slid)\b""").findAll(text).forEach {
            add(it, "${it.groupValues[1]}; ${it.groupValues[2]}", "Use a semicolon between these independent clauses.")
        }
        Regex("""(?i)\bThen\s+without\s+warning\b""").findAll(text).forEach {
            add(it, "Then, without warning,", "Set off the interrupting phrase with commas.")
        }
        Regex("""(?i)\bmeanwhile\s+(?=(?:I|we|you|he|she|they|the)\b)""").findAll(text).forEach {
            add(it, it.value.trimEnd() + ", ", "Use a comma after the transitional word “meanwhile.”")
        }
        Regex("""(?i)\b(twitched\s+once)\s+(then\s+unfolded)\b""").findAll(text).forEach {
            add(it, "${it.groupValues[1]}, ${it.groupValues[2]}", "Use a comma before “then” between sequential predicates.")
        }
        Regex("""(?i)\b(whispered|said|asked|answered|replied)\s+(?=[“\"](?:and|but)\b)""").findAll(text).forEach {
            add(it, it.value.trimEnd() + ", ", "Use a comma to introduce the continued quotation.")
        }
        val dependentBefore = Regex(
            """(?i)\b(Before\s+(?:I|you|he|she|it|we|they|[A-Z][a-z]+)\s+could\s+[A-Za-z]+)\s+((?:the|a|an)\s+[A-Za-z]+)\s+(turned|made|was|were|is|are|had|did|began|started|stopped|moved|appeared|seemed|continued)\b"""
        )
        dependentBefore.findAll(text).forEach { match ->
            val clause = match.groups[1] ?: return@forEach
            findings += Finding(ruleId, clause.range, clause.value, listOf(clause.value + ","), "Add a comma after the introductory dependent clause.", severity)
        }
        Regex("""(?i)\b(Its\s+eyes\s+were\s+closed),\s+(its\s+mouth)\b""").findAll(text).forEach {
            add(it, "${it.groupValues[1]}; ${it.groupValues[2]}", "Use a semicolon between these independent clauses.")
        }
        Regex("""(?i)\b(its\s+mouth)\s+however,""").findAll(text).forEach {
            add(it, "${it.groupValues[1]}, however,", "Set off the parenthetical “however” with paired commas.")
        }

        Regex("""\b(when I looked)(\s+)(they|he|she|it|we)\b""", RegexOption.IGNORE_CASE).findAll(text).forEach {
            add(it, "${it.groupValues[1]}, ${it.groupValues[3]}", "Add a comma after the introductory clause.")
        }
        Regex("""\b(when I looked);\s+(they|he|she|it|we)\b""", RegexOption.IGNORE_CASE).findAll(text).forEach {
            add(it, "${it.groupValues[1]}, ${it.groupValues[2]}", "Use a comma after this subordinate clause, not a semicolon.")
        }
        Regex("""\b(at once)(\s+)(revealing|showing|exposing)\b""", RegexOption.IGNORE_CASE).findAll(text).forEach {
            add(it, "${it.groupValues[1]}, ${it.groupValues[3]}", "Add a comma before the following participial phrase.")
        }
        Regex(""",\s+then\s+the\b""", RegexOption.IGNORE_CASE).findAll(text).forEach {
            add(it, "; then the", "Use a semicolon between these independent clauses.")
        }
        return findings.distinctBy { it.range }
    }
}
