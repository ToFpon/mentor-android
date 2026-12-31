package fr.tofpon.mentor

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.WindowManager
import android.widget.*

internal fun Context.px(n: Int) = (n * resources.displayMetrics.density).toInt()

internal fun Context.rounded(color: Int, radius: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = px(radius).toFloat()
}

internal fun Button.pill(primary: Boolean = true) {
    isAllCaps = false
    textSize = 16f
    minHeight = context.px(52)
    setPadding(context.px(16), context.px(10), context.px(16), context.px(10))
    setTextColor(if (primary) tint(0xff211033) else tint(0xffeee5ff))
    background = RippleDrawable(ColorStateList.valueOf(tint(0x33ffffff)),
        context.rounded(if (primary) tint(0xffceb7ff) else tint(0xff302442), 26), null)
}

internal fun Activity.sheet(title: String, detail: String, choices: List<String>,
                            cancel: Boolean = true, onCancel: () -> Unit = {},
                            form: android.view.View? = null, valid: () -> Boolean = { true },
                            // The « Annuler » button only: touching outside or going back is no decision.
                            onCancelButton: () -> Unit = {},
                            pick: (Int) -> Unit) {
    val dialog = Dialog(this, R.style.AssistantSheet)
    dialog.window!!.apply {
        setGravity(Gravity.BOTTOM)
        setDimAmount(.40f)
        addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        if (this@sheet !is AssistantPanel) background = rounded(tint(0xff191329), 30)
        setPadding(px(22), px(24), px(22), px(18))
    }
    fun label(value: String, size: Float, color: Int) {
        body.addView(TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            setPadding(px(4), 0, px(4), px(12))
        }, -1, -2)
    }
    label(title, 22f, Color.WHITE)
    if (detail.isNotEmpty()) label(detail, 17f, tint(0xffd5c9e6))
    if (form != null) body.addView(form, -1, -2)
    fun action(value: String, primary: Boolean, click: () -> Unit) {
        body.addView(Button(this).apply {
            text = value
            pill(primary)
            setOnClickListener { click() }
        }, LinearLayout.LayoutParams(-1,-2).apply { topMargin = px(8) })
    }
    choices.forEachIndexed { index, value ->
        action(value, choices.size == 1) { if (valid()) { dialog.dismiss(); pick(index) } }
    }
    if (cancel) action("Annuler", false) { onCancelButton(); dialog.cancel() }
    dialog.setOnCancelListener { onCancel() }
    dialog.setContentView(ScrollView(this).apply {
        if (this@sheet !is AssistantPanel) setPadding(px(12),px(12),px(12),px(16))
        addView(body)
    })
    if (this is AssistantPanel) dialog.window!!.violetGlass(body)
    else dialog.window!!.setLayout(minOf(resources.displayMetrics.widthPixels, px(520)), -2)
    dialog.show()
}
