package fr.tofpon.mentor

import android.Manifest.permission.*
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.provider.Settings
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*

class MainActivity : Activity() {
    private companion object {
        const val ASSISTANT_PATH = "Paramètres → Applications → Applications par défaut → Application d’assistance numérique → Mentor"
    }
    private lateinit var assistant: Button
    private var awaitingPermission: Command? = null
    private var shortcut = false
    private var pendingToken: String? = null
    private val prefs by lazy { getSharedPreferences("prefs", MODE_PRIVATE) }
    private val lavender = 0xffc7acff.toInt()
    private val muted = 0xffb7afca.toInt()
    private val ink = 0xff100d1c.toInt()
    private val surface = 0xff211b32.toInt()
    private val light = 0xfff8f5ff.toInt()
    private lateinit var spoken: Switch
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
        android.content.res.ColorStateList.valueOf(0x33e2cfff), base, null)

    private fun icon(resource: Int, color: Int) = getDrawable(resource)!!.mutate().apply {
        setTint(color)
        setBounds(0, 0, dp(22), dp(22))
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
        addView(orb, -1, dp(282))
        state = label("", 27f, light, true).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        hint = label("", 15f, muted, true)
        gap(20, 1f)
        toggle = button("") {
            if (Session.running) stopService(Intent(this@MainActivity, ListeningService::class.java))
            else begin()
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
            background = panel(surface, 26).apply { setStroke(dp(1),0xff403454.toInt()) }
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
            setOnEditorActionListener { _, _, _ -> review(); true }
        }
        input.addView(field, LinearLayout.LayoutParams(0,dp(48),1f))
        input.addView(iconButton(R.drawable.ic_arrow,"Vérifier la commande") { review() }.apply {
            background = ripple(panel(0xff493570.toInt(),24))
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
        spoken = Switch(context).apply {
            text = "Réponses et confirmation vocales"
            textSize = 16f
            setTextColor(light)
            switchPadding = dp(12)
            minHeight = dp(56)
            isChecked = prefs.getBoolean("spoken",true)
            setOnCheckedChangeListener { _, value -> prefs.edit().putBoolean("spoken",value).apply() }
        }
        addView(spoken,-1,-2)
        preferencesHint = label("",15f)
        gap(24)
        label("Assistant Android",19f,light)
        gap(8)
        assistant = button("Assistant par défaut") { openDefaults() }.apply {
            setTextColor(lavender)
            setCompoundDrawablesRelative(null,null,icon(R.drawable.ic_arrow,lavender),null)
        }
        addView(assistant,-1,-2)
        gap(8)
        label("Choisis Mentor dans les applications par défaut pour utiliser le raccourci de ton téléphone.",15f)
        gap(20)
        label("Confidentialité",19f,light)
        label("La reconnaissance vocale reste sur ton téléphone. L’écoute se coupe au verrouillage.",15f)
    }

    private fun buildExamples() = with(page("Exemples")) {
        gap(16)
        label("Touche une phrase pour la modifier ou la vérifier avant de la lancer.",15f)
        val examples = linkedMapOf(
            "Horloge et agenda" to listOf("Alarme à sept heures et demie", "Réveil à six heures quinze",
                "Minuteur de cinq minutes", "Rendez-vous dentiste demain à 14h"),
            "Téléphone" to listOf("Allume la lampe torche", "Éteins la lampe torche",
                "Mets le volume à cinquante pour cent", "Ouvre Horloge", "Appelle Paul"),
            "Recherche et trajets" to listOf("Recherche recette de crêpes", "Météo à Lyon demain", "Itinéraire vers Nantes")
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
        outState.putInt("page", screens.displayedChild)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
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

    private fun openDefaults() {
        for (action in listOf(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)) {
            if (tryLaunch { startActivity(Intent(action)) }) return
        }
        AlertDialog.Builder(this).setTitle("Ouvre les paramètres du téléphone")
            .setMessage(ASSISTANT_PATH).setPositiveButton("Compris", null).show()
    }

    private fun receive(request: Intent) {
        shortcut = request.action == Intent.ACTION_ASSIST
        pendingToken = request.getStringExtra("confirmed")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onResume() {
        super.onResume()
        assistant.text = if (isAssistant()) "Assistant par défaut · Mentor" else "Assistant par défaut"
        Session.launch = ::launch
        if (shortcut) {
            show(Page.HOME)
            shortcut = false
            if (Session.running && !Session.busy) Session.shortcutUntil = SystemClock.elapsedRealtime() + 3000
            else if (!Session.running) feedback.text = "Active l’écoute pour parler à Mentor."
        }
        pendingToken?.let { token ->
            pendingToken = null
            Session.takeConfirmed?.invoke(token)?.let { launch(it) }
        }
    }

    override fun onPause() {
        Session.launch = null
        super.onPause()
    }

    override fun onStart() {
        super.onStart()
        Session.render = ::render
        render()
    }

    override fun onStop() {
        Session.render = null
        super.onStop()
    }

    private fun render() {
        spoken.isEnabled = !Session.running
        state.text = Session.status
        toggle.text = if (Session.running) "Arrêter l’écoute" else "Activer l’écoute"
        val name = prefs.getString("name", "Mentor")
        hint.text = when {
            !Session.running -> "Mot d’activation · $name"
            Session.busy -> "Confirmation vocale"
            else -> "L’écoute se coupe au verrouillage"
        }
        preferencesHint.text = if (Session.running) "Arrête l’écoute sur l’accueil pour modifier ces réglages."
            else "Après le bip, dis « oui » pour confirmer ou « annule » pour abandonner."
        val foreground = if (Session.running) lavender else ink
        toggle.setTextColor(foreground)
        toggle.background = ripple(panel(if (Session.running) 0xff35244e.toInt() else lavender, 32))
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
        Session.heard?.let {
            show(Page.HOME)
            field.setText(it)
            feedback.text = "Vérifie ce que j’ai entendu."
            Session.heard = null
        }
    }

    private fun begin() {
        val missing = mutableListOf(RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) missing.add(POST_NOTIFICATIONS)
        missing.removeAll { checkSelfPermission(it) == PERMISSION_GRANTED }
        if (missing.isEmpty()) startForegroundService(Intent(this, ListeningService::class.java))
        else requestPermissions(missing.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 2) {
            val command = awaitingPermission
            awaitingPermission = null
            if (command != null && results.firstOrNull() == PERMISSION_GRANTED) launch(command)
            else feedback.text = "Action annulée. Autorisation manquante."
            return
        }
        if (results.isNotEmpty() && results.all { it == PERMISSION_GRANTED }) begin()
        else feedback.text = "Autorise le micro et les notifications pour activer l’écoute. La saisie reste disponible."
    }

    private fun review() {
        if (Session.busy) {
            feedback.text = "Termine la confirmation vocale ou arrête l’écoute."
            return
        }
        val command = Commands.parse(field.text.toString())
        if (command == null) {
            feedback.text = "Commande non reconnue. Essaie un exemple."
            return
        }
        android.app.AlertDialog.Builder(this).setTitle("Confirmer la demande")
            .setMessage(command.label).setNegativeButton("Annuler", null)
            .setPositiveButton("Continuer") { _, _ ->
                launch(command)
            }.show()
    }

    private fun launch(command: Command) {
        show(Page.HOME)
        val permission = when (command) {
            is Command.Torch -> CAMERA
            is Command.Dial -> READ_CONTACTS
            else -> null
        }
        if (permission != null && checkSelfPermission(permission) != PERMISSION_GRANTED) {
            awaitingPermission = command
            requestPermissions(arrayOf(permission), 2)
            return
        }
        try {
            perform(command) { feedback.text = it }
        } catch (_: android.content.ActivityNotFoundException) {
            feedback.text = "Aucune application compatible installée."
        } catch (_: SecurityException) {
            feedback.text = "Android a refusé cette action."
        } catch (_: android.hardware.camera2.CameraAccessException) {
            feedback.text = "Caméra déjà utilisée ou inaccessible."
        } catch (_: IllegalArgumentException) {
            feedback.text = "Fonction indisponible sur cet appareil."
        }
    }
}
