package com.tmwrath.evokb

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.*
import androidx.appcompat.widget.SwitchCompat
import androidx.core.graphics.ColorUtils
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.theme.KeyboardTheme
import com.tmwrath.evokb.theme.KeyboardThemeStore
import com.tmwrath.evokb.ui.DkUi
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.roundToInt

// Keep the chosen hue. Only midtones need a veil on a solid background.
internal class SettingsPalette(base: Int, photo: Boolean) {
    val light = ColorUtils.calculateLuminance(base) > 0.22
    val ink = if (light) Color.BLACK else Color.WHITE
    val secondary = if (light) 0xff343434.toInt() else 0xffdedede.toInt()
    val accent = if (light) 0xff003854.toInt() else 0xffa4e4ff.toInt()
    private val paper = if (light) Color.WHITE else Color.BLACK
    private fun safe(c: Int) = if (light) ColorUtils.calculateLuminance(c) >= .43 else ColorUtils.calculateLuminance(c) <= .078
    val veil = ColorUtils.setAlphaComponent(paper, (0..255 step 5).first {
        safe(ColorUtils.compositeColors(ColorUtils.setAlphaComponent(paper,it), if (photo) ink else base))
    })
    private val backdrop = ColorUtils.compositeColors(veil,base)
    private val surface = ColorUtils.blendARGB(backdrop,paper,.15f)
    val control = ColorUtils.blendARGB(surface,ink,.075f).let { if (safe(it)) it else surface }
    val card = ColorUtils.setAlphaComponent(control, if (photo) 115 else 192)
    val drawer = ColorUtils.blendARGB(surface, paper,.36f)
    val edge = ColorUtils.setAlphaComponent(ink,52)
    val switchThumb = states(accent,secondary)
    val switchTrack = states(ColorUtils.setAlphaComponent(accent,138),edge)
    private fun states(on: Int,off: Int) = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(on,off))
}

// Downsample before composing; bounded software blur works on API 24+ and never
// touches the full-resolution keyboard bitmap or the foreground view hierarchy.
internal fun settingsPhoto(context: Context, theme: KeyboardTheme, w: Int, h: Int): Bitmap? {
    val uri = theme.keyboardBackgroundImageUri?.let(Uri::parse) ?: return null
    return try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val resolver = context.contentResolver
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxOf(options.outWidth,options.outHeight)/options.inSampleSize > 1024) options.inSampleSize *= 2
        val src = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) } ?: return null
        val ratio = 240f / maxOf(w,h,1)
        val width = (w*ratio).roundToInt().coerceAtLeast(1)
        val height = (h*ratio).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(theme.keyboardBackgroundColor ?: Color.WHITE)
        val zoom = maxOf(width.toFloat()/src.width,height.toFloat()/src.height) * theme.keyboardBackgroundImageScale.coerceIn(1f,3f)
        val x = (width-src.width*zoom)*theme.keyboardBackgroundImageOffsetX
        val y = (height-src.height*zoom)*theme.keyboardBackgroundImageOffsetY
        canvas.drawBitmap(src,null,RectF(x,y,x+src.width*zoom,y+src.height*zoom),Paint(Paint.FILTER_BITMAP_FLAG))
        theme.keyboardBackgroundOverlayColor?.let { canvas.drawColor(ColorUtils.setAlphaComponent(it,theme.keyboardBackgroundOverlayOpacity*255/100)) }
        val pixels = IntArray(width*height)
        val tmp = IntArray(pixels.size)
        out.getPixels(pixels,0,width,0,0,width,height)
        val radius = 2 + theme.keyboardBackgroundImageBlur / 5
        val count = 2*radius+1
        fun pass(input: IntArray, output: IntArray, rows: Int, cols: Int, stride: Int, step: Int) {
            for (row in 0 until rows) for (i in 0 until cols) {
                var r=0; var g=0; var b=0
                for (j in i-radius..i+radius) {
                    val c = input[row*stride + j.coerceIn(0,cols-1)*step]
                    r += Color.red(c); g += Color.green(c); b += Color.blue(c)
                }
                output[row*stride+i*step] = Color.rgb(r/count,g/count,b/count)
            }
        }
        repeat(2) {
            pass(pixels,tmp,height,width,width,1)
            pass(tmp,pixels,width,height,1,width)
        }
        out.setPixels(pixels,0,width,0,0,width,height)
        out
    } catch (_: Exception) { null }
}

internal class SettingsChrome {
    // Remember original resource colors across palette changes and fresh tab drawables.
    private val fills = WeakHashMap<GradientDrawable,Int>()
    private val styled = WeakHashMap<View,SettingsPalette>()
    fun apply(v: View, p: SettingsPalette) {
        if (v.visibility == View.GONE || v is KeyboardView || v is AccuracyPreviewView ||
            v.id == R.id.preview_container || v.id == R.id.theme_symbol_key_grid) return
        val bg = v.background
        if (bg is ColorDrawable && bg.alpha != 0 && v is TextView) return // color sample
        val fresh = styled[v] !== p
        if (fresh) styled[v] = p
        if (bg is GradientDrawable) {
            val original = fills[bg] ?: bg.color?.defaultColor
            val selected = original == 0xff252525.toInt()
            val primary = original == 0xff242424.toInt()
            val danger = original == 0xff201616.toInt()
            val fill = when (original) {
                0xf0121212.toInt(),0xff181818.toInt() -> if (v.id == R.id.nav_drawer) p.drawer else p.card
                0xff252525.toInt(),0xff242424.toInt(),0xff111111.toInt(),0xff151515.toInt(),0xff201616.toInt() -> p.control
                else -> null
            }
            if (fill != null && (fresh || !fills.containsKey(bg))) {
                fills[bg] = original!!
                bg.mutate()
                v.backgroundTintList = null
                bg.setColor(fill)
                bg.setStroke(v.resources.displayMetrics.density.roundToInt(),when {
                    danger -> if (p.light) 0xff9f2020.toInt() else 0xffff8888.toInt()
                    selected || primary -> p.accent
                    else -> p.edge
                })
            }
        } else if (fresh && bg is ColorDrawable && (bg.color == DkUi.DIVIDER || v.javaClass == View::class.java && (v.layoutParams?.height ?: 0) in 1..6)) {
            bg.mutate(); bg.color = p.edge
        }
        if (v is TextView) {
            val color = when (v.currentTextColor) {
                DkUi.TEXT_SECONDARY,0xff343434.toInt(),0xffdedede.toInt(),0xff9ca3af.toInt() -> p.secondary
                DkUi.ACCENT,DkUi.ACCENT_SOFT,0xff003854.toInt(),0xffa4e4ff.toInt() -> p.accent
                else -> p.ink
            }
            if (v.currentTextColor != color) v.setTextColor(color)
            if (fresh) {
                v.setHintTextColor(p.secondary)
                if (v.compoundDrawables.any { it != null }) v.compoundDrawableTintList = ColorStateList.valueOf(p.ink)
            }
        }
        if (fresh) when (v) {
            is ImageButton -> v.imageTintList = ColorStateList.valueOf(p.ink)
            is SwitchCompat -> { v.thumbTintList=p.switchThumb; v.trackTintList=p.switchTrack }
            is CompoundButton -> v.buttonTintList=p.switchThumb
            is SeekBar -> {
                v.thumbTintList=ColorStateList.valueOf(p.accent)
                v.progressTintList=ColorStateList.valueOf(p.accent)
                v.progressBackgroundTintList=ColorStateList.valueOf(p.edge)
            }
            is Spinner -> v.backgroundTintList=ColorStateList.valueOf(p.secondary)
            is Button -> if (bg !is GradientDrawable && v.backgroundTintList != null) v.backgroundTintList=ColorStateList.valueOf(p.control)
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) apply(v.getChildAt(i),p)
    }
}

internal class SettingsAppearance(private val root: ViewGroup) {
    private val content = root.getChildAt(0)
    private val chrome = SettingsChrome()
    private val worker = Executors.newSingleThreadExecutor()
    private var pending: Future<*>? = null
    private var current: List<Any?>? = null
    var palette = SettingsPalette(Color.BLACK,false)
        private set
    private val layout = ViewTreeObserver.OnGlobalLayoutListener { chrome.apply(root,palette) }
    init {
        content.background = null
        root.viewTreeObserver.addOnGlobalLayoutListener(layout)
        root.addOnLayoutChangeListener { _,l,t,r,b,ol,ot,or,ob -> if (r-l != or-ol || b-t != ob-ot) refresh() }
    }
    fun refresh() {
        val theme = KeyboardThemeStore.load(root.context)
        val video = theme.keyboardVideo != null && !theme.adaptiveColorsEnabled
        val base = if (video) Color.BLACK else theme.keyboardBackgroundColor ?: Color.WHITE
        val w = root.width; val h = root.height
        val photo = !video && !theme.adaptiveColorsEnabled && !theme.keyboardBackgroundImageUri.isNullOrBlank() && w>0 && h>0
        val key = if (!photo) listOf(base) else listOf(base,w,h,theme.keyboardBackgroundImageUri,theme.keyboardBackgroundImageBlur,
            theme.keyboardBackgroundImageScale,theme.keyboardBackgroundImageOffsetX,theme.keyboardBackgroundImageOffsetY,
            theme.keyboardBackgroundOverlayColor,theme.keyboardBackgroundOverlayOpacity)
        if (key == current) { chrome.apply(root,palette); return }
        pending?.cancel(true)
        current = key
        if (!photo) { render(base,null); return }
        val app = root.context.applicationContext
        pending = worker.submit {
            val bitmap = settingsPhoto(app,theme,w,h)
            root.post { if (current === key) render(base,bitmap) }
        }
    }
    private fun render(base: Int, bitmap: Bitmap?) {
        val tone = if (bitmap == null) base else Bitmap.createScaledBitmap(bitmap,8,8,true).let { sample ->
            val colors = List(64) { sample.getPixel(it%8,it/8) }
            Color.rgb(colors.sumOf { Color.red(it) }/64,colors.sumOf { Color.green(it) }/64,colors.sumOf { Color.blue(it) }/64)
        }
        palette = SettingsPalette(tone,bitmap != null)
        root.background = if (bitmap == null) ColorDrawable(ColorUtils.compositeColors(palette.veil,base))
            else LayerDrawable(arrayOf(BitmapDrawable(root.resources,bitmap).apply { isFilterBitmap=true },ColorDrawable(palette.veil)))
        chrome.apply(root,palette)
    }
    fun close() {
        current = null
        root.viewTreeObserver.removeOnGlobalLayoutListener(layout)
        worker.shutdownNow()
    }
}