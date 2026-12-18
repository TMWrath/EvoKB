package com.tmwrath.evokb.proofread

import com.tmwrath.ravenproofread.core.ProofreadEngine
import com.tmwrath.ravenproofread.core.Severity
import com.tmwrath.ravenproofread.core.rules.HomophoneYourYoureRule
import com.tmwrath.ravenproofread.core.rules.RavenRuleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProofreadSuggestionBridgeTest {
    @Test
    fun frequencyVocabularyRanksSpellingAheadOfAlphabeticalNearMisses() {
        val ranked = rankedProofreadWords(
            priorityWords = emptyList(),
            commonWords = listOf("spelling"),
            broadWords = listOf("seeling", "speeling", "spelding", "spelling")
        )

        assertEquals(listOf("spelling", "seeling", "speeling", "spelding"), ranked)
    }

    private val bridge = ProofreadSuggestionBridge(
        ProofreadEngine(listOf(HomophoneYourYoureRule()))
    )

    @Test fun correctionsUseFullContextButPredictionsUseOnlyPrefixAndDoNotOwnEdits() {
        val row = routeSuggestionRow("your welcome", 2, bridge::suggestionsFor) { prefix ->
            listOf("You're welcome", prefix + "s")
        }
        assertEquals(listOf("You're welcome", "welcomes"), row.labels)
        assertEquals(setOf("You're welcome"), row.edits.keys)
        assertEquals("your welcome".length, row.edits.values.single().deleteBeforeCursor)
    }

    @Test fun failedProofreadDoesNotDisablePredictionsOrTurnThemIntoCorrections() {
        val row = routeSuggestionRow("They (wel)", 2, { _, _ -> error("unavailable") }) { listOf(it + "come") }
        assertEquals(listOf("welcome"), row.labels)
        assertTrue(row.edits.isEmpty())
    }

    @Test
    fun `turns a finding before the cursor into an atomic replacement`() {
        val suggestions = bridge.suggestionsFor("your welcome", maxSuggestions = 3)

        assertEquals(1, suggestions.size)
        assertEquals("You're welcome", suggestions.single().replacement)
        assertEquals("your welcome".length, suggestions.single().deleteBeforeCursor)
        assertEquals(Severity.WARNING, suggestions.single().severity)
    }

    @Test
    fun `keeps a correction available after terminal punctuation is committed`() {
        val suggestions = bridge.suggestionsFor("your welcome!", maxSuggestions = 3)

        assertEquals(1, suggestions.size)
        assertEquals("You're welcome!", suggestions.single().replacement)
        assertEquals("your welcome!".length, suggestions.single().deleteBeforeCursor)
    }

    @Test
    fun `does not surface findings outside the trailing phrase`() {
        val suggestions = bridge.suggestionsFor("your welcome. Thanks", maxSuggestions = 3)

        assertTrue(suggestions.isEmpty())
    }

    @Test
    fun `never checks an unbounded editor history`() {
        val longContext = "x".repeat(600) + " your welcome"

        val suggestion = bridge.suggestionsFor(longContext, maxSuggestions = 1).single()

        assertEquals("You're welcome", suggestion.replacement)
        assertTrue(suggestion.deleteBeforeCursor < longContext.length)
    }

    @Test
    fun `accepted correction is stable under the production rule registry`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )

        val correction = productionBridge.suggestionsFor("your welcome", maxSuggestions = 3).first()
        val rescanned = productionBridge.suggestionsFor(correction.replacement, maxSuggestions = 3)

        assertEquals("You're welcome", correction.replacement)
        assertTrue(rescanned.none { it.replacement.equals("your welcome", ignoreCase = true) })
    }

    @Test
    fun `production grammar applies unrelated rule families through one stable bridge`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val cases = listOf(
            "Were are you?" to "Where are you?",
            "your welcome" to "You're welcome",
            "I could of helped" to "I could have helped",
            "This is more tighter" to "This is tighter",
            "I seen it" to "I saw it",
            "Open the the door" to "Open the door"
        )

        cases.forEach { (original, expected) ->
            val corrections = productionBridge.suggestionsFor(original, maxSuggestions = 6)
            val correction = corrections.firstOrNull { suggestion ->
                applySuggestion(original, suggestion) == expected
            }

            assertEquals(
                "Missing broad grammar correction for: $original",
                expected,
                correction?.let { applySuggestion(original, it) }
            )
            assertTrue(correction != null && correction.deleteBeforeCursor <= original.length)
            assertTrue(
                "Correction must be stable after applying: $expected",
                productionBridge.suggestionsFor(expected, maxSuggestions = 6)
                    .none { it.replacement.equals(original, ignoreCase = true) }
            )
        }
    }

    @Test
    fun `production bridge suggests a comma after a conversational interjection`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val original = "Hey are you there?"

        val suggestion = productionBridge.suggestionsFor(original, maxSuggestions = 6)
            .firstOrNull { applySuggestion(original, it) == "Hey, are you there?" }

        assertEquals("Hey, are you there?", suggestion?.let { applySuggestion(original, it) })
        assertEquals(original.length, suggestion?.deleteBeforeCursor)
        assertTrue(
            productionBridge.suggestionsFor("Hey, are you there?", maxSuggestions = 6)
                .none { it.replacement == "Hey are you there?" }
        )
    }

    @Test
    fun `production bridge finds conversational commas in realistic editor context`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val cases = listOf(
            "hey where are you" to "hey, where are you",
            "Ok sometimes it works sometimes it doesn't ... Like i can say: hey are you ok" to
                "Ok sometimes it works sometimes it doesn't ... Like i can say: hey, are you ok"
        )

        cases.forEach { (original, expected) ->
            val suggestion = productionBridge.suggestionsFor(original, maxSuggestions = 6)
                .firstOrNull { applySuggestion(original, it) == expected }

            assertEquals(
                "Missing contextual comma correction for: $original",
                expected,
                suggestion?.let { applySuggestion(original, it) }
            )
        }
    }

    @Test
    fun `production bridge suggests terminal punctuation for the current question`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )

        val suggestion = productionBridge.suggestionsFor("hey how are you", maxSuggestions = 6)
            .firstOrNull { it.replacement == "hey how are you?" }

        assertEquals("hey how are you?", suggestion?.replacement)
        assertEquals("hey how are you".length, suggestion?.deleteBeforeCursor)
    }

    @Test
    fun `production bridge suggests punctuation for informal state checks`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val cases = listOf(
            "Hey, you ok" to "Hey, you ok?",
            "we good" to "we good?",
            "everything alright" to "everything alright?",
            "something wrong" to "something wrong?",
            "anyone there" to "anyone there?"
        )

        cases.forEach { (original, expected) ->
            val suggestion = productionBridge.suggestionsFor(original, maxSuggestions = 6)
                .firstOrNull { applySuggestion(original, it) == expected }

            assertEquals(
                "Missing informal question correction for: $original",
                expected,
                suggestion?.let { applySuggestion(original, it) }
            )
        }
    }

    @Test
    fun `production bridge suggests terminal punctuation for a question after a colon`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val original = "Like i can say: hey, are you ok"
        val expected = "Like i can say: hey, are you ok?"

        val suggestion = productionBridge.suggestionsFor(original, maxSuggestions = 6)
            .firstOrNull { applySuggestion(original, it) == expected }

        assertEquals("hey, are you ok?", suggestion?.replacement)
        assertEquals("hey, are you ok".length, suggestion?.deleteBeforeCursor)
    }

    @Test
    fun `production bridge corrects the trailing sentence without replacing earlier sentences`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val original = "Good morning. hey how are you"

        val suggestion = productionBridge.suggestionsFor(original, maxSuggestions = 6)
            .firstOrNull { applySuggestion(original, it) == "Good morning. hey how are you?" }

        assertEquals("hey how are you?", suggestion?.replacement)
        assertEquals("hey how are you".length, suggestion?.deleteBeforeCursor)
    }

    @Test
    fun `production bridge corrects unrelated rule families in trailing sentences`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val cases = listOf(
            "Good morning. your welcome" to "Good morning. You're welcome",
            "I understand! I could of helped" to "I understand! I could have helped",
            "Ready? Open the the door" to "Ready? Open the door"
        )

        cases.forEach { (original, expected) ->
            val suggestion = productionBridge.suggestionsFor(original, maxSuggestions = 6)
                .firstOrNull { applySuggestion(original, it) == expected }

            assertEquals("Missing trailing-sentence correction for: $original", expected,
                suggestion?.let { applySuggestion(original, it) })
            assertTrue(suggestion != null && suggestion.deleteBeforeCursor < original.length)
        }
    }

    @Test
    fun `production grammar leaves nearby valid constructions alone`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(RavenRuleRegistry.create())
        )
        val validText = listOf(
            "Were you there?",
            "You're welcome",
            "I could have helped",
            "This is tighter",
            "I saw it",
            "Open the door"
        )

        validText.forEach { text ->
            assertTrue(
                "Valid construction produced an actionable grammar correction: $text",
                productionBridge.suggestionsFor(text, maxSuggestions = 6).isEmpty()
            )
        }
    }

    private fun applySuggestion(original: String, suggestion: ProofreadSuggestion): String =
        original.dropLast(suggestion.deleteBeforeCursor) + suggestion.replacement

    @Test
    fun `offline corrections are precise and leave accepted text alone`() {
        val bridge = ProofreadSuggestionBridge(ProofreadEngine(RavenRuleRegistry.create()))
        for ((original, expected) in listOf(
            "I juat called." to "I just called.",
            "Juat a minute!" to "Just a minute!",
            "She didn't went home." to "She didn't go home.",
            "We didn’t took it." to "We didn’t take it."
        )) {
            val correction = bridge.suggestionsFor(original, 1).single()
            assertEquals(expected, applySuggestion(original, correction))
            assertTrue("Unexpected suggestion for $expected", bridge.suggestionsFor(expected, 6).isEmpty())
        }
    }

    @Test
    fun `clean prose does not trigger guesses about agreement or perfect tense`() {
        val bridge = ProofreadSuggestionBridge(ProofreadEngine(RavenRuleRegistry.create()))
        for (text in listOf("This was easy.", "The bus was late.", "James was right.",
            "I could of course help.", "I have heard and seen it.", "Have I seen it?",
            "Please don't worry.", "I stopped and I was glad.")) {
            assertTrue("Unexpected suggestion for $text", bridge.suggestionsFor(text, 6).isEmpty())
        }
    }

    @Test
    fun `feeds EvoKB spelling corrections through the Raven bridge`() {
        val spellingBridge = ProofreadSuggestionBridge(
            ProofreadEngine(
                rules = emptyList(),
                spellChecker = EvoKbSpellChecker { word ->
                    if (word.equals("mesage", ignoreCase = true)) listOf("message", "massage") else emptyList()
                }
            )
        )

        val suggestions = spellingBridge.suggestionsFor("send mesage!", maxSuggestions = 3)

        assertEquals(listOf("message!", "massage!"), suggestions.map { it.replacement })
        assertTrue(suggestions.all { it.deleteBeforeCursor == "mesage!".length })
        assertTrue(suggestions.all { it.severity == Severity.ERROR })
    }

    @Test
    fun `surfaces spelling corrections before grammar corrections`() {
        val productionBridge = ProofreadSuggestionBridge(
            ProofreadEngine(
                rules = RavenRuleRegistry.create(),
                spellChecker = EvoKbSpellChecker { word ->
                    if (word.equals("mesage", ignoreCase = true)) listOf("message") else emptyList()
                }
            )
        )

        val suggestions = productionBridge.suggestionsFor("Open the the mesage", maxSuggestions = 6)

        assertEquals("message", suggestions.first().replacement)
        assertEquals("mesage".length, suggestions.first().deleteBeforeCursor)
        assertEquals(Severity.ERROR, suggestions.first().severity)
        assertTrue(
            "Grammar correction must still be offered after spelling: ${suggestions.map { it.replacement }}",
            suggestions.any { it.replacement == "the mesage" }
        )
    }

    @Test
    fun `spelling adapter preserves initial capitalization`() {
        val checker = EvoKbSpellChecker { word ->
            if (word.equals("mesage", ignoreCase = true)) listOf("message", "massage") else emptyList()
        }

        val finding = checker.check("Mesage received").single()

        assertEquals(0..5, finding.range)
        assertEquals(listOf("Message", "Massage"), finding.suggestions)
    }

    @Test
    fun `spelling adapter ignores words without a correction`() {
        val checker = EvoKbSpellChecker { emptyList() }

        assertTrue(checker.check("ordinary words").isEmpty())
    }
}
