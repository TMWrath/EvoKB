package com.tmwrath.evokb.proofread

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.Severity
import com.tmwrath.ravenproofread.core.SpellChecker

/** Adapts EvoKB's deterministic autocorrect candidate provider to Raven findings. */
class EvoKbSpellChecker(
    private val correctionsFor: (String) -> List<String>
) : SpellChecker {
    override fun check(text: String): List<Finding> {
        return WORD.findAll(text).mapNotNull { match ->
            val original = match.value
            val replacements = correctionsFor(original)
                .filterNot { it.equals(original, ignoreCase = false) }
                .distinctBy { it.lowercase() }
            if (replacements.isEmpty()) return@mapNotNull null

            Finding(
                ruleId = RULE_ID,
                range = match.range,
                original = original,
                suggestions = replacements.map { matchCase(original, it) },
                message = "\"$original\" may be misspelled.",
                severity = Severity.ERROR
            )
        }.toList()
    }

    private fun matchCase(original: String, replacement: String): String {
        return if (original.firstOrNull()?.isUpperCase() == true) {
            replacement.replaceFirstChar { it.uppercase() }
        } else {
            replacement
        }
    }

    companion object {
        const val RULE_ID = "evokb-spell-check"
        private val WORD = Regex("[A-Za-z]+(?:'[A-Za-z]+)?")
    }
}
