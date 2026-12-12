package fr.tofpon.mentor

import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.media.*
import android.os.*
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.StorageService

// All UI state is confined to the main thread. Voice data never goes to disk.
object Session {
    var running = false
    var status = "Micro coupé"
    var heard: String? = null
    var render: (() -> Unit)? = null
}

class ListeningService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val power by lazy { getSystemService(PowerManager::class.java)!! }
    private val lock by lazy { getSystemService(KeyguardManager::class.java)!! }
    private val audio by lazy { getSystemService(AudioManager::class.java)!! }
    private val notices by lazy { getSystemService(NotificationManager::class.java)!! }
    @Volatile private var active = false
    private var failure: String? = null

    override fun onBind(intent: Intent?) = null

    private fun notification(message: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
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
        notices.createNotificationChannel(NotificationChannel("voice", "Écoute", NotificationManager.IMPORTANCE_LOW))
        val name = getSharedPreferences("prefs", MODE_PRIVATE).getString("name", "Mentor")!!
        try {
            startForeground(1, notification("Préparation du modèle français…"))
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
                Model(StorageService.sync(this, "model", "voice")).use { model ->
                    listen(model, name)
                }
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

    private fun update(message: String, heard: String? = null) {
        main.post {
            if (active) {
                Session.status = message
                if (heard != null && allowed()) Session.heard = heard
                Session.render?.invoke()
                notices.notify(1, notification(message))
            }
        }
    }

    private fun allowed() = active && power.isInteractive && !lock.isKeyguardLocked &&
        !lock.isDeviceLocked && audio.mode == AudioManager.MODE_NORMAL

    @SuppressLint("MissingPermission")
    private fun listen(model: Model, name: String) {
        val word = name.lowercase()
        val rate = 16000
        val buffer = ShortArray(1600)
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val size = maxOf(12800, AudioRecord.getMinBufferSize(rate, channel, format))
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        try {
            Recognizer(model, rate.toFloat(), """["$word", "[unk]"]""").use { wake ->
                Recognizer(model, rate.toFloat()).use { speech ->
                    while (active) {
                        if (!allowed()) {
                            update("Micro en pause")
                            while (active && !allowed()) Thread.sleep(300)
                            continue
                        }
                        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, channel, format, size)
                        try {
                            if (!allowed()) continue
                            mic.startRecording()
                            check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                            wake.reset()
                            var deadline = 0L
                            update("Dis « $name »")
                            while (allowed()) {
                                val count = mic.read(buffer, 0, buffer.size)
                                check(count > 0)
                                if (!allowed()) break
                                val now = SystemClock.elapsedRealtime()
                                if (deadline != 0L && now >= deadline) {
                                    deadline = 0
                                    wake.reset()
                                    update("Délai écoulé · Dis « $name »")
                                    continue
                                }
                                val engine = if (deadline == 0L) wake else speech
                                if (!engine.acceptWaveForm(buffer, count)) continue
                                val text = JSONObject(engine.result).optString("text").trim()
                                if (deadline == 0L) {
                                    if (text != word || !allowed()) continue
                                    speech.reset()
                                    deadline = now + 10000
                                    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                                    update("Je t’écoute…")
                                } else if (text.isNotBlank()) {
                                    deadline = 0
                                    wake.reset()
                                    update("Commande à vérifier · Dis « $name »", text)
                                }
                            }
                        } finally {
                            mic.release()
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
        Session.running = false
        Session.status = failure ?: "Micro coupé"
        Session.render?.invoke()
        super.onDestroy()
    }
}
