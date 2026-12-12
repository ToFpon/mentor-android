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
    private lateinit var entry: EditText
    private lateinit var accept: Button
    private var request: SingleRequest? = null
    private var firstResume = true
    private var resumed = false
    private val dismiss = Runnable { if (!isFinishing) finish() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action != Intent.ACTION_ASSIST || savedInstanceState != null || !canListen()) {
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
            setImageResource(R.drawable.ic_stop)
            contentDescription = "Fermer"
            setBackgroundColor(Color.TRANSPARENT)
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
        entry = EditText(this).apply {
            visibility = View.GONE
            setTextColor(Color.WHITE)
            maxLines = 3
        }
        sheet.addView(entry,-1,-2)
        accept = Button(this).apply {
            visibility = View.GONE
            text = "Vérifier"
            isAllCaps = false
            setOnClickListener {
                val command = Commands.parse(entry.text.toString())
                if (command == null) status.text = "Commande non reconnue. Corrige le texte."
                else android.app.AlertDialog.Builder(this@AssistantPanel)
                    .setMessage(command.label).setNegativeButton("Annuler") { _, _ -> finish() }
                    .setPositiveButton("Confirmer") { _, _ -> submit(command) }.show()
            }
        }
        sheet.addView(accept,-1,-2)
        setContentView(ScrollView(this).apply {
            setPadding(dp(12),dp(8),dp(12),dp(16))
            addView(sheet)
        })
        window.setLayout(minOf(resources.displayMetrics.widthPixels,dp(520)), -2)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (isFinishing || !firstResume) return
        firstResume = false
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
        val turn = SingleRequest(applicationContext) { message ->
            runOnUiThread { if (request != null) status.text = message }
        }
        request = turn
        Thread {
            val result = runCatching { turn.run() }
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

    private fun submit(command: Command) {
        entry.visibility = View.GONE
        accept.visibility = View.GONE
        status.text = command.label
        execute(command)
    }

    override fun report(message: String) {
        status.text = message
        status.postDelayed(dismiss, 1400)
    }

    override fun onPause() {
        resumed = false
        val recording = request != null
        request?.cancel()
        request = null
        Session.panelVisible = false
        if (recording) finish()
        super.onPause()
    }

    override fun onDestroy() {
        if (::status.isInitialized) status.removeCallbacks(dismiss)
        super.onDestroy()
    }
}
