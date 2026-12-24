package com.tmwrath.evokb.keyboard

import android.graphics.*
import android.os.Build
import com.tmwrath.evokb.theme.EffectColorResolver
import com.tmwrath.evokb.theme.EffectColors
import kotlin.math.ceil
import kotlin.math.hypot

internal enum class PanelAnimation {
    BOTTOM, TOP, LEFT, RIGHT, FADE_IN, FADE_OUT, DOTS, GLITCH, PENUMBRA, OFF;

    companion object {
        fun parse(id: String?) = values().firstOrNull { it.name == id } ?: DOTS
    }
}

/** Input always belongs to the destination. Only Signal Loss needs a second frame for glyph copies. */
internal class PanelCompositor {
    private val mask = Path()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bounds = Rect()
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val echo = Paint(Paint.FILTER_BITMAP_FLAG)
    private var incoming: Bitmap? = null
    private var filtered: Bitmap? = null
    private var filters = emptyList<ColorMatrixColorFilter>()
    var colors: EffectColors? = null

    fun clear() {
        incoming = null
        filtered = null
    }

    private fun eclipse(canvas: Canvas, t: Float, density: Float) {
        val strength = minOf(1f,t*8f,(1f-t)*8f)
        // A soft shadow under the corona keeps the white glow visible on pale themes.
        rim.color = Color.BLACK
        for (i in 12 downTo 1) {
            rim.alpha = ((2 + (12-i)*2) * strength).toInt()
            rim.strokeWidth = (14f + 4f*i)*density
            canvas.drawPath(mask,rim)
        }
        for (i in PenumbraTrail.radii.indices) {
            rim.color = if (i == PenumbraTrail.radii.lastIndex) Color.BLACK else Color.WHITE
            rim.alpha = (PenumbraTrail.powers[i]*strength).toInt()
            rim.strokeWidth = (3f+PenumbraTrail.radii[i])*density
            canvas.drawPath(mask,rim)
        }
    }

    // Extract light ink on dark themes or dark ink on light ones. Flat backgrounds stay clear.
    private fun prepareInk(src: Bitmap) {
        if (filtered === src) return
        filtered = src
        var light = 0
        for (y in 0..4) for (x in 0..8) {
            val pixel = src.getPixel(x*(src.width-1)/8,y*(src.height-1)/4)
            if (Color.red(pixel)+Color.green(pixel)+Color.blue(pixel)>382) light++
        }
        val sign = if (light > 22) -1f else 1f
        filters = listOf(EffectColorResolver.signalLossLeft(colors), EffectColorResolver.signalLossRight(colors),
            EffectColorResolver.signalLossSlice(colors)).map { color ->
            ColorMatrixColorFilter(floatArrayOf(
                0f,0f,0f,0f,Color.red(color).toFloat(),
                0f,0f,0f,0f,Color.green(color).toFloat(),
                0f,0f,0f,0f,Color.blue(color).toFloat(),
                .6f*sign,1.2f*sign,.2f*sign,if (sign < 0f) 1.75f else -.25f,0f))
        }
    }

    private fun signalLoss(canvas: Canvas, old: Bitmap, density: Float, t: Float, returning: Boolean, live: (Canvas) -> Unit) {
        val next = incoming ?: run {
            val frame = try { Bitmap.createBitmap(old.width,old.height,Bitmap.Config.ARGB_8888) }
                catch (_: OutOfMemoryError) { live(canvas); return }
            val target = Canvas(frame)
            target.scale(frame.width.toFloat()/bounds.width(),frame.height.toFloat()/bounds.height())
            live(target)
            incoming = frame
            frame
        }
        val main = if (returning) next else old
        val panel = if (returning) old else next
        val intensity = minOf(1f,t/.12f,(1f-t)/.82f)
        val split = (1.2f + 3.8f*intensity)*density
        val noise = ((t*100f).toInt()*73+31) and 63
        val jitter = (noise/31.5f-1f)*(.6f+intensity*2.4f)*density
        val mix = ((t-.38f)/.24f).coerceIn(0f,1f)
        if (mix < 1f) canvas.drawBitmap(main,null,bounds,paint)
        if (mix > 0f) {
            paint.alpha = (255*mix).toInt()
            canvas.drawBitmap(panel,null,bounds,paint)
        }
        val src = if (t < .5f) main else panel
        prepareInk(src)
        fun copy(index: Int, dx: Float, dy: Float, alpha: Float) {
            val save = canvas.save()
            canvas.translate(dx,dy)
            echo.colorFilter = filters[index]
            echo.alpha = alpha.toInt().coerceIn(0,255)
            canvas.drawBitmap(src,null,bounds,echo)
            canvas.restoreToCount(save)
        }
        val power = minOf(235f, (120f+120f*intensity)*minOf(1f,intensity*3f))
        copy(0,-split+jitter,0f,power)
        copy(1,split+jitter*.55f,0f,power)
        if (intensity > .34f) {
            // Keep the lifted white slice narrow so it cannot wash out either chromatic copy.
            val save = canvas.save()
            mask.rewind()
            val step = maxOf(1f,12f*density)
            var y = (noise % 9)*density
            while (y < bounds.height()) {
                mask.addRect(0f,y,bounds.width().toFloat(),y+2f*density,Path.Direction.CW)
                y += step
            }
            canvas.clipPath(mask)
            copy(2,-1.2f*jitter,-1.8f*density,70f+80f*intensity)
            canvas.restoreToCount(save)
        }
    }

    @Suppress("DEPRECATION")
    fun render(canvas: Canvas, old: Bitmap, w: Int, h: Int, density: Float,
               mode: PanelAnimation, progress: Float, returning: Boolean = false, live: (Canvas) -> Unit) {
        if (progress >= 1f || mode == PanelAnimation.OFF) { live(canvas); return }
        val t = if (returning) 1f-progress else progress
        bounds.set(0,0,w,h)
        paint.alpha = 255
        if (progress <= 0f) { canvas.drawBitmap(old,null,bounds,paint); return }
        // Keep the panel in the same layer on both legs. Only the outgoing layer is frozen.
        fun layer(isPanel: Boolean, opacity: Int = 255) {
            if (isPanel == returning) {
                paint.alpha = opacity
                canvas.drawBitmap(old,null,bounds,paint)
            } else if (opacity == 255) live(canvas) else {
                val layer = canvas.saveLayerAlpha(0f,0f,w.toFloat(),h.toFloat(),opacity)
                live(canvas)
                canvas.restoreToCount(layer)
            }
        }
        val save = canvas.save()
        canvas.clipRect(bounds)
        when (mode) {
            PanelAnimation.GLITCH -> signalLoss(canvas,old,density,t,returning,live)
            PanelAnimation.FADE_OUT -> {
                layer(true)
                layer(false, (255*(1f-t)).toInt())
            }
            PanelAnimation.FADE_IN -> {
                layer(false, (255*(1f-t)).toInt())
                layer(true, (255*t).toInt())
            }
            else -> {
                val dx = when (mode) {
                    PanelAnimation.LEFT -> -w*(1f-t)
                    PanelAnimation.RIGHT -> w*(1f-t)
                    else -> 0f
                }
                val dy = when (mode) {
                    PanelAnimation.TOP -> -h*(1f-t)
                    PanelAnimation.BOTTOM -> h*(1f-t)
                    else -> 0f
                }
                mask.rewind()
                if (mode == PanelAnimation.PENUMBRA) {
                    mask.addCircle(w*.5f,h*.5f,(hypot(w.toFloat(),h.toFloat())*.5f+1f)*t,Path.Direction.CW)
                } else if (mode == PanelAnimation.DOTS) {
                    val pitch = 56f*density
                    val cols = ceil(w/pitch).toInt().coerceIn(1,48)
                    val rows = ceil(h/pitch).toInt().coerceIn(1,32)
                    val cw = w.toFloat()/cols
                    val ch = h.toFloat()/rows
                    // Half the cell diagonal reaches the last uncovered pixel in every corner.
                    val radius = (hypot(cw,ch)*.5f+1.5f)*t
                    for (y in 0 until rows) for (x in 0 until cols) {
                        mask.addCircle((x+.5f)*cw,(y+.5f)*ch,radius,Path.Direction.CW)
                    }
                } else mask.addRect(dx,dy,dx+w,dy+h,Path.Direction.CW)
                val outside = canvas.save()
                if (Build.VERSION.SDK_INT >= 26) canvas.clipOutPath(mask)
                else canvas.clipPath(mask,Region.Op.DIFFERENCE)
                layer(false)
                canvas.restoreToCount(outside)
                val inside = canvas.save()
                canvas.clipPath(mask)
                canvas.translate(dx,dy)
                layer(true)
                canvas.restoreToCount(inside)
                if (mode == PanelAnimation.PENUMBRA) eclipse(canvas,t,density)
            }
        }
        canvas.restoreToCount(save)
    }
}