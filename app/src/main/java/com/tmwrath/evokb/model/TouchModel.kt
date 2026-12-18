package com.tmwrath.evokb.model

import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Per-key learned tap offset: how far the user naturally taps from each key's visual center.
 * Maintained as a cumulative running average so every calibration pass improves the model.
 */
data class KeyOffset(
    val dx: Float,
    val dy: Float,
    val count: Int
)

/**
 * A persisted heat-map cluster for one intended key.
 * dx/dy are offsets from the visual key center; count is the cluster strength.
 */
data class TapSpot(
    val dx: Float,
    val dy: Float,
    val count: Int
)

/**
 * Resolves raw touch coordinates to keyboard characters using per-user learned offsets.
 *
 * Calibration now accumulates instead of replacing: repeated calibration runs keep adding to
 * the cumulative average and heat-map clusters. Weak scattered spots are pruned only when a
 * key has too many clusters, while repeated spots become stronger/brighter in debug mode.
 */
class TouchModel {

    companion object {
        const val MAX_HEATMAP_SPOTS_PER_KEY = 40
        private const val HEATMAP_MERGE_RADIUS_PX = 12f
    }

    private val offsets = mutableMapOf<Char, KeyOffset>()
    private val heatmap = mutableMapOf<Char, MutableList<TapSpot>>()

    val isCalibrated: Boolean get() = offsets.isNotEmpty()

    fun recordTap(key: Char, tapX: Float, tapY: Float, visualCenterX: Float, visualCenterY: Float) {
        val normalizedKey = key.lowercaseChar()
        val dx = tapX - visualCenterX
        val dy = tapY - visualCenterY
        val existing = offsets[normalizedKey]
        offsets[normalizedKey] = if (existing != null) {
            val n = existing.count + 1
            KeyOffset(
                dx = (existing.dx * existing.count + dx) / n,
                dy = (existing.dy * existing.count + dy) / n,
                count = n
            )
        } else {
            KeyOffset(dx, dy, 1)
        }
        recordHeatmapSpot(normalizedKey, dx, dy, 1)
    }

    /**
     * Conservatively resolves a tap using learned centers.
     *
     * The visual key the user actually touched remains the default. Calibration may only
     * steal the tap for a nearby letter if the learned center is clearly closer. This keeps
     * early/rough calibration from making the keyboard feel random.
     */
    fun resolveKey(tapX: Float, tapY: Float, keyBounds: Map<Char, RectF>, visualKey: Char?): Char? {
        if (visualKey == null) return nearestVisualKey(tapX, tapY, keyBounds)
        if (!visualKey.isLetter()) return visualKey

        val visualRect = keyBounds[visualKey] ?: return visualKey
        val visualDist = distanceToLearnedCenter(visualKey, visualRect, tapX, tapY)
        var bestKey = visualKey
        var bestDist = visualDist

        val maxHorizontalReach = visualRect.width() * 1.45f
        val maxVerticalReach = visualRect.height() * 0.95f

        for ((key, rect) in keyBounds) {
            if (!key.isLetter()) continue
            if (abs(rect.centerX() - visualRect.centerX()) > maxHorizontalReach) continue
            if (abs(rect.centerY() - visualRect.centerY()) > maxVerticalReach) continue

            val dist = distanceToLearnedCenter(key, rect, tapX, tapY)
            if (dist < bestDist) {
                bestDist = dist
                bestKey = key
            }
        }

        val switchMargin = (visualRect.width() * 0.12f).coerceAtLeast(8f)
        return if (bestKey != visualKey && bestDist + switchMargin < visualDist) bestKey else visualKey
    }

    private fun distanceToLearnedCenter(key: Char, rect: RectF, tapX: Float, tapY: Float): Float {
        val offset = offsets[key.lowercaseChar()]
        val learnedCx = rect.centerX() + (offset?.dx ?: 0f)
        val learnedCy = rect.centerY() + (offset?.dy ?: 0f)
        return hypot(tapX - learnedCx, tapY - learnedCy)
    }

    private fun nearestVisualKey(tapX: Float, tapY: Float, keyBounds: Map<Char, RectF>): Char? {
        var bestKey: Char? = null
        var bestDist = Float.MAX_VALUE
        for ((key, rect) in keyBounds) {
            val dist = hypot(tapX - rect.centerX(), tapY - rect.centerY())
            if (dist < bestDist) {
                bestDist = dist
                bestKey = key
            }
        }
        return bestKey
    }

    private fun recordHeatmapSpot(key: Char, dx: Float, dy: Float, count: Int) {
        val spots = heatmap.getOrPut(key.lowercaseChar()) { mutableListOf() }
        val nearestIndex = spots.indices.minByOrNull { i ->
            val spot = spots[i]
            hypot(dx - spot.dx, dy - spot.dy)
        }
        if (nearestIndex != null) {
            val nearest = spots[nearestIndex]
            val distance = hypot(dx - nearest.dx, dy - nearest.dy)
            if (distance <= HEATMAP_MERGE_RADIUS_PX) {
                val n = nearest.count + count
                spots[nearestIndex] = TapSpot(
                    dx = (nearest.dx * nearest.count + dx * count) / n,
                    dy = (nearest.dy * nearest.count + dy * count) / n,
                    count = n
                )
                return
            }
        }

        spots.add(TapSpot(dx, dy, count))
        if (spots.size > MAX_HEATMAP_SPOTS_PER_KEY) {
            val weakestIndex = spots.indices.minByOrNull { spots[it].count } ?: return
            spots.removeAt(weakestIndex)
        }
    }

    fun getOffsets(): Map<Char, KeyOffset> = offsets.toMap()

    fun getOffset(key: Char): KeyOffset? = offsets[key.lowercaseChar()]

    fun getKeyHeatmapSpots(key: Char): List<TapSpot> =
        heatmap[key.lowercaseChar()]?.sortedByDescending { it.count } ?: emptyList()

    fun getHeatmap(): Map<Char, List<TapSpot>> =
        heatmap.mapValues { (_, spots) -> spots.sortedByDescending { it.count } }

    fun getCalibrationSummary(keyBounds: Map<Char, RectF>): String {
        if (offsets.isEmpty()) return "calibration: none"
        val letters = offsets.keys.count { it.isLetter() }
        val samples = offsets.values.sumOf { it.count }
        val learnedCenters = offsets.mapNotNull { (key, offset) ->
            val rect = keyBounds[key] ?: return@mapNotNull null
            key to Pair(rect.centerX() + offset.dx, rect.centerY() + offset.dy)
        }
        val keyWidth = keyBounds.values.firstOrNull { it.width() > 0f }?.width() ?: 48f
        val overlapRadius = keyWidth * 0.35f
        var worstKey: Char? = null
        var worstOverlap = 0
        for ((key, center) in learnedCenters) {
            val overlap = learnedCenters.count { (_, other) ->
                hypot(center.first - other.first, center.second - other.second) <= overlapRadius
            }
            if (overlap > worstOverlap) {
                worstOverlap = overlap
                worstKey = key
            }
        }
        return if (worstOverlap >= 4) {
            "AMBIGUOUS: $worstOverlap letters overlap near ${worstKey ?: '?'}"
        } else {
            "calibrated: $letters letters / $samples taps"
        }
    }

    fun loadOffsets(data: Map<Char, KeyOffset>) {
        offsets.clear()
        offsets.putAll(data.mapKeys { it.key.lowercaseChar() })
    }

    fun loadHeatmap(data: Map<Char, List<TapSpot>>) {
        heatmap.clear()
        for ((key, spots) in data) {
            val normalizedKey = key.lowercaseChar()
            heatmap[normalizedKey] = spots
                .sortedByDescending { it.count }
                .take(MAX_HEATMAP_SPOTS_PER_KEY)
                .toMutableList()
        }
    }

    /** Backward-compatible loader for calibration.json files written with raw tap history. */
    fun loadTapHistory(data: Map<Char, List<Pair<Float, Float>>>) {
        heatmap.clear()
        for ((key, taps) in data) {
            for ((dx, dy) in taps) {
                recordHeatmapSpot(key, dx, dy, 1)
            }
        }
    }

    fun clear() {
        offsets.clear()
        heatmap.clear()
    }
}
