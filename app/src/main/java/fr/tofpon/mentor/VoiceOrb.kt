package fr.tofpon.mentor

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.*

/** Only the amplitude crosses from the existing recorder to the UI. */
object AudioLevel {
    @Volatile private var level = 0f
    @Volatile private var updated = 0L

    fun measure(samples: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var energy = 0.0
        for (i in 0 until count) energy += samples[i].toDouble() * samples[i]
        val rms = sqrt(energy / count)
        return (ln(max(1.0, rms / 90)) / 4.3).coerceIn(0.0, 1.0).toFloat()
    }

    fun update(samples: ShortArray, count: Int) {
        level = measure(samples, count)
        updated = SystemClock.elapsedRealtime()
    }

    fun dictation(db: Float) {
        level = ((db + 2f) / 12f).coerceIn(0f, 1f)
        updated = SystemClock.elapsedRealtime()
    }

    fun clear() { level = 0f }
    fun current() = if (SystemClock.elapsedRealtime() - updated < 260) level else 0f
}

class VoiceOrb(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Path()
    private val disc = Path().apply { addCircle(0f, 0f, 1f, Path.Direction.CW) }
    private val clamp = Shader.TileMode.CLAMP
    private val aura = RadialGradient(0f, 0f, 1.26f, tint(0xab8732ff), tint(0x008237ff), clamp)
    private val sphere = RadialGradient(-.14f, -.18f, 1.26f,
        intArrayOf(tint(0xff301058), tint(0xff170933), tint(0xff44168e), tint(0xffa272ff)),
        floatArrayOf(0f,.59f,.86f,1f), clamp)
    private val edge = SweepGradient(0f, 0f, intArrayOf(tint(0xff9f64ff), tint(0xfff1b6ff),
        tint(0xff5634dc), tint(0xffd0aeff), tint(0xff793df8), tint(0xff9f64ff)), null)
    private val shine = RadialGradient(-.36f, -.85f, .85f, tint(0x94bb9bff), tint(0x005a16ff), clamp)
    private val ribbons = arrayOf(
        LinearGradient(-1f,0f,1f,0f,tint(0xff796dff),tint(0xffdd5eff),clamp),
        LinearGradient(-1f,0f,1f,0f,tint(0xffda73ff),tint(0xff8574ff),clamp),
        LinearGradient(-1f,0f,1f,0f,tint(0xff8ceaff),tint(0xfff9c8ff),clamp)
    )
    private var amplitude = 0f
    private var phase = 0f
    private var last = 0L

    private fun circle(canvas: Canvas, shader: Shader, radius: Float, stroke: Float = 0f) {
        paint.shader = shader
        paint.alpha = 255
        paint.style = if (stroke > 0) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = stroke
        canvas.drawCircle(0f, 0f, radius, paint)
    }

    override fun onDraw(canvas: Canvas) {
        val animate = isShown && windowVisibility == VISIBLE && ValueAnimator.areAnimatorsEnabled()
        val now = SystemClock.uptimeMillis()
        val dt = (now - last).coerceIn(0L, 80L)
        last = now
        val target = if (animate && (Session.running || Session.panelVisible)) AudioLevel.current() else 0f
        amplitude += (target - amplitude) * if (target > amplitude) .55f else .18f
        if (animate) phase += dt * (if ((Session.running || Session.panelVisible)) .00082f + amplitude * .002f else .00032f)
        val r = min(width, height) * (.367f + .024f * amplitude)
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(r, r)
        circle(canvas, aura, 1.26f)
        circle(canvas, sphere, 1f)
        canvas.save()
        canvas.clipPath(disc)
        circle(canvas, shine, 1f)
        paint.style = Paint.Style.STROKE
        for (band in ribbons.indices) {
            paint.shader = ribbons[band]
            for (strand in 0..18) {
                val k = strand / 18f
                line.rewind()
                for (i in 0..80) {
                    val x = i / 40f - 1f
                    val wave = sin(4.1f*x + band*2.15f + k*1.35f + phase)
                    val envelope = 1f - x*x
                    val y = -.18f*x + envelope * ((.36f + amplitude*.32f)*wave +
                        .12f*sin(x*6f - phase*1.4f + band) + (k-.5f)*.38f)
                    if (i == 0) line.moveTo(x,y) else line.lineTo(x,y)
                }
                paint.strokeWidth = if (strand == 0) .013f else .006f
                paint.alpha = if (strand == 0) 255 else (145 - 105*k).toInt()
                canvas.drawPath(line,paint)
            }
        }
        canvas.restore()
        circle(canvas, edge, .996f, .012f)
        canvas.restore()
        if (animate) postInvalidateDelayed(if ((Session.running || Session.panelVisible)) 32L else 65L)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) invalidate()
    }
}
