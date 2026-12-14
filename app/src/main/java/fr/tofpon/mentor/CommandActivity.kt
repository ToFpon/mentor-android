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

    protected fun execute(command: Command, useForm: Boolean = false) {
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
            is Command.Dial -> READ_CONTACTS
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

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 2) return
        val command = awaitingPermission
        awaitingPermission = null
        if (isFinishing || isDestroyed) return
        if (command is Command.Meeting) {
            execute(command, useForm = results.size != 2 || results.any { it != PERMISSION_GRANTED })
        } else if (command != null && results.firstOrNull() == PERMISSION_GRANTED) execute(command)
        else result(ActionReport("Action annulée. Autorisation manquante."))
    }
}
