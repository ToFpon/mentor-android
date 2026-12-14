package fr.tofpon.mentor

import android.Manifest.permission.RECORD_AUDIO
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

/** Private system-assistant entry. Never downgrade a locked request to an unrestricted turn. */
open class LockedAssistPanel : AssistantPanel()
class LockedVoicePanel : LockedAssistPanel()

/** A transient Android assistant activity. Never requests the draw-over-other-apps permission. */
open class AssistantPanel : CommandActivity() {
    final override var lockedTurn = false
        private set
    private fun permitted() = canListen(lockedTurn)
    private fun permitted(command: Command) = permitted() && (!lockedTurn || command.lockSafe)
    private lateinit var status: TextView
    private lateinit var receipt: TextView
    private var observing: WakePanel? = null
    private var pendingResult: TurnResult? = null
    private var submitted: Command? = null
    private var reported = false
    private var pendingLaunch: Command? = null
    private val openTarget = Runnable {
        val command = pendingLaunch
        pendingLaunch = null
        if (command != null && resumed && !isFinishing && permitted(command)) execute(command)
        else finish()
    }
    private lateinit var entry: EditText
    private lateinit var accept: Button
    private var request: SingleRequest? = null
    private var firstResume = true
    private var resumed = false
    private val dismiss = Runnable { if (!isFinishing) finish() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockedTurn = locked() && intent.action == Intent.ACTION_ASSIST && lockDemandEnabled()
        if (savedInstanceState != null || !permitted() || (this is LockedAssistPanel && !lockedTurn)) {
            finish()
            return
        }
        if (lockedTurn) {
            setShowWhenLocked(true)
            if (this is LockedAssistPanel) MentorVoiceService.lockStatus = "Panneau créé"
        }
        pendingResult = PanelRequest.take(intent)
        if (intent.action != Intent.ACTION_ASSIST && intent.action != WakePanel.ACTION && pendingResult == null) {
            finish()
            return
        }
        window.setGravity(Gravity.BOTTOM)
        window.setDimAmount(.22f)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setFinishOnTouchOutside(true)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                setColor(0xff191329.toInt())
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), 0xff594177.toInt())
            }
            setPadding(dp(18), dp(12), dp(18), dp(16))
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "Mentor"
            setTextColor(0xffceb7ff.toInt())
            textSize = 18f
        }, LinearLayout.LayoutParams(0,-2,1f))
        header.addView(ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(0xffdfceff.toInt())
            contentDescription = "Fermer"
            background = rounded(0xff302442, 24)
            setOnClickListener { finish() }
        }, dp(48),dp(48))
        sheet.addView(header,-1,-2)
        sheet.addView(VoiceOrb(this),-1,dp(132))
        status = TextView(this).apply {
            text = "Préparation…"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 19f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0,0,0,dp(10))
        }
        sheet.addView(status,-1,-2)
        receipt = TextView(this).apply {
            visibility = View.GONE
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(0xffeadfff.toInt())
            background = rounded(0xff352451, 20)
            setPadding(dp(16),dp(20),dp(16),dp(20))
        }
        // Keep the result above the orb, clear of the system toast at the bottom.
        sheet.addView(receipt,1,LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(10) })
        entry = EditText(this).apply {
            visibility = View.GONE
            setTextColor(Color.WHITE)
            maxLines = 3
            background = rounded(0xff302442, 18)
            setPadding(dp(16),dp(12),dp(16),dp(12))
        }
        sheet.addView(entry,-1,-2)
        accept = Button(this).apply {
            visibility = View.GONE
            text = "Envoyer"
            pill()
            setOnClickListener { reviewEdit() }
        }
        sheet.addView(accept, LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(12) })
        setContentView(ScrollView(this).apply {
            setPadding(dp(12),dp(8),dp(12),dp(16))
            addView(sheet)
        })
        window.setLayout(minOf(resources.displayMetrics.widthPixels,dp(520)), -2)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A second assistant gesture can reuse a still-visible receipt.
        if (intent.action == Intent.ACTION_ASSIST && submitted != null) {
            finish()
            startActivity(Intent(this, AssistantPanel::class.java).setAction(Intent.ACTION_ASSIST))
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (isFinishing) return
        if (submitted != null || entry.visibility == View.VISIBLE) Session.panelVisible = true
        if (reported) scheduleDismiss()
        if (!firstResume) return
        firstResume = false
        if (intent.action == WakePanel.ACTION) {
            val panel = WakePanel.claim(intent)
            if (panel == null || !canListen()) { finish(); return }
            // The service still owns the mic until it hands us the final result.
            observing = panel
            panel.attach({ status.text = it }) { result ->
                observing = null
                if (!resumed || isFinishing || !canListen()) finish()
                else {
                    Session.panelVisible = true
                    display(result)
                }
            }
            return
        }
        pendingResult?.let { result ->
            pendingResult = null
            Session.panelVisible = true
            status.post {
                if (resumed && !isFinishing && canListen()) display(result) else finish()
            }
            return
        }
        if (this is LockedAssistPanel) MentorVoiceService.lockStatus = "Panneau au premier plan"
        if (lockedTurn && checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED) {
            report("Autorise d’abord le micro dans Mentor, téléphone déverrouillé.")
        } else if (lockedTurn && this !is TilePanel && this !is LockedVoicePanel) {
            // ACTION_ASSIST is exported. Require a real tap before using the microphone over keyguard.
            val origin = if (this is LockedAssistPanel) MentorVoiceService.lockSource else "Appel externe"
            status.text = "Écran verrouillé · Réveil, minuteur ou torche\n$origin"
            accept.text = "Parler à Mentor"
            accept.filterTouchesWhenObscured = true
            accept.visibility = View.VISIBLE
            accept.setOnClickListener {
                status.removeCallbacks(dismiss)
                accept.visibility = View.GONE
                listen()
            }
            status.postDelayed(dismiss, 12000)
        } else if (checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) listen()
        else {
            requestPermissions(arrayOf(RECORD_AUDIO), 1)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 1 || isFinishing) return
        if (results.firstOrNull() == PERMISSION_GRANTED) {
            if (resumed) listen() else firstResume = true
        } else report("Autorise le microphone pour parler à Mentor.")
    }

    private fun listen() {
        if (!permitted() || !resumed) { finish(); return }
        Session.panelVisible = true
        Session.results.cancel()
        status.text = "Préparation de la dictée Android…"
        val turn = SingleRequest(applicationContext, lockedTurn) { message ->
            runOnUiThread { if (request != null) status.text = message }
        }
        request = turn
        Thread {
            val result = runCatching { turn.run() }
            runOnUiThread {
                if (request !== turn || isFinishing || isDestroyed) return@runOnUiThread
                request = null
                if (!permitted()) { finish(); return@runOnUiThread }
                display(result.getOrNull())
            }
        }.start()
    }

    private fun display(outcome: TurnResult?) {
        when (outcome) {
            is TurnResult.Accepted -> submit(outcome.command)
            is TurnResult.Review -> {
                if (lockedTurn) {
                    val safe = Commands.parse(outcome.text)?.takeIf { it.lockSafe }
                        ?: return report("Déverrouille le téléphone et répète ta demande.")
                    status.text = safe.label
                    accept.text = "Confirmer"
                    accept.visibility = View.VISIBLE
                    accept.filterTouchesWhenObscured = true
                    accept.setOnClickListener { submit(safe) }
                    status.postDelayed(dismiss, 12000)
                    return
                }
                status.text = outcome.message
                entry.setText(outcome.text)
                entry.visibility = View.VISIBLE
                accept.visibility = View.VISIBLE
                val command = Commands.parse(outcome.text)
                if (command != null) {
                    status.text = "${outcome.message}\n${command.label}"
                    accept.text = "Confirmer"
                    accept.setOnClickListener {
                        if (entry.text.toString() == outcome.text) submit(command)
                        else reviewEdit()
                    }
                }
            }
            is TurnResult.Unavailable -> report(outcome.message)
            TurnResult.Cancelled -> finish()
            null -> report("Écoute indisponible. Réessaie dans Mentor.")
        }
    }

    private fun reviewEdit() {
        val command = Commands.parse(entry.text.toString())
        if (command == null) status.text = "Commande non reconnue. Corrige le texte."
        else if (command.quick && quickEnabled()) submit(command)
        else sheet("Confirmer la demande", command.label, listOf("Confirmer")) { submit(command) }
    }

    internal fun submit(command: Command) {
        if (receipt.visibility == View.VISIBLE || isFinishing) return
        if (!permitted(command) || (lockedTurn && !resumed)) {
            report("Déverrouille le téléphone et répète ta demande.")
            return
        }
        if (lockedTurn && command is Command.Torch &&
            checkSelfPermission(android.Manifest.permission.CAMERA) != PERMISSION_GRANTED) {
            report("Autorise d’abord la caméra dans Mentor pour utiliser la torche.")
            return
        }
        status.removeCallbacks(dismiss)
        entry.visibility = View.GONE
        accept.visibility = View.GONE
        submitted = command
        val description = command.panelText()
        receipt.text = android.text.SpannableString(description).apply {
            val split = description.indexOf('\n')
            if (split > 0) {
                setSpan(android.text.style.RelativeSizeSpan(1.38f), 0, split, 0)
                setSpan(android.text.style.ForegroundColorSpan(0xffcfb7ff.toInt()), split + 1, length, 0)
            }
        }
        receipt.visibility = View.VISIBLE
        if (receipt.isAttachedToWindow && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            receipt.measure(View.MeasureSpec.makeMeasureSpec((receipt.parent as View).width - dp(36),
                View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            val height = receipt.measuredHeight
            android.animation.ValueAnimator.ofInt(0, height).apply {
                duration = 240
                addUpdateListener {
                    receipt.alpha = it.animatedFraction
                    receipt.layoutParams = receipt.layoutParams.apply {
                        this.height = if (it.animatedFraction >= 1f) -2 else it.animatedValue as Int
                    }
                }
                start()
            }
        }
        status.text = "En cours…"
        val clock = command is Command.Alarm || command is Command.Timer
        if (clock || command is Command.Search) {
            status.text = if (clock) "Envoi à Horloge…" else "Ouverture du navigateur…"
            pendingLaunch = command
            status.postDelayed(openTarget, if (clock) 500L else 900L)
        } else execute(command)
    }

    override fun report(message: String) {
        val command = submitted
        status.text = message.removeSuffix(" · ${command?.label}")
        reported = true
        if (resumed || !isClock()) scheduleDismiss()
    }

    private fun isClock() = submitted is Command.Alarm || submitted is Command.Timer

    private fun scheduleDismiss() {
        status.removeCallbacks(dismiss)
        status.postDelayed(dismiss, if (isClock()) 8000L else 3300L)
    }

    override fun onPause() {
        resumed = false
        if (isClock() && ::status.isInitialized) status.removeCallbacks(dismiss)
        val recording = request != null || observing != null
        observing?.cancel()
        observing = null
        request?.cancel()
        request = null
        Session.panelVisible = false
        if (lockedTurn || recording || pendingLaunch != null) {
            if (::status.isInitialized) status.removeCallbacks(openTarget)
            pendingLaunch = null
            finish()
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (::status.isInitialized) {
            status.removeCallbacks(dismiss)
            status.removeCallbacks(openTarget)
        }
        super.onDestroy()
    }
}
