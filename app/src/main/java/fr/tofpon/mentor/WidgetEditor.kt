package fr.tofpon.mentor

import android.app.Activity
import android.graphics.Color
import android.widget.*

internal val WidgetSettings.heightLabel get() = when (rows) {
    0 -> "Auto"
    1 -> "1 ligne"
    else -> "$rows lignes"
}
internal val WidgetSettings.timeLabel get() = if (seconds == 0) "Manuel" else "$seconds s"

internal fun Activity.editWidget(spec: WidgetSettings, store: WidgetStore, save: (WidgetSettings) -> Unit) {
    val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fun label(value: String) = TextView(this).apply {
        text = value
        setTextColor(tint(0xffe6d9fc))
        textSize = 16f
        setPadding(px(4), px(12), px(4), px(6))
        form.addView(this, -1, -2)
    }
    label(if (spec.weather) "Autres phrases pour la météo (facultatif)" else "Phrases de déclenchement")
    val phrases = EditText(this).apply {
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        setText(spec.phrases.joinToString("\n"))
        hint = if (spec.weather) "Le ciel du jour" else "Ma musique\nLecteur audio\nMusicolet"
        minLines = 3
        maxLines = 6
        setTextColor(Color.WHITE)
        setHintTextColor(tint(0xffb7afca))
        setPadding(px(12), px(10), px(12), px(10))
        background = rounded(tint(0xff302442), 16)
    }
    form.addView(phrases, -1, -2)
    val height = label("Hauteur · ${spec.heightLabel}")
    val slider = SeekBar(this).apply {
        max = 6
        progress = spec.rows
        contentDescription = "Hauteur du widget en lignes"
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(view: SeekBar, value: Int, user: Boolean) {
                height.text = "Hauteur · ${spec.copy(rows = value).heightLabel}"
            }
            override fun onStartTrackingTouch(view: SeekBar) {}
            override fun onStopTrackingTouch(view: SeekBar) {}
        })
    }
    form.addView(slider, -1, px(48))
    label("Fermeture du panneau")
    var seconds = spec.seconds
    val times = RadioGroup(this)
    for (duration in WidgetSettings.durations) {
        val option = RadioButton(this).apply {
            text = if (duration == 0) "Fermeture manuelle" else "Après $duration secondes"
            setTextColor(Color.WHITE)
            minHeight = px(44)
            setOnCheckedChangeListener { _, checked -> if (checked) seconds = duration }
        }
        times.addView(option)
        if (duration == spec.seconds) times.check(option.id)
    }
    form.addView(times, -1, -2)
    var draft = spec
    sheet(if (spec.id == 0) "Ajouter un widget" else "Phrases et affichage",
        "Une phrase par ligne, sans le nom d’activation. Pour un widget 4 × 2, essaie 2 lignes.",
        listOf(if (spec.id == 0) "Choisir un widget" else "Enregistrer"), form = form, valid = {
            val names = phrases.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            draft = spec.copy(phrases = names, rows = slider.progress, seconds = seconds)
            val error = store.error(draft)
            if (error != null) {
                phrases.requestFocus()
                phrases.error = error
            }
            error == null
        }) { save(draft) }
}
