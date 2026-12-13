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

/** A transient Android assistant activity. Never requests the draw-over-other-apps permission. */
class AssistantPanel : CommandActivity() {
    private lateinit var status: TextView
    private lateinit var receipt: TextView
    private var toSubmit: Command? = null
    private var submitted: Command? = null
    private var reported = false
    private var pendingLaunch: Command? = null
    private val openTarget = Runnable {
        val command = pendingLaunch
        pendingLaunch = null
        if (command != null && resumed && !isFinishing && canListen()) execute(command)
        else finish()
    }
    private lateinit var entry: EditText
    private lateinit var accept: Button
    private var request: SingleRequest? = null
    private var device: DeviceSpeech? = null
    private var firstResume = true
    private var resumed = false
    private val dismiss = Runnable { if (!isFinishing) finish() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || !canListen()) {
            finish()
            return
        }
        toSubmit = PanelRequest.take(intent)
        if (intent.action != Intent.ACTION_ASSIST && toSubmit == null) {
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
            setOnClickListener {
                val command = Commands.parse(entry.text.toString())
                if (command == null) status.text = "Commande non reconnue. Corrige le texte."
                else if (command.quick && quickEnabled()) submit(command)
                else sheet("Confirmer la demande", command.label, listOf("Confirmer")) { submit(command) }
            }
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
        if (submitted != null) Session.panelVisible = true
        if (reported) scheduleDismiss()
        if (!firstResume) return
        firstResume = false
        toSubmit?.let { command ->
            toSubmit = null
            Session.panelVisible = true
            status.post {
                if (resumed && !isFinishing && canListen()) submit(command) else finish()
            }
            return
        }
        if (checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) listen()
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
        if (!canListen() || !resumed) { finish(); return }
        Session.panelVisible = true
        if (getSharedPreferences("prefs", MODE_PRIVATE).getBoolean("nativeSpeech", false)) {
            status.text = "Préparation de la dictée Android…"
            device = DeviceSpeech(applicationContext, { status.text = it }, { result ->
                device = null
                if (result == null || !resumed || isFinishing || !canListen()) finish()
                else {
                    val command = Commands.parse(result.text)
                    if (command != null && command.quick && quickEnabled() && result.reliable) submit(command)
                    else {
                        status.text = "Dictée Android · ${result.text}"
                        vosk(result)
                    }
                }
            }, {
                device = null
                if (resumed && !isFinishing && canListen()) {
                    status.text = "Dictée Android indisponible · Attends le bip de Vosk"
                    vosk()
                } else finish()
            })
            device?.start()
        } else vosk()
    }

    private fun vosk(dictation: Dictation? = null) {
        val turn = SingleRequest(applicationContext) { message ->
            runOnUiThread { if (request != null) status.text = message }
        }
        request = turn
        Thread {
            val result = runCatching { turn.run(dictation) }
            runOnUiThread {
                if (request !== turn || isFinishing || isDestroyed) return@runOnUiThread
                request = null
                if (!canListen()) { finish(); return@runOnUiThread }
                when (val outcome = result.getOrNull()) {
                    is TurnResult.Accepted -> submit(outcome.command)
                    is TurnResult.Review -> {
                        status.text = outcome.message
                        entry.setText(outcome.text)
                        entry.visibility = View.VISIBLE
                        accept.visibility = View.VISIBLE
                    }
                    TurnResult.Cancelled -> finish()
                    null -> report("Écoute indisponible. Réessaie dans Mentor.")
                }
            }
        }.start()
    }

    internal fun submit(command: Command) {
        if (receipt.visibility == View.VISIBLE || isFinishing) return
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
        val recording = request != null || device != null
        device?.close()
        device = null
        request?.cancel()
        request = null
        Session.panelVisible = false
        if (recording || pendingLaunch != null) {
            status.removeCallbacks(openTarget)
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
