package com.tmwrath.evokb.speech

import android.content.Context
import com.tmwrath.evokb.KeyboardPrefs

/** Runs on the local WebView resource thread; no audio or full labels cross the bridge. */
internal object TrainerHints {
    private val word = Regex("[a-z]{3,32}")
    private val separator = Regex("[^a-z]+")
    private val common = setOf("are", "for", "from", "there", "here", "your", "their", "were", "our", "more", "other", "very")

    fun read(context: Context): List<String> {
        if (!KeyboardPrefs.trainerEnabled(context)) return emptyList()
        val taught = RhotacismCorrections.all(context).values.asSequence()
            .map { it.lowercase() }.filter { word.matches(it) }.distinct().take(12)
        val samples = runCatching { RhotacismTrainingStore.getAllSamples(context) }.getOrDefault(emptyList())
        val labels = samples.asReversed().asSequence().take(64)
            .flatMap { it.transcript.take(240).lowercase().split(separator) }
            .filter { word.matches(it) && 'r' in it && it !in common }
        return (taught + labels).distinct().take(24).toList()
    }
}
