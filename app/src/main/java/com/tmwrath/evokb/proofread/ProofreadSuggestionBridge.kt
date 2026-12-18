package com.tmwrath.evokb.proofread

import com.tmwrath.ravenproofread.core.EngineConfig
import com.tmwrath.ravenproofread.core.ProofreadEngine
import com.tmwrath.ravenproofread.core.Severity

data class ProofreadSuggestion(
    val replacement: String,
    val deleteBeforeCursor: Int,
    val severity: Severity,
    val message: String
)

internal fun rankedProofreadWords(
    priorityWords: Iterable<String>,
    commonWords: Iterable<String>,
    broadWords: Iterable<String>
): List<String> = LinkedHashSet<String>().apply {
    addAll(priorityWords)
    addAll(commonWords)
    addAll(broadWords)
}.toList()

internal data class SuggestionRow(val labels: List<String>, val edits: Map<String, ProofreadSuggestion>, val reusable: Boolean)

/** Only the proofreader owns edit spans. A completion must remain a completion even if proofreading fails. */
internal fun routeSuggestionRow(
    context: String, limit: Int,
    proofread: (String, Int) -> List<ProofreadSuggestion>,
    onProofreadFailure: (String, Int) -> List<ProofreadSuggestion> = { _, _ -> emptyList() },
    predict: (String) -> List<String>
): SuggestionRow {
    val prefix = context.takeLastWhile { !it.isWhitespace() && !it.isISOControl() }
        .trim(',', ';', ':', '!', '?', '(', ')', '[', ']', '{', '}', '"')
    val proof = runCatching { proofread(context, limit) }
    val edits = proof.recoverCatching { onProofreadFailure(context, limit) }.getOrDefault(emptyList())
        .associateBy { it.replacement }
    val predictions = runCatching { predict(prefix) }
    val words = predictions.getOrDefault(emptyList())
    val labels = (edits.keys.asSequence() + words.asSequence()).distinctBy { it.lowercase() }.take(limit).toList()
    return SuggestionRow(labels, edits.filterKeys { it in labels }, proof.isSuccess && predictions.isSuccess)
}

class ProofreadSuggestionBridge(
    private val engine: ProofreadEngine,
    private val contextLimit: Int = DEFAULT_CONTEXT_LIMIT
) {
    fun suggestionsFor(textBeforeCursor: String, maxSuggestions: Int): List<ProofreadSuggestion> {
        if (maxSuggestions <= 0 || textBeforeCursor.isBlank()) return emptyList()

        val context = textBeforeCursor.takeLast(contextLimit)
        val phraseContentEnd = context.indexOfLast { char ->
            !char.isWhitespace() && char !in TERMINAL_PUNCTUATION
        }
        val trailingPhraseStart = if (phraseContentEnd < 0) {
            0
        } else {
            context.substring(0, phraseContentEnd).indexOfLast {
                it in TERMINAL_PUNCTUATION || it == '\n'
            } + 1
        }
        return engine.check(context, EngineConfig(checkSpelling = true)).findings.asSequence()
            .filter { finding ->
                finding.suggestions.isNotEmpty() && finding.range.first >= trailingPhraseStart
            }
            .flatMap { finding ->
                finding.suggestions.asSequence().map { replacement ->
                    val suffix = context.substring(finding.range.last + 1)
                    ProofreadSuggestion(
                        replacement = replacement + suffix,
                        deleteBeforeCursor = context.length - finding.range.first,
                        severity = finding.severity,
                        message = finding.message
                    )
                }
            }
            .distinctBy { it.replacement.lowercase() }
            .take(maxSuggestions)
            .toList()
    }

    companion object {
        const val DEFAULT_CONTEXT_LIMIT = 256
        private val TERMINAL_PUNCTUATION = setOf('.', '!', '?')
    }
}
