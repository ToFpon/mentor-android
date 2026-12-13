package fr.tofpon.mentor

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.*
import java.util.UUID

/** User-defined scenes only. The relay receives a single opaque action, never voice text. */
internal object SmartLife {
    const val RELAY = "com.arlosoft.macrodroid"
    private const val PREFIX = "scene."
    private val spaces = Regex("""[\s\p{Zs}]+""")
    fun key(name: String) = PREFIX + name.trim().lowercase().replace(spaces, " ")

    fun signal(context: Context, scene: Command.Scene): Intent? {
        if (context.locked()) return null
        val action = context.getSharedPreferences("prefs", 0).getString(key(scene.name), null) ?: return null
        return Intent(action).setPackage(RELAY)
    }

    fun send(activity: Activity, scene: Command.Scene): String {
        if (activity.locked()) return "Déverrouille le téléphone pour la maison."
        val intent = signal(activity, scene) ?: return "Ajoute cette scène dans Préférences → Smart Life."
        if (activity.packageManager.getLaunchIntentForPackage(RELAY) == null)
            return "MacroDroid absent. Configure le relais dans Préférences → Smart Life."
        activity.sendBroadcast(intent)
        return "Signal envoyé à MacroDroid · Exécution non vérifiée"
    }

    fun settings(activity: Activity, body: LinearLayout) = with(activity) {
        val prefs = getSharedPreferences("prefs", 0)
        val field = EditText(activity).apply {
            hint = "Nom de scène, par exemple salon"
            setSingleLine()
            maxLengthFilter()
        }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun refresh() {
            list.removeAllViews()
            for (key in prefs.all.keys.filter { it.startsWith(PREFIX) }.sorted()) {
                val name = key.removePrefix(PREFIX)
                list.addView(Button(activity).apply {
                    pill(false)
                    text = "Smart Life · $name"
                    setOnClickListener {
                        sheet("Smart Life · $name",
                            "Dans MacroDroid, utilise le déclencheur Intent reçu. Colle l’action copiée puis associe ta macro à cette scène. Dis « Smart Life $name » et confirme.",
                            listOf("Copier l’action", "Retirer de Mentor")) { index ->
                            if (index == 0) {
                                val value = prefs.getString(key, null) ?: return@sheet
                                getSystemService(ClipboardManager::class.java)!!.setPrimaryClip(
                                    ClipData.newPlainText("Action MacroDroid", value))
                                Toast.makeText(activity, "Action copiée", Toast.LENGTH_SHORT).show()
                            } else {
                                prefs.edit().remove(key).apply()
                                refresh()
                            }
                        }
                    }
                }, -1, -2)
            }
        }
        body.addView(field, -1, -2)
        body.addView(Button(activity).apply {
            pill(false)
            text = "Ajouter une scène"
            setOnClickListener {
                val key = key(field.text.toString())
                when {
                    key == PREFIX -> field.error = "Donne un nom à la scène."
                    prefs.contains(key) -> field.error = "Cette scène existe déjà."
                    else -> {
                        prefs.edit().putString(key, "fr.tofpon.mentor.SCENE_" +
                            UUID.randomUUID().toString().replace("-", "")).apply()
                        field.text.clear()
                        refresh()
                    }
                }
            }
        }, -1, -2)
        body.addView(list, -1, -2)
        refresh()
    }

    private fun EditText.maxLengthFilter() {
        filters = arrayOf(android.text.InputFilter.LengthFilter(60))
    }
}
