package com.tmwrath.evokb.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.webkit.*
import android.widget.Toast
import android.util.Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/** Same pinned Whistle model/runtime as Spire; microphone PCM and inference stay on-device. */
class WhistleSpeechEngine(private val context: Context, private val listener: SpeechEngine.Listener) : SpeechEngine {
    private val handler = Handler(Looper.getMainLooper())
    private val session = LocalSpeechSession()
    @Volatile private var token = 0
    private var view: WebView? = null
    private var ready = false
    private var pending = false
    private var busy = false
    private var recording = AtomicBoolean(false)
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var pcm = ByteArray(0)
    private val timeout = Runnable { fail(token) }

    @SuppressLint("SetJavaScriptEnabled")
    private fun prepare() {
        if (view != null) return
        view = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.domStorageEnabled = false
            addJavascriptInterface(object {
                @JavascriptInterface fun result(id: Int, text: String) {
                    this@WhistleSpeechEngine.handler.post {
                        if (session.accepts(id)) {
                            session.finish(id)
                            busy = false
                            pcm = ByteArray(0)
                            this@WhistleSpeechEngine.handler.removeCallbacks(timeout)
                            listener.onProcessingChanged(false)
                            listener.onResult(text)
                            if (text.isBlank()) Toast.makeText(context, "No speech detected. Try again.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                @JavascriptInterface fun failure(id: Int, stage: String) {
                    Log.w("EvoWhistle", "Worker failure category: " + stage.take(40))
                    this@WhistleSpeechEngine.handler.post { fail(id) }
                }
            }, "EvoSpeech")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?) = true
                override fun shouldInterceptRequest(v: WebView?, request: WebResourceRequest): WebResourceResponse {
                    val uri = request.url
                    if (uri.scheme != "https" || uri.host != "localhost") return denied()
                    Log.d("EvoWhistle", "Asset request: " + uri.path.orEmpty().replace(Regex("/audio/[0-9]+"), "/audio/session"))
                    val path = uri.path.orEmpty()
                    if (path == "/hints/$token" && pcm.isNotEmpty()) {
                        val json = runCatching { AcousticProfile.payload(context) }
                            .getOrDefault("[]")
                        return WebResourceResponse("application/json", "UTF-8", 200, "OK",
                            mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(json.toByteArray()))
                    }
                    if (path == "/audio/$token") return WebResourceResponse("application/octet-stream", null, ByteArrayInputStream(pcm))
                    if (!path.startsWith("/voice/") || path.contains("..")) return denied()
                    return try {
                        val mime = when {
                            path.endsWith(".js") -> "text/javascript"
                            path.endsWith(".html") -> "text/html"
                            path.endsWith(".wasm") -> "application/wasm"
                            else -> "application/octet-stream"
                        }
                        WebResourceResponse(mime, null, context.assets.open(path.removePrefix("/")))
                    } catch (_: Exception) { denied() }
                }
                override fun onPageFinished(v: WebView?, url: String?) {
                    if (v !== view) return
                    Log.d("EvoWhistle", "Page ready")
                    ready = true
                    dispatch()
                }
                override fun onRenderProcessGone(v: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    fail(token)
                    return true
                }
            }
            loadUrl("https://localhost/voice/index.html")
        }
    }

    private fun denied() = WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    @SuppressLint("MissingPermission")
    override fun startListening() {
        if (busy) {
            Toast.makeText(context, "Whistle is transcribing…", Toast.LENGTH_SHORT).show()
            return
        }
        token = session.start()
        val id = token
        busy = true
        try {
            prepare()
            val size = maxOf(4096, AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT))
            val audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
            recorder = audio
            check(audio.state == AudioRecord.STATE_INITIALIZED)
            audio.startRecording()
            check(audio.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val running = AtomicBoolean(true)
            recording = running
            listener.onListeningStarted()
            Thread({
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var error = false
                var noSpeech = false
                val endpoint = SpeechEndpoint()
                try {
                    while (running.get() && output.size() < 30 * 16000 * 2) {
                        val count = audio.read(buffer, 0, minOf(buffer.size, 30 * 16000 * 2 - output.size()))
                        if (count <= 0) { if (running.get()) error = true; break }
                        output.write(buffer, 0, count)
                        var energy = 0.0
                        for (i in 0 until count - 1 step 2) {
                            val value = ((buffer[i].toInt() and 255) or (buffer[i+1].toInt() shl 8)).toShort().toDouble() / 32768.0
                            energy += value * value
                        }
                        val rms = sqrt(energy / maxOf(1, count / 2))
                        handler.post { if (session.accepts(id)) listener.onRmsChanged((rms * 30).toFloat()) }
                        when (endpoint.accept(rms, count / 2)) {
                            SpeechEndpoint.Decision.FINISH -> break
                            SpeechEndpoint.Decision.NO_SPEECH -> { noSpeech = true; break }
                            SpeechEndpoint.Decision.CONTINUE -> Unit
                        }
                    }
                } catch (_: Exception) { error = true }
                finally { runCatching { audio.stop() }; audio.release() }
                handler.post {
                    if (session.accepts(id)) {
                        recording.set(false)
                        recorder = null
                        listener.onListeningStopped()
                        if (noSpeech) {
                            session.finish(id)
                            busy = false
                            Toast.makeText(context, "No speech detected. Try again.", Toast.LENGTH_SHORT).show()
                        } else if (error || output.size() < 3200) fail(id)
                        else {
                            pcm = output.toByteArray()
                            pending = true
                            listener.onProcessingChanged(true)
                            handler.postDelayed(timeout, 120000)
                            dispatch()
                        }
                    }
                }
            }, "EvoKB-microphone").start()
        } catch (_: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            fail(id)
        }
    }

    private fun dispatch() {
        if (!ready || !pending || !session.accepts(token)) return
        pending = false
        Log.d("EvoWhistle", "Dispatching recorded audio")
        view?.evaluateJavascript("transcribe($token)", null)
    }
    private fun fail(id: Int) {
        if (!session.accepts(id)) return
        cancel()
        listener.onError(5)
        Toast.makeText(context, "Whistle could not transcribe. Check microphone access and try again.", Toast.LENGTH_LONG).show()
    }
    override fun stopListening() {
        recording.set(false)
        runCatching { recorder?.stop() }
    }
    override fun isListening() = recording.get()
    override fun cancel() {
        session.cancel()
        stopListening()
        handler.removeCallbacks(timeout)
        busy = false
        pending = false
        ready = false
        pcm = ByteArray(0)
        view?.removeJavascriptInterface("EvoSpeech")
        view?.destroy()
        view = null
        listener.onProcessingChanged(false)
        listener.onListeningStopped()
    }
}
