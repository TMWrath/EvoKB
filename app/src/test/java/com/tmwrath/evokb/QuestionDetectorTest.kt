package com.tmwrath.evokb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionDetectorTest {

    @Test
    fun interrogativeWordsReturnTrue() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("What are you doing "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Who is there "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("When did this happen "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Where are you "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Why did you do that "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("How are you "))
    }

    @Test
    fun auxiliaryVerbStartsReturnTrue() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Do you want coffee "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Does it work "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Did you see that "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Can you help me "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Could you do that "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Would you like some "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Should I go "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Will you be there "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Is it done "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Are you coming "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Am I right "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Was it good "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Were you there "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Have you eaten "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Has it been done "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Had you known "))
    }

    @Test
    fun isTherePhraseReturnsTrue() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Is there a way to do this "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("is there any milk "))
    }

    @Test
    fun greetingCommaClauseCanBeQuestion() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hey, how are you "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hey, How are you "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hey‚ How are you "))
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Hey "))
    }

    @Test
    fun informalStateChecksReturnTrueWithoutPromotingNearbyStatements() {
        val questions = listOf(
            "Hey, you ok ",
            "you okay ",
            "we good ",
            "everyone ready ",
            "this alright ",
            "something wrong ",
            "anything wrong ",
            "anyone there ",
            "you still there ",
            "all good ",
            "all set ",
            "So, we ready ",
            "WELL, EVERYTHING OKAY ",
            "That worked. hey, you safe "
        )
        questions.forEach { text ->
            assertTrue("Expected an informal question: $text", QuestionDetector.shouldEndWithQuestionMark(text))
        }

        val statements = listOf(
            "you look okay ",
            "we had good food ",
            "everyone got ready ",
            "everything seems alright ",
            "something went wrong ",
            "anyone can be there ",
            "all good things end "
        )
        statements.forEach { text ->
            assertFalse("Expected a statement: $text", QuestionDetector.shouldEndWithQuestionMark(text))
        }

        assertFalse(QuestionDetector.shouldEndWithQuestionMark("Hey, you ok?"))
    }

    @Test
    fun statementsReturnFalse() {
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("The weather is nice today "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("I went to the store "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("This is great "))
    }

    @Test
    fun alreadyEndsInPunctuationReturnsFalse() {
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("Are you there?"))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("What is this!"))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("This is done."))
    }

    @Test
    fun multiSentencePicksLastSentence() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("I went to the store. Did you know "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("Did you go? I went to the store "))
    }

    @Test
    fun caseInsensitiveDetection() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("WHAT are you doing "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("HOW is it going "))
    }

    @Test
    fun emptyAndBlankInputReturnFalse() {
        assertFalse(QuestionDetector.shouldEndWithQuestionMark(""))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("   "))
    }

    // Comma-clause question detection (greeting prefix gate)
    @Test
    fun greetingCommaQuestionClauseReturnsTrue() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hey, how are you "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hi, did you see that "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hello, can you help me "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Yo, what is going on "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Good morning, is everything ok "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hey, is there a problem "))
    }

    @Test
    fun nonGreetingCommaClauseNotPromoted() {
        // "how it is" after non-greeting comma must not trigger question mark
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("You know, how it is "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("I think, therefore I am "))
    }

    // Greeting comma insertion
    @Test
    fun standaloneGreetingInsertsComma() {
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Hey "))
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Hi "))
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Hello "))
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Yo "))
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Good morning "))
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Good afternoon "))
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Good evening "))
    }

    @Test
    fun greetingWithExtraWordsDoesNotInsertComma() {
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Hey there "))
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Hello John "))
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Good morning everyone "))
    }

    @Test
    fun greetingCommaInsertionIgnoresAlreadyPunctuated() {
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Hey."))
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Hey,"))
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Hey!"))
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Hey?"))
    }

    @Test
    fun greetingCommaInsertionAfterSentenceBoundary() {
        // Greeting is the current sentence after a sentence boundary
        assertTrue(QuestionDetector.shouldInsertCommaAfterGreeting("Sounds good. Hey "))
        assertFalse(QuestionDetector.shouldInsertCommaAfterGreeting("Sounds good. Hey there "))
    }

    // Leading interjection before question starter
    @Test
    fun leadingInterjectionBeforeQuestionStarterReturnsTrue() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Oh did you know "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("oh did you know "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("So did you see that "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Well is there any way "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hey did you know "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Wait can you hear me "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Hmm is this right "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Ok did you check "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Okay did you get my message "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("Well is there a problem "))
    }

    @Test
    fun leadingInterjectionBeforeStatementReturnsFalse() {
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("Oh the weather is nice "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("So I went to the store "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("Well that was unexpected "))
        // interjection alone must not trigger
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("oh "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("hmm "))
    }

    // Tag-question endings
    @Test
    fun tagQuestionEndingsReturnTrue() {
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("You know you shouldn't do that right "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("That was a great movie right "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("You're coming tomorrow right "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("That makes sense correct "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("We're meeting at noon okay "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("We're meeting at noon ok "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("You don't want any no "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("That was amazing yeah "))
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("That was amazing yes "))
        // Comma before tag is fine
        assertTrue(QuestionDetector.shouldEndWithQuestionMark("You know you shouldn't do that, right "))
    }

    @Test
    fun tagTokenAloneOrTooShortDoesNotTrigger() {
        // Single-word messages must not become questions
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("right "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("ok "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("yeah "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("no "))
        // Two-word: one word before tag — below MIN_WORDS_BEFORE_TAG
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("that right "))
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("okay right "))
        // Three words total (two before tag) — still below threshold
        assertFalse(QuestionDetector.shouldEndWithQuestionMark("you are right "))
    }
}
