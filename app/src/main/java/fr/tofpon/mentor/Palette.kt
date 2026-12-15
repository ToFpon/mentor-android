package fr.tofpon.mentor

import android.content.Context
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Colour palettes. The violet design stays the same: every drawn colour keeps its saturation,
 * HSV value and opacity, only its hue turns from Mentor's violet to the chosen one; whites and
 * greys do not move. The same HSV value does not mean the same contrast (perceived luminance
 * depends on the hue): about 9.8:1 for the selected button text in violet, 15:1 in green, both
 * very readable. Check a new palette's lightest colours against dark text before adding it.
 */
internal object Palette {
    /** Hue of Mentor's violet, the reference of all the colours written in the code. */
    const val VIOLET = 262f

    /** Preference key → label shown in the preferences, in display order. */
    val choices = linkedMapOf(
        "violet" to "Violet", "blue" to "Bleu", "teal" to "Turquoise", "green" to "Vert",
        "amber" to "Ambre", "rose" to "Rose", "system" to "Système"
    )
    private val hues = mapOf("violet" to VIOLET, "blue" to 218f, "teal" to 178f, "green" to 138f,
        "amber" to 32f, "rose" to 335f)

    /** Hue turn applied to every colour, in degrees (0 = Mentor's violet). */
    @Volatile var shift = 0f
        private set

    fun key(context: Context): String =
        context.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("palette", "violet")!!
            .takeIf { it in choices } ?: "violet"

    /** To call before building any view: colours are read when the views are created. */
    fun load(context: Context) {
        val key = key(context)
        val hue = if (key == "system") systemHue(context) else hues[key]
        shift = if (hue == null) 0f else hue - VIOLET
    }

    /** The lavender of the buttons in another palette, to show each choice in its own colour. */
    fun preview(key: String, context: Context): Int {
        val hue = if (key == "system") systemHue(context) else hues[key]
        return tint(0xffc7acff.toInt(), (hue ?: VIOLET) - VIOLET)
    }

    /** Accent of the wallpaper colours (Android 12+), or null for a grey accent. */
    private fun systemHue(context: Context): Float? = runCatching {
        hueOf(context.getColor(android.R.color.system_accent1_500))
    }.getOrNull()

    /** Hue of a colour, or null when it is too grey to have one. */
    fun hueOf(argb: Int): Float? {
        val hsv = toHsv(argb)
        return if (hsv[1] < .12f) null else hsv[0]
    }

    fun tint(argb: Int, turn: Float = shift): Int {
        if (turn == 0f) return argb
        val hsv = toHsv(argb)
        if (hsv[1] < .04f) return argb          // white, grey, black: unchanged
        hsv[0] = ((hsv[0] + turn) % 360f + 360f) % 360f
        return fromHsv(argb ushr 24, hsv)
    }

    /** For drawables with several colours (clock, close): same hue turn, applied by the renderer. */
    fun filter(): ColorFilter? = if (shift == 0f) null else ColorMatrixColorFilter(hueMatrix(shift))

    // Plain Kotlin HSV, so the palette can be tested without Android.
    fun toHsv(argb: Int): FloatArray {
        val r = (argb shr 16 and 0xff) / 255f
        val g = (argb shr 8 and 0xff) / 255f
        val b = (argb and 0xff) / 255f
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val delta = high - low
        val hue = when {
            delta == 0f -> 0f
            high == r -> 60f * (((g - b) / delta) % 6f)
            high == g -> 60f * ((b - r) / delta + 2f)
            else -> 60f * ((r - g) / delta + 4f)
        }
        return floatArrayOf((hue + 360f) % 360f, if (high == 0f) 0f else delta / high, high)
    }

    fun fromHsv(alpha: Int, hsv: FloatArray): Int {
        val (h, s, v) = Triple(hsv[0], hsv[1], hsv[2])
        val c = v * s
        val x = c * (1 - abs((h / 60f) % 2f - 1))
        val m = v - c
        val (r, g, b) = when ((h / 60f).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun byte(f: Float) = ((f + m) * 255f + .5f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
    }

    // Standard hue rotation matrix (luminance kept), for ColorMatrixColorFilter.
    private fun hueMatrix(degrees: Float): ColorMatrix {
        val a = Math.toRadians(degrees.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        val (lr, lg, lb) = Triple(.213f, .715f, .072f)
        return ColorMatrix(floatArrayOf(
            lr + c * (1 - lr) + s * -lr, lg + c * -lg + s * -lg, lb + c * -lb + s * (1 - lb), 0f, 0f,
            lr + c * -lr + s * .143f, lg + c * (1 - lg) + s * .140f, lb + c * -lb + s * -.283f, 0f, 0f,
            lr + c * -lr + s * -(1 - lr), lg + c * -lg + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
    }
}

/** A colour of the violet design, turned to the chosen palette. */
internal fun tint(argb: Long): Int = Palette.tint(argb.toInt())
internal fun tint(argb: Int): Int = Palette.tint(argb)
