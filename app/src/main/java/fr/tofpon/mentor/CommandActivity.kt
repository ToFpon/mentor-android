package fr.tofpon.mentor

import android.Manifest.permission.*
import android.app.Activity
import android.content.pm.PackageManager.PERMISSION_GRANTED

abstract class CommandActivity : Activity() {
    private var awaitingPermission: Command? = null
    protected abstract fun report(message: String)

    protected fun execute(command: Command) {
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
            perform(command, ::report)
        } catch (_: android.content.ActivityNotFoundException) {
            report("Aucune application compatible installée.")
        } catch (_: SecurityException) {
            report("Android a refusé cette action.")
        } catch (_: android.hardware.camera2.CameraAccessException) {
            report("Caméra déjà utilisée ou inaccessible.")
        } catch (_: IllegalArgumentException) {
            report("Fonction indisponible sur cet appareil.")
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 2) return
        val command = awaitingPermission
        awaitingPermission = null
        if (command != null && results.firstOrNull() == PERMISSION_GRANTED) execute(command)
        else report("Action annulée. Autorisation manquante.")
    }
}
