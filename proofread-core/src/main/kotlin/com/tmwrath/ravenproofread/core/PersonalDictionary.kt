package com.tmwrath.ravenproofread.core

/**
 * Personal dictionary: words/phrases the engine must never flag.
 * Stored alongside settings. Thread-safe, mutable at runtime.
 *
 * Interactions:
 * - system-spell-check: every personal word passes spelling
 * - double-word: per-phrase allowlist (e.g. "that that", "had had")
 * - repeated-word-near: per-phrase allowlist (e.g. "very very")
 * - capitalization-proper-noun: per-phrase allowlist for unusual forms
 */
class PersonalDictionary(
    initial: Collection<String> = emptySet()
) {
    private val words: MutableSet<String> = HashSet(initial.map { it.lowercase() })

    @Synchronized
    fun add(word: String) {
        words.add(word.lowercase())
    }

    @Synchronized
    fun remove(word: String) {
        words.remove(word.lowercase())
    }

    @Synchronized
    fun contains(word: String): Boolean = words.contains(word.lowercase())

    @Synchronized
    fun snapshot(): Set<String> = words.toSet()
}
