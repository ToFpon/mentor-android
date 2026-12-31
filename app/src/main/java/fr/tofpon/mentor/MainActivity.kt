package fr.tofpon.mentor

import android.Manifest.permission.*
import android.app.role.RoleManager
import android.provider.Settings
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*

class MainActivity : CommandActivity() {
    private companion object {
        const val ASSISTANT_PATH = "Paramètres → Applications → Applications par défaut → Application d’assistance numérique → Mentor"
    }
    private val widgets by lazy { PanelWidgets(this) }
    private lateinit var widgetList: LinearLayout
    private lateinit var assistant: Button
    private lateinit var voiceStatus: TextView
    private lateinit var backgroundPanel: Button
    private lateinit var allowPanel: Button
    private val mode get() = ListeningMode.read(this)
    private var hybridArmed = false
    private val modeButtons = mutableMapOf<ListeningMode, RadioButton>()
    private val listener get() = Intent(this, ListeningService::class.java)
    private val prefs by lazy { getSharedPreferences("prefs", MODE_PRIVATE) }
    private val lavender get() = tint(0xffc7acff)
    private val muted get() = tint(0xffb7afca)
    private val ink get() = tint(0xff100d1c)
    private val surface get() = tint(0xff211b32)
    private val light get() = tint(0xfff8f5ff)
    private lateinit var toggle: Button
    private lateinit var state: TextView
    private lateinit var hint: TextView
    private lateinit var field: EditText
    private lateinit var feedback: TextView
    private lateinit var orb: VoiceOrb
    private lateinit var preferencesHint: TextView
    private val choices = mutableListOf<Button>()
    private lateinit var screens: ViewFlipper
    private enum class Page { HOME, PREFERENCES, EXAMPLES }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun panel(color: Int, radius: Int = 20) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(color)
    }

    private fun ripple(base: GradientDrawable) = android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(tint(0x33e2cfff)), base, null)

    private fun icon(resource: Int, color: Int) = getDrawable(resource)!!.mutate().apply {
        setTint(color)
        setBounds(0, 0, dp(22), dp(22))
    }

    /** Switches and radio buttons follow the palette (the theme accent stays violet). */
    private fun accent(view: CompoundButton) {
        if (Palette.shift == 0f) return
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        if (view is Switch) {
            view.thumbTintList = android.content.res.ColorStateList(states, intArrayOf(lavender, tint(0xffcfc9d8)))
            view.trackTintList = android.content.res.ColorStateList(states,
                intArrayOf(lavender and 0x80ffffff.toInt(), muted and 0x66ffffff))
        } else view.buttonTintList = android.content.res.ColorStateList(states, intArrayOf(lavender, muted))
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 16f
        setTextColor(light)
        minHeight = dp(52)
        minimumWidth = 0
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = ripple(panel(surface))
        setOnClickListener { action() }
    }

    private fun iconButton(resource: Int, title: String, action: () -> Unit) = ImageButton(this).apply {
        contentDescription = title
        setImageDrawable(icon(resource, lavender))
        background = ripple(panel(surface, 28))
        setOnClickListener { action() }
    }

    private fun LinearLayout.label(value: String, size: Float, color: Int = muted, centered: Boolean = false) =
        TextView(context).also {
            it.text = value
            it.textSize = size
            it.gravity = if (centered) Gravity.CENTER else Gravity.START
            it.setTextColor(color)
            it.setPadding(0, dp(5), 0, dp(5))
            addView(it, -1, -2)
        }

    private fun LinearLayout.gap(height: Int, stretch: Float = 0f) {
        addView(Space(context), LinearLayout.LayoutParams(1, dp(height), stretch))
    }

    private fun page(title: String): LinearLayout {
        val home = screens.childCount == 0
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(12), dp(22), dp(18))
            isFocusableInTouchMode = true
        }
        screens.addView(ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(content)
        })
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (home) {
            header.addView(ImageView(this).apply { setImageDrawable(icon(R.drawable.ic_mark, lavender)) },dp(28),dp(28))
        } else {
            header.addView(iconButton(R.drawable.ic_back, "Retour à l’accueil") { show(Page.HOME) }, dp(48),dp(48))
        }
        header.addView(TextView(this).apply {
            text = title
            setPadding(dp(12),0,0,0)
            textSize = 24f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(light)
        }, LinearLayout.LayoutParams(0,-2,1f))
        if (home) header.addView(iconButton(R.drawable.ic_settings, "Préférences") {
            show(Page.PREFERENCES)
        },dp(48),dp(48))
        content.addView(header,-1,-2)
        return content
    }

    private fun buildHome() = with(page("Mentor")) {
        gap(4, 1f)
        orb = VoiceOrb(context)
        orb.contentDescription = "Dicter une commande"
        orb.setOnClickListener { openPanel() }
        addView(orb, -1, dp(282))
        state = label("", 27f, light, true).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        hint = label("", 15f, muted, true)
        allowPanel = button("Autoriser le panneau flottant", ::openPanelSettings).apply {
            setTextColor(lavender)
            visibility = View.GONE
        }
        addView(allowPanel, -1, -2)
        gap(20, 1f)
        toggle = button("") {
            when {
                mode == ListeningMode.DEMAND -> openPanel()
                Session.running -> {
                    hybridArmed = false
                    stopService(listener)
                }
                else -> begin()
            }
        }.apply {
            minHeight = dp(58)
            textSize = 17f
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val available = v.width - paint.measureText(text.toString()).toInt() - dp(34)
                val inset = (available / 2).coerceAtLeast(dp(14))
                if (paddingLeft != inset) setPadding(inset, dp(12), inset, dp(12))
            }
        }
        addView(toggle, -1, -2)
        gap(14)
        val input = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16),dp(6),dp(6),dp(6))
            background = panel(surface, 26).apply { setStroke(dp(1),tint(0xff403454)) }
        }
        field = EditText(context).apply {
            id = android.R.id.edit
            hint = "Écris une commande"
            textSize = 16f
            setTextColor(light)
            setHintTextColor(muted)
            background = null
            setSingleLine()
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, _, event ->
                if (event == null || event.action == android.view.KeyEvent.ACTION_UP) review()
                true
            }
        }
        input.addView(field, LinearLayout.LayoutParams(0,dp(48),1f))
        input.addView(iconButton(R.drawable.ic_arrow,"Envoyer la commande") { review() }.apply {
            background = ripple(panel(tint(0xff493570),24))
        }, dp(48),dp(48))
        addView(input,-1,-2)
        feedback = label("", 15f, lavender, true).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        addView(button("Exemples de commandes") { show(Page.EXAMPLES) }.apply {
            setTextColor(lavender)
            textSize = 15f
            setCompoundDrawablesRelative(icon(R.drawable.ic_examples, lavender), null, null, null)
            compoundDrawablePadding = dp(10)
            background = ripple(panel(Color.TRANSPARENT))
        }, -2, -2)
        gap(0, .5f)
        requestFocus()
    }

    private fun buildPreferences() = with(page("Préférences")) {
        gap(26)
        label("Mode d’écoute", 19f, light)
        for (option in ListeningMode.entries) {
            val item = RadioButton(context).apply {
                accent(this)
                text = option.title
                textSize = 17f
                setTextColor(light)
                minHeight = dp(48)
                setOnClickListener {
                    if (mode != option) {
                        hybridArmed = false
                        stopService(listener)
                        prefs.edit().putString("mode", option.name).apply()
                        feedback.text = ""
                    }
                    render()
                }
            }
            modeButtons[option] = item
            addView(item, -1, -2)
            label(option.description, 14f).setPadding(dp(34),0,0,dp(8))
        }
        gap(14)
        addView(Switch(context).apply {
            accent(this)
            text = "À la demande sur écran verrouillé"
            setTextColor(light)
            minHeight = dp(48)
            isChecked = prefs.getBoolean("lockDemand", false)
            setOnCheckedChangeListener { _, enabled -> prefs.edit().putBoolean("lockDemand", enabled).apply() }
        }, -1, -2)
        label("En mode À la demande, toute personne peut régler un réveil, lancer un minuteur ou utiliser la torche. Déverrouille le téléphone pour consulter la météo. Choisis Mentor comme assistant par défaut pour tester l’appui long sur Marche/Arrêt, écran allumé. Tu peux aussi utiliser la tuile Mentor.", 14f)
        addView(Switch(context).apply {
            accent(this)
            text = "Écoute directe sans geste identifié"
            setTextColor(light)
            minHeight = dp(48)
            isChecked = prefs.getBoolean("lockUnspecifiedSession", false)
            setOnCheckedChangeListener { _, enabled ->
                prefs.edit().putBoolean("lockUnspecifiedSession", enabled).apply()
            }
        }, -1, -2)
        label("Sur écran verrouillé, autorise une dictée à chaque ouverture de la session système sans origine indiquée, même si Mentor ne peut pas vérifier l’appui long. Désactivé par défaut.", 14f)
        if (Build.VERSION.SDK_INT >= 33) {
            gap(8)
            addView(button("Ajouter la tuile Mentor") {
                getSystemService(android.app.StatusBarManager::class.java)?.requestAddTileService(
                    android.content.ComponentName(this@MainActivity, DemandTile::class.java),
                    "Mentor", android.graphics.drawable.Icon.createWithResource(this@MainActivity, R.drawable.ic_mic),
                    mainExecutor
                ) { result ->
                    val message = when (result) {
                        android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                            "Tuile ajoutée. Déroule les réglages rapides pour trouver Mentor."
                        android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                            "Mentor est déjà dans les réglages rapides. Vérifie les autres pages."
                        else -> "Ajoute Mentor depuis le crayon des réglages rapides."
                    }
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                }
            }, -1, -2)
        }
        gap(14)
        label("Mot d’activation", 19f, light)
        gap(8)
        val row = LinearLayout(context)
        addView(row,-1,-2)
        for (name in listOf("Mentor","Lola","Athéna")) {
            val choice = button(name) {
                prefs.edit().putString("name", name).apply()
                render()
            }
            choice.setPadding(dp(3),dp(8),dp(3),dp(8))
            choices.add(choice)
            row.addView(choice, LinearLayout.LayoutParams(0,-2,1f).apply {
                setMargins(dp(2),0,dp(2),0)
            })
        }
        gap(18)
        label("Couleurs", 19f, light)
        label("La teinte de l’orbe, des boutons et du panneau. « Système » suit les couleurs du fond d’écran (Material You).", 14f)
        gap(8)
        val current = Palette.key(context)
        Palette.choices.entries.chunked(4).forEach { line ->
            val paletteRow = LinearLayout(context)
            for ((key, title) in line) {
                val selected = key == current
                paletteRow.addView(button(title) {
                    if (key != Palette.key(this@MainActivity)) {
                        prefs.edit().putString("palette", key).apply()
                        recreate()          // every colour is read again with the new palette
                    }
                }.apply {
                    textSize = 14f
                    setPadding(dp(3),dp(8),dp(3),dp(8))
                    isSelected = selected
                    contentDescription = if (selected) "$title, choisi" else title
                    val preview = Palette.preview(key, this@MainActivity)
                    background = ripple(panel(if (selected) preview else surface))
                    setTextColor(if (selected) ink else preview)
                }, LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(dp(2),dp(2),dp(2),dp(2)) })
            }
            repeat(4 - line.size) { paletteRow.addView(Space(context), LinearLayout.LayoutParams(0,1,1f)) }
            addView(paletteRow,-1,-2)
        }
        gap(18)
        fun voiceSwitch(key: String, title: String, hint: String) {
            addView(Switch(context).apply {
                accent(this)
                text = title
                textSize = 16f
                setTextColor(light)
                switchPadding = dp(12)
                minHeight = dp(52)
                isChecked = prefs.voiceEnabled(key)
                setOnCheckedChangeListener { _, value ->
                    prefs.edit().putBoolean(key, value).apply()
                    if (key == "responses" && !value) Session.results.cancel()
                }
            }, -1, -2)
            label(hint, 14f)
        }
        voiceSwitch("responses", "Réponses vocales", "Annonce le résultat des commandes.")
        voiceSwitch("confirmation", "Confirmation vocale des appels", "En mode hybride ou permanent, réponds oui ou non au lieu de confirmer à l’écran. À la demande, Mentor appelle directement si un seul numéro correspond, même avec un score de dictée faible.")
        preferencesHint = label("",15f)
        gap(14)
        label("Vérifie les adresses précises à l’écran. Les autres commandes, y compris les trajets vers une ville, partent directement.", 15f)
        gap(24)
        label("Dictée locale Android",19f,light)
        label("Le téléphone transcrit les commandes et les réponses en français. Vosk détecte le mot d’activation.",15f)
        gap(20)
        label("Assistant Android",19f,light)
        gap(8)
        assistant = button("Assistant par défaut") { openDefaults() }.apply {
            setTextColor(lavender)
            setCompoundDrawablesRelative(null,null,icon(R.drawable.ic_arrow,lavender),null)
        }
        addView(assistant,-1,-2)
        gap(8)
        voiceStatus = label("", 15f)
        gap(20)
        backgroundPanel = button("Panneau en arrière-plan", ::openPanelSettings)
        addView(backgroundPanel,-1,-2)
        label("Facultatif en écoute permanente. Autorise Mentor à s’afficher par-dessus les applis pour voir le panneau dès que le nom est reconnu. Sinon, touche la notification.",15f)
        gap(20)
        label("Mes widgets",19f,light)
        addView(button("Widgets natifs · Notes et tableaux") { boardsMenu() }, -1, -2)
        label("Prononce une phrase pour afficher son widget, téléphone déverrouillé. Rien à placer sur l’écran d’accueil.", 15f)
        widgetList = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        addView(widgetList, -1, -2)
        gap(8)
        addView(button("＋ Ajouter un widget") {
            editWidget(WidgetSettings(), widgets.store) { widgets.choose(this@MainActivity, it, ::refreshWidget) }
        }.apply { setTextColor(lavender) }, -1, -2)
        gap(20)
        label("Agenda",19f,light)
        gap(8)
        addView(button("Oublier l’agenda choisi") {
            prefs.edit().remove("agendaId").apply()
            sheet("Choix effacé", "Si plusieurs agendas sont disponibles, choisis-en un au prochain rendez-vous.", listOf("Compris"), cancel = false) {}
        },-1,-2)
        gap(18)
        label("Confidentialité",19f,light)
        label("La reconnaissance vocale reste sur ton téléphone. L’écoute se coupe au verrouillage.",15f)
    }

    private fun buildExamples() = with(page("Exemples")) {
        gap(16)
        label("Touche une phrase pour la modifier ou la vérifier avant de la lancer.",15f)
        val examples = linkedMapOf(
            "Horloge et agenda" to listOf("Alarme à sept heures et demie", "Réveil à six heures quinze",
                "Minuteur de cinq minutes", "Rendez-vous dentiste demain à 14h",
                "Rendez-vous dentiste le 14 janvier à 15h", "Quelle est ma prochaine réunion ?",
                "Qu’est-ce que j’ai demain ?", "Quel est mon prochain événement ?",
                "Quel est le prochain anniversaire ?", "Décale mon rendez-vous dentiste de trente minutes",
                "Supprime mon rendez-vous dentiste de demain"),
            "Téléphone" to listOf("Allume la lampe torche", "Éteins la lampe torche",
                "Mets le volume à cinquante pour cent", "Ouvre Horloge", "Appelle Paul"),
            "Recherche et trajets" to listOf("Recherche recette de crêpes", "Qui a inventé le cinéma ?",
                "Météo", "Météo à Lyon demain", "Itinéraire vers Nantes",
                "Naviguer vers 34 rue du Potager à Lalaland")
        )
        for ((group, items) in examples) {
            gap(18)
            label(group,18f,lavender)
            for (example in items) {
                gap(6)
                addView(button(example) {
                    field.setText(example)
                    field.setSelection(example.length)
                    feedback.text = ""
                    show(Page.HOME)
                }.apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    setCompoundDrawablesRelative(null,null,icon(R.drawable.ic_arrow,lavender),null)
                    compoundDrawablePadding = dp(8)
                },-1,-2)
            }
        }
    }

    private val goHome by lazy { android.window.OnBackInvokedCallback { show(Page.HOME) } }

    private fun show(page: Page) {
        if (screens.displayedChild == page.ordinal) return
        field.clearFocus()
        window.insetsController?.hide(WindowInsets.Type.ime())
        if (Build.VERSION.SDK_INT >= 33) {
            if (page == Page.HOME) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(goHome)
            else if (screens.displayedChild == 0) onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, goHome)
        }
        screens.displayedChild = page.ordinal
    }

    @Deprecated("Android 12")
    override fun onBackPressed() {
        if (screens.displayedChild != 0) show(Page.HOME) else super.onBackPressed()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        widgets.save(outState)
        outState.putInt("page", screens.displayedChild)
        outState.putBoolean("hybrid",hybridArmed)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgets.restore(savedInstanceState)
        Palette.load(this)          // before any view: colours are read when the views are built
        hybridArmed = savedInstanceState?.getBoolean("hybrid") == true
        screens = ViewFlipper(this).apply {
            setBackgroundColor(ink)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                insets
            }
        }
        setContentView(screens)
        buildHome()
        buildPreferences()
        buildExamples()
        show(Page.entries[savedInstanceState?.getInt("page") ?: 0])
    }

    private val roles by lazy { getSystemService(RoleManager::class.java) }

    private fun isAssistant() = roles?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true

    private fun tryLaunch(action: () -> Unit): Boolean = try {
        action()
        true
    } catch (_: android.content.ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun openPanelSettings() {
        if (!tryLaunch { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:$packageName"))) }) {
            sheet("Affichage par-dessus les applis", "Dans les accès spéciaux des paramètres Android, choisis Mentor et autorise l’affichage par-dessus les autres applis.", listOf("Compris"), cancel = false) {}
        }
    }

    private fun openDefaults() {
        for (action in listOf(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)) {
            if (tryLaunch { startActivity(Intent(action)) }) return
        }
        sheet("Paramètres du téléphone", ASSISTANT_PATH, listOf("Compris"), cancel = false) {}
    }

    private fun refreshWidget(): Unit = with(widgetList) {
        removeAllViews()
        if (widgets.id == 0) {
            gap(8)
            addView(button("Choisir le widget météo") {
                widgets.choose(this@MainActivity, WidgetSettings(weather = true), ::refreshWidget)
            }, -1, -2)
        }
        for (spec in widgets.store.all()) {
            gap(10)
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                background = panel(surface)
                setPadding(dp(14), dp(10), dp(14), dp(6))
            }
            val name = if (spec.weather) "Météo" else spec.phrases.first()
            card.addView(Switch(this@MainActivity).apply {
                text = name
                textSize = 17f
                setTextColor(light)
                isChecked = spec.enabled
                accent(this)
                setOnCheckedChangeListener { _, checked -> widgets.store.save(spec.copy(enabled = checked)) }
            }, -1, -2)
            card.label(widgets.description(spec), 14f)
            if (spec.phrases.size > (if (spec.weather) 0 else 1))
                card.label(spec.phrases.drop(if (spec.weather) 0 else 1).joinToString(" · "), 14f)
            card.addView(button("Configurer · ${spec.heightLabel} · ${spec.timeLabel}") {
                val current = widgets.store.get(spec.id) ?: return@button
                sheet(name, widgets.description(current),
                    listOf("Phrases et affichage", "Changer de widget", "Retirer de Mentor")) { choice ->
                    when (choice) {
                        0 -> editWidget(current, widgets.store) {
                            widgets.store.save(it)
                            refreshWidget()
                        }
                        1 -> widgets.choose(this@MainActivity, current, ::refreshWidget)
                        2 -> sheet("Retirer « $name » ?", "Ses phrases et ses réglages seront effacés de Mentor.",
                            listOf("Retirer")) {
                            widgets.remove(current.id)
                            refreshWidget()
                        }
                    }
                }
            }.apply { setTextColor(lavender); textSize = 14f }, -1, -2)
            addView(card, -1, -2)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        widgets.result(this, requestCode, resultCode)
        refreshWidget()
    }

    override fun onResume() {
        super.onResume()
        refreshWidget()
        backgroundPanel.text = if (Settings.canDrawOverlays(this)) "Panneau en arrière-plan · Autorisé"
            else "Panneau en arrière-plan · Autoriser"
        assistant.text = if (isAssistant()) "Assistant par défaut · Mentor" else "Assistant par défaut"
        val voiceActive = android.service.voice.VoiceInteractionService.isActiveService(
            this, android.content.ComponentName(this, MentorVoiceService::class.java))
        voiceStatus.text = if (voiceActive) {
            "Service vocal actif · Appels reçus sur écran verrouillé depuis le démarrage de Mentor : ${MentorVoiceService.lockedRequests}" +
                MentorVoiceService.lockStatus.let { if (it.isEmpty()) "" else "\nDernier appel · ${MentorVoiceService.lockSource} · $it" }
        } else "Pour l’appui long, choisis Mentor comme assistant par défaut. Si nécessaire, sélectionne « Aucun » puis Mentor."
        Session.launch = { result -> PanelRequest.open(this, result) }
        Session.homeVisible = true
        Session.render = ::render
        render()
        if (hybridArmed && mode == ListeningMode.HYBRID && checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) {
            startService(listener)
        }
    }

    override fun onPause() {
        Session.homeVisible = false
        Session.launch = null
        Session.render = null
        if (mode == ListeningMode.HYBRID) stopService(listener)
        super.onPause()
    }

    private fun openPanel() {
        startActivity(Intent(this, AssistantPanel::class.java).setAction(Intent.ACTION_ASSIST))
    }

    private fun render() {
        val selectedMode = mode
        for ((option, item) in modeButtons) item.isChecked = option == selectedMode
        state.text = Session.status
        toggle.text = when {
            selectedMode == ListeningMode.DEMAND -> "Parler à Mentor"
            Session.running -> "Arrêter l’écoute"
            else -> "Activer l’écoute"
        }
        val name = prefs.getString("name", "Mentor")
        val needsPanel = selectedMode == ListeningMode.ALWAYS && !Settings.canDrawOverlays(this)
        allowPanel.visibility = if (needsPanel) View.VISIBLE else View.GONE
        hint.text = when {
            needsPanel -> "En arrière-plan, touche la notification pour lancer la commande."
            selectedMode == ListeningMode.DEMAND -> "À la demande · Touche l’orbe pour parler"
            !Session.running -> "${selectedMode.title} · Mot d’activation · $name"
            Session.busy -> "Commande en cours"
            else -> "L’écoute se coupe au verrouillage"
        }
        preferencesHint.text = when {
            Session.running -> "Arrête l’écoute sur l’accueil pour modifier le nom."
            selectedMode == ListeningMode.DEMAND -> "À la demande, parle après le bip sans dire le nom."
            else -> "Active l’écoute sur l’accueil pour utiliser le mot d’activation."
        }
        val foreground = if (Session.running) lavender else ink
        toggle.setTextColor(foreground)
        toggle.background = ripple(panel(if (Session.running) tint(0xff35244e) else lavender, 32))
        val symbol = if (Session.running) R.drawable.ic_stop else R.drawable.ic_mic
        toggle.setCompoundDrawablesRelative(icon(symbol, foreground), null, null, null)
        toggle.compoundDrawablePadding = dp(8)
        orb.invalidate()
        for (choice in choices) {
            val selected = choice.text == prefs.getString("name", "Mentor")
            choice.isEnabled = !Session.running
            choice.isSelected = selected
            choice.background = ripple(panel(if (selected) lavender else surface))
            choice.setTextColor(if (selected) ink else muted)
        }
    }

    private fun begin() {
        if (mode == ListeningMode.DEMAND) return
        val missing = mutableListOf(RECORD_AUDIO)
        if (mode == ListeningMode.ALWAYS && Build.VERSION.SDK_INT >= 33) missing.add(POST_NOTIFICATIONS)
        missing.removeAll { checkSelfPermission(it) == PERMISSION_GRANTED }
        when {
            missing.isNotEmpty() -> requestPermissions(missing.toTypedArray(), 1)
            mode == ListeningMode.HYBRID -> {
                hybridArmed = true
                startService(listener)
            }
            else -> startForegroundService(listener)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 1) return
        if (results.isNotEmpty() && results.all { it == PERMISSION_GRANTED }) begin()
        else feedback.text = if (mode == ListeningMode.HYBRID) "Autorise le microphone pour l’écoute hybride."
            else "Autorise le micro et les notifications pour l’écoute permanente."
    }

    private fun review() {
        if (Session.busy) {
            feedback.text = "Termine la commande vocale ou arrête l’écoute."
            return
        }
        val command = parseRequest(field.text.toString())
        if (command == null) {
            feedback.text = "Commande non reconnue. Essaie un exemple."
            return
        }
        if (command.quick) {
            field.text.clear()
            launch(command)
        }
        else if (command is Command.Navigate) {
            PanelRequest.open(this, TurnResult.Review(field.text.toString(), command.reviewMessage(), command))
        }
        else sheet("Confirmer la demande", command.label, listOf(command.confirmLabel("Continuer"))) { launch(command.confirmedByUser()) }
    }

    private fun launch(command: Command) {
        show(Page.HOME)
        if (command is Command.CalendarRequest) agendaUnavailable()?.let { report(it); return }
        if (command.quick) PanelRequest.open(this, command) else execute(command)
    }

    override fun report(message: String) {
        feedback.text = message
    }
}
