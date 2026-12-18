package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.ProofreadEngine
import com.tmwrath.ravenproofread.core.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeededPassageCoverageTest {
    private val engine = ProofreadEngine(
        listOf(
            CommonGrammarErrorsRule(),
            RepeatedAgainRedundancyRule(),
            CommaSpliceRule(),
            MissingCommaIntroRule(),
            HomophoneAffectEffectRule(),
            HomophoneToTooTwoRule(),
            PronounCaseRule(),
            SubjectVerbAgreementRule(),
            CapitalizationProperNounRule(),
            CapitalizationSentenceStartRule(),
            SeededPunctuationRule(),
            EllipsisSpacingRule(),
            PrepositionStrandingRule(),
            WeakVerbRule()
        )
    )

    @Test
    fun `seeded high confidence grammar mistakes are detected`() {
        val cases = listOf(
            "I could of sworn it moved." to "modal-perfect",
            "We should of left earlier." to "modal-perfect",
            "Me and Mara was waiting." to "pronoun-case",
            "Neither Mara or I wanted to stay." to "neither-nor",
            "The doors of the building were closed." to null,
            "The building were closed." to "subject-verb-agreement",
            "The road became more tighter." to "double-comparative",
            "The newspapers laid untouched." to "lay-lie-confusion",
            "I seen the figure yesterday." to "irregular-past",
            "I didn't want too admit it." to "homophone-to-too-two",
            "We were talking too." to null,
            "It effected our judgment." to "homophone-affect-effect",
            "None of them noticed us, they only watched." to "comma-splice",
            "Yesterday, evening, Mara and I walked." to "seeded-punctuation",
            "Mara and I was walking." to "subject-verb-agreement",
            "when she Suddenly stopped" to "capitalization-sentence-start",
            "wind, but There were footsteps" to "capitalization-sentence-start",
            "“Did you hear that”?" to "seeded-punctuation",
            "pavement, however, the station" to "seeded-punctuation",
            "she said, “This place gives me the creeps.”" to "seeded-punctuation",
            "when I looked they were still" to "seeded-punctuation",
            "turned on at once revealing passengers" to "seeded-punctuation",
            "a moment Before." to "capitalization-sentence-start",
            "louder this time, then the clock ticked." to "seeded-punctuation",
            "Mara nodded silently... then someone answered." to null
        )

        for ((text, expectedRule) in cases) {
            val rules = engine.check(text).findings.map { it.ruleId }
            if (expectedRule == null) {
                assertTrue("Expected no high-confidence finding for '$text', got $rules", rules.none { it !in setOf("preposition-stranding", "weak-verb") })
            } else {
                assertTrue("Expected $expectedRule for '$text', got $rules", expectedRule in rules)
            }
        }
    }

    @Test
    fun `accepted corrections remain stable when rescanned`() {
        val stableTexts = listOf(
            "There were footsteps behind us.",
            "Suddenly, the lights turned on.",
            "Neither of us was willing to turn around.",
            "Mara and I were walking toward the station.",
            "She suddenly stopped. Later, she suddenly whispered."
        )

        for (text in stableTexts) {
            val findings = engine.check(text).findings.filter {
                it.ruleId in setOf(
                    "capitalization-proper-noun",
                    "capitalization-sentence-start",
                    "subject-verb-agreement"
                )
            }
            assertTrue("Expected accepted correction to remain stable: '$text', got $findings", findings.isEmpty())
        }

        val mixedCase = engine.check("She suddenly stopped, but later she Suddenly whispered.").findings
        assertTrue(mixedCase.any { it.ruleId == "capitalization-sentence-start" && it.suggestions == listOf("suddenly") })
        assertTrue(mixedCase.none { it.ruleId == "capitalization-proper-noun" })
    }

    @Test
    fun `revised passage errors have exact stable corrections`() {
        val cases = listOf(
            Triple("Yesterday, evening Mara and I walked.", "seeded-punctuation", "Yesterday evening, Mara"),
            Triple("I picked one up and seen that every page matched.", "irregular-past", "saw"),
            Triple("Mara asked. “Who is she?”", "seeded-punctuation", "asked, “"),
            Triple("Who is she talking too?", "homophone-to-too-two", "to"),
            Triple("Curiosity effected our judgment.", "homophone-affect-effect", "affected"),
            Triple("But when I looked; they were still pointing.", "seeded-punctuation", "looked, they"),
            Triple("Someone behind me answered. “You already did.”", "seeded-punctuation", "answered, “"),
            Triple("The voice repeated my name again.", "redundancy-repeated-again", "repeated my name")
        )

        for ((text, ruleId, expectedSuggestionFragment) in cases) {
            val finding = engine.check(text).findings.firstOrNull { it.ruleId == ruleId }
            assertTrue("Expected $ruleId for '$text'", finding != null)
            assertTrue(
                "Expected suggestion containing '$expectedSuggestionFragment' for '$text', got ${finding?.suggestions}",
                finding!!.suggestions.any { expectedSuggestionFragment in it }
            )
        }

        val corrected = listOf(
            "Yesterday evening, Mara and I walked.",
            "I picked one up and saw that every page matched.",
            "Mara asked, “Who is she?”",
            "Who is she talking to?",
            "Curiosity affected our judgment.",
            "But when I looked, they were still pointing.",
            "Someone behind me answered, “You already did.”",
            "The voice repeated my name."
        )
        val relevantRules = cases.map { it.second }.toSet()
        for (text in corrected) {
            val findings = engine.check(text).findings.filter { it.ruleId in relevantRules }
            assertTrue("Corrected text must remain stable: '$text', got $findings", findings.isEmpty())
        }
    }

    @Test
    fun `interacting punctuation corrections reach a fixed point`() {
        val correctedTexts = listOf(
            "Yesterday evening, Mara and I walked.",
            "But when I looked, they were still pointing."
        )
        val punctuationRules = setOf("seeded-punctuation", "comma-splice", "missing-comma-intro")

        for (text in correctedTexts) {
            val findings = engine.check(text).findings.filter { it.ruleId in punctuationRules }
            assertTrue("Corrected punctuation must not loop for '$text': $findings", findings.isEmpty())
        }
    }

    @Test
    fun `high confidence findings are ordered before style hints`() {
        val findings = engine.check("Who are you talking to? I could of sworn it moved.").findings
        assertEquals("modal-perfect", findings.first().ruleId)
        assertTrue(findings.first().severity != Severity.HINT)
    }
}
