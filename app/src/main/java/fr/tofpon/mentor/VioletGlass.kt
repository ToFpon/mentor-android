package fr.tofpon.mentor

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.function.Consumer
import kotlin.math.*

/** Blur the surface behind this window only. Its rounded outline also bounds the system blur. */
internal fun Window.violetGlass(body: LinearLayout) {
    val host = body.context
    val manager = host.getSystemService(WindowManager::class.java)!!
    val radius = host.px(32).toFloat()
    setBackgroundDrawable(host.rounded(tint(0x33180932), 32))
    setBackgroundBlurRadius(host.px(26).coerceIn(48, 80))
    setElevation(host.px(10).toFloat())
    attributes = attributes.apply { y = host.px(12) }
    setLayout(minOf(host.resources.displayMetrics.widthPixels - host.px(24), host.px(496)), -2)
    val scroll = body.parent as ScrollView
    // A dark veil keeps white text readable over bright apps, even without the compositor effect.
    val veil = host.rounded(tint(0xf21a102d), 32)
    scroll.background = veil
    scroll.clipToOutline = true
    scroll.foreground = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(tint(0x27ffffff), tint(0x02ffffff), tint(0x197e49bc))).apply {
        cornerRadius = radius
        setStroke(ceil(host.resources.displayMetrics.density * .6f).toInt(), tint(0x76f2dcff))
    }
    val glassTint = host.rounded(tint(0x33935cd8), 32)
    body.background = glassTint
    val listener = Consumer<Boolean> { enabled ->
        veil.setColor(if (enabled) tint(0x8c120923) else tint(0xf21a102d))
    }
    scroll.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            listener.accept(manager.isCrossWindowBlurEnabled)
            manager.addCrossWindowBlurEnabledListener(host.mainExecutor, listener)
        }
        override fun onViewDetachedFromWindow(v: View) {
            manager.removeCrossWindowBlurEnabledListener(listener)
        }
    })
}

/** Procedural ribbons. No audio buffer or extra microphone is needed for the animation. */
internal class VoiceRibbon(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var phase = 0f
    private var last = 0L
    private var volume = 0f
    private lateinit var light: Shader
    private lateinit var glow: Shader

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        light = LinearGradient(0f,0f,w.toFloat(),0f,
            intArrayOf(tint(0x00916fff),tint(0xffa97aff),tint(0xfff9dfff),tint(0xffc088ff),tint(0x00916fff)),
            null, Shader.TileMode.CLAMP)
        glow = RadialGradient(0f,0f,1f,tint(0x99974bff),tint(0x008137f9),Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val animate = isShown && windowVisibility == VISIBLE && ValueAnimator.areAnimatorsEnabled()
        val now = SystemClock.uptimeMillis()
        val level = if (animate) AudioLevel.current() else 0f
        volume += (level - volume) * if (level > volume) .55f else .18f
        if (animate) phase += (now - last).coerceIn(0, 60) * (.00165f + volume * .004f)
        last = now
        val mid = height * .5f
        canvas.save()
        canvas.translate(width * .5f, mid)
        canvas.scale(width * .49f, mid)
        paint.style = Paint.Style.FILL
        paint.shader = glow
        paint.alpha = 255
        canvas.drawCircle(0f,0f,1f,paint)
        canvas.restore()
        paint.shader = light
        paint.style = Paint.Style.STROKE
        for (band in 0..2) for (strand in 0..10) {
            val t = strand / 10f
            path.rewind()
            for (i in 0..84) {
                val x = i / 42f - 1f
                val env = 1f - x*x
                val osc = sin(8f*x + phase + band*2.1f + t*1.35f)
                val y = mid + mid * (.45f + .45f*volume) * env*env * osc * (1f - .5f*t)
                if (i == 0) path.moveTo(0f, y) else path.lineTo(width * i / 84f, y)
            }
            paint.strokeWidth = resources.displayMetrics.density * if (strand == 0) 1.15f else .8f
            paint.alpha = if (strand == 0) 232 else 52
            canvas.drawPath(path, paint)
        }
        if (animate) postInvalidateDelayed(32)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) invalidate()
    }
}
