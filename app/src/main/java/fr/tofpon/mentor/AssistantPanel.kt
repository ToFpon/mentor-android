package fr.tofpon.mentor

import android.Manifest.permission.RECORD_AUDIO
import android.Manifest.permission.CALL_PHONE
import android.Manifest.permission.READ_CONTACTS
import android.app.KeyguardManager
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
    private fun permitted(command: Command) = permitted() && (!lockedTurn || command.lockSafe ||
        (command is Command.Weather && !locked()))
    private lateinit var status: TextView
    private lateinit var receipt: LinearLayout
    private lateinit var wave: VoiceRibbon
    private var sent: TextView? = null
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
        Palette.load(this)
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
            setPadding(dp(18), dp(10), dp(18), dp(18))
        }
        sheet.addView(View(this).apply { background = rounded(tint(0xbde2c6ff), 3) }, dp(40), dp(4))
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_glass_mark)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(tint(0xffab8bff),tint(0xff7432ac))).apply { shape = GradientDrawable.OVAL }
        }, dp(34), dp(34))
        val name = getSharedPreferences("prefs", MODE_PRIVATE).getString("name", "Mentor")
        header.addView(TextView(this).apply {
            text = name
            setTextColor(Color.WHITE)
            textSize = 21f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(10),0,0,0)
        }, LinearLayout.LayoutParams(0,-2,1f))
        header.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_glass_close)
            colorFilter = Palette.filter()
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0,0,0,0)
            contentDescription = "Fermer"
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(tint(0x33ffffff)), null, rounded(tint(0xffffffff),24))
            setOnClickListener { finish() }
        }, dp(48),dp(48))
        sheet.addView(header,-1,-2)
        receipt = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
        }
        sheet.addView(receipt,-1,-2)
        wave = VoiceRibbon(this)
        sheet.addView(wave,-1,dp(82))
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
            background = rounded(tint(0xff302442), 18)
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
            addView(sheet)
        })
        window.violetGlass(sheet)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A second assistant gesture can reuse a still-visible receipt.
        if (intent.action == Intent.ACTION_ASSIST && submitted != null) {
            finish()
            startActivity(Intent(this, AssistantPanel::class.java).setAction(Intent.ACTION_ASSIST))
        }
    }

    private var awaitingCall: CallTarget? = null
    private var callPermissionReturned = false

    private fun callAllowed() = resumed && !lockedTurn && !isFinishing && !isDestroyed &&
        canListen() && ListeningMode.read(this) == ListeningMode.DEMAND

    internal fun handleDemandCall(command: Command.Dial, matches: List<CallTarget>?) {
        if (command !== submitted || !callAllowed()) return finish()
        if (matches == null) return report("Accès aux contacts indisponible.")
        if (matches.isEmpty()) return report("Aucun numéro pour « ${command.name} ». Répète le nom complet.")
        if (command.canSkipChoice(matches)) return startCall(matches.single())
        sheet("Qui appeler ?", "Vérifie le nom et le numéro.", matches.map { it.label },
            onCancel = { finish() }) { startCall(matches[it]) }
    }

    private fun startCall(target: CallTarget) {
        if (!callAllowed()) return finish()
        if (target.ordinary != null && checkSelfPermission(CALL_PHONE) != PERMISSION_GRANTED) {
            awaitingCall = target
            requestPermissions(arrayOf(CALL_PHONE), 3)
        } else launchCall(target)
    }

    private fun resumeCall() {
        if (!callPermissionReturned || !resumed) return
        callPermissionReturned = false
        val target = awaitingCall ?: return
        awaitingCall = null
        launchCall(target)
    }

    private fun launchCall(target: CallTarget) {
        if (!callAllowed() || checkSelfPermission(READ_CONTACTS) != PERMISSION_GRANTED) return finish()
        val intent = target.intent(checkSelfPermission(CALL_PHONE) == PERMISSION_GRANTED)
        try {
            startActivity(intent)
            report(if (intent.action == Intent.ACTION_CALL) "Appel en cours…" else "À toi de lancer l’appel.")
        } catch (_: SecurityException) {
            report("Android a refusé l’appel.")
        } catch (_: android.content.ActivityNotFoundException) {
            report("Application Téléphone indisponible.")
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (isFinishing) return
        if (waitingForCalendar) {
            waitingForCalendar = false
            if (canListen()) board?.load() else finish()
            return
        }
        if (callPermissionReturned) return resumeCall()
        if (unlockSucceeded) {
            openWeatherAfterUnlock()
            return
        }
        if (submitted != null || entry.visibility == View.VISIBLE) Session.panelVisible = true
        if (reported) scheduleDismiss()
        if (!firstResume) return
        firstResume = false
        if (intent.action == WakePanel.ACTION) {
            val panel = WakePanel.claim(intent)
            if (panel == null || !canListen()) { finish(); return }
            // The service still owns the mic until it hands us the final result.
            observing = panel
            panel.attach(::showStatus) { result ->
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
            status.text = "Écran verrouillé · Réveil, minuteur, torche ou météo\n$origin"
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
        if (code == 4 && board != null) {
            waitingForCalendar = true
            if (resumed) {
                waitingForCalendar = false
                if (canListen()) board?.load() else finish()
            }
            return
        }
        if (code == 3 && awaitingCall != null) {
            if (results.isEmpty() || !canListen()) return finish()
            callPermissionReturned = true
            return resumeCall()
        }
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
            runOnUiThread { if (request != null) showStatus(message) }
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
                if (lockedTurn) return report("Déverrouille le téléphone et répète ta demande.")
                status.text = outcome.message
                entry.setText(outcome.text)
                entry.visibility = View.VISIBLE
                accept.visibility = View.VISIBLE
                val command = outcome.command ?: parseRequest(outcome.text)
                if (command is Command.Navigate) return reviewAddress(command)
                if (command != null) {
                    status.text = "${outcome.message}\n${command.label}"
                    accept.text = command.confirmLabel("Confirmer")
                    accept.setOnClickListener {
                        if (entry.text.toString() == outcome.text) submit(command.confirmedByUser())
                        else reviewEdit()
                    }
                }
            }
            is TurnResult.Unavailable -> report(outcome.message)
            TurnResult.Cancelled -> finish()
            null -> report("Écoute indisponible. Réessaie dans Mentor.")
        }
    }

    private fun reviewAddress(command: Command.Navigate) {
        status.text = command.reviewMessage()
        entry.setText(command.place)
        entry.setSelection(entry.length())
        accept.text = "Confirmer l’adresse"
        accept.filterTouchesWhenObscured = true
        accept.setOnClickListener {
            val place = entry.text.toString().trim()
            if (place.none(Char::isLetterOrDigit)) status.text = "Indique une adresse."
            else submit(Command.Navigate(place))
        }
    }

    private fun reviewEdit() {
        val command = parseRequest(entry.text.toString())
        if (command == null) status.text = "Commande non reconnue. Corrige le texte."
        else if (command.quick) submit(command)
        else if (command is Command.Navigate) reviewAddress(command)
        else sheet("Confirmer la demande", command.label, listOf(command.confirmLabel("Confirmer"))) { submit(command.confirmedByUser()) }
    }

    private fun showStatus(message: String) {
        status.text = if (message == "Je t’écoute · Android") "Je t’écoute…" else message
    }

    private fun bindReceipt(command: Command) {
        val lines = command.panelText().split('\n', limit = 2)
        val clock = command is Command.Alarm || command is Command.Timer
        val card = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = rounded(tint(0x55210f36), 20).apply { setStroke(dp(1), tint(0x45e6cbff)) }
            setPadding(dp(14),dp(14),dp(14),dp(14))
        }
        if (clock) {
            receipt.addView(TextView(this).apply {
                text = "« ${lines.first()} »"
                gravity = Gravity.CENTER
                textSize = 17f
                setTextColor(tint(0xffead5ff))
                setPadding(0,dp(5),0,dp(14))
            }, -1,-2)
            card.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_glass_clock)
                colorFilter = Palette.filter()
            },
                dp(38),dp(38))
        }
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (clock) Gravity.START else Gravity.CENTER
            if (clock) setPadding(dp(14),0,dp(6),0)
        }
        fields.addView(TextView(this).apply {
            text = when (command) {
                is Command.Alarm -> command.time.toString()
                is Command.Timer -> "${command.minutes} min"
                else -> lines.first()
            }
            textSize = if (clock) 32f else 20f
            gravity = if (clock) Gravity.START else Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        lines.getOrNull(1)?.let { detail ->
            fields.addView(TextView(this).apply {
                text = detail
                textSize = 16f
                setTextColor(tint(0xffefe3ff))
            })
        }
        card.addView(fields, LinearLayout.LayoutParams(0,-2,1f))
        if (clock) {
            sent = TextView(this).apply {
                text = "✓"
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(tint(0xff361855))
                background = rounded(tint(0xffddbeff), 16)
                visibility = View.INVISIBLE
            }
            card.addView(sent,dp(30),dp(30))
        }
        receipt.addView(card,-1,-2)
        compactRibbon()
    }

    private fun compactRibbon() {
        receipt.setPadding(0,0,0,dp(12))
        // With the receipt above, move the smaller ribbon below the status.
        val parent = wave.parent as LinearLayout
        parent.removeView(wave)
        parent.addView(wave, parent.indexOfChild(status) + 1,
            LinearLayout.LayoutParams(dp(166),dp(36)))
        status.setPadding(0,0,0,0)
    }

    private val widget by lazy { PanelWidgets(this) }
    private var board: BoardView? = null
    private var waitingForCalendar = false
    private var showingWidget = false
    // Keep only this weather request in memory while Android authenticates the user.
    private var weatherToOpen: Command.Weather? = null
    private var unlockSucceeded = false

    private fun openWeatherAfterUnlock() {
        val weather = weatherToOpen ?: return
        if (!resumed) return
        weatherToOpen = null
        unlockSucceeded = false
        if (isFinishing || isDestroyed || !permitted(weather)) return finish()
        submit(weather)
    }

    private fun unlockForWeather(weather: Command.Weather) {
        weatherToOpen = weather
        Session.panelVisible = false
        accept.visibility = View.GONE
        status.text = "Déverrouille le téléphone pour ouvrir la météo."
        status.removeCallbacks(dismiss)
        status.postDelayed(dismiss, 30000)
        getSystemService(KeyguardManager::class.java)!!.requestDismissKeyguard(this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    unlockSucceeded = true
                    openWeatherAfterUnlock()
                }
                override fun onDismissCancelled() = finish()
                override fun onDismissError() = finish()
            })
    }

    internal fun submit(command: Command) {
        if (receipt.visibility == View.VISIBLE || isFinishing || weatherToOpen != null) return
        if (lockedTurn && resumed && command is Command.Weather && permitted() && locked()) {
            unlockForWeather(command)
            return
        }
        if (!permitted(command) || (lockedTurn && !resumed)) {
            if (command is Command.CalendarRequest) agendaUnavailable()?.let { report(it); return }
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
        if (command is Command.AddNote) {
            Notes(this).save(command.body)
            return submit(Command.Board("notes"))
        }
        val spec = if (command is Command.Widget || command is Command.Weather) widget.settingsFor(command) else null
        val hosted = spec?.let { widget.open(command, lockedTurn) }
        if (hosted == null && command is Command.Widget) {
            report("Widget indisponible ou désactivé. Vérifie Mes widgets dans les préférences.")
            return
        }
        if (command is Command.Board) {
            val settings = Boards(this).all().find { it.id == command.id } ?: return finish()
            val view = BoardView(this, settings.copy(days = command.days ?: settings.days), widget) {
                resumed && !lockedTurn && !isFinishing && !isDestroyed && canListen()
            }
            board = view
            receipt.addView(view, -1, -2)
            compactRibbon()
            status.visibility = View.GONE
        } else if (hosted == null) bindReceipt(command) else {
            showingWidget = true
            val width = minOf(resources.displayMetrics.widthPixels - dp(60), dp(460))
            val provider = hosted.appWidgetInfo
            val rows = if (spec.rows > 0 || spec.weather) spec.rows else provider.targetCellHeight.coerceIn(0, 6)
            val height = if (rows > 0) maxOf(dp(72), width * rows / 4)
                else maxOf(dp(200), (width * .84f).toInt(), provider.minHeight.coerceAtMost(dp(380)))
            receipt.addView(hosted, -1, height)
            compactRibbon()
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
        board?.let {
            val permission = android.Manifest.permission.READ_CALENDAR
            if (it.needsCalendar && checkSelfPermission(permission) != PERMISSION_GRANTED) {
                waitingForCalendar = true
                requestPermissions(arrayOf(permission), 4)
            } else it.load()
            return
        }
        if (hosted != null) {
            status.visibility = View.GONE
            if (spec.weather) {
                accept.text = "Ouvrir la météo"
                accept.visibility = View.VISIBLE
                accept.setOnClickListener {
                    if (resumed && !isFinishing && permitted(command)) {
                        accept.isEnabled = false
                        openWidgetWeather(hosted.appWidgetInfo.provider.packageName)
                    } else finish()
                }
            }
            if (spec.seconds > 0) status.postDelayed(dismiss, spec.seconds * 1000L)
            return
        }
        status.text = "En cours…"
        val clock = command is Command.Alarm || command is Command.Timer
        if (clock || command is Command.Search || command is Command.Weather) {
            status.text = when {
                clock -> "Envoi à Horloge…"
                command is Command.Weather -> "Ouverture de la météo…"
                else -> "Ouverture du navigateur…"
            }
            pendingLaunch = command
            status.postDelayed(openTarget, if (clock) 500L else 900L)
        } else execute(command)
    }

    override fun report(message: String) {
        val command = submitted
        status.visibility = View.VISIBLE
        status.text = message.removeSuffix(" · ${command?.label}")
        if (message.startsWith("Transmis à Horloge · ")) sent?.visibility = View.VISIBLE
        reported = true
        if (resumed || !isClock()) scheduleDismiss()
    }

    private fun isClock() = submitted is Command.Alarm || submitted is Command.Timer

    private fun scheduleDismiss() {
        status.removeCallbacks(dismiss)
        val command = submitted
        val delay = when {
            command is Command.Schedule && command.kind == Command.Schedule.Kind.DAY -> 30000L
            isClock() || command is Command.Schedule -> 8000L
            else -> 3300L
        }
        status.postDelayed(dismiss, delay)
    }

    override fun onPause() {
        resumed = false
        if (board != null && !waitingForCalendar) {
            board?.close()
            board = null
            finish()
        }
        if (showingWidget) {
            widget.close()
            finish()
        }
        if (isClock() && ::status.isInitialized) status.removeCallbacks(dismiss)
        val recording = request != null || observing != null
        observing?.cancel()
        observing = null
        request?.cancel()
        request = null
        Session.panelVisible = false
        if ((lockedTurn && weatherToOpen == null) || recording || pendingLaunch != null) {
            if (::status.isInitialized) status.removeCallbacks(openTarget)
            pendingLaunch = null
            finish()
        }
        super.onPause()
    }

    override fun onDestroy() {
        board?.close()
        weatherToOpen = null
        if (::status.isInitialized) {
            status.removeCallbacks(dismiss)
            status.removeCallbacks(openTarget)
        }
        super.onDestroy()
    }
}
