package fr.tofpon.mentor

import android.Manifest.permission.*
import android.app.Activity
import android.content.pm.PackageManager.PERMISSION_GRANTED

abstract class CommandActivity : Activity() {
    protected open val lockedTurn: Boolean get() = false
    private fun result(outcome: ActionReport) {
        report(outcome.text)
        Session.results.announce(applicationContext, outcome.speech, lockedTurn)
    }

    private var awaitingPermission: Command? = null
    protected abstract fun report(message: String)

    protected fun agendaUnavailable(): String? = when {
        lockedTurn || locked() -> "Déverrouille le téléphone et répète ta demande."
        !getSystemService(android.os.PowerManager::class.java)!!.isInteractive -> "Rallume l’écran et répète ta demande."
        !canListen() -> "Indisponible pendant un appel."
        else -> null
    }

    protected fun openWidgetWeather(providerPackage: String) {
        // The displayed widget may belong to a different app than Android's default.
        try {
            packageManager.getLaunchIntentForPackage(providerPackage)?.let {
                startActivity(it)
                return result(ActionReport("Demande transmise à l’application.", WEATHER_SPEECH))
            }
        } catch (_: android.content.ActivityNotFoundException) {
            // The provider disappeared while the panel was open.
        } catch (_: SecurityException) {
            // Its launcher is no longer accessible.
        }
        execute(Command.Weather(""))
    }

    protected fun execute(command: Command, useForm: Boolean = false) {
        if (command is Command.CalendarRequest) {
            agendaUnavailable()?.let { report(it); return }
            val permissions = calendarPermissions(command)
            if (permissions.any { checkSelfPermission(it) != PERMISSION_GRANTED }) {
                awaitingPermission = command
                requestPermissions(permissions, 2)
            } else readAgenda(command)
            return
        }
        if (command is Command.Meeting && !useForm) {
            val calendar = arrayOf(READ_CALENDAR, WRITE_CALENDAR)
            if (calendar.all { checkSelfPermission(it) == PERMISSION_GRANTED }) {
                saveMeeting(command, ::result)
            } else {
                awaitingPermission = command
                requestPermissions(calendar, 2)
            }
            return
        }
        val permission = when (command) {
            is Command.Torch -> CAMERA
            is Command.Dial -> if (command.number == null) READ_CONTACTS else null
            else -> null
        }
        if (permission != null && checkSelfPermission(permission) != PERMISSION_GRANTED) {
            awaitingPermission = command
            requestPermissions(arrayOf(permission), 2)
            return
        }
        try {
            perform(command, ::result)
        } catch (_: android.content.ActivityNotFoundException) {
            result(ActionReport("Aucune application compatible installée."))
        } catch (_: SecurityException) {
            result(ActionReport("Android a refusé cette action."))
        } catch (_: android.hardware.camera2.CameraAccessException) {
            result(ActionReport("Caméra déjà utilisée ou inaccessible."))
        } catch (_: IllegalArgumentException) {
            result(ActionReport("Fonction indisponible sur cet appareil."))
        }
    }

    private fun calendarPermissions(command: Command.CalendarRequest) =
        if (command is Command.Schedule && command.editing) arrayOf(READ_CALENDAR, WRITE_CALENDAR)
        else arrayOf(READ_CALENDAR)

    @Volatile private var readingAgenda = false

    private fun readAgenda(command: Command.CalendarRequest) {
        readingAgenda = true
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        Thread({
            var items = emptyList<CalendarItem>()
            val message = try {
                if (!canListen()) null else when (command) {
                    Command.NextMeeting -> contentResolver.nextMeeting()
                    is Command.Schedule -> {
                        items = contentResolver.items(command)
                        command.summary(items)
                    }
                }
            } catch (_: RuntimeException) {
                items = emptyList()
                "Impossible de consulter l’agenda."
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || !readingAgenda) return@runOnUiThread
                val unavailable = agendaUnavailable()
                when {
                    unavailable != null -> report(unavailable)
                    message == null || calendarPermissions(command).any { checkSelfPermission(it) != PERMISSION_GRANTED } ->
                        report("Consultation interrompue. Répète ta demande.")
                    command is Command.Schedule && command.editing && items.isNotEmpty() -> selectMeeting(command, items)
                    else -> result(ActionReport(message))
                }
            }
        }, "Mentor-agenda").start()
    }

    private fun selectMeeting(command: Command.Schedule, items: List<CalendarItem>) {
        val cancel = { report("Aucune modification.") }
        fun review(item: CalendarItem) {
            if (!readingAgenda || isFinishing || isDestroyed) return
            agendaUnavailable()?.let { report(it); return }
            val change = item.plan(command) ?: return report("Horaire invalide ou inchangé. Vérifie dans Agenda.")
            sheet("${command.label} ?", change.detail, listOf(change.action), onCancel = cancel) {
                if (!readingAgenda || isFinishing || isDestroyed) return@sheet
                agendaUnavailable()?.let { report(it); return@sheet }
                Thread({
                    val saved = try {
                        contentResolver.commitChange(change) { readingAgenda && agendaUnavailable() == null }
                    } catch (_: Exception) { false }
                    runOnUiThread {
                        if (!readingAgenda || isFinishing || isDestroyed) return@runOnUiThread
                        agendaUnavailable()?.let { report(it); return@runOnUiThread }
                        val message = when {
                            !saved -> "Modification non confirmée. Vérifie dans Agenda (série, invitation, droits ou événement modifié)."
                            change.newStart == null -> "Rendez-vous supprimé."
                            else -> "Rendez-vous déplacé."
                        }
                        val speech = if (saved) Dialogue.changedMeeting(change)
                            else "Je n’ai pas pu confirmer la modification."
                        result(ActionReport(message, speech))
                    }
                }, "Mentor-agenda-edit").start()
            }
        }
        if (items.size == 1) review(items.single())
        else sheet("Quel rendez-vous ?", "Choisis le rendez-vous à vérifier.",
            items.map { it.describe(java.time.LocalDate.now()) + "\n" + it.calendar },
            onCancel = cancel) { review(items[it]) }
    }

    override fun onPause() {
        // Never restore a private result after the panel loses the foreground.
        if (readingAgenda) {
            readingAgenda = false
            if (this is AssistantPanel) finish()
        }
        super.onPause()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 2) return
        val command = awaitingPermission
        awaitingPermission = null
        if (isFinishing || isDestroyed) return
        if (command is Command.CalendarRequest) {
            if (results.isNotEmpty() && results.all { it == PERMISSION_GRANTED } &&
                calendarPermissions(command).all { checkSelfPermission(it) == PERMISSION_GRANTED })
                execute(command)
            else report("Accès à l’agenda refusé. Aucune recherche envoyée.")
            return
        }
        if (command is Command.Meeting) {
            execute(command, useForm = results.size != 2 || results.any { it != PERMISSION_GRANTED })
        } else if (command != null && results.firstOrNull() == PERMISSION_GRANTED) execute(command)
        else result(ActionReport("Action annulée. Autorisation manquante."))
    }
}
