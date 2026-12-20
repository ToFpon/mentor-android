package fr.tofpon.mentor

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.widget.*
import java.util.UUID

internal fun Activity.boardsMenu() {
    val boards = Boards(this)
    val items = boards.all()
    sheet("Widgets natifs", "Choisis une vue à personnaliser ou compose ton propre tableau.",
        items.map { it.phrases.first() + "  ·  " + it.blocks.joinToString(", ") { b -> b.title } } +
            listOf("＋ Créer un tableau", "Applis · Notifications récentes", "Applis · Mails notifiés", "Accès aux notifications")) { index ->
        when (index) {
            items.size -> editBoard(BoardSpec(UUID.randomUUID().toString(), emptyList(), listOf(Block.EVENTS)))
            items.size + 1 -> chooseApps(Block.NOTICES)
            items.size + 2 -> chooseApps(Block.MAIL)
            items.size + 3 -> sheet("Accès facultatif",
                "Android donne accès à toutes les notifications. Mentor affiche uniquement les notifications actives des applications choisies, sans historique. Les expéditeurs et aperçus seront visibles dans le panneau déverrouillé.",
                listOf("Réglages Android")) {
                runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    .onFailure { Toast.makeText(this, "Ouvre les accès spéciaux dans Android.", Toast.LENGTH_LONG).show() }
            }
            else -> {
                val item = items[index]
                val reset = BoardSpec.defaults.any { it.id == item.id }
                sheet(item.phrases.first(), item.phrases.joinToString(" · "),
                    listOf("Afficher", "Personnaliser", if (reset) "Réinitialiser" else "Supprimer")) {
                    when (it) {
                        0 -> PanelRequest.open(this, Command.Board(item.id))
                        1 -> editBoard(item)
                        else -> sheet("Confirmer", item.phrases.first(), listOf(if (reset) "Réinitialiser" else "Supprimer")) {
                            boards.remove(item.id)
                            boardsMenu()
                        }
                    }
                }
            }
        }
    }
}

private fun Activity.chooseApps(block: Block) {
    val prefs = Boards(this).prefs
    val selected = prefs.getStringSet(block.sourceKey, emptySet()).orEmpty()
    val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .distinctBy { it.activityInfo.packageName }.filter { it.activityInfo.packageName != packageName }
        .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
    val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val boxes = apps.associate { app ->
        val id = app.activityInfo.packageName
        id to CheckBox(this).apply {
            text = app.loadLabel(packageManager)
            setTextColor(Color.WHITE)
            isChecked = id in selected
            form.addView(this, -1, px(48))
        }
    }
    sheet(block.title, if (block == Block.MAIL) "Coche tes applications mail. Leurs alertes de service peuvent aussi apparaître."
        else "Choisis les applications à afficher dans cette liste. Aucun historique ne sera enregistré.",
        listOf("Enregistrer"), form = form) {
        prefs.edit().putStringSet(block.sourceKey, boxes.filterValues { it.isChecked }.keys.toSet()).apply()
        boardsMenu()
    }
}

private fun Activity.editBoard(original: BoardSpec) {
    val boards = Boards(this)
    val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fun label(value: String) = form.addView(TextView(this).apply {
        text = value
        setTextColor(tint(0xffe6d9fc))
        textSize = 16f
        setPadding(0, px(12), 0, px(6))
    })
    label("Première phrase = titre du tableau")
    val phrases = EditText(this).apply {
        setText(original.phrases.joinToString("\n"))
        setTextColor(Color.WHITE)
        minLines = 2
        background = rounded(tint(0xff302442), 14)
        setPadding(px(12), px(8), px(12), px(8))
    }
    form.addView(phrases, -1, -2)
    label("Contenu · ↑ pour remonter une rubrique")
    val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    form.addView(rows, -1, -2)
    val order = (original.blocks + Block.entries).distinct().toMutableList()
    val checks = order.associateWith { block -> CheckBox(this).apply {
        text = block.title
        setTextColor(Color.WHITE)
        isChecked = block in original.blocks
    } }
    fun arrange() {
        rows.removeAllViews()
        for (block in order) {
            val row = LinearLayout(this)
            val box = checks.getValue(block)
            (box.parent as? LinearLayout)?.removeView(box)
            row.addView(box, LinearLayout.LayoutParams(0,-2,1f))
            row.addView(Button(this).apply {
                text = "↑"
                pill(false)
                contentDescription = "Remonter " + block.title
                isEnabled = order.first() != block
                setOnClickListener {
                    val index = order.indexOf(block)
                    if (index > 0) java.util.Collections.swap(order, index, index - 1)
                    arrange()
                }
            }, px(54), px(48))
            rows.addView(row, -1, -2)
        }
    }
    arrange()
    fun option(title: String, values: List<Int>, initial: Int, display: (Int) -> String): () -> Int {
        var index = values.indexOf(initial).coerceAtLeast(0)
        form.addView(Button(this).apply {
            pill(false)
            fun showValue() { text = "$title · ${display(values[index])}" }
            showValue()
            setOnClickListener { index = (index + 1) % values.size; showValue() }
        }, -1, -2)
        return { values[index] }
    }
    label("Touche chaque réglage pour le changer")
    val days = option("Période", listOf(1,7,30,90), original.days) { if (it == 1) "Aujourd’hui" else "$it jours" }
    val limit = option("Par rubrique", listOf(0,3,5,10,20), original.limit) { if (it == 0) "Tout" else "$it éléments" }
    val height = option("Hauteur", listOf(30,40,50,60), original.height) { "$it %" }
    val seconds = option("Fermeture", WidgetSettings.durations, original.seconds) { if (it == 0) "Manuelle" else "$it s" }
    var draft = original
    sheet("Personnaliser", "Une phrase par ligne, sans le mot d’activation.", listOf("Enregistrer"), form = form, valid = {
        val names = phrases.text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val blocks = order.filter { checks.getValue(it).isChecked }
        val keys = names.map(::widgetPhrase)
        val used = WidgetStore(this).all().flatMap { it.phrases }.map(::widgetPhrase)
        val error = when {
            original.id == "notes" && Block.NOTES !in blocks -> "Garde les notes dans ce tableau."
            blocks.isEmpty() -> "Choisis au moins une rubrique."
            names.isEmpty() || keys.any { it.isEmpty() } -> "Indique une phrase."
            keys.distinct().size != keys.size -> "Une phrase est répétée."
            names.any { name ->
                val key = widgetPhrase(name)
                val match = boards.match(key)
                key in used || key in listOf("mentor","lola","athena") ||
                    (match != null && (match.id != original.id || match.days != null)) ||
                    (name !in original.phrases && (Commands.parse(name) != null || Commands.parse(key) != null))
            } -> "Une phrase est déjà utilisée par un widget ou une commande."
            else -> null
        }
        if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show()
        draft = original.copy(phrases = names, blocks = blocks, days = days(), seconds = seconds(), limit = limit(), height = height())
        error == null
    }) { boards.save(draft); boardsMenu() }
}
