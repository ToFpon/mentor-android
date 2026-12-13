package fr.tofpon.mentor

import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.media.*
import android.os.*
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

// All UI state is confined to the main thread. Voice data never goes to disk.
object Session {
    var running = false
    var status = "Micro coupé"
    @Volatile var homeVisible = false
    @Volatile var panelVisible = false
    val recorder = Any()
    var takeResult: ((String) -> TurnResult?)? = null
    var launch: ((TurnResult) -> Unit)? = null
    var busy = false
    var render: (() -> Unit)? = null
}

class ListeningService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var mode: ListeningMode
    private var live: WakePanel? = null

    private fun openWakePanel(): WakePanel {
        val panel = WakePanel()
        main.post {
            if (allowed()) {
                clearHandoff()
                live = panel
                panel.open(this)
            }
        }
        return panel
    }

    internal fun showPartial(text: String) {
        live?.update(text)
    }

    private fun finishWakePanel(panel: WakePanel, result: TurnResult, name: String) {
        main.post {
            if (live === panel) live = null
            if (!allowed()) {
                panel.finish(TurnResult.Cancelled)
                return@post
            }
            if (panel.finish(result)) {
                update("Dis « $name »")
            } else handleResult(result, name)
        }
    }

    private fun handleResult(result: TurnResult, name: String) {
        when (result) {
            is TurnResult.Accepted, is TurnResult.Review -> deliver(result, name)
            is TurnResult.Unavailable -> update(result.message)
            TurnResult.Cancelled -> update("Demande annulée · Dis « $name »")
        }
    }
    private val notices by lazy { getSystemService(NotificationManager::class.java)!! }
    @Volatile private var active = false
    private val expire = Runnable { if (active) update("Délai écoulé · Nouvelle commande possible") }
    private var handoff: PendingIntent? = null

    private fun clearHandoff() {
        if (handoff != null) notices.cancel(2)
        handoff?.cancel()
        handoff = null
        Session.takeResult = null
        main.removeCallbacks(expire)
    }

    private var failure: String? = null

    override fun onBind(intent: Intent?) = null

    private fun notification(message: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE
        val open = handoff ?: PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, javaClass).setAction("STOP"), flags)
        return Notification.Builder(this, "voice")
            .setSmallIcon(R.drawable.orb).setContentTitle("Mentor").setContentText(message)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(Notification.Action.Builder(null, "Arrêter", stop).build()).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        if (intent?.action == "STOP") {
            active = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (active) return START_NOT_STICKY
        mode = ListeningMode.read(this)
        if (mode == ListeningMode.DEMAND) {
            stopSelf()
            return START_NOT_STICKY
        }
        notices.createNotificationChannel(NotificationChannel("voice", "Écoute", NotificationManager.IMPORTANCE_LOW))
        val name = getSharedPreferences("prefs", MODE_PRIVATE).getString("name", "Mentor")!!
        try {
            if (mode == ListeningMode.ALWAYS) startForeground(1, notification("Préparation du modèle français…"))
        } catch (_: SecurityException) {
            failure = "Accès au micro refusé. Relance depuis Mentor."
            stopSelf()
            return START_NOT_STICKY
        }
        active = true
        Session.running = true
        update("Préparation du modèle français…")
        Thread {
            try {
                val model = FrenchModel.get(this)
                if (!active) return@Thread
                listen(model, name)
            } catch (e: Exception) {
                main.post {
                    if (active) {
                        failure = "Écoute interrompue (${e.javaClass.simpleName}). Réessaie depuis Mentor."
                        stopSelf()
                    }
                }
            }
        }.start()
        return START_NOT_STICKY
    }

    private fun update(message: String, busy: Boolean = false) {
        main.post {
            if (active) {
                clearHandoff()
                if (busy) live?.update(message)
                Session.busy = busy
                Session.status = message
                Session.render?.invoke()
                if (mode == ListeningMode.ALWAYS) notices.notify(1, notification(message))
            }
        }
    }

    internal fun pendingNotice(result: TurnResult, open: PendingIntent): Notification {
        notices.createNotificationChannel(NotificationChannel(
            "pending", "Commandes en attente", NotificationManager.IMPORTANCE_HIGH))
        return Notification.Builder(this, "pending")
            .setSmallIcon(R.drawable.orb)
            .setContentTitle("Mentor · Action en attente")
            .setContentText(result.notificationPrompt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(30000)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .build()
    }

    private fun allowed() = active && !Session.panelVisible &&
        mode.acceptsWakeWord(Session.homeVisible) && canListen()

    private fun deliver(result: TurnResult, name: String) {
        main.post {
            if (!allowed()) return@post
            Session.busy = false
            val launch = Session.launch
            if (launch != null) {
                Session.status = "Dis « $name »"
                launch(result)
            } else if (mode == ListeningMode.ALWAYS) {
                // The optional automatic launch and notification share one single-use token.
                val token = java.util.UUID.randomUUID().toString()
                Session.takeResult = { supplied ->
                    if (supplied == token && allowed()) {
                        clearHandoff()
                        update("Dis « $name »")
                        result
                    } else null
                }
                val open = PanelRequest.intent(this, token)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                handoff = PendingIntent.getActivity(this, 2, open,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_CANCEL_CURRENT)
                Session.status = result.notificationPrompt()
                main.postDelayed(expire, 30000)
                val automatic = android.provider.Settings.canDrawOverlays(this)
                val pending = handoff
                main.postDelayed({
                    if (pending != null && pending === handoff && allowed()) {
                        notices.notify(2, pendingNotice(result, pending))
                    }
                }, if (automatic) 1500L else 0L)
                if (automatic) {
                    // Android may still deny a background launch. Keep the notification until consumed.
                    runCatching { startActivity(open) }
                }
            }
            Session.render?.invoke()
            if (mode == ListeningMode.ALWAYS) notices.notify(1, notification(Session.status))
        }
    }

    // A fresh decoder measures the wake word relative to this buffer, even after long silences.
    private fun replay(model: Model, word: String, audio: ShortArray, target: ShortArray): Int {
        try {
            Recognizer(model, 16000f, """["$word", "[unk]"]""").use { decoder ->
                decoder.setWords(true)
                decoder.acceptWaveForm(audio, audio.size)
                val first = JSONObject(decoder.finalResult).optJSONArray("result")?.optJSONObject(0) ?: return 0
                if (first.optString("word") != word || first.optDouble("conf", 0.0) < .75) return 0
                val end = (first.optDouble("end", 0.0) * 16000).toInt()
                if (end !in 1 until audio.size) return 0
                audio.copyInto(target, 0, end, audio.size)
                return audio.size - end
            }
        } finally {
            audio.fill(0)
        }
    }

    @SuppressLint("MissingPermission")
    private fun listen(model: Model, name: String) {
        val word = name.lowercase()
        val rate = 16000
        val buffer = ShortArray(1600)
        val history = RecentAudio(rate * 10)
        val utterance = ShortArray(rate * 10)
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val size = maxOf(64000, AudioRecord.getMinBufferSize(rate, channel, format))
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        try {
            Recognizer(model, rate.toFloat(), """["$word", "[unk]"]""").use { wake ->
                while (active) {
                    if (!allowed()) {
                        update("Micro en pause")
                        while (active && !allowed()) Thread.sleep(300)
                        continue
                    }
                    synchronized(Session.recorder) {
                        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, channel, format, size)
                        var preview: WakePanel? = null
                        val cue = WakeCue(word)
                        try {
                            if (!allowed()) return@synchronized
                            mic.startRecording()
                            check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                            wake.reset()
                            update("Dis « $name »")
                            while (allowed()) {
                                val count = mic.read(buffer, 0, buffer.size)
                                check(count > 0)
                                if (!allowed()) break
                                AudioLevel.update(buffer, count)
                                history.append(buffer, count)
                                if (!wake.acceptWaveForm(buffer, count)) {
                                    if (mode != ListeningMode.ALWAYS) continue
                                    val partial = JSONObject(wake.partialResult).optString("partial").trim()
                                    if (cue.partial(partial)) preview = openWakePanel()
                                    if (cue.expired) {
                                        preview?.let { finishWakePanel(it, TurnResult.Cancelled, name) }
                                        preview = null
                                        cue.reset()
                                        wake.reset()
                                        history.clear()
                                    }
                                    continue
                                }
                                cue.reset()
                                val text = JSONObject(wake.result).optString("text").trim()
                                val used = if (text.startsWith("$word [unk]")) {
                                    replay(model, word, history.snapshot(), utterance)
                                } else 0
                                history.clear()
                                if ((text != word && used == 0) || !allowed() || preview?.cancelled == true) {
                                    preview?.let { finishWakePanel(it, TurnResult.Cancelled, name) }
                                    preview = null
                                    continue
                                }
                                if (mode == ListeningMode.ALWAYS && preview == null) preview = openWakePanel()
                                // Hand the mic to Android, or replay only the PCM following the name.
                                mic.stop()
                                AudioLevel.clear()
                                wake.reset()
                                update("Dictée Android…", busy = true)
                                val clip = if (used > 0) utterance.copyOf(used) else null
                                utterance.fill(0)
                                val panel = preview
                                val turn = SpeechTurn(this, { allowed() && panel?.cancelled != true }) {
                                    update(it, busy = true)
                                }
                                val result = try { turn.run(tone, clip) } finally { clip?.fill(0) }
                                if (!allowed()) break
                                if (panel != null) finishWakePanel(panel, result, name)
                                else handleResult(result, name)
                                preview = null
                                mic.startRecording()
                            }
                        } finally {
                            preview?.let { finishWakePanel(it, TurnResult.Cancelled, name) }
                            history.clear()
                            AudioLevel.clear()
                            mic.release()
                            utterance.fill(0)
                        }
                    }
                }
            }
        } finally {
            tone.release()
        }
    }

    override fun onDestroy() {
        active = false
        live?.finish(TurnResult.Cancelled)
        live = null
        clearHandoff()
        Session.busy = false
        Session.running = false
        Session.status = failure ?: "Micro coupé"
        Session.render?.invoke()
        super.onDestroy()
    }
}
