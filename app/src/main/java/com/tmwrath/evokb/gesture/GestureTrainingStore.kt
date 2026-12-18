package com.tmwrath.evokb.gesture

import android.content.Context
import android.content.ContentResolver
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.sqrt


data class GestureTrainingRecord(
    val index: Int,
    val timestamp: Long,
    val word: String,
    val letters: String,
    val rawLetters: String,
    val durationMs: Long,
    val trailLengthPx: Float,
    val pointCount: Int,
    val jsonLine: String
)

data class GesturePrediction(
    val word: String,
    val score: Float,
    val confidence: Int,
    val sampleCount: Int
)

object GestureTrainingStore {
    private const val DIR = "gesture_training_lab"
    @Volatile private var sampleCache: List<JSONObject>? = null
    @Volatile private var sampleCacheModified: Long = -1L
    private const val SAMPLES = "samples.jsonl"
    private const val USED_WORDS = "used_words.txt"

    // Hard cap on retained training samples. Each parsed sample (with its point
    // array) lives in sampleCache during prediction, so an unbounded JSONL file
    // means an unbounded heap spike. When the file outgrows this, we keep only the
    // newest samples — recent swipes reflect the user's current style anyway.
    private const val MAX_SAMPLES = 4_000
    private const val TRIM_TRIGGER_BYTES = 6L * 1024 * 1024 // ~6MB before we bother rewriting

    /** Drops the parsed-sample cache. Next prediction rebuilds it from disk. */
    fun clearCache() {
        sampleCache = null
        sampleCacheModified = -1L
    }

    /**
     * Keeps the samples file from growing without bound by retaining only the most
     * recent [MAX_SAMPLES] lines. Cheap-guarded by file size so the common path
     * (small file) never reads or rewrites anything.
     */
    private fun trimSamplesIfNeeded(context: Context) {
        runCatching {
            val f = samplesFile(context)
            if (!f.exists() || f.length() < TRIM_TRIGGER_BYTES) return
            val lines = f.readLines().filter { it.isNotBlank() }
            if (lines.size <= MAX_SAMPLES) return
            val kept = lines.takeLast(MAX_SAMPLES)
            f.writeText(kept.joinToString("\n") + "\n")
            sampleCache = null
            sampleCacheModified = -1L
        }
    }

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }
    private fun samplesFile(context: Context): File = File(dir(context), SAMPLES)
    private fun usedWordsFile(context: Context): File = File(dir(context), USED_WORDS)
    fun saveSample(context: Context, capture: GestureTrainingCapture, intendedWord: String, markUsed: Boolean = true): Boolean {
        val word = intendedWord.trim().lowercase().filter { it in 'a'..'z' }
        if (word.isBlank()) return false
        val pointsArr = JSONArray()
        capture.points.forEach { p ->
            pointsArr.put(JSONObject().put("x", p.x.toDouble()).put("y", p.y.toDouble()).put("ms", p.ms))
        }
        // backward-compat: unique-char dwell map for aligned letters
        val dwells = JSONObject()
        capture.letterDwells.forEach { (ch, ms) -> dwells.put(ch.toString(), ms) }
        // duplicate-safe ordered visit list aligned to target
        val letterVisitsArr = JSONArray()
        capture.letterVisits.forEach { v ->
            letterVisitsArr.put(JSONObject().put("l", v.letter.toString()).put("start_ms", v.startMs).put("dwell_ms", v.dwellMs).put("synthetic", v.synthetic))
        }
        // raw crossed key visits (debug/training metadata), preserving repeated non-consecutive letters
        val rawVisitsArr = JSONArray()
        capture.rawLetterVisits.forEach { v ->
            rawVisitsArr.put(JSONObject().put("l", v.letter.toString()).put("start_ms", v.startMs).put("dwell_ms", v.dwellMs).put("synthetic", v.synthetic))
        }
        val rawDwells = JSONObject()
        capture.rawLetterDwells.forEach { (ch, ms) -> rawDwells.put(ch.toString(), ms) }
        val obj = JSONObject()
            .put("timestamp", System.currentTimeMillis())
            .put("word", word)
            .put("letters", capture.lettersVisited.joinToString(""))  // aligned (backward compat)
            .put("duration_ms", capture.durationMs)
            .put("length_px", capture.trailLengthPx.toDouble())
            .put("dwells", dwells)                                     // aligned unique-char dwells (backward compat)
            .put("letter_visits", letterVisitsArr)                     // duplicate-safe aligned visits
            .put("raw_letters", capture.rawLettersVisited.joinToString(""))
            .put("raw_letter_visits", rawVisitsArr)
            .put("raw_dwells", rawDwells)
            .put("points", pointsArr)
        return runCatching {
            samplesFile(context).appendText(obj.toString() + "\n")
            sampleCache = null
            sampleCacheModified = -1L
            trimSamplesIfNeeded(context)
            if (markUsed) markWordUsed(context, word)
            true
        }.getOrDefault(false)
    }

    fun nextWord(context: Context): String? {
        val used = usedWords(context)
        val words = loadTrainingWords(context)
        return words.firstOrNull { it !in used }
    }

    fun usedWordCount(context: Context): Int = usedWords(context).size

    fun trainingWordCount(context: Context): Int = loadTrainingWords(context).size

    fun resetUsedWords(context: Context) {
        usedWordsFile(context).delete()
    }

    private fun markWordUsed(context: Context, word: String) {
        val clean = word.trim().lowercase().filter { it in 'a'..'z' }
        if (clean.isNotBlank()) usedWordsFile(context).appendText(clean + "\n")
    }

    private fun usedWords(context: Context): Set<String> = runCatching {
        val f = usedWordsFile(context)
        if (!f.exists()) emptySet() else f.readLines().map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
    }.getOrDefault(emptySet())

    private fun loadTrainingWords(context: Context): List<String> = runCatching {
        context.assets.open("gesture_training_words.txt").bufferedReader().useLines { lines ->
            lines.map { it.trim().lowercase().filter { ch -> ch in 'a'..'z' } }
                .filter { it.length >= 2 }
                .distinct()
                .toList()
        }
    }.getOrDefault(listOf("so", "to", "you", "the", "hello", "love", "wrath", "aphelion"))

    fun sampleCount(context: Context): Int = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) 0 else f.useLines { lines -> lines.count { it.isNotBlank() } }
    }.getOrDefault(0)

    fun samplesPath(context: Context): String = samplesFile(context).absolutePath


    fun sampleRecords(context: Context, limit: Int = 250): List<GestureTrainingRecord> = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) return@runCatching emptyList()
        val recent = ArrayDeque<GestureTrainingRecord>()
        f.bufferedReader().useLines { lines ->
            lines.forEachIndexed { index, line ->
                if (line.isBlank()) return@forEachIndexed
                val record = runCatching {
                    val obj = JSONObject(line)
                    val points = obj.optJSONArray("points")
                    GestureTrainingRecord(
                        index = index,
                        timestamp = obj.optLong("timestamp", 0L),
                        word = obj.optString("word", "").ifBlank { "unknown" },
                        letters = obj.optString("letters", ""),
                        rawLetters = obj.optString("raw_letters", ""),
                        durationMs = obj.optLong("duration_ms", 0L),
                        trailLengthPx = obj.optDouble("length_px", 0.0).toFloat(),
                        pointCount = points?.length() ?: 0,
                        jsonLine = line
                    )
                }.getOrNull() ?: return@forEachIndexed
                recent.addLast(record)
                if (recent.size > limit.coerceAtLeast(1)) recent.removeFirst()
            }
        }
        recent.toList()
    }.getOrDefault(emptyList())

    fun sampleCountsByWord(context: Context): Map<String, Int> = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) return@runCatching emptyMap<String, Int>()
        val counts = mutableMapOf<String, Int>()
        f.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                if (line.isBlank()) return@forEach
                val word = runCatching {
                    JSONObject(line).optString("word", "").trim().lowercase().filter { it in 'a'..'z' }
                }.getOrDefault("")
                if (word.isNotBlank()) counts[word] = (counts[word] ?: 0) + 1
            }
        }
        counts.toSortedMap()
    }.getOrDefault(emptyMap())

    fun deleteSample(context: Context, index: Int): Boolean = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) return@runCatching false
        val kept = f.readLines().filterIndexed { i, _ -> i != index }
        f.writeText(kept.filter { it.isNotBlank() }.joinToString("\n").let { if (it.isBlank()) "" else "$it\n" })
        sampleCache = null
        sampleCacheModified = -1L
        true
    }.getOrDefault(false)

    fun resetSamples(context: Context): Boolean = runCatching {
        val f = samplesFile(context)
        val deleted = if (f.exists()) f.delete() else true
        sampleCache = null
        sampleCacheModified = -1L
        deleted
    }.getOrDefault(false)

    fun exportSamplesText(context: Context): String = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) "" else f.readText()
    }.getOrDefault("")

    fun defaultExportFileName(): String = "evolution-keyboard-gesture-samples-" +
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".jsonl"

    fun importSamplesText(context: Context, text: String, replace: Boolean): Int {
        val source = text.byteInputStream(Charsets.UTF_8).bufferedReader()
        return importSamplesFromReader(context, source, replace)
    }

    fun importSamplesFromUri(context: Context, contentResolver: ContentResolver, uri: Uri, replace: Boolean): Int {
        val reader = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
            ?: error("Could not open import file")
        return importSamplesFromReader(context, reader, replace)
    }

    private fun importSamplesFromReader(context: Context, reader: java.io.BufferedReader, replace: Boolean): Int {
        var imported = 0
        val destination = samplesFile(context)
        if (replace) {
            val tmp = File(dir(context), "samples_import_tmp.jsonl")
            runCatching { tmp.delete() }
            try {
                tmp.bufferedWriter(Charsets.UTF_8).use { out ->
                    reader.useLines { lines ->
                        lines.forEach { raw ->
                            val normalized = normalizedSampleLine(raw.trim()) ?: return@forEach
                            out.write(normalized)
                            out.newLine()
                            imported++
                        }
                    }
                }
                if (imported > 0) {
                    if (!tmp.renameTo(destination)) {
                        destination.delete()
                        if (!tmp.renameTo(destination)) error("Could not replace sample file")
                    }
                } else {
                    tmp.delete()
                }
            } catch (e: Throwable) {
                tmp.delete()
                throw e
            } finally {
                reader.close()
            }
        } else {
            try {
                java.io.FileOutputStream(destination, true).bufferedWriter(Charsets.UTF_8).use { out ->
                    reader.useLines { lines ->
                        lines.forEach { raw ->
                            val normalized = normalizedSampleLine(raw.trim()) ?: return@forEach
                            out.write(normalized)
                            out.newLine()
                            imported++
                        }
                    }
                }
            } finally {
                reader.close()
            }
        }
        sampleCache = null
        sampleCacheModified = -1L
        return imported
    }

    private fun normalizedSampleLine(line: String): String? = runCatching {
        val obj = JSONObject(line)
        val word = obj.optString("word", "").trim().lowercase().filter { it in 'a'..'z' }
        val points = obj.optJSONArray("points")
        if (word.isBlank() || points == null || points.length() < 2) return@runCatching null
        obj.put("word", word)
        if (!obj.has("timestamp")) obj.put("timestamp", System.currentTimeMillis())
        obj.toString()
    }.getOrNull()

    fun predictFromCapture(context: Context, capture: GestureTrainingCapture, limit: Int = 5): List<GesturePrediction> {
        val gesture = normalize(capture.points)
        if (gesture.size < 2) return emptyList()
        val byWord = mutableMapOf<String, MutableList<Float>>()

        fun scoreSample(obj: JSONObject) {
            val word = obj.optString("word", "").trim().lowercase().filter { it in 'a'..'z' }
            val samplePoints = parsePoints(obj.optJSONArray("points"))
            val score = compareNormalized(gesture, normalize(samplePoints))
            if (word.isNotBlank() && score.isFinite()) byWord.getOrPut(word) { mutableListOf() }.add(score)
        }

        val f = samplesFile(context)
        if (f.exists() && f.length() > 50L * 1024L * 1024L) {
            f.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (line.isNotBlank()) runCatching { JSONObject(line) }.getOrNull()?.let { scoreSample(it) }
                }
            }
        } else {
            cachedSampleJsonObjects(context).forEach { scoreSample(it) }
        }
        SyntheticDefaults.samples.forEach { scoreSample(it) }

        if (byWord.isEmpty()) return emptyList()

        // Velocity-adaptive hybrid: blend trail-shape distance with how well a
        // candidate's letters line up with the keys the finger deliberately
        // lingered on. dwellWeight is chosen from the swipe's own style (see
        // dwellWeightFor), so a fast flick leans on shape and a slow, paused
        // drag leans on dwell — which is what separates short same-row words
        // like you / our / pit that have nearly identical shapes.
        val dwellLetters = deliberateDwellLetters(capture)
        val dwellWeight = dwellWeightFor(capture, dwellLetters)

        return byWord.map { (word, scores) ->
            val best = scores.minOrNull() ?: Float.MAX_VALUE
            val avg = scores.average().toFloat()
            val shapeScore = best * 0.72f + avg * 0.28f
            val finalScore = if (dwellWeight <= 0f || dwellLetters.isEmpty()) {
                shapeScore
            } else {
                // dwellDistance is 0 (perfect) .. 1 (no overlap); blend as a distance.
                val dwellDistance = 1f - dwellSubsequenceMatch(word, dwellLetters)
                shapeScore * (1f - dwellWeight) + dwellDistance * dwellWeight
            }
            GesturePrediction(word, finalScore, ((1f - finalScore.coerceIn(0f, 1f)) * 100f).toInt(), scores.size)
        }.sortedBy { it.score }.take(limit)
    }

    /**
     * The letters the finger deliberately lingered on, in order. A visit counts
     * as deliberate when its dwell time is meaningfully above the swipe's own
     * average dwell, so the test is relative and works whether the user swipes
     * fast or slow. The first letter is always a dwell (the finger starts there)
     * and carries little intent, so it is down-weighted by requiring a higher
     * bar for the first visit than for interior ones.
     */
    private fun deliberateDwellLetters(capture: GestureTrainingCapture): List<Char> {
        val visits = capture.rawLetterVisits.ifEmpty { capture.letterVisits }
        if (visits.size < 2) return emptyList()
        val dwells = visits.map { it.dwellMs.toFloat() }
        val avg = dwells.average().toFloat().coerceAtLeast(1f)
        return visits.mapIndexedNotNull { i, v ->
            // Interior pauses are deliberate above ~1.15x average; the first
            // letter must clear a much higher bar (1.8x) because everyone dwells
            // at the start regardless of which word they mean.
            val bar = if (i == 0) avg * 1.8f else avg * 1.15f
            if (v.dwellMs >= bar) v.letter.lowercaseChar() else null
        }
    }

    /**
     * Chooses how much the dwell signal should count (0f..MAX_DWELL_WEIGHT).
     *
     * The decision is made from the *start* of the swipe — the first-to-second
     * letter leg reveals the user's style before the word finishes: a slow first
     * leg means a deliberate, pause-on-letters swipe (trust dwell); a fast first
     * leg means a flick (trust shape). We combine that early signal with the
     * overall dwell spread so a swipe with no real pauses never leans on dwell.
     */
    private fun dwellWeightFor(capture: GestureTrainingCapture, dwellLetters: List<Char>): Float {
        if (dwellLetters.size < 2) return 0f
        val visits = capture.rawLetterVisits.ifEmpty { capture.letterVisits }
        if (visits.size < 2) return 0f

        // 1) Early-leg speed: dwell on the first letter before moving. A long
        //    first dwell relative to the average leg time predicts a deliberate
        //    swiper. Normalize against the mean dwell so it is speed-independent.
        val dwells = visits.map { it.dwellMs.toFloat() }
        val meanDwell = dwells.average().toFloat().coerceAtLeast(1f)
        val firstLegRatio = (dwells.first() / meanDwell).coerceIn(0f, 3f) / 3f

        // 2) Dwell spread: if every key got the same time, pauses carry no
        //    information (a flick). High variation = clear deliberate pauses.
        val variance = dwells.map { (it - meanDwell) * (it - meanDwell) }.average().toFloat()
        val spread = (sqrt(variance) / meanDwell).coerceIn(0f, 1f)

        // Blend the two cues, then scale into the allowed dwell-weight band.
        val confidence = (firstLegRatio * 0.5f + spread * 0.5f).coerceIn(0f, 1f)
        return MAX_DWELL_WEIGHT * confidence
    }

    /**
     * How well [word] contains [dwellLetters] as an in-order subsequence,
     * returned as 0f (no match) .. 1f (all dwell letters found in order). This
     * rewards candidates whose letters pass through the user's deliberate pauses
     * in the right sequence without demanding they be adjacent.
     */
    private fun dwellSubsequenceMatch(word: String, dwellLetters: List<Char>): Float {
        if (dwellLetters.isEmpty()) return 0f
        var wi = 0
        var matched = 0
        for (dl in dwellLetters) {
            while (wi < word.length && word[wi] != dl) wi++
            if (wi < word.length) { matched++; wi++ } else break
        }
        return matched.toFloat() / dwellLetters.size
    }

    private const val MAX_DWELL_WEIGHT = 0.5f

    fun warmPredictionCache(context: Context) {
        cachedSampleJsonObjects(context)
        SyntheticDefaults.warm()
    }

    private fun cachedSampleJsonObjects(context: Context): List<JSONObject> = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) {
            sampleCache = emptyList()
            sampleCacheModified = -1L
            return@runCatching emptyList()
        }
        val modified = f.lastModified()
        val cached = sampleCache
        if (cached != null && sampleCacheModified == modified) return@runCatching cached
        if (f.length() > 50L * 1024L * 1024L) {
            sampleCache = emptyList()
            sampleCacheModified = modified
            return@runCatching emptyList()
        }
        val loaded = f.bufferedReader().useLines { lines ->
            lines.mapNotNull { line -> if (line.isBlank()) null else runCatching { JSONObject(line) }.getOrNull() }.toList()
        }
        sampleCache = loaded
        sampleCacheModified = modified
        loaded
    }.getOrDefault(emptyList())

    private fun parsePoints(arr: JSONArray?): List<GesturePoint> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            GesturePoint(obj.optDouble("x", 0.0).toFloat(), obj.optDouble("y", 0.0).toFloat(), obj.optLong("ms", 0L))
        }
    }

    private fun normalize(points: List<GesturePoint>, targetCount: Int = 24): List<GesturePoint> {
        if (points.size < 2) return points
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        // Uniform scale by the larger dimension preserves aspect ratio. Scaling
        // x and y independently blew up near-flat horizontal swipes — same-row
        // words like "you", "our", "it", "pit" trace an almost-zero-height line,
        // so dividing y by that tiny height stretched finger jitter to fill the
        // whole unit box and turned a straight swipe into noise that matched
        // nothing. Scaling both axes by the same factor keeps a straight swipe
        // straight so it lines up with the straight synthetic template.
        val span = maxOf(maxX - minX, maxY - minY).coerceAtLeast(1f)
        val scaled = points.map { GesturePoint((it.x - minX) / span, (it.y - minY) / span, it.ms) }
        return resample(scaled, targetCount)
    }

    private fun resample(points: List<GesturePoint>, targetCount: Int): List<GesturePoint> {
        if (points.size <= 1 || targetCount <= 1) return points
        val total = (1 until points.size).sumOf { i -> hypot((points[i].x - points[i - 1].x).toDouble(), (points[i].y - points[i - 1].y).toDouble()) }
        if (total <= 0.0001) return points
        val out = mutableListOf(points.first())
        for (step in 1 until targetCount - 1) {
            val wanted = total * step / (targetCount - 1)
            var walked = 0.0
            for (i in 1 until points.size) {
                val a = points[i - 1]
                val b = points[i]
                val segLen = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
                if (walked + segLen >= wanted && segLen > 0.0) {
                    val t = ((wanted - walked) / segLen).toFloat().coerceIn(0f, 1f)
                    out += GesturePoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, 0L)
                    break
                }
                walked += segLen
            }
        }
        out += points.last()
        return out
    }

    private fun compareNormalized(a: List<GesturePoint>, b: List<GesturePoint>): Float {
        val end = minOf(a.size, b.size)
        if (end < 2) return Float.MAX_VALUE
        var d = 0.0
        for (i in 0 until end) d += hypot((a[i].x - b[i].x).toDouble(), (a[i].y - b[i].y).toDouble())
        return (d / end).toFloat()
    }


    fun summarize(capture: GestureTrainingCapture): String {
        // Show dwell for every letter the finger actually swept (raw crossed keys), not just
        // the target-aligned ones — those read 0ms whenever the swipe didn't match the target
        // word, which hid useful timing for every other letter.
        val visits = capture.rawLetterVisits.ifEmpty {
            capture.rawLettersVisited.map { LetterVisit(it, 0L, capture.rawLetterDwells[it] ?: 0L) }
        }.ifEmpty {
            capture.letterVisits.ifEmpty { capture.lettersVisited.map { LetterVisit(it, 0L, capture.letterDwells[it] ?: 0L) } }
        }
        val letters = visits.joinToString(" → ") { it.letter.toString() }.ifBlank { "none" }
        val dwell = visits.joinToString("  ") { "${it.letter}:${it.dwellMs}ms" }.ifBlank { "none" }
        val sb = StringBuilder()
        sb.append("Letters: $letters")
        sb.append("\nDwell:   $dwell")
        sb.append("\nDuration: ${capture.durationMs}ms  Length: ${capture.trailLengthPx.toInt()}px  Points: ${capture.points.size}")
        // When training a specific target word, also show how the raw path aligned to it.
        val target = capture.targetWord
        if (target != null && capture.letterVisits.isNotEmpty()) {
            val aligned = capture.letterVisits.joinToString("  ") { "${it.letter}:${it.dwellMs}ms" }
            sb.append("\nTarget \"$target\": $aligned")
        }
        return sb.toString()
    }
}

// Built-in synthetic gesture baseline generated from QWERTY key centers.
// Three path variants per word: centerline, x-drift, y-curve.
// Cached via lazy; never written to disk; excluded from reset/export/import.
private object SyntheticDefaults {
    // Virtual keyboard grid: row y-centers and per-row x-offsets matching staggered QWERTY.
    private val KEY_XY: Map<Char, Pair<Float, Float>> = buildMap {
        val r1 = 75f; val r2 = 225f; val r3 = 375f
        "qwertyuiop".forEachIndexed { i, c -> put(c, Pair(50f + i * 100f, r1)) }
        "asdfghjkl".forEachIndexed  { i, c -> put(c, Pair(100f + i * 100f, r2)) }
        "zxcvbnm".forEachIndexed    { i, c -> put(c, Pair(175f + i * 100f, r3)) }
    }

    private val WORDS = listOf(
        // High-frequency English (top function/common words)
        "the", "there", "their", "they", "them", "then", "than", "that", "this", "these", "those",
        "thing", "things", "think", "thanks", "thank",
        "and", "but", "for", "not", "with", "you", "your", "yours", "yeah", "yes",
        "what", "when", "where", "which", "who", "why", "how",
        "have", "has", "had", "will", "would", "could", "should", "can", "cannot",
        "just", "like", "here", "want", "need", "know", "good", "great",
        "time", "today", "tonight", "tomorrow", "now", "soon", "later", "okay",
        "from", "about", "into", "over", "after", "before", "because",
        "make", "made", "take", "come", "going", "get", "got", "see", "look",
        "people", "work", "home", "house", "phone", "world", "right", "left",
        // More common verbs / connectors
        "are", "was", "were", "been", "being", "does", "did", "done", "say", "said",
        "tell", "told", "ask", "asked", "give", "gave", "find", "found", "feel", "felt",
        "keep", "kept", "let", "put", "use", "used", "try", "tried", "turn", "start",
        "stop", "play", "read", "write", "wait", "stay", "move", "live", "show", "send",
        "open", "close", "buy", "pay", "run", "walk", "sit", "stand", "eat", "drink",
        "sleep", "wake", "watch", "listen", "learn", "teach", "build", "change", "help",
        // Common nouns / adjectives
        "day", "days", "week", "month", "year", "hour", "minute", "moment", "morning",
        "place", "thing", "word", "name", "number", "part", "kind", "fact", "idea",
        "way", "life", "love", "friend", "family", "girl", "guy", "man", "woman",
        "child", "kids", "money", "food", "water", "music", "song", "game", "movie",
        "story", "book", "school", "city", "country", "light", "dark", "high", "low",
        "long", "short", "big", "small", "little", "much", "many", "more", "most",
        "less", "best", "better", "first", "last", "next", "new", "old", "same", "each",
        "every", "some", "any", "all", "both", "other", "another", "such", "only",
        "really", "very", "still", "even", "also", "always", "never", "maybe", "almost",
        // Pronouns / question / connectors
        "him", "her", "his", "she", "our", "out", "off", "down", "back", "away",
        "around", "again", "between", "without", "through", "while", "since", "until",
        // Greetings / conversational
        "hello", "hey", "hi", "miss", "talk", "call", "text", "message", "chat",
        "night", "please", "sorry", "thanks", "welcome", "great", "nice", "cool",
        "lol", "haha", "yep", "nope", "sure", "fine", "alright", "anyway",
        "wrath", "aphelion",
        // Project / domain vocab
        "keyboard", "driftkey", "evokb", "evolution", "nexus", "eden", "rendezvous",
        "settings", "input", "suggestion", "suggestions", "swipe", "typing", "type",
        "test", "privacy", "custom", "customize", "adaptable", "android", "evo",
        "gesture", "trainer", "handwriting", "letter", "letters", "sample", "samples",
        // Extra common words (deeper frequency coverage)
        "able", "above", "across", "add", "afraid", "against", "ago", "agree", "ahead",
        "almost", "alone", "along", "already", "although", "among", "amount", "answer",
        "anyone", "anything", "appear", "area", "arrive", "available", "avoid",
        "become", "begin", "behind", "believe", "below", "beside", "beyond", "blue",
        "body", "break", "bring", "brother", "brown", "business", "busy", "care",
        "carry", "catch", "cause", "center", "certain", "chance", "check", "clear",
        "clean", "clothes", "color", "company", "complete", "computer", "consider",
        "continue", "control", "cover", "create", "cross", "current", "decide",
        "deep", "describe", "design", "develop", "different", "difficult", "dinner",
        "direct", "discover", "doctor", "dollar", "door", "double", "doubt", "dream",
        "drive", "during", "early", "earth", "easy", "either", "else", "empty",
        "end", "enough", "enter", "entire", "especially", "evening", "event", "ever",
        "everyone", "everything", "exactly", "example", "expect", "experience",
        "explain", "express", "face", "fall", "false", "father", "favorite", "fear",
        "feeling", "field", "figure", "fill", "final", "finish", "follow", "force",
        "forget", "forward", "free", "fresh", "front", "full", "future", "garden",
        "general", "given", "glass", "green", "ground", "group", "grow", "guess",
        "half", "hand", "happen", "happy", "hard", "head", "hear", "heart", "heavy",
        "history", "hold", "hope", "however", "huge", "human", "hundred", "hungry",
        "ill", "image", "imagine", "important", "include", "increase", "indeed",
        "inside", "instead", "interest", "involve", "issue", "itself", "join",
        "judge", "keep", "kitchen", "knowledge", "language", "large", "lead", "least",
        "leave", "level", "local", "lose", "lost", "lunch", "machine", "maybe",
        "mean", "meet", "member", "memory", "middle", "might", "mind", "minute",
        "mistake", "moment", "morning", "mother", "mountain", "music", "myself",
        "nation", "near", "nearly", "necessary", "neither", "north", "nothing",
        "notice", "object", "offer", "office", "often", "once", "order", "others",
        "outside", "paper", "parent", "party", "pass", "past", "perfect", "perhaps",
        "period", "person", "picture", "piece", "plan", "plant", "please", "point",
        "police", "poor", "possible", "power", "practice", "prepare", "present",
        "pretty", "price", "probably", "problem", "process", "produce", "product",
        "promise", "protect", "provide", "public", "pull", "purpose", "push",
        "quality", "question", "quick", "quiet", "quite", "race", "rather", "reach",
        "ready", "real", "reason", "receive", "recent", "record", "red", "reduce",
        "remember", "remove", "report", "rest", "result", "return", "rich", "road",
        "rock", "room", "round", "rule", "safe", "save", "scene", "science",
        "season", "seat", "second", "secret", "section", "seem", "sell", "sense",
        "serious", "serve", "service", "settle", "several", "shape", "share",
        "sharp", "short", "shoulder", "side", "sign", "similar", "simple", "single",
        "sister", "situation", "size", "skill", "skin", "small", "smile", "social",
        "society", "soft", "solve", "someone", "something", "sometimes", "sound",
        "south", "space", "speak", "special", "spend", "spirit", "spring", "square",
        "staff", "stage", "stair", "state", "station", "step", "stick", "stone",
        "store", "straight", "strange", "street", "strong", "structure", "student",
        "study", "stuff", "subject", "succeed", "success", "suddenly", "suggest",
        "summer", "support", "suppose", "surface", "surprise", "system", "table",
        "team", "tear", "term", "thank", "themselves", "third", "though", "thought",
        "thousand", "throw", "tired", "together", "toward", "town", "trade",
        "travel", "treat", "tree", "trip", "trouble", "true", "trust", "truth",
        "understand", "unless", "upon", "value", "various", "voice", "vote", "wall",
        "warm", "wear", "weather", "week", "weight", "welcome", "west", "whatever",
        "wheel", "whether", "white", "whole", "whose", "wide", "wife", "win", "wind",
        "window", "winter", "wish", "within", "without", "woman", "wonder", "wood",
        "worry", "worth", "wrong", "yard", "young", "yourself"
    )

    val samples: List<JSONObject> by lazy { buildAll() }

    fun warm() { samples.size }

    private fun buildAll(): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        for (word in WORDS.distinct()) {
            val coords = word.mapNotNull { c -> KEY_XY[c] }
            if (coords.size < 2) continue
            for (variant in 0 until VARIANT_COUNT) {
                val pts = buildPath(coords, variant)
                if (pts.size < 2) continue
                val arr = JSONArray()
                pts.forEach { (x, y) ->
                    arr.put(JSONObject().put("x", x.toDouble()).put("y", y.toDouble()).put("ms", 0L))
                }
                result += JSONObject().put("word", word).put("points", arr)
            }
        }
        return result
    }

    private const val VARIANT_COUNT = 7

    // Builds a path through key centers with interpolated midpoints. Real swipes
    // are messy — they curve, drift sideways, overshoot key centers, and round
    // off corners — so each word gets several differently-distorted templates.
    // More variety here means a real-world swipe (e.g. "you") lands close to at
    // least one template instead of missing the single clean centerline.
    // variant 0: straight centerline
    // variant 1: midpoints nudged +28px in x (right-thumb bias)
    // variant 2: midpoints nudged -28px in x (left-thumb bias)
    // variant 3: midpoints curved toward the middle row (sagging arc)
    // variant 4: midpoints curved away from the middle row (bowed arc)
    // variant 5: key centers overshot ~8% past each corner (fast swipe)
    // variant 6: rounded corners — extra points easing through each key center
    private fun buildPath(coords: List<Pair<Float, Float>>, variant: Int): List<Pair<Float, Float>> {
        if (variant == 5) return overshootPath(coords)
        if (variant == 6) return roundedPath(coords)
        val pts = mutableListOf(coords.first())
        for (i in 0 until coords.size - 1) {
            val (ax, ay) = coords[i]
            val (bx, by) = coords[i + 1]
            val mx = (ax + bx) / 2f
            val my = (ay + by) / 2f
            pts += when (variant) {
                1    -> Pair(mx + 28f, my)
                2    -> Pair(mx - 28f, my)
                3    -> Pair(mx, my + (225f - my) * 0.22f)
                4    -> Pair(mx, my - (225f - my) * 0.22f)
                else -> Pair(mx, my)
            }
            pts += Pair(bx, by)
        }
        return pts
    }

    // Simulates a fast swipe that shoots slightly past each key before turning,
    // so the trail apexes are beyond the key centers rather than on them.
    private fun overshootPath(coords: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val pts = mutableListOf(coords.first())
        for (i in 0 until coords.size - 1) {
            val (ax, ay) = coords[i]
            val (bx, by) = coords[i + 1]
            pts += Pair((ax + bx) / 2f, (ay + by) / 2f)
            val nx = if (i + 2 < coords.size) coords[i + 2].first else bx
            val ny = if (i + 2 < coords.size) coords[i + 2].second else by
            // overshoot past the target before the next leg pulls it back.
            // Kept small (8%): a larger overshoot pushed short same-row words
            // past their neighbors — "our" overshot into "put"/"pit" territory.
            pts += Pair(bx + (bx - nx) * 0.08f, by + (by - ny) * 0.08f)
            pts += Pair(bx, by)
        }
        return pts
    }

    // Inserts easing points just before/after each key center so corners are
    // rounded rather than sharp — closer to how a continuous drag actually moves.
    private fun roundedPath(coords: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val pts = mutableListOf(coords.first())
        for (i in 0 until coords.size - 1) {
            val (ax, ay) = coords[i]
            val (bx, by) = coords[i + 1]
            pts += Pair(ax + (bx - ax) * 0.35f, ay + (by - ay) * 0.35f)
            pts += Pair(ax + (bx - ax) * 0.65f, ay + (by - ay) * 0.65f)
            pts += Pair(bx, by)
        }
        return pts
    }
}
