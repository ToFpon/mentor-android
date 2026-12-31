package fr.tofpon.mentor

import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract

import android.app.Activity
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import java.text.Normalizer
import kotlin.math.roundToInt
import java.time.ZoneId

fun Command.toIntent(): Intent = when (val command = this) {
    is Command.Weather -> Command.Search("météo $location".trim()).toIntent()
    // A plain implicit intent lets Android remember the user's preferred map app.
    is Command.Navigate -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place)))
    is Command.Torch, is Command.AddNote, is Command.Board, is Command.Widget, is Command.App, is Command.Dial, is Command.CalendarRequest, is Command.Volume -> error("Action locale")
    is Command.Alarm -> Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, command.time.hour)
        .putExtra(AlarmClock.EXTRA_MINUTES, command.time.minute)
    is Command.Timer -> Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, command.minutes * 60)
    is Command.Search -> Intent(Intent.ACTION_VIEW,
        Uri.parse("https://duckduckgo.com/").buildUpon().appendQueryParameter("q", command.query).build())
    is Command.Meeting -> {
        val start = command.date.atTime(command.time).atZone(ZoneId.systemDefault())
        Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, command.title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.plusHours(1).toInstant().toEpochMilli())
    }
}

private val latinAccents = Regex("(?<=[a-z])[\\u0300-\\u036f]+")
private val emojiMarks = Regex("[\\ufe00-\\ufe0f\\u20d0-\\u20ff]+")
private val notWords = Regex("""[^\p{L}\p{N}\p{M}]+""")

/** Accents and punctuation aside, letters of every alphabet kept: « Sofia Смирнова » is not « Sofia Иванова ». */
internal fun String.key() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
    .replace(latinAccents, "").replace(emojiMarks, "").replace("œ", "oe").replace("æ", "ae").replace("ß", "ss")
    .replace(notWords, " ").trim()

private val article = Regex("""^(?:l['’] ?|(?:la|les?|mon|ma|mes|une?) )(?=\S)""", RegexOption.IGNORE_CASE)

/** « la calculatrice » → « calculatrice », null without an article. */
internal fun String.withoutArticle(): String? = trim().replaceFirst(article, "").takeIf { it != trim() }

data class ActionReport(val text: String, val speech: String = text)

internal const val WEATHER_SPEECH = "Je te montre les prévisions."

private fun Activity.choose(title: String, options: List<Pair<String, Intent>>, speech: String, report: (ActionReport) -> Unit): ActionReport? {
    if (options.isEmpty()) return ActionReport("Aucun résultat pour « $title ».", "Aucun résultat.")
    if (options.size == 1) {
        startActivity(options.first().second)
        return ActionReport("Demande transmise à l’application.", speech)
    }
    sheet("Choisir · $title", "", options.map { it.first },
        onCancel = { if (this is AssistantPanel) finish() }) { i ->
        runCatching { startActivity(options[i].second) }.onSuccess {
            report(ActionReport("Demande transmise à l’application.", speech))
        }.onFailure {
            android.widget.Toast.makeText(this, "Application indisponible.", android.widget.Toast.LENGTH_SHORT).show()
        }
        if (this is AssistantPanel) finish()
    }
    return null
}

private fun Activity.openApp(name: String, report: (ActionReport) -> Unit): ActionReport? {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    if (name.key().isEmpty()) return ActionReport("Nom d’application manquant.")
    val apps = packageManager.queryIntentActivities(launcher, 0).filter { it.activityInfo.packageName != packageName }
        .map { it.loadLabel(packageManager).toString() to it.activityInfo }
    fun named(value: String) = value.key().replace(" ", "").let { key ->
        apps.filter { (label, _) -> label.key().replace(" ", "") == key }
    }
    // The exact name first: « La Banque Postale » keeps its article.
    val matches = named(name).ifEmpty { name.withoutArticle()?.let(::named).orEmpty() }.map { (label, info) ->
        label to Intent.makeMainActivity(android.content.ComponentName(info.packageName, info.name))
    }
    return choose(name, matches, "Je l’ouvre.", report)
}

private fun Activity.dial(command: Command.Dial, report: (ActionReport) -> Unit) {
    val name = command.name
    if (name.key().isBlank()) return report(ActionReport("Nom du contact manquant."))
    command.number?.let {
        startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it, null)))
        return report(ActionReport("À toi de lancer l’appel.", "L’appel est prêt. À toi de le lancer."))
    }
    Thread {
        val matches = runCatching { findPhones(name) }.getOrNull()
        runOnUiThread {
            if (isDestroyed || isFinishing) return@runOnUiThread
            if (command.demand && this is AssistantPanel) {
                handleDemandCall(command, matches)
            } else if (Session.launch != null || this is AssistantPanel && hasWindowFocus()) {
                runCatching {
                    val options = checkNotNull(matches).map { it.label to it.intent(false) }
                    choose(name, options, "L’appel est prêt. À toi de le lancer.", report)
                }.getOrDefault(ActionReport("Contacts ou composeur indisponibles."))?.let(report)
            }
        }
    }.start()
}

fun Activity.perform(command: Command, report: (ActionReport) -> Unit) {
    // Last barrier before anything reaches an app or the web: covers the weather app,
    // its web fallback and every path that may have skipped the review.
    val personal = when (command) {
        is Command.Search -> !command.confirmed && command.personal
        is Command.Weather -> Privacy.isPersonal(command.location)
        is Command.Navigate -> command.aboutContact
        else -> false
    }
    if (personal)
        return report(ActionReport("Demande personnelle : rien n’a été envoyé."))
    if (command is Command.Weather) {
        val targets = weatherTargets(command.location)
        if (targets.isNotEmpty()) {
            try {
                choose("Météo", targets, WEATHER_SPEECH, report)?.let(report)
                return
            } catch (_: android.content.ActivityNotFoundException) {
                // App disabled between discovery and launch. Keep the web fallback below.
            } catch (_: SecurityException) {
                // The weather provider may require a permission unavailable to Mentor.
            }
        }
    }
    val message = when (command) {
        is Command.App -> openApp(command.name, report)
        is Command.Dial -> return dial(command, report)
        is Command.Torch -> {
            val camera = getSystemService(CameraManager::class.java)!!
            val id = camera.cameraIdList.firstOrNull {
                val info = camera.getCameraCharacteristics(it)
                info[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true &&
                    info[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK
            } ?: return report(ActionReport("Lampe torche indisponible."))
            camera.setTorchMode(id, command.on)
            ActionReport(if (command.on) "Lampe allumée." else "Lampe éteinte.")
        }
        is Command.Volume -> {
            val audio = getSystemService(AudioManager::class.java)!!
            val stream = AudioManager.STREAM_MUSIC
            if (audio.isVolumeFixed) return report(ActionReport("Le volume est fixe sur cet appareil."))
            val value = (audio.getStreamMaxVolume(stream) * command.percent / 100.0).roundToInt()
            audio.setStreamVolume(stream, value, AudioManager.FLAG_SHOW_UI)
            ActionReport(command.label, "Volume réglé à ${command.percent} pour cent.")
        }
        else -> {
            val target = command.toIntent()
            if (command is Command.Alarm || command is Command.Timer) {
                target.putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            try {
                startActivity(target)
            } catch (missing: android.content.ActivityNotFoundException) {
                if (command !is Command.Navigate) throw missing
                // Keep the existing web route on devices without a geo handler.
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/")
                    .buildUpon().appendQueryParameter("api", "1")
                    .appendQueryParameter("destination", command.place).build()))
            }
            when (command) {
                is Command.Timer, is Command.Alarm -> ActionReport("Transmis à Horloge · ${command.label}", Dialogue.clockRequest(command))
                is Command.Meeting -> ActionReport("Fiche ouverte · Enregistre le rendez-vous dans Agenda.",
                    "Il te reste à enregistrer le rendez-vous.")
                is Command.Search -> ActionReport("Recherche envoyée au navigateur.", "Je cherche ça pour toi.")
                is Command.Weather -> ActionReport("Recherche envoyée au navigateur.", WEATHER_SPEECH)
                is Command.Navigate -> ActionReport("Demande transmise à l’application.", "Je te montre l’itinéraire.")
                else -> ActionReport("Demande transmise à l’application.")
            }
        }
    }
    message?.let(report)
}
