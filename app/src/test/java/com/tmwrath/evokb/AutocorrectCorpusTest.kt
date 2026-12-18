package com.tmwrath.evokb

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AutocorrectCorpusTest {
    private val words = File("src/main/assets/common_english_words.txt").readLines()
        .map { it.trim().lowercase().filter { c -> c in 'a'..'z' } }
        .filter { it.length in 2..18 }.distinct()
    private val rank = words.take(30000).withIndex().associate { it.value to it.index }
    private val buckets = words.groupBy { it.length }
    private fun correct(word: String) = AutocorrectEngine.candidate(word, buckets, rank, emptyList(), words.toSet())

    @Test fun keyboardTyposAgainstBundledDictionary() {
        for ((typo, expected) in mapOf("buils" to "build", "keyboars" to "keyboard", "typinf" to "typing", "workinf" to "working")) {
            assertEquals(typo, expected, correct(typo))
        }
    }
    @Test fun validWordsRemainUnchanged() {
        for (word in listOf("build", "built", "builds", "bills", "typing", "working")) assertNull(word, correct(word))
    }
    @Test fun reportWarmCorpusLatency() {
        val protected = words.toSet()
        val inputs = listOf("buils", "keyboars", "typinf", "workinf")
        repeat(3) { for (word in inputs) AutocorrectEngine.candidate(word,buckets,rank,emptyList(),protected) }
        val times = (0 until 40).map { i ->
            val start = System.nanoTime()
            AutocorrectEngine.candidate(inputs[i % inputs.size],buckets,rank,emptyList(),protected)
            (System.nanoTime()-start)/1e6
        }.sorted()
        println("AUTOCORRECT_CORPUS_MS p50=${times[20]} p95=${times[38]} max=${times.last()}")
    }
}
