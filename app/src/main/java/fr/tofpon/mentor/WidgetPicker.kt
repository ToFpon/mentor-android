package fr.tofpon.mentor

import android.app.Activity
import android.app.Dialog
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import kotlin.math.ceil

/** Columns and rows on a home screen. Older widgets only give a minimum size: same rule as Android's. */
internal fun AppWidgetProviderInfo.cells(density: Float): Pair<Int, Int> {
    fun cells(target: Int, min: Int) = if (target > 0) target else maxOf(1, ceil((min / density + 30) / 70).toInt())
    return cells(targetCellWidth, minWidth) to cells(targetCellHeight, minHeight)
}

internal class WidgetGroup(val packageName: String, val name: String, val widgets: List<AppWidgetProviderInfo>)

/** Like Android's own picker: one line per app, its widgets shown as they look once touched. */
internal fun Activity.pickWidget(title: String, detail: String, groups: List<WidgetGroup>, open: Int = -1,
                                 pick: (AppWidgetProviderInfo) -> Unit) {
    val dialog = Dialog(this, R.style.AssistantSheet)
    val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val scroll = ScrollView(this).apply { addView(list) }
    fun text(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    val sections = mutableListOf<Pair<LinearLayout, ImageView>>()
    fun toggle(index: Int) = sections.forEachIndexed { i, (content, arrow) ->
        val show = i == index && content.visibility != View.VISIBLE
        // Previews are only drawn for the app being looked at.
        if (show && content.childCount == 0) previews(content, groups[i]) { dialog.dismiss(); pick(it) }
        content.visibility = if (show) View.VISIBLE else View.GONE
        arrow.rotation = if (show) 180f else 0f
        (arrow.parent as View).stateDescription = if (show) "Développé" else "Réduit"
    }

    groups.forEachIndexed { index, group ->
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(tint(0xff251c38), 20)
        }
        val arrow = ImageView(this).apply {
            setImageResource(android.R.drawable.arrow_down_float)
            setColorFilter(tint(0xffceb7ff))
        }
        card.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(68)
            setPadding(px(14), px(8), px(16), px(8))
            addView(ImageView(context).apply {
                setImageDrawable(runCatching { packageManager.getApplicationIcon(group.packageName) }.getOrNull())
            }, px(40), px(40))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(14), 0, px(8), 0)
                addView(text(group.name, 17f, Color.WHITE))
                addView(text(if (group.widgets.size == 1) "1 widget" else "${group.widgets.size} widgets", 14f, tint(0xffb7afca)))
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(arrow)
            setOnClickListener {
                toggle(index)
                // Closing the app above moves this one: keep it in sight.
                scroll.post { scroll.smoothScrollTo(0, card.top) }
            }
        }, -1, -2)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(8), 0, px(8), px(12))
            visibility = View.GONE
        }
        card.addView(content, -1, -2)
        sections.add(content to arrow)
        list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
    }
    if (open in groups.indices) toggle(open)

    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(tint(0xff191329), 30)
        setPadding(px(16), px(22), px(16), px(12))
        addView(text(title, 22f, Color.WHITE).apply { setPadding(px(8), 0, px(8), px(6)) })
        addView(text(detail, 15f, tint(0xffd5c9e6)).apply { setPadding(px(8), 0, px(8), px(6)) })
        addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(Button(context).apply {
            text = "Annuler"
            pill(false)
            setOnClickListener { dialog.cancel() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
    }
    dialog.window!!.apply {
        setGravity(Gravity.BOTTOM)
        setDimAmount(.40f)
        addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    dialog.setContentView(FrameLayout(this).apply {
        setPadding(px(12), px(12), px(12), px(16))
        addView(body, -1, -1)
    })
    val screen = resources.displayMetrics
    dialog.window!!.setLayout(minOf(screen.widthPixels, px(520)), screen.heightPixels * 88 / 100)
    dialog.show()
}

/** Small widgets side by side, wide ones alone on their line. */
private fun Activity.previews(content: LinearLayout, group: WidgetGroup, pick: (AppWidgetProviderInfo) -> Unit) {
    val density = resources.displayMetrics.density
    var line: LinearLayout? = null
    for (info in group.widgets) {
        val (columns, rows) = info.cells(density)
        val small = columns <= 2
        val target = line?.takeIf { small } ?: LinearLayout(this).also {
            it.gravity = Gravity.BOTTOM
            content.addView(it, -1, -2)
        }
        line = if (small && line == null) target else null
        val name = runCatching { info.loadLabel(packageManager) }.getOrNull().orEmpty().ifEmpty { group.name }
        val about = runCatching { info.loadDescription(this) }.getOrNull()?.toString().orEmpty()
        target.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(8), px(12), px(8), px(10))
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(tint(0x33ffffff)), null, rounded(Color.WHITE, 16))
            contentDescription = listOf(name, "$columns colonnes sur $rows lignes", about).filter { it.isNotEmpty() }.joinToString(", ")
            addView(WidgetPreview(context, info, group.packageName), LinearLayout.LayoutParams(-1, -2))
            fun caption(value: String, size: Float, color: Int, lines: Int) = addView(TextView(context).apply {
                text = value
                textSize = size
                gravity = Gravity.CENTER
                maxLines = lines
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(color)
                setPadding(0, px(if (lines == 2) 8 else 2), 0, 0)
            }, -1, -2)
            caption(name, 15f, Color.WHITE, 2)
            caption("$columns × $rows", 14f, tint(0xffceb7ff), 1)
            if (about.isNotEmpty()) caption(about, 13f, tint(0xffb7afca), 3)
            setOnClickListener { pick(info) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }
}

/**
 * The widget as it looks, from the best source its app offers: the live preview (Android 15), the preview layout
 * (Android 12), the picture, and the app's icon at worst. Drawn at its home-screen size, then shrunk to fit.
 */
internal class WidgetPreview(context: Context, info: AppWidgetProviderInfo, packageName: String) : FrameLayout(context) {
    private val natural: Pair<Int, Int>?
    private val child: View

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val density = resources.displayMetrics.density
        val layout = layout(info)
        if (layout != null) {
            val (columns, rows) = info.cells(density)
            natural = context.px(minOf(columns, 5) * 70 - 14) to context.px(minOf(rows, 5) * 82 - 14)
            child = layout.apply {
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) =
                        outline.setRoundRect(0, 0, view.width, view.height, context.px(20).toFloat())
                }
                clipToOutline = true
            }
        } else {
            natural = null
            child = ImageView(context).apply {
                val image = runCatching { info.loadPreviewImage(context, 0) }.getOrNull()
                setImageDrawable(image ?: runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull())
                adjustViewBounds = image != null
                maxHeight = context.px(MAX_HEIGHT)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        }
        val size = if (layout == null && (child as ImageView).adjustViewBounds) LayoutParams(-1, -2) else LayoutParams(context.px(72), context.px(72))
        addView(child, size.apply { gravity = Gravity.CENTER })
    }

    /** Another app's layout, limited by Android to what widgets may contain. A broken one falls back to the picture. */
    private fun layout(info: AppWidgetProviderInfo): View? {
        val views = runCatching { generated(info) }.getOrNull()
            ?: info.previewLayout.takeIf { it != 0 }?.let { RemoteViews(info.provider.packageName, it) } ?: return null
        return runCatching {
            views.apply(context.applicationContext, this).also {
                it.measure(MeasureSpec.makeMeasureSpec(context.px(200), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(context.px(200), MeasureSpec.EXACTLY))
            }
        }.getOrNull()
    }

    private fun generated(info: AppWidgetProviderInfo): RemoteViews? {
        val home = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        if (Build.VERSION.SDK_INT < 35 || info.generatedPreviewCategories and home == 0) return null
        return AppWidgetManager.getInstance(context).getWidgetPreview(info.provider, info.profile, home)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val (width, height) = natural ?: return super.onMeasure(widthSpec, heightSpec)
        val available = MeasureSpec.getSize(widthSpec)
        child.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        val scale = minOf(1f, available / width.toFloat(), context.px(MAX_HEIGHT) / height.toFloat())
        child.pivotX = 0f
        child.pivotY = 0f
        child.scaleX = scale
        child.scaleY = scale
        setMeasuredDimension(available, (height * scale).toInt())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val (width, height) = natural ?: return super.onLayout(changed, l, t, r, b)
        val left = ((r - l - width * child.scaleX) / 2).toInt()
        child.layout(left, 0, left + width, height)
    }

    // The preview is a picture: its buttons never act, the touch goes to the card.
    override fun onInterceptTouchEvent(event: MotionEvent) = true
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent) = false

    private companion object { const val MAX_HEIGHT = 190 }
}
