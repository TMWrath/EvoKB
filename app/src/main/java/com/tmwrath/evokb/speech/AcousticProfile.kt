// SPDX-License-Identifier: Apache-2.0
package com.tmwrath.evokb.speech

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.*
import com.tmwrath.evokb.KeyboardPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File

internal object AcousticProfile {
    private fun prefs(c: Context) = c.getSharedPreferences("pronunciation_v1", Context.MODE_PRIVATE)
    fun clear(c: Context) = prefs(c).edit().clear().apply()
    fun count(c: Context) = prefs(c).getInt("count", 0)
    private val phrase = Regex("[a-z']{1,32}( [a-z']{1,32}){0,11}")
    fun inputs(c: Context): List<Pair<String, File>> {
        if (!KeyboardPrefs.trainerEnabled(c)) return emptyList()
        val dir = RhotacismTrainingStore.sampleDir(c).canonicalFile
        val recent = RhotacismTrainingStore.getAllSamples(c).asReversed().asSequence().mapNotNull {
            val label = it.transcript.lowercase().replace(Regex("[.,!?;:]+"), " ").trim().replace(Regex(" +"), " ")
            val f = File(dir, it.audioFile)
            if (label.length !in 2..120 || !phrase.matches(label) || f.name != it.audioFile ||
                f.extension != "m4a" || f.canonicalFile.parentFile != dir || !f.isFile || f.length() !in 1L..524288L) null
            else label to f
        }.take(120).toList()
        // Reserve room for single words and phrases; only then fill with alternate takes.
        val distinct = recent.distinctBy { it.first }
        val words = distinct.filterNot { ' ' in it.first }.take(12)
        val phrases = distinct.filter { ' ' in it.first }.take(12)
        return (words + phrases + distinct + recent).distinctBy { it.second }.take(24)
    }

    fun save(c: Context, expected: List<Pair<String, File>>, raw: String): Int {
        if (raw.length > 600000 || expected.isEmpty() || inputs(c) != expected) return 0
        val refs = JSONArray(raw)
        if (refs.length() !in 1..expected.size) return 0
        val labels = expected.map { it.first }.toMutableList()
        for (i in 0 until refs.length()) {
            val row = refs.getJSONArray(i)
            if (!labels.remove(row.getString(0))) return 0
            val frames = row.getJSONArray(1)
            if (frames.length() !in 96..4800 || frames.length() % 16 != 0) return 0
        }
        prefs(c).edit().putString("refs", raw).putInt("count", refs.length()).apply()
        return refs.length()
    }

    fun payload(c: Context): String {
        if (!KeyboardPrefs.trainerEnabled(c)) return "[]"
        val refs = JSONArray(prefs(c).getString("refs", "[]") ?: "[]")
        val enrolled = (0 until refs.length()).map { refs.getJSONArray(it).getString(0) }.toSet()
        val hints = TrainerHints.read(c).filterNot { it in enrolled }
        return JSONObject().put("refs", refs).put("hints", JSONArray(hints)).toString()
    }
}

/** Only packaged scripts and indexed private recordings are reachable in this view. */
internal class AcousticTraining(private val context: Context, private val done: (Int) -> Unit) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var web: WebView? = null
    private val timeout = Runnable { complete(0) }
    private fun complete(count: Int) {
        if (web == null) return
        close()
        done(count)
    }
    fun close() {
        val view = web ?: return
        web = null
        main.removeCallbacks(timeout)
        view.removeJavascriptInterface("EvoTrainer")
        view.destroy()
    }
    @SuppressLint("SetJavaScriptEnabled")
    fun start() {
        val inputs = AcousticProfile.inputs(context)
        if (inputs.isEmpty()) return done(0)
        val view = WebView(context)
        web = view
        view.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_NO_CACHE
        }
        view.addJavascriptInterface(object {
            @JavascriptInterface fun finish(raw: String) {
                main.post {
                    if (web === view) complete(runCatching { AcousticProfile.save(context, inputs, raw) }.getOrDefault(0))
                }
            }
        }, "EvoTrainer")
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?) = true
            override fun shouldInterceptRequest(v: WebView?, request: WebResourceRequest): WebResourceResponse {
                val uri = request.url
                val path = uri.path.orEmpty()
                fun blocked() = WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(byteArrayOf()))
                if (uri.scheme != "https" || uri.authority != "localhost") return blocked()
                return try {
                    val (mime, stream) = when (path) {
                        "/voice/index.html" -> "text/html" to context.assets.open("voice/index.html")
                        "/voice/page.js" -> "text/javascript" to context.assets.open("voice/page.js")
                        "/voice/cleanup.wasm" -> "application/wasm" to context.assets.open("voice/cleanup.wasm")
                        "/training/index" -> "application/json" to JSONArray(inputs.map { it.first }).toString().byteInputStream()
                        else -> {
                            if (!path.startsWith("/training/")) return blocked()
                            val i = path.removePrefix("/training/").toIntOrNull() ?: return blocked()
                            "audio/mp4" to (inputs.getOrNull(i)?.second?.inputStream() ?: return blocked())
                        }
                    }
                    WebResourceResponse(mime, null, 200, "OK", mapOf("Cache-Control" to "no-store"), stream)
                } catch (_: Exception) { blocked() }
            }
        }
        main.postDelayed(timeout, 60000)
        view.loadUrl("https://localhost/voice/index.html")
    }
}
