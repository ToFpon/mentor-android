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
        const val REQUEST_ASSISTANT = 42
        const val ASSISTANT_PATH = "Paramètres → Applications → Applications par défaut → Application d’assistance numérique → Mentor"
    }
    private lateinit var assistant: Button
    private var awaitingPermission: Command? = null
    private var shortcut = false
    private var pendingToken: String? = null
    private val prefs by lazy { getSharedPreferences("prefs", MODE_PRIVATE) }
    private val mint = 0xff89edd8.toInt()
    private val muted = 0xffb1bcd4.toInt()
    private val ink = 0xff101728.toInt()
    private lateinit var spoken: CheckBox
    private lateinit var toggle: Button
    private lateinit var state: TextView
    private lateinit var field: EditText
    private lateinit var feedback: TextView
    private lateinit var orb: View
    private val choices = mutableListOf<Button>()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun panel(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(20).toFloat()
        setColor(color)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(18), dp(22), dp(30))
            isFocusableInTouchMode = true
            requestFocus()
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(ink)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
            addView(column)
        })

        fun label(value: String, size: Float, color: Int = muted) = TextView(this).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(color)
            setPadding(0, dp(7), 0, dp(7))
            column.addView(this)
        }
        fun button(value: String, action: () -> Unit) = Button(this).apply {
            text = value
            isAllCaps = false
            background = panel(mint)
            setTextColor(ink)
            setOnClickListener { action() }
        }
        label("MENTOR", 16f, mint).letterSpacing = .24f
        orb = object : View(this) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                val r = width / 2f
                val phase = SystemClock.uptimeMillis() / 500.0
                paint.shader = RadialGradient(r*.72f, r*.64f, r*1.35f,
                    intArrayOf(mint, 0xff527fd8.toInt(), 0xff372e68.toInt()), null, Shader.TileMode.CLAMP)
                canvas.drawCircle(r, r, r*.88f, paint)
                paint.shader = null
                paint.color = Color.WHITE
                paint.strokeWidth = r*.064f
                paint.strokeCap = Paint.Cap.ROUND
                for (i in -4..4) {
                    val wave = if (Session.running) kotlin.math.sin(phase*3+i).toFloat() else 0f
                    val h = r*(.34f-.065f*kotlin.math.abs(i))*(1f+.5f*wave)
                    val x = r + i*r*.13f
                    canvas.drawLine(x, r-h, x, r+h, paint)
                }
                if (Session.running) postInvalidateDelayed(50)
            }
        }
        column.addView(orb, dp(152), dp(152))
        state = label("", 21f, Color.WHITE)
        toggle = button("") {
            if (Session.running) stopService(Intent(this, ListeningService::class.java))
            else begin()
        }
        column.addView(toggle, -1, dp(52))
        label("Mot d’activation", 14f)
        val row = LinearLayout(this)
        column.addView(row, -1, -2)
        for (name in listOf("Mentor", "Lola", "Athéna")) {
            val choice = button(name) {
                prefs.edit().putString("name", name).apply()
                render()
            }
            choices.add(choice)
            row.addView(choice, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(dp(2), 0, dp(2), 0)
            })
        }
        spoken = CheckBox(this).apply {
            text = "Réponses et confirmation vocales"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("spoken", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("spoken", checked).apply() }
        }
        column.addView(spoken)
        label("Dis « Lola, minuteur de cinq minutes » avec le nom choisi, ou attends le bip après le nom.\nL’écoute se coupe au verrouillage.", 14f)
        field = EditText(this).apply {
            id = android.R.id.edit
            hint = "Écris ou dicte une commande"
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = panel(0xff202d48.toInt())
            maxLines = 4
        }
        column.addView(field, -1, -2)
        feedback = label("", 15f, mint)
        column.addView(button("Vérifier la commande") { review() }, -1, dp(50))
        assistant = button("Assistant par défaut") { assistantOptions() }.apply {
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x4489edd8), panel(0xff202d48.toInt()), null)
            setTextColor(mint)
        }
        column.addView(assistant, -1, dp(52))
        label("Exemples · touche pour essayer", 14f)
        for (example in listOf("Alarme à sept heures et demie", "Minuteur de cinq minutes",
                "Recherche recette de crêpes", "Rendez-vous dentiste demain à 14h",
                "Météo à Lyon demain", "Allume la lampe torche", "Éteins la lampe torche",
                "Mets le volume à cinquante pour cent", "Ouvre Horloge", "Appelle Paul",
                "Itinéraire vers Nantes")) {
            val sample = button(example) { field.setText(example); feedback.text = "" }
            sample.background = panel(ink)
            sample.setTextColor(mint)
            column.addView(sample, -1, dp(48))
        }
    }

    private val roles by lazy { getSystemService(RoleManager::class.java) }

    private fun isAssistant() = roles?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true

    private fun assistantOptions(settingsOnly: Boolean = false) {
        val held = isAssistant()
        val canRequest = !settingsOnly && !held && roles?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true
        val message = when {
            held -> "Mentor est déjà ton assistant par défaut."
            canRequest -> "Choisis Mentor dans la fenêtre Android ou passe par les paramètres."
            else -> "Mentor n’est pas défini comme assistant. Tu peux le choisir dans les paramètres."
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Assistant par défaut")
            .setMessage("$message\n\n$ASSISTANT_PATH")
            .setNegativeButton("Fermer", null)
            .setNeutralButton("Paramètres") { _, _ -> openDefaults() }
        if (canRequest) {
            dialog.setPositiveButton("Choisir") { _, _ ->
                // Android's role controller needs a caller to return the decision to.
                if (!tryLaunch { startActivityForResult(roles!!.createRequestRoleIntent(
                        RoleManager.ROLE_ASSISTANT), REQUEST_ASSISTANT) }) {
                    assistantOptions(settingsOnly = true)
                }
            }
        }
        dialog.show()
    }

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

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ASSISTANT && resultCode != RESULT_OK && !isAssistant()) {
            assistantOptions(settingsOnly = true)
        }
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
        orb.alpha = if (Session.running) 1f else .55f
        orb.invalidate()
        for (choice in choices) {
            val selected = choice.text == prefs.getString("name", "Mentor")
            choice.isEnabled = !Session.running
            choice.background = panel(if (selected) mint else 0xff202d48.toInt())
            choice.setTextColor(if (selected) ink else muted)
        }
        Session.heard?.let {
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
            feedback.text = "Commande non reconnue. Essaie un exemple ci-dessous."
            return
        }
        android.app.AlertDialog.Builder(this).setTitle("Confirmer la demande")
            .setMessage(command.label).setNegativeButton("Annuler", null)
            .setPositiveButton("Continuer") { _, _ ->
                launch(command)
            }.show()
    }

    private fun launch(command: Command) {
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
