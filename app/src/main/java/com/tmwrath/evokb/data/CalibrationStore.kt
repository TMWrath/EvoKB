package com.tmwrath.evokb.data

import android.content.Context
import com.tmwrath.evokb.model.KeyOffset
import com.tmwrath.evokb.model.TapSpot
import com.tmwrath.evokb.model.TouchModel
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists EvoKB calibration in app-private storage.
 *
 * Format is intentionally local/simple JSON and remains backward-compatible with older files
 * that only had dx/dy/count or the short-lived raw "taps" debug array.
 */
object CalibrationStore {

    private const val FILE_NAME = "calibration.json"

    fun save(context: Context, model: TouchModel) {
        val json = JSONObject()
        val heatmap = model.getHeatmap()
        for ((key, offset) in model.getOffsets()) {
            val entry = JSONObject().apply {
                put("dx", offset.dx.toDouble())
                put("dy", offset.dy.toDouble())
                put("count", offset.count)
            }
            val spots = heatmap[key]
            if (!spots.isNullOrEmpty()) {
                val heatmapArray = JSONArray()
                for (spot in spots) {
                    heatmapArray.put(JSONObject().apply {
                        put("dx", spot.dx.toDouble())
                        put("dy", spot.dy.toDouble())
                        put("count", spot.count)
                    })
                }
                entry.put("heatmap", heatmapArray)
            }
            json.put(key.toString(), entry)
        }
        context.openFileOutput(FILE_NAME, Context.MODE_PRIVATE).use { out ->
            out.write(json.toString().toByteArray(Charsets.UTF_8))
        }
    }

    fun load(context: Context, model: TouchModel) {
        val file = context.getFileStreamPath(FILE_NAME)
        if (!file.exists()) return
        try {
            val text = file.readText(Charsets.UTF_8)
            val json = JSONObject(text)
            val offsetData = mutableMapOf<Char, KeyOffset>()
            val heatmapData = mutableMapOf<Char, List<TapSpot>>()
            val legacyTapData = mutableMapOf<Char, List<Pair<Float, Float>>>()
            for (keyStr in json.keys()) {
                val ch = keyStr.firstOrNull()?.lowercaseChar() ?: continue
                val entry = json.getJSONObject(keyStr)
                offsetData[ch] = KeyOffset(
                    dx = entry.getDouble("dx").toFloat(),
                    dy = entry.getDouble("dy").toFloat(),
                    count = entry.getInt("count")
                )

                if (entry.has("heatmap")) {
                    val heatmapArray = entry.getJSONArray("heatmap")
                    val spots = mutableListOf<TapSpot>()
                    for (i in 0 until heatmapArray.length()) {
                        val spot = heatmapArray.getJSONObject(i)
                        spots.add(
                            TapSpot(
                                dx = spot.getDouble("dx").toFloat(),
                                dy = spot.getDouble("dy").toFloat(),
                                count = spot.optInt("count", 1).coerceAtLeast(1)
                            )
                        )
                    }
                    heatmapData[ch] = spots
                } else if (entry.has("taps")) {
                    // Short-lived debug build compatibility: convert raw tap offsets to clusters.
                    val tapsArray = entry.getJSONArray("taps")
                    val taps = mutableListOf<Pair<Float, Float>>()
                    for (i in 0 until tapsArray.length()) {
                        val tap = tapsArray.getJSONObject(i)
                        taps.add(Pair(tap.getDouble("dx").toFloat(), tap.getDouble("dy").toFloat()))
                    }
                    legacyTapData[ch] = taps
                }
            }
            model.loadOffsets(offsetData)
            if (heatmapData.isNotEmpty()) {
                model.loadHeatmap(heatmapData)
            } else if (legacyTapData.isNotEmpty()) {
                model.loadTapHistory(legacyTapData)
            }
        } catch (_: Exception) {
            // Corrupt file — start fresh rather than crashing the keyboard.
        }
    }

    fun exists(context: Context): Boolean =
        context.getFileStreamPath(FILE_NAME).exists()

    fun delete(context: Context) {
        context.deleteFile(FILE_NAME)
    }
}
