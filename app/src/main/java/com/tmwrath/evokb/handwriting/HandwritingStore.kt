package com.tmwrath.evokb.handwriting

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.hypot

data class HandwritingPoint(val x: Float, val y: Float, val ms: Long = 0L)

/** One pen-down to pen-up trace. A character may be made of several strokes. */
typealias HandwritingStroke = List<HandwritingPoint>

data class HandwritingPrediction(
    val text: String,
    val score: Float,
    val confidence: Int,
    val sampleCount: Int
)

/**
 * Local-only handwriting sample store and recognizer.
 *
 * Mirrors GestureTrainingStore: samples are JSONL on disk, one per drawn
 * character, and recognition is template matching against the user's own
 * training samples plus a small synthetic baseline. The matcher is a $P-style
 * point-cloud comparison, so stroke order and direction do not matter much —
 * that keeps it tolerant of personal handwriting quirks once trained.
 */
object HandwritingStore {
    private const val DIR = "handwriting_training"
    private const val SAMPLES = "samples.jsonl"
    const val TARGET_SAMPLES_PER_CHAR = 2
    private const val CLOUD_POINTS = 32

    // Interleaved uppercase/lowercase (A, a, B, b, ...) so each letter trains
    // both cases together instead of all of one case before the other.
    val TRAINING_CHARS: List<String> = ('a'..'z').flatMap { listOf(it.uppercaseChar().toString(), it.toString()) }

    private data class Template(val text: String, val cloud: List<HandwritingPoint>, val strokeCount: Int, val synthetic: Boolean)

    @Volatile private var templateCache: List<Template>? = null
    @Volatile private var templateCacheModified: Long = -1L

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }
    private fun samplesFile(context: Context): File = File(dir(context), SAMPLES)

    fun saveSample(context: Context, char: String, strokes: List<HandwritingStroke>): Boolean {
        val text = char.trim().take(1)
        if (text.isBlank() || strokes.sumOf { it.size } < 4) return false
        val strokesArr = JSONArray()
        strokes.forEach { stroke ->
            val strokeArr = JSONArray()
            stroke.forEach { p ->
                strokeArr.put(JSONObject().put("x", p.x.toDouble()).put("y", p.y.toDouble()).put("ms", p.ms))
            }
            strokesArr.put(strokeArr)
        }
        val obj = JSONObject()
            .put("char", text)
            .put("timestamp", System.currentTimeMillis())
            .put("strokes", strokesArr)
        return runCatching {
            samplesFile(context).appendText(obj.toString() + "\n")
            invalidateCache()
            true
        }.getOrDefault(false)
    }

    /**
     * Result of saving a whole word at once. [saved] is how many letters were
     * stored; [glyphCount] is how many ink groups the word was split into so the
     * UI can warn when the split does not match the typed word length.
     */
    data class WordSaveResult(val saved: Int, val glyphCount: Int, val expected: Int) {
        val matched: Boolean get() = glyphCount == expected && saved == expected
    }

    /**
     * Saves a handwritten word by segmenting the ink into letter groups and
     * storing each group as a labeled single-character sample. This trains many
     * letters at once and reuses the existing per-character matcher, so no second
     * recognition architecture is needed. When the number of detected ink groups
     * does not match the word length we save nothing and report the mismatch so
     * the user can rewrite with clearer letter spacing.
     */
    fun saveWordSample(context: Context, word: String, strokes: List<HandwritingStroke>): WordSaveResult {
        val clean = word.trim().filter { !it.isWhitespace() }
        if (clean.isBlank() || strokes.sumOf { it.size } < 4) return WordSaveResult(0, 0, clean.length)
        val groups = segmentIntoGlyphs(strokes)
        if (groups.size != clean.length) return WordSaveResult(0, groups.size, clean.length)
        var saved = 0
        groups.forEachIndexed { i, group ->
            if (saveSample(context, clean[i].toString(), group)) saved++
        }
        return WordSaveResult(saved, groups.size, clean.length)
    }

    fun sampleCountsByChar(context: Context): Map<String, Int> {
        val counts = mutableMapOf<String, Int>()
        userTemplates(context).forEach { counts[it.text] = (counts[it.text] ?: 0) + 1 }
        return counts
    }

    fun sampleCount(context: Context): Int = userTemplates(context).size

    fun trainedCharCount(context: Context): Int = sampleCountsByChar(context).count { it.value > 0 }

    /**
     * Next alphabet character that still needs training samples, or null when done.
     * Walks the alphabet in passes (Aa Bb Cc … then a second sample of each) instead
     * of asking for every sample of one character back to back.
     */
    fun nextCharNeedingSamples(context: Context): String? {
        val counts = sampleCountsByChar(context)
        val pending = TRAINING_CHARS.filter { (counts[it] ?: 0) < TARGET_SAMPLES_PER_CHAR }
        if (pending.isEmpty()) return null
        val fewest = pending.minOf { counts[it] ?: 0 }
        return pending.first { (counts[it] ?: 0) == fewest }
    }

    fun deleteSamplesForChar(context: Context, char: String): Boolean = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) return@runCatching false
        val kept = f.readLines().filter { line ->
            line.isBlank() || runCatching { JSONObject(line).optString("char", "") }.getOrDefault("") != char
        }
        f.writeText(kept.filter { it.isNotBlank() }.joinToString("\n").let { if (it.isBlank()) "" else "$it\n" })
        invalidateCache()
        true
    }.getOrDefault(false)

    fun resetSamples(context: Context): Boolean = runCatching {
        val f = samplesFile(context)
        val deleted = if (f.exists()) f.delete() else true
        invalidateCache()
        deleted
    }.getOrDefault(false)

    fun exportSamplesText(context: Context): String = runCatching {
        val f = samplesFile(context)
        if (!f.exists()) "" else f.readText()
    }.getOrDefault("")

    fun defaultExportFileName(): String = "evolution-keyboard-handwriting-samples-" +
        java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
            .format(java.util.Date()) + ".jsonl"

    /** Appends (or replaces) samples from a JSONL string. Returns count imported. */
    fun importSamplesText(context: Context, text: String, replace: Boolean): Int = runCatching {
        val f = samplesFile(context)
        val kept = StringBuilder()
        if (!replace && f.exists()) kept.append(f.readText().let { if (it.endsWith("\n") || it.isBlank()) it else "$it\n" })
        var imported = 0
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isBlank()) return@forEach
            val ok = runCatching {
                val obj = JSONObject(line)
                val char = obj.optString("char", "").trim().take(1)
                val strokes = parseStrokes(obj.optJSONArray("strokes"))
                char.isNotBlank() && strokes.isNotEmpty()
            }.getOrDefault(false)
            if (ok) { kept.append(line).append("\n"); imported++ }
        }
        if (imported > 0 || replace) f.writeText(kept.toString())
        invalidateCache()
        imported
    }.getOrDefault(0)

    fun warmCache(context: Context) {
        userTemplates(context)
        SyntheticGlyphs.templates.size
    }

    /**
     * Ranks candidate characters for the drawn strokes. User samples count more
     * than the synthetic baseline so the keyboard adapts to trained handwriting.
     */
    fun recognize(context: Context, strokes: List<HandwritingStroke>, limit: Int = 5): List<HandwritingPrediction> {
        val cloud = normalizedCloud(strokes.flatten(), strokes)
        if (cloud.size < 4) return emptyList()
        val strokeCount = strokes.size
        data class Best(var score: Float, var count: Int)
        val byChar = mutableMapOf<String, Best>()

        fun consider(template: Template) {
            var d = cloudDistance(cloud, template.cloud)
            // Mild penalty when the stroke count differs, but capped: people are
            // not very consistent about stroke counts until well trained, and an
            // unbounded penalty made the matcher reject correct letters drawn in
            // one stroke vs two (a vs a, t crossbar attached vs separate).
            val strokeDelta = kotlin.math.abs(strokeCount - template.strokeCount)
            d *= 1f + (0.05f * strokeDelta).coerceAtMost(0.15f)
            if (template.synthetic) d *= 1.18f
            val entry = byChar.getOrPut(template.text) { Best(Float.MAX_VALUE, 0) }
            entry.count++
            if (d < entry.score) entry.score = d
        }

        userTemplates(context).forEach(::consider)
        SyntheticGlyphs.templates.forEach(::consider)
        if (byChar.isEmpty()) return emptyList()
        return byChar.map { (text, best) ->
            HandwritingPrediction(
                text = text,
                score = best.score,
                confidence = ((1f - best.score.coerceIn(0f, 1f)) * 100f).toInt(),
                sampleCount = best.count
            )
        }.sortedBy { it.score }.take(limit)
    }

    /**
     * Recognizes the ink as a whole word: each horizontally separated stroke
     * group is matched as one letter and the letters are joined left to right.
     * Single-group ink (or ink where any group fails to match) falls back to
     * plain single-character recognition.
     */
    fun recognizeWord(context: Context, strokes: List<HandwritingStroke>, limit: Int = 5): List<HandwritingPrediction> {
        val groups = segmentIntoGlyphs(strokes)
        if (groups.size <= 1) return recognize(context, strokes, limit)
        // Groups too small to match are stray marks — drop them instead of
        // throwing the whole word away and committing it as a single letter.
        val perGlyph = groups.map { recognize(context, it, limit = 3) }.filter { it.isNotEmpty() }
        if (perGlyph.size <= 1) return recognize(context, strokes, limit)

        fun candidate(swapIndex: Int, swap: HandwritingPrediction?): Pair<String, Float> {
            var score = 0f
            val text = buildString {
                perGlyph.forEachIndexed { i, predictions ->
                    val pick = if (i == swapIndex && swap != null) swap else predictions.first()
                    append(pick.text)
                    score += pick.score
                }
            }
            return text to score / perGlyph.size
        }

        // Best letter at every position, then alternates that swap one position
        // for its runner-up matches — cheap, and covers the typical case of a
        // single ambiguous letter in an otherwise clear word.
        val candidates = mutableListOf(candidate(-1, null))
        perGlyph.forEachIndexed { i, predictions ->
            predictions.drop(1).forEach { alt -> candidates += candidate(i, alt) }
        }
        val sampleFloor = perGlyph.minOf { it.first().sampleCount }
        return candidates
            .distinctBy { it.first }
            .sortedBy { it.second }
            .take(limit)
            .map { (text, avgScore) ->
                HandwritingPrediction(
                    text = text,
                    score = avgScore,
                    confidence = ((1f - avgScore.coerceIn(0f, 1f)) * 100f).toInt(),
                    sampleCount = sampleFloor
                )
            }
    }

    /**
     * Splits ink into per-letter stroke groups by horizontal position. A stroke
     * joins the current letter only when its x-range genuinely overlaps it —
     * letters written close together must still split, so proximity alone is
     * not enough. Tiny marks (i/j dots, stray taps) attach to whichever letter
     * they sit nearest. Groups come back in left-to-right order regardless of
     * drawing order, so a crossbar added after the rest of the word still
     * joins its letter.
     */
    internal fun segmentIntoGlyphs(strokes: List<HandwritingStroke>): List<List<HandwritingStroke>> {
        val inked = strokes.filter { it.isNotEmpty() }
        if (inked.size <= 1) return if (inked.isEmpty()) emptyList() else listOf(inked)
        val minY = inked.minOf { s -> s.minOf { it.y } }
        val maxY = inked.maxOf { s -> s.maxOf { it.y } }
        val inkHeight = (maxY - minY).coerceAtLeast(1f)

        // A stroke's axis-aligned bounding box. We segment with union-find so a
        // letter understands where it starts and ends even when its strokes do
        // not physically touch.
        data class Box(val stroke: HandwritingStroke, val minX: Float, val maxX: Float, val minY: Float, val maxY: Float) {
            val width: Float get() = maxX - minX
            val height: Float get() = maxY - minY
            val centerX: Float get() = (minX + maxX) / 2f
        }
        fun box(stroke: HandwritingStroke) = Box(
            stroke,
            stroke.minOf { it.x }, stroke.maxOf { it.x },
            stroke.minOf { it.y }, stroke.maxOf { it.y },
        )

        // Dots are short in every direction; everything else counts as letter body.
        val tinyLimit = inkHeight * 0.18f
        val (tiny, body) = inked.map(::box).partition {
            it.width < tinyLimit && strokeLength(it.stroke) < tinyLimit
        }
        if (body.isEmpty()) return listOf(inked)
        if (body.size == 1) {
            // Single body stroke: just reattach any dots and return one glyph.
            val one = body.first().stroke
            return listOf(listOf(one) + tiny.map { it.stroke })
        }

        val bodyBoxes = body

        val parent = IntArray(bodyBoxes.size) { it }
        fun find(x: Int): Int {
            var r = x
            while (parent[r] != r) { parent[r] = parent[parent[r]]; r = parent[r] }
            return r
        }
        fun union(a: Int, b: Int) { parent[find(a)] = find(b) }

        // Pass 1: strokes that overlap in BOTH x and y belong to the same letter.
        // Pure x-overlap isn't enough: a T crossbar extends far right and would
        // bleed into the next letter's column when letters are written close
        // together. Adding a y-overlap requirement stops that chain — a crossbar
        // at y=12 can't pull in a following letter whose strokes start at y=46+.
        val touchTol = inkHeight * 0.02f
        // At a shared edge the full bounding boxes can overlap even when one stroke
        // is at the top and the other at the bottom. Compare only the ink in that
        // narrow column. Include line segments, not just sampled points.
        fun edgeY(b: Box, left: Float, right: Float): Pair<Float, Float> {
            var low = Float.POSITIVE_INFINITY
            var high = Float.NEGATIVE_INFINITY
            for (k in 1 until b.stroke.size) {
                val p = b.stroke[k - 1]
                val q = b.stroke[k]
                if (maxOf(p.x, q.x) < left || minOf(p.x, q.x) > right) continue
                val dx = q.x - p.x
                fun yAt(x: Float) = p.y + (q.y - p.y) * ((x - p.x) / dx).coerceIn(0f, 1f)
                val y1 = if (dx == 0f) p.y else yAt(left)
                val y2 = if (dx == 0f) q.y else yAt(right)
                low = minOf(low, y1, y2)
                high = maxOf(high, y1, y2)
            }
            return low to high
        }
        for (i in bodyBoxes.indices) {
            for (j in i + 1 until bodyBoxes.size) {
                val xOverlap = minOf(bodyBoxes[i].maxX, bodyBoxes[j].maxX) -
                    maxOf(bodyBoxes[i].minX, bodyBoxes[j].minX)
                val yOverlap = minOf(bodyBoxes[i].maxY, bodyBoxes[j].maxY) -
                    maxOf(bodyBoxes[i].minY, bodyBoxes[j].minY)
                if (xOverlap <= -touchTol || yOverlap <= -touchTol) continue
                val a = bodyBoxes[i]
                val b = bodyBoxes[j]
                if (xOverlap <= touchTol && minOf(a.width, b.width) > touchTol) {
                    val leftEdge = maxOf(a.minX, b.minX)
                    val rightEdge = minOf(a.maxX, b.maxX)
                    val left = minOf(leftEdge, rightEdge)
                    val right = maxOf(leftEdge, rightEdge)
                    val (aLow, aHigh) = edgeY(a, left, right)
                    val (bLow, bHigh) = edgeY(b, left, right)
                    if (minOf(aHigh, bHigh) + touchTol < maxOf(aLow, bLow)) continue
                }
                union(i, j)
            }
        }

        fun rootGroups(): Map<Int, List<Int>> {
            val m = linkedMapOf<Int, MutableList<Int>>()
            bodyBoxes.indices.forEach { m.getOrPut(find(it)) { mutableListOf() } += it }
            return m
        }

        // Pass 2: a lone wide horizontal stroke (a crossbar) that has a separate
        // group reaching close on BOTH its left and right is an internal crossbar
        // — the bar of an H or A whose verticals it does not physically touch.
        // Merge all three. Requiring a neighbour on *both* sides is what stops a
        // crossbar from reaching sideways into the next letter (cat's t-bar) or
        // chaining a whole word together.
        fun isConnector(b: Box) = b.width > maxOf(b.height * 1.6f, inkHeight * 0.18f)
        val reach = inkHeight * 0.22f
        rootGroups().forEach { (root, members) ->
            if (members.size != 1) return@forEach
            val bar = bodyBoxes[members.first()]
            if (!isConnector(bar)) return@forEach
            var left: Int? = null
            var right: Int? = null
            rootGroups().forEach inner@{ (other, idxs) ->
                if (other == root) return@inner
                val gMinX = idxs.minOf { bodyBoxes[it].minX }
                val gMaxX = idxs.maxOf { bodyBoxes[it].maxX }
                if (gMaxX <= bar.centerX && bar.minX - gMaxX <= reach) left = other
                if (gMinX >= bar.centerX && gMinX - bar.maxX <= reach) right = other
            }
            if (left != null && right != null) {
                union(members.first(), left!!)
                union(members.first(), right!!)
            }
        }

        data class Group(var minX: Float, var maxX: Float, val strokes: MutableList<HandwritingStroke>)
        val byRoot = linkedMapOf<Int, Group>()
        bodyBoxes.forEachIndexed { i, b ->
            val g = byRoot.getOrPut(find(i)) { Group(b.minX, b.maxX, mutableListOf()) }
            g.strokes += b.stroke
            g.minX = minOf(g.minX, b.minX)
            g.maxX = maxOf(g.maxX, b.maxX)
        }
        // Left-to-right reading order regardless of drawing order.
        val groups = byRoot.values.sortedBy { it.minX }.toMutableList()

        // Dots (i/j tittles, stray taps) attach to the nearest letter by center.
        tiny.forEach { dot ->
            val center = dot.centerX
            val nearest = groups.minBy { g ->
                when {
                    center < g.minX -> g.minX - center
                    center > g.maxX -> center - g.maxX
                    else -> 0f
                }
            }
            nearest.strokes += dot.stroke
        }
        return groups.map { it.strokes }
    }

    private fun invalidateCache() {
        templateCache = null
        templateCacheModified = -1L
    }

    private fun userTemplates(context: Context): List<Template> {
        val f = samplesFile(context)
        if (!f.exists()) return emptyList()
        val modified = f.lastModified()
        templateCache?.let { if (templateCacheModified == modified) return it }
        val loaded = runCatching {
            f.bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    if (line.isBlank()) return@mapNotNull null
                    runCatching {
                        val obj = JSONObject(line)
                        val text = obj.optString("char", "")
                        val strokes = parseStrokes(obj.optJSONArray("strokes"))
                        if (text.isBlank() || strokes.isEmpty()) null
                        else Template(text, normalizedCloud(strokes.flatten(), strokes), strokes.size, synthetic = false)
                    }.getOrNull()
                }.toList()
            }
        }.getOrDefault(emptyList())
        templateCache = loaded
        templateCacheModified = modified
        return loaded
    }

    private fun parseStrokes(arr: JSONArray?): List<HandwritingStroke> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { s ->
            val strokeArr = arr.optJSONArray(s) ?: return@mapNotNull null
            (0 until strokeArr.length()).mapNotNull { i ->
                val p = strokeArr.optJSONObject(i) ?: return@mapNotNull null
                HandwritingPoint(p.optDouble("x", 0.0).toFloat(), p.optDouble("y", 0.0).toFloat(), p.optLong("ms", 0L))
            }.takeIf { it.isNotEmpty() }
        }
    }

    // --- $P-style point cloud matching ---------------------------------------

    /** Resamples per stroke, then scales/translates the merged cloud to a unit box centered at origin. */
    internal fun normalizedCloud(allPoints: List<HandwritingPoint>, strokes: List<HandwritingStroke>): List<HandwritingPoint> {
        if (allPoints.size < 2) return emptyList()
        val totalLen = strokes.sumOf { strokeLength(it).toDouble() }.toFloat().coerceAtLeast(0.0001f)
        val resampled = mutableListOf<HandwritingPoint>()
        strokes.forEach { stroke ->
            if (stroke.isEmpty()) return@forEach
            val share = ((strokeLength(stroke) / totalLen) * CLOUD_POINTS).toInt().coerceAtLeast(2)
            resampled += resample(stroke, share)
        }
        if (resampled.size < 2) return emptyList()
        val minX = resampled.minOf { it.x }
        val maxX = resampled.maxOf { it.x }
        val minY = resampled.minOf { it.y }
        val maxY = resampled.maxOf { it.y }
        // Uniform scale by the larger dimension preserves aspect ratio, so a
        // narrow "l" stays distinguishable from a wide "w".
        val scale = maxOf(maxX - minX, maxY - minY).coerceAtLeast(0.0001f)
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        return resampled.map { HandwritingPoint((it.x - cx) / scale, (it.y - cy) / scale, it.ms) }
    }

    private fun strokeLength(stroke: HandwritingStroke): Float {
        var len = 0f
        for (i in 1 until stroke.size) {
            len += hypot(stroke[i].x - stroke[i - 1].x, stroke[i].y - stroke[i - 1].y)
        }
        return len
    }

    private fun resample(stroke: HandwritingStroke, targetCount: Int): List<HandwritingPoint> {
        if (stroke.size <= 1) return List(targetCount.coerceAtLeast(1)) { stroke.first() }
        if (targetCount <= 1) return listOf(stroke.first())
        val total = strokeLength(stroke).coerceAtLeast(0.0001f)
        val interval = total / (targetCount - 1)
        val out = mutableListOf(stroke.first())
        var walked = 0f
        var i = 1
        var prev = stroke.first()
        while (i < stroke.size && out.size < targetCount - 1) {
            val cur = stroke[i]
            val segLen = hypot(cur.x - prev.x, cur.y - prev.y)
            if (walked + segLen >= interval && segLen > 0f) {
                val t = (interval - walked) / segLen
                val nx = prev.x + (cur.x - prev.x) * t
                val ny = prev.y + (cur.y - prev.y) * t
                val p = HandwritingPoint(nx, ny)
                out += p
                prev = p
                walked = 0f
            } else {
                walked += segLen
                prev = cur
                i++
            }
        }
        out += stroke.last()
        return out
    }

    /** Greedy cloud distance in both directions, normalized to roughly 0..1. */
    private fun cloudDistance(a: List<HandwritingPoint>, b: List<HandwritingPoint>): Float =
        (greedyMatch(a, b) + greedyMatch(b, a)) / 2f

    private fun greedyMatch(from: List<HandwritingPoint>, to: List<HandwritingPoint>): Float {
        if (from.isEmpty() || to.isEmpty()) return Float.MAX_VALUE
        val matched = BooleanArray(to.size)
        var sum = 0f
        from.forEachIndexed { index, p ->
            var bestDist = Float.MAX_VALUE
            var bestIndex = -1
            to.forEachIndexed { j, q ->
                if (!matched[j]) {
                    val d = hypot(p.x - q.x, p.y - q.y)
                    if (d < bestDist) {
                        bestDist = d
                        bestIndex = j
                    }
                }
            }
            if (bestIndex >= 0) matched[bestIndex] = true
            // Earlier points weigh slightly more, like the $P weighting term.
            val weight = 1f - (index.toFloat() / from.size) * 0.5f
            sum += bestDist * weight
        }
        return sum / from.size
    }

    // Exposes synthetic templates lazily; built once per process.
    private object SyntheticGlyphs {
        val glyphStrokes: List<Pair<String, List<HandwritingStroke>>> by lazy { buildGlyphs() }
        val templates: List<Template> by lazy {
            glyphStrokes.map { (text, strokes) ->
                Template(text, normalizedCloud(strokes.flatten(), strokes), strokes.size, synthetic = true)
            }
        }

        private fun pt(x: Float, y: Float) = HandwritingPoint(x, y)

        /** Straight polyline through the given (x, y) pairs. */
        private fun line(vararg xy: Float): HandwritingStroke {
            val pts = mutableListOf<HandwritingPoint>()
            var i = 0
            while (i + 1 < xy.size) {
                pts += pt(xy[i], xy[i + 1])
                i += 2
            }
            return pts
        }

        /** Arc sampled from startDeg to endDeg (degrees, clockwise screen coords). */
        private fun arc(cx: Float, cy: Float, rx: Float, ry: Float, startDeg: Float, endDeg: Float, steps: Int = 14): HandwritingStroke {
            return (0..steps).map { i ->
                val t = Math.toRadians((startDeg + (endDeg - startDeg) * i / steps).toDouble())
                pt(cx + rx * Math.cos(t).toFloat(), cy + ry * Math.sin(t).toFloat())
            }
        }

        // No custom plus operator here: HandwritingStroke IS List<HandwritingPoint>,
        // so a custom operator would resolve to itself and recurse infinitely
        // (caused a launch StackOverflowError). Stdlib List.plus does the joining.

        // Glyph skeletons in a 100x100 box (y grows downward). These are crude
        // print-letter shapes — just enough signal for first-run recognition;
        // user training samples quickly dominate them.
        private fun buildGlyphs(): List<Pair<String, List<HandwritingStroke>>> {
            val g = mutableListOf<Pair<String, List<HandwritingStroke>>>()
            fun add(ch: String, vararg strokes: HandwritingStroke) { g += ch to strokes.toList() }

            // Lowercase
            add("a", arc(50f, 65f, 22f, 22f, -60f, 240f), line(72f, 50f, 72f, 88f))
            add("b", line(30f, 12f, 30f, 88f), arc(30f, 68f, 20f, 20f, 90f, -90f))
            add("c", arc(55f, 60f, 26f, 26f, -50f, 230f))
            add("d", line(72f, 12f, 72f, 88f), arc(72f, 68f, 20f, 20f, 90f, 270f))
            add("e", line(30f, 62f, 72f, 62f) + arc(50f, 65f, 22f, 22f, -10f, 200f))
            // Open-e variant: many people never close the loop, leaving a gap on
            // the right. Baking it in stops an open e from drifting toward c/l
            // before the user has trained their own samples.
            add("e", line(34f, 60f, 70f, 60f) + arc(50f, 63f, 22f, 22f, -25f, 150f))
            add("f", arc(60f, 28f, 16f, 16f, 0f, -160f) + line(44f, 28f, 44f, 88f), line(30f, 52f, 60f, 52f))
            add("g", arc(50f, 60f, 20f, 20f, -60f, 240f), line(70f, 45f, 70f, 92f) + arc(52f, 92f, 18f, 14f, 0f, 140f))
            add("h", line(30f, 12f, 30f, 88f), arc(48f, 66f, 18f, 16f, 180f, 0f) + line(66f, 66f, 66f, 88f))
            add("i", line(50f, 40f, 50f, 88f), line(50f, 22f, 50f, 26f))
            add("j", line(58f, 40f, 58f, 86f) + arc(44f, 86f, 14f, 12f, 0f, 130f), line(58f, 22f, 58f, 26f))
            add("k", line(32f, 12f, 32f, 88f), line(66f, 44f, 32f, 66f, 68f, 88f))
            add("l", line(50f, 12f, 50f, 88f))
            add("m", line(24f, 88f, 24f, 46f), arc(36f, 58f, 12f, 14f, 180f, 0f) + line(48f, 58f, 48f, 88f), arc(60f, 58f, 12f, 14f, 180f, 0f) + line(72f, 58f, 72f, 88f))
            add("n", line(32f, 88f, 32f, 46f), arc(50f, 62f, 18f, 16f, 180f, 0f) + line(68f, 62f, 68f, 88f))
            add("o", arc(50f, 66f, 22f, 22f, -90f, 270f))
            add("p", line(30f, 46f, 30f, 96f), arc(30f, 64f, 20f, 18f, 90f, -90f))
            add("q", arc(50f, 62f, 20f, 18f, -60f, 240f), line(70f, 46f, 70f, 96f))
            add("r", line(36f, 88f, 36f, 46f), arc(54f, 60f, 18f, 14f, 180f, -40f))
            // Full-height-stem r variants: many people extend the stem all the way
            // up and draw a wider/higher arm coming off the top.
            add("r", line(36f, 12f, 36f, 88f), line(36f, 28f, 70f, 14f, 64f, 52f))
            add("r", line(36f, 12f, 36f, 88f), arc(54f, 32f, 18f, 20f, 180f, -40f))
            add("s", arc(52f, 54f, 16f, 12f, -20f, 200f) + arc(48f, 76f, 16f, 12f, 160f, 380f))
            add("t", line(48f, 20f, 48f, 80f) + arc(58f, 80f, 10f, 8f, 180f, 90f), line(32f, 44f, 66f, 44f))
            add("t", line(48f, 20f, 48f, 88f), line(32f, 44f, 66f, 44f))
            add("u", line(32f, 46f, 32f, 74f) + arc(50f, 74f, 18f, 14f, 180f, 360f) + line(68f, 74f, 68f, 46f))
            add("v", line(32f, 46f, 50f, 88f, 68f, 46f))
            add("w", line(24f, 46f, 36f, 88f, 50f, 56f, 64f, 88f, 76f, 46f))
            add("x", line(32f, 46f, 68f, 88f), line(68f, 46f, 32f, 88f))
            add("y", line(32f, 46f, 50f, 80f), line(68f, 46f, 44f, 96f))
            add("y", line(32f, 46f, 50f, 80f), line(68f, 46f, 50f, 96f))
            add("z", line(32f, 46f, 68f, 46f, 32f, 88f, 68f, 88f))

            // Uppercase
            add("A", line(28f, 88f, 50f, 12f, 72f, 88f), line(36f, 60f, 64f, 60f))
            add("B", line(30f, 12f, 30f, 88f), arc(30f, 30f, 20f, 18f, -90f, 90f) + arc(30f, 68f, 24f, 20f, -90f, 90f))
            add("C", arc(56f, 50f, 28f, 38f, -55f, 235f))
            add("D", line(32f, 12f, 32f, 88f), arc(32f, 50f, 36f, 38f, -90f, 90f))
            add("E", line(68f, 12f, 30f, 12f, 30f, 88f, 68f, 88f), line(30f, 50f, 60f, 50f))
            add("F", line(68f, 12f, 30f, 12f, 30f, 88f), line(30f, 50f, 60f, 50f))
            add("G", arc(54f, 50f, 28f, 38f, -55f, 235f) + line(76f, 60f, 76f, 78f, 56f, 60f))
            add("H", line(30f, 12f, 30f, 88f), line(70f, 12f, 70f, 88f), line(30f, 50f, 70f, 50f))
            // Short/floating-crossbar H: the bar does not reach the verticals.
            // The proximity segmenter still groups it as one glyph; this template
            // lets it match an H instead of two stray verticals on first run.
            add("H", line(30f, 12f, 30f, 88f), line(70f, 12f, 70f, 88f), line(42f, 50f, 58f, 50f))
            add("I", line(50f, 12f, 50f, 88f))
            add("J", line(64f, 12f, 64f, 74f) + arc(48f, 74f, 16f, 14f, 0f, 150f))
            add("K", line(30f, 12f, 30f, 88f), line(70f, 12f, 30f, 52f, 72f, 88f))
            add("L", line(32f, 12f, 32f, 88f, 70f, 88f))
            add("M", line(26f, 88f, 26f, 12f, 50f, 56f, 74f, 12f, 74f, 88f))
            add("N", line(30f, 88f, 30f, 12f, 70f, 88f, 70f, 12f))
            add("O", arc(50f, 50f, 28f, 38f, -90f, 270f))
            add("P", line(30f, 12f, 30f, 88f), arc(30f, 32f, 24f, 20f, -90f, 90f))
            add("Q", arc(50f, 50f, 28f, 36f, -90f, 270f), line(56f, 66f, 76f, 92f))
            add("R", line(30f, 12f, 30f, 88f), arc(30f, 32f, 24f, 20f, -90f, 90f) + line(30f, 52f, 72f, 88f))
            add("S", arc(52f, 30f, 22f, 18f, -20f, 200f) + arc(48f, 68f, 22f, 18f, 160f, 380f))
            add("T", line(26f, 12f, 74f, 12f), line(50f, 12f, 50f, 88f))
            add("T", line(38f, 12f, 62f, 12f), line(50f, 12f, 50f, 88f))
            add("U", line(28f, 12f, 28f, 66f) + arc(50f, 66f, 22f, 20f, 180f, 360f) + line(72f, 66f, 72f, 12f))
            add("V", line(28f, 12f, 50f, 88f, 72f, 12f))
            add("W", line(22f, 12f, 34f, 88f, 50f, 36f, 66f, 88f, 78f, 12f))
            add("X", line(28f, 12f, 72f, 88f), line(72f, 12f, 28f, 88f))
            add("Y", line(28f, 12f, 50f, 50f, 72f, 12f), line(50f, 50f, 50f, 88f))
            add("Z", line(28f, 12f, 72f, 12f, 28f, 88f, 72f, 88f))

            // Digits
            add("0", arc(50f, 50f, 28f, 38f, -90f, 270f))
            add("1", line(40f, 20f, 50f, 12f, 50f, 88f))
            add("1", line(50f, 12f, 50f, 88f))
            add("2", arc(56f, 32f, 22f, 20f, -120f, 80f) + line(34f, 52f, 68f, 88f), line(34f, 88f, 68f, 88f))
            add("3", arc(52f, 36f, 20f, 24f, -100f, 120f) + arc(52f, 64f, 20f, 24f, -120f, 100f))
            add("4", line(64f, 12f, 28f, 66f, 72f, 66f), line(64f, 12f, 64f, 88f))
            add("5", line(64f, 12f, 30f, 12f, 28f, 50f) + arc(50f, 66f, 22f, 18f, -145f, 90f))
            add("6", arc(50f, 36f, 22f, 24f, -100f, 200f) + arc(50f, 66f, 22f, 20f, -90f, 270f))
            add("7", line(28f, 12f, 72f, 12f, 40f, 88f))
            add("8", arc(50f, 34f, 18f, 22f, -90f, 270f) + arc(50f, 66f, 20f, 22f, -90f, 270f))
            add("9", arc(50f, 36f, 22f, 20f, -90f, 270f) + line(72f, 36f, 60f, 88f))
            return g
        }
    }
}
