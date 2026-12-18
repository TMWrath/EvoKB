package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.Finding
import com.tmwrath.ravenproofread.core.GrammarRule
import com.tmwrath.ravenproofread.core.Severity

/** Narrow style hint for "repeated ... again" redundancy. */
class RepeatedAgainRedundancyRule : GrammarRule {
    override val ruleId = "redundancy-repeated-again"
    override val severity = Severity.HINT
    override val displayName = "Redundancy"

    override fun check(text: String): List<Finding> =
        Regex("""(?i)\brepeated\s+((?:my|your|his|her|our|their|the)\s+)?([a-z]+)\s+again\b""")
            .findAll(text)
            .map { match ->
                val replacement = match.value.replace(Regex("""(?i)\s+again$"""), "")
                Finding(
                    ruleId = ruleId,
                    range = match.range,
                    original = match.value,
                    suggestions = listOf(replacement),
                    message = "“Repeated” already conveys that this happened again.",
                    severity = severity
                )
            }
            .toList()
}
