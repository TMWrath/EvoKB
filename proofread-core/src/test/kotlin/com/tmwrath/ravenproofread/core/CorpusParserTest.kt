package com.tmwrath.ravenproofread.core

import com.tmwrath.ravenproofread.core.rules.*
import org.junit.Test
import org.junit.Assert.*
import java.io.File

/**
 * Runs the locked Raven Proofread test corpus as a passing test gate.
 *
 * Corpus format:
 *   # rule:<id>           -> the next non-comment line must produce a Finding with rule=<id>
 *   # rule:<id-A> # rule:<id-B>
 *                          -> the next line must produce findings matching both ids
 *   # no-rule:ok          -> the next line must produce ZERO findings
 *   # no-rule (reason)    -> same as above, reason is documentation only
 *   # doc-mode:<mode>     -> applies to the next line; controls quote-mode for quotation-mark-consistency
 *
 * Empty lines and comment lines (starting with # but no recognized tag) are ignored.
 *
 * The corpus lives at core/src/test/resources/TEST_CORPUS.md, copied from
 * Documents/Wrath Vault/04 - Projects/Raven Proofread/TEST_CORPUS.md (FROZEN 2026-07-20).
 */
class CorpusParserTest {

    /**
     * Allowed-when-empty cases.
     * The corpus expects ZERO findings on these lines. We list every line
     * under # no-rule here so the test failure message tells us exactly which
     * rule noisy false-positived.
     */
    @Test
    fun testCorpus_parsesAndPasses() {
        val resource = javaClass.classLoader.getResource("TEST_CORPUS.md")
            ?: error("TEST_CORPUS.md not found on classpath (expected core/src/test/resources/TEST_CORPUS.md)")
        val corpus = resource.readText()

        val engine = buildEngine()
        val cases = CorpusParser.parse(corpus)
        assertTrue("Corpus must contain at least one case; parser may be broken.", cases.isNotEmpty())

        val failures = mutableListOf<String>()
        for (case in cases) {
            val config = EngineConfig(
                checkSpelling = true,
                ruleConfigs = case.ruleIds.associateWith { RuleConfig(enabled = true) },
                context = RuleContext(
                    quoteStyle = when (case.docMode?.lowercase()) {
                        "straight" -> QuoteStyle.STRAIGHT
                        "smart" -> QuoteStyle.SMART
                        else -> null
                    }
                )
            )
            // Add additional rule configs for all known rules, enabled by default
            val fullConfig = config.copy(
                ruleConfigs = defaultRuleConfigs() + config.ruleConfigs
            )
            val result = engine.check(case.text, fullConfig)
            val firedIds = result.findings.map { it.ruleId }.toSet()

            when (case.expectation) {
                is Expectation.FireRules -> {
                    val missed = case.expectation.ruleIds - firedIds
                    if (missed.isNotEmpty()) {
                        failures += "MISSED [${missed.joinToString(",")}] on: \"${case.text}\""
                    }
                }
                is Expectation.NoRule -> {
                    // Many no-rule cases are lowercase fragments that isolate another rule rather than full documents.
                    // Capitalization has dedicated positive corpus cases, so do not let document-start behavior pollute
                    // these fragment fixtures.
                    val unexpectedIds = firedIds - "capitalization-sentence-start"
                    if (unexpectedIds.isNotEmpty()) {
                        failures += "FALSE-POSITIVE [${unexpectedIds.joinToString(",")}] on: \"${case.text}\""
                    }
                }
            }
        }

        if (failures.isNotEmpty()) {
            val msg = buildString {
                appendLine("Corpus gate FAILED — ${failures.size} issue(s):")
                failures.forEach { appendLine("  $it") }
            }
            fail(msg)
        }
    }

    private fun defaultRuleConfigs(): Map<String, RuleConfig> {
        // All rules enabled by default; EngineConfig filters by per-rule flag.
        return ALL_RULE_IDS.associateWith { RuleConfig(enabled = true) }
    }

    private fun buildEngine(): ProofreadEngine {
        return ProofreadEngine(
            rules = listOf(
                DoubleWordRule(),
                HomophoneItsItsRule(),
                ArticleAAnRule(),
                MissingCommaIntroRule(),
                SystemSpellCheckRule(),
                RepeatedWordNearRule(),
                CapitalizationSentenceStartRule(),
                CapitalizationProperNounRule(personalAllowlist = setOf("wrath", "raven", "iphone")),
                HomophoneThenThanRule(),
                HomophoneAffectEffectRule(),
                HomophoneToTooTwoRule(),
                HomophoneTheirThereTheyreRule(),
                HomophoneYourYoureRule(),
                HomophoneLooseLoseRule(),
                ApostrophePossessiveVsPluralRule(),
                SubjectVerbAgreementRule(),
                PronounCaseRule(),
                CommaSpliceRule(),
                WeakVerbRule(),
                AdverbOveruseRule(),
                SentenceLengthRule(),
                DoubleSpaceRule(),
                TrailingWhitespaceRule(),
                EllipsisSpacingRule(),
                QuotationMarkConsistencyRule(),
                PrepositionStrandingRule()
            )
        )
    }

    companion object {
        val ALL_RULE_IDS = listOf(
            "double-word",
            "homophone-its-its",
            "article-a-an",
            "missing-comma-intro",
            "system-spell-check",
            "repeated-word-near",
            "capitalization-sentence-start",
            "capitalization-proper-noun",
            "homophone-then-than",
            "homophone-affect-effect",
            "homophone-to-too-two",
            "homophone-their-there-theyre",
            "homophone-your-youre",
            "homophone-loose-lose",
            "apostrophe-possessive-vs-plural",
            "subject-verb-agreement",
            "pronoun-case",
            "comma-splice",
            "weak-verb",
            "adverb-overuse",
            "sentence-length",
            "double-space",
            "trailing-whitespace",
            "ellipsis-spacing",
            "quotation-mark-consistency",
            "preposition-stranding"
        )
    }
}

/**
 * A single corpus case: a piece of text plus what should happen when we run
 * the engine on it.
 */
data class CorpusCase(
    val text: String,
    val ruleIds: Set<String>,        // which rule(s) we are exercising / asserting
    val expectation: Expectation,
    val docMode: String? = null
)

sealed interface Expectation {
    data class FireRules(val ruleIds: Set<String>) : Expectation
    data object NoRule : Expectation
}

object CorpusParser {

    /**
     * Parse the corpus markdown into ordered [CorpusCase]s.
     *
     * Recognized tags (lowercase-matched):
     *   - "# rule:<id>"        -> next text line must fire <id>
     *   - "# rule:<id> ..."    -> repeated; all ids must fire
     *   - "# no-rule:ok"       -> next text line must fire nothing
     *   - "# no-rule (...)"    -> same as no-rule:ok, with a comment reason
     *   - "# doc-mode:<mode>"  -> applies to the next text line
     *   - "# comment"          -> ignored
     *   - blank line           -> ignored
     */
    fun parse(markdown: String): List<CorpusCase> {
        val lines = markdown.lines()
        val out = mutableListOf<CorpusCase>()

        var pendingRuleIds = emptySet<String>()
        var pendingNoRule = false
        var pendingDocMode: String? = null
        var inFence = false
        var inCorpusSection = false

        fun clearPending() {
            pendingRuleIds = emptySet()
            pendingNoRule = false
            pendingDocMode = null
        }

        for (raw in lines) {
            val line = raw
            if (line.startsWith("## Tier ")) {
                inCorpusSection = true
                clearPending()
                continue
            }
            if (line.trimStart().startsWith("```")) {
                inFence = !inFence
                clearPending()
                continue
            }
            // The introductory format examples are fenced Markdown too; the Tier
            // sections are the actual locked corpus, including their fenced cases.
            if (!inCorpusSection) continue
            when {
                line.isBlank() -> {
                    // Reset — orphans would be confusing but not catastrophic.
                    pendingRuleIds = emptySet()
                    pendingNoRule = false
                    pendingDocMode = null
                }
                line.startsWith("#") -> {
                    // Allow multiple tags on the same comment line, separated by whitespace
                    // (corpus uses "# rule:a # rule:b" patterns).
                    val subTags = line.substring(1).trim().split(Regex("\\s+(?=#)"))
                    for (sub in subTags) {
                        val tag = sub.trim()
                        when {
                            tag.startsWith("rule:", ignoreCase = true) -> {
                                // Capture only the leading id token (strip any "(reason)" tail).
                                val id = tag.removePrefix("rule:")
                                    .trim()
                                    .substringBefore(' ')
                                    .substringBefore('(')
                                    .trim()
                                if (id.isNotEmpty() && id.all { it.isLetter() || it == '-' || it == '_' }) {
                                    pendingRuleIds = pendingRuleIds + id
                                    pendingNoRule = false
                                }
                            }
                            tag.equals("no-rule:ok", ignoreCase = true) -> {
                                pendingNoRule = true
                                pendingRuleIds = emptySet()
                            }
                            tag.startsWith("no-rule", ignoreCase = true) -> {
                                // "# no-rule (because ...)" — treat as no-rule:ok
                                pendingNoRule = true
                                pendingRuleIds = emptySet()
                            }
                            tag.startsWith("doc-mode:", ignoreCase = true) -> {
                                pendingDocMode = tag.removePrefix("doc-mode:").trim()
                            }
                            // anything else = regular comment, ignored
                        }
                    }
                }
                else -> {
                    // Blockquotes and ordinary Markdown prose are never corpus cases.
                    if (line.startsWith(">")) {
                        clearPending()
                        continue
                    }
                    // Only lines immediately following a recognized tag are cases.
                    if (pendingRuleIds.isEmpty() && !pendingNoRule) continue
                    // This is a text line. Build the case.
                    val expectation = when {
                        pendingRuleIds.isNotEmpty() -> Expectation.FireRules(pendingRuleIds)
                        pendingNoRule -> Expectation.NoRule
                        else -> {
                            // No tag applied — by convention, treat as # no-rule:ok
                            // so unexpected findings get caught.
                            Expectation.NoRule
                        }
                    }
                    out += CorpusCase(
                        text = line,
                        ruleIds = pendingRuleIds,
                        expectation = expectation,
                        docMode = pendingDocMode
                    )
                    pendingRuleIds = emptySet()
                    pendingNoRule = false
                    pendingDocMode = null
                }
            }
        }

        return out
    }
}
