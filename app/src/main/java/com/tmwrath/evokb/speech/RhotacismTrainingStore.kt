package com.tmwrath.evokb.speech

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object RhotacismTrainingStore {
    private const val PREFS = "evokb_rhotacism_training"
    private const val KEY_IMPORTED_PROFILE = "imported_profile_json"
    private const val SAMPLE_DIR = "rhotacism_samples"
    private const val SAMPLE_INDEX = "samples.json"

    data class PairSpec(
        val id: String,
        val labels: List<String>,
        val cue: String,
        val prompts: List<String>
    )

    val defaultPairs = listOf(
        PairSpec(
            id = "room_vs_zoom",
            labels = listOf("room", "zoom"),
            cue = "Practice the initial R sound in room",
            prompts = listOf("Please leave the room.", "Zoom in on the map.")
        ),
        PairSpec(
            id = "work_vs_walk",
            labels = listOf("work", "walk"),
            cue = "walk has a stronger L/lateral cue; work is duller/less lateral",
            prompts = listOf(
                "I need to work on this.",
                "We walk down the road.",
                "I am working on the keyboard.",
                "I am walking outside."
            )
        ),
        PairSpec(
            id = "ripe_vs_white",
            labels = listOf("ripe", "white"),
            cue = "ripe can be heard as white; fruit context often means ripe",
            prompts = listOf(
                "This apple is ripe.",
                "The wall is white.",
                "The banana is ripe.",
                "The shirt is white."
            )
        ),
        PairSpec(
            id = "really_vs_willy",
            labels = listOf("really", "willy"),
            cue = "really may be heard as willy",
            prompts = listOf("I really need this.", "This is really working.")
        ),
        PairSpec(
            id = "rain_vs_wayne",
            labels = listOf("rain", "wayne"),
            cue = "rain may be heard as Wayne",
            prompts = listOf("The rain is heavy.", "It is raining outside.")
        ),
        PairSpec(
            id = "speech_vs_see_ch",
            labels = listOf("speech", "see ch"),
            cue = "speech may be split into see ch by dictation/autocorrect",
            prompts = listOf("Speech to text is enabled.", "The speech trainer is in Dev.")
        )
    )

    fun sampleDir(context: Context): File = File(context.filesDir, SAMPLE_DIR).apply { mkdirs() }

    fun newSampleFile(context: Context): File = File(
        sampleDir(context),
        "sample_${System.currentTimeMillis()}.m4a"
    )

    fun saveSample(context: Context, audioFile: File, transcript: String): Int {
        val cleanTranscript = transcript.trim().take(240)
        require(cleanTranscript.isNotBlank()) { "Type what you said before saving." }
        require(audioFile.exists() && audioFile.length() > 0L) { "Record audio before saving." }
        val samples = samplesJson(context)
        samples.put(JSONObject().apply {
            put("audioFile", audioFile.name)
            put("transcript", cleanTranscript)
            put("createdAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date()))
        })
        writeSamplesJson(context, samples)
        return samples.length()
    }

    fun sampleCount(context: Context): Int = samplesJson(context).length()
    
    data class Sample(
        val audioFile: String,
        val transcript: String,
        val createdAt: String
    )
    
    fun getAllSamples(context: Context): List<Sample> {
        val arr = samplesJson(context)
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            Sample(
                audioFile = obj.optString("audioFile", ""),
                transcript = obj.optString("transcript", ""),
                createdAt = obj.optString("createdAt", "")
            )
        }
    }
    
    fun deleteSample(context: Context, index: Int) {
        val samples = samplesJson(context)
        if (index < 0 || index >= samples.length()) return
        val obj = samples.getJSONObject(index)
        val audioFile = obj.optString("audioFile", "")
        if (audioFile.isNotBlank()) {
            val dir = sampleDir(context).canonicalFile
            val file = File(dir, audioFile)
            if (file.extension == "m4a" && file.canonicalFile.parentFile == dir) file.delete()
        }
        val newSamples = JSONArray()
        for (i in 0 until samples.length()) {
            if (i != index) newSamples.put(samples.get(i))
        }
        writeSamplesJson(context, newSamples)
    }

    fun clearSamples(context: Context) {
        sampleDir(context).listFiles()?.forEach { it.delete() }
        writeSamplesJson(context, JSONArray())
    }

    fun exportZip(context: Context, output: OutputStream) {
        ZipOutputStream(output.buffered()).use { zip ->
            fun writeEntry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            writeEntry("profile.json", defaultProfileJson(containsRawAudio = true).toByteArray())
            writeEntry(SAMPLE_INDEX, samplesJson(context).toString(2).toByteArray())
            sampleDir(context).listFiles()?.filter { it.isFile && it.extension == "m4a" }?.forEach { file ->
                zip.putNextEntry(ZipEntry("samples/${file.name}"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Restores a sample backup produced by [exportZip]: replaces the current
     * samples index and audio files with the ones in the archive. Returns the
     * number of samples restored.
     */
    fun importZip(context: Context, input: InputStream): Int {
        var indexBytes: ByteArray? = null
        val restoredAudio = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    name.substringAfterLast('/') == SAMPLE_INDEX -> indexBytes = zip.readBytes()
                    name.startsWith("samples/") && name.endsWith(".m4a") -> {
                        val fileName = name.substringAfterLast('/')
                        if (fileName.isNotBlank()) restoredAudio.add(fileName to zip.readBytes())
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val index = indexBytes?.let { runCatching { JSONArray(String(it, Charsets.UTF_8)) }.getOrNull() }
            ?: throw IllegalArgumentException("Backup is missing $SAMPLE_INDEX")
        clearSamples(context)
        val dir = sampleDir(context)
        restoredAudio.forEach { (fileName, bytes) -> File(dir, fileName).writeBytes(bytes) }
        writeSamplesJson(context, index)
        return index.length()
    }

    fun defaultProfileJson(containsRawAudio: Boolean = false): String = JSONObject().apply {
        put("schemaVersion", 1)
        put("profileType", "rhotacism-stt")
        put("locale", "en-US")
        put("createdBy", "EvoKB")
        put("createdAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date()))
        put("containsRawAudio", containsRawAudio)
        put("note", "Dev trainer export: labeled audio samples plus typed transcripts for building a rhotacism-aware speech profile.")
        put("ambiguousPairs", JSONArray().apply {
            defaultPairs.forEach { pair ->
                put(JSONObject().apply {
                    put("id", pair.id)
                    put("labels", JSONArray(pair.labels))
                    put("cue", pair.cue)
                    put("prompts", JSONArray(pair.prompts))
                })
            }
        })
    }.toString(2)

    fun saveImportedProfile(context: Context, json: String) {
        JSONObject(json)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_IMPORTED_PROFILE, json)
            .apply()
    }

    fun importedProfileSummary(context: Context): String {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_IMPORTED_PROFILE, null)
            ?: return "No imported rhotacism profile yet. Export samples, send them for tuning, then import an updated profile here."
        return runCatching {
            val obj = JSONObject(raw)
            val pairs = obj.optJSONArray("ambiguousPairs")?.length() ?: 0
            "Imported profile: schema ${obj.optInt("schemaVersion", 0)}, $pairs ambiguous pairs."
        }.getOrDefault("Imported profile is present, but summary failed.")
    }

    fun trainerPromptSummary(): String = buildString {
        appendLine("Rhotacism Trainer prompts")
        defaultPairs.forEach { pair ->
            appendLine()
            appendLine(pair.id.replace('_', ' '))
            appendLine("Cue: ${pair.cue}")
            pair.prompts.forEach { appendLine("• $it") }
        }
    }.trim()

    private fun samplesJson(context: Context): JSONArray {
        val file = File(sampleDir(context), SAMPLE_INDEX)
        if (!file.exists()) return JSONArray()
        return runCatching { JSONArray(file.readText()) }.getOrDefault(JSONArray())
    }

    private fun writeSamplesJson(context: Context, samples: JSONArray) {
        AcousticProfile.clear(context)
        File(sampleDir(context), SAMPLE_INDEX).writeText(samples.toString(2))
    }
}
