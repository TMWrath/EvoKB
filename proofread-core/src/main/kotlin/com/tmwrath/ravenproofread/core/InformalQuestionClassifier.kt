package com.tmwrath.ravenproofread.core

/** Recognizes short, copula-omitting questions common in conversational typing. */
object InformalQuestionClassifier {
    private val PATTERN = Regex(
        """^(?:(?:hey|hi|hello|yo|oh|so|well|wait|ok|okay|hmm)\s*[,‚]?\s+)?(?:""" +
            """(?:you|we|they|he|she|it|this|that|everything|everyone|everybody)\s+""" +
            """(?:still\s+)?(?:ok|okay|alright|good|ready|set|safe|sure)|""" +
            """(?:something|anything)\s+wrong|""" +
            """(?:anyone|anybody|everyone|everybody|you|we|they|he|she)\s+(?:still\s+)?there|""" +
            """all\s+(?:good|set|okay|ok|alright|ready))$""",
        RegexOption.IGNORE_CASE
    )

    fun isQuestion(phrase: String): Boolean = PATTERN.matches(phrase.trim())
}
