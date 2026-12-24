package com.tmwrath.evokb.keyboard

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.util.AttributeSet
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import java.io.File
import java.io.FileInputStream

/** A sibling surface: video frames never invalidate the IME's key bitmap. */
class VideoHost @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {
    // A MATCH_PARENT TextureView takes the entire AT_MOST window otherwise.
    // Only the keyboard/preview controls may contribute to wrap_content.
    override fun measureChildWithMargins(child: android.view.View, parentWidthMeasureSpec: Int,
        widthUsed: Int, parentHeightMeasureSpec: Int, heightUsed: Int) {
        if (child is TextureView) {
            val zero = MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY)
            child.measure(zero, zero)
        } else super.measureChildWithMargins(child, parentWidthMeasureSpec, widthUsed, parentHeightMeasureSpec, heightUsed)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val texture = getChildAt(0) ?: return
        if (texture !is TextureView) return
        texture.measure(MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY))
    }

    private var owner: KeyboardView? = null
    private var layer: VideoLayer? = null

    internal fun display(view: KeyboardView, source: String?) {
        if (source == null && owner !== view) return
        if (source != null && owner === view && layer?.source == source) return
        clearVideo()
        if (source == null || !isHardwareAccelerated) return
        setBackgroundColor(android.graphics.Color.BLACK)
        owner = view
        val texture = VideoLayer(context, source) { video, ready ->
            if (layer === video) view.videoReady = ready
        }
        layer = texture
        addView(texture, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun clearVideo() {
        owner?.videoReady = false
        owner = null
        val old = layer ?: return
        layer = null
        old.stopVideo()
        removeView(old)
        background = null
    }

    override fun onDetachedFromWindow() {
        clearVideo()
        super.onDetachedFromWindow()
    }
}

private class VideoLayer(context: Context, val source: String, val ready: (VideoLayer, Boolean) -> Unit) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private class Playback(val handler: Handler) { var player: MediaPlayer? = null }
    @Volatile private var session: Playback? = null
    private var aspect = 0f
    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
        isClickable = false
        surfaceTextureListener = this
    }

    private fun resize() {
        if (aspect <= 0 || width == 0 || height == 0) return
        val ratio = aspect * height / width
        // The central square contains the whole emblem; only crop black padding.
        val fit = minOf(1f, width.toFloat() / height)
        val x = if (source == "beast") ratio * fit else maxOf(1f, ratio)
        val y = if (source == "beast") fit else maxOf(1f, 1f / ratio)
        setTransform(Matrix().apply { setScale(x, y, width / 2f, height / 2f) })
        isOpaque = x >= 1f && y >= 1f
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        val thread = HandlerThread("EvoKB video").apply { start() }
        val worker = Handler(thread.looper)
        val playback = Playback(worker)
        session = playback
        val surface = Surface(texture)
        val app = context.applicationContext
        fun failed() = post { if (session === playback) stopVideo() }
        worker.post {
            try {
                val mp = MediaPlayer()
                playback.player = mp
                mp.setSurface(surface)
                mp.setVolume(0f, 0f)
                mp.isLooping = true
                mp.setOnErrorListener { _, _, _ -> failed(); true }
                mp.setOnPreparedListener {
                    try {
                        val ratio = it.videoWidth.toFloat() / it.videoHeight.coerceAtLeast(1)
                        require(ratio > 0f)
                        post { if (session === playback) { aspect = ratio; resize() } }
                        if (session === playback) it.start()
                    } catch (_: Exception) { failed() }
                }
                mp.setOnInfoListener { _, event, _ ->
                    if (event == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) post {
                        if (session === playback) ready(this, true)
                    }
                    false
                }
                if (source == "beast") {
                    app.assets.openFd("beast_penumbra.mp4").use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                } else {
                    FileInputStream(File(app.noBackupFilesDir, "background.mp4")).use { mp.setDataSource(it.fd) }
                }
                mp.prepareAsync()
            } catch (_: Exception) { failed() } finally { surface.release() }
        }
    }

    fun stopVideo() {
        val playback = session ?: return
        val worker = playback.handler
        session = null
        ready(this, false)
        worker.post {
            playback.player?.release()
            playback.player = null
            worker.looper.quitSafely()
        }
    }
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { stopVideo(); return true }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = resize()
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}
