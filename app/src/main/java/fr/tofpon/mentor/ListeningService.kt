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
    var heard: String? = null
    @Volatile var homeVisible = false
    @Volatile var panelVisible = false
    val recorder = Any()
    var takeConfirmed: ((String) -> Command?)? = null
    var launch: ((Command) -> Unit)? = null
    var busy = false
    var render: (() -> Unit)? = null
}

class ListeningService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var mode: ListeningMode
    private val turn = SpeechTurn(::allowed) { update(it, busy = true) }
    private val notices by lazy { getSystemService(NotificationManager::class.java)!! }
    @Volatile private var active = false
    private val expire = Runnable { if (active) update("Délai écoulé · Nouvelle commande possible") }
    private var handoff: PendingIntent? = null

    private fun clearHandoff() {
        handoff?.cancel()
        handoff = null
        Session.takeConfirmed = null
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
        val spoken = getSharedPreferences("prefs", MODE_PRIVATE).getBoolean("spoken", true)
        Thread {
            try {
                val model = FrenchModel.get(this)
                if (!active) return@Thread
                val voice = if (spoken) LocalVoice(this) else null
                voice.use { listen(model, name, it) }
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

    private fun update(message: String, heard: String? = null, busy: Boolean = false) {
        main.post {
            if (active) {
                clearHandoff()
                Session.busy = busy
                Session.status = message
                if (busy) Session.heard = null
                if (heard != null && allowed()) Session.heard = heard
                Session.render?.invoke()
                if (mode == ListeningMode.ALWAYS) notices.notify(1, notification(message))
            }
        }
    }

    private fun allowed() = active && !Session.panelVisible &&
        mode.acceptsWakeWord(Session.homeVisible) && canListen()

    private fun confirmed(command: Command, name: String) {
        main.post {
            if (!allowed()) return@post
            Session.busy = false
            val launch = Session.launch
            if (launch != null) {
                Session.status = "Dis « $name »"
                launch(command)
            } else if (mode == ListeningMode.ALWAYS) {
                // The optional automatic launch and notification share one single-use token.
                val token = java.util.UUID.randomUUID().toString()
                Session.takeConfirmed = { supplied ->
                    if (supplied == token && allowed()) {
                        clearHandoff()
                        update("Dis « $name »")
                        command
                    } else null
                }
                val open = if (command.quick) {
                    PanelRequest.intent(this, token).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                } else Intent(this, MainActivity::class.java).putExtra("confirmed", token)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                handoff = PendingIntent.getActivity(this, 2, open,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_CANCEL_CURRENT)
                Session.status = "Commande prête · Touche la notification"
                main.postDelayed(expire, 30000)
                if (command.quick && android.provider.Settings.canDrawOverlays(this)) {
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
    private fun listen(model: Model, name: String, voice: LocalVoice?) {
        val word = name.lowercase()
        val rate = 16000
        val buffer = ShortArray(1600)
        val history = RecentAudio(rate * 10)
        val utterance = ShortArray(rate * 10)
        var used = 0
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val size = maxOf(64000, AudioRecord.getMinBufferSize(rate, channel, format))
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        try {
            Recognizer(model, rate.toFloat(), """["$word", "[unk]"]""").use { wake ->
                Recognizer(model, rate.toFloat()).use { speech ->
                    speech.setWords(true)
                    while (active) {
                        if (!allowed()) {
                            update("Micro en pause")
                            while (active && !allowed()) Thread.sleep(300)
                            continue
                        }
                        synchronized(Session.recorder) {
                            val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, channel, format, size)
                            try {
                                if (!allowed()) return@synchronized
                                mic.startRecording()
                                check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                                wake.reset()
                                var deadline = 0L
                                var combined = false
                                update("Dis « $name »")
                                while (allowed()) {
                                    val count = mic.read(buffer, 0, buffer.size)
                                    AudioLevel.update(buffer, count)
                                    check(count > 0)
                                    if (!allowed()) break
                                    val now = SystemClock.elapsedRealtime()
                                    if (deadline != 0L && (now >= deadline || used + count > utterance.size)) {
                                        history.clear()
                                        combined = false
                                        deadline = 0
                                        utterance.fill(0)
                                        used = 0
                                        wake.reset()
                                        update("Délai écoulé · Dis « $name »")
                                        continue
                                    }
                                    if (deadline != 0L) {
                                        val copied = minOf(count, utterance.size - used)
                                        buffer.copyInto(utterance, used, 0, copied)
                                        used += copied
                                    }
                                    if (deadline == 0L || combined) history.append(buffer, count)
                                    val engine = if (deadline == 0L) wake else speech
                                    if (!engine.acceptWaveForm(buffer, count)) continue
                                    val decoded = JSONObject(engine.result)
                                    val text = decoded.optString("text").trim()
                                    if (deadline == 0L) {
                                        combined = text.startsWith("$word [unk]")
                                        used = if (combined) replay(model, word, history.snapshot(), utterance) else 0
                                        if (used == 0) history.clear()
                                        if ((text != word && used == 0) || !allowed()) continue
                                        speech.reset()
                                        deadline = now + 10000
                                        update("Je t’écoute…")
                                        if (used == 0) {
                                            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                                            continue
                                        }
                                        // Continue with live audio until the unrestricted decoder finds
                                        // the end of the command, not the end of the wake grammar.
                                        if (!speech.acceptWaveForm(utterance, used)) continue
                                    }
                                    val spoken = if (engine === wake) JSONObject(speech.result) else decoded
                                    val transcript = spoken.optString("text").trim()
                                    if (transcript.isNotBlank() || used >= rate) {
                                        deadline = 0
                                        wake.reset()
                                        val alternative = if (Commands.parse(transcript) != null) null else {
                                            val named = if (combined) history.snapshot().let { clip ->
                                                try { turn.suggest(model, clip, clip.size, word) } finally { clip.fill(0) }
                                            } else null
                                            named ?: turn.suggest(model, utterance, used)
                                        }
                                        history.clear()
                                        combined = false
                                        utterance.fill(0)
                                        used = 0
                                        if (!allowed()) break
                                        val textHeard = alternative ?: transcript
                                        val result = turn.confirm(model, mic, buffer, voice, tone, textHeard,
                                            quickEnabled() && alternative == null && spoken.reliableFor(transcript))
                                        if (!allowed()) break
                                        when (result) {
                                            is TurnResult.Accepted -> confirmed(result.command, name)
                                            is TurnResult.Review -> update(result.message, result.text)
                                            TurnResult.Cancelled -> update("Demande annulée · Dis « $name »")
                                        }
                                        mic.startRecording()
                                    }
                                }
                            } finally {
                                history.clear()
                                AudioLevel.clear()
                                mic.release()
                                utterance.fill(0)
                                used = 0
                            }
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
        clearHandoff()
        Session.busy = false
        Session.running = false
        Session.status = failure ?: "Micro coupé"
        Session.render?.invoke()
        super.onDestroy()
    }
}
