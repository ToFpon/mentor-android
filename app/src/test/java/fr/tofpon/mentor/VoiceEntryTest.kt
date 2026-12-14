package fr.tofpon.mentor

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.service.voice.VoiceInteractionService
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoiceEntryTest {
    private val service = Robolectric.buildService(MentorVoiceService::class.java).create().get()
    private val app = shadowOf(service.application)
    private val guard = shadowOf(service.getSystemService(KeyguardManager::class.java)!!)
    private val prefs = service.getSharedPreferences("prefs", 0)

    @Test fun keyguardRequiresOptInAndInteractiveDemandMode() {
        guard.setKeyguardLocked(true)
        service.onLaunchVoiceAssistFromKeyguard()
        assertNull(app.nextStartedActivity)
        prefs.edit().putBoolean("lockDemand", true).commit()
        service.onLaunchVoiceAssistFromKeyguard()
        val target = app.nextStartedActivity
        assertEquals(Intent.ACTION_ASSIST, target.action)
        assertEquals(TilePanel::class.java.name, target.component?.className)
        assertNull(target.extras)
        prefs.edit().putString("mode", ListeningMode.ALWAYS.name).commit()
        service.onLaunchVoiceAssistFromKeyguard()
        assertNull(app.nextStartedActivity)
        prefs.edit().putString("mode", ListeningMode.DEMAND.name).commit()
        shadowOf(service.getSystemService(PowerManager::class.java)!!).setIsInteractive(false)
        service.onLaunchVoiceAssistFromKeyguard()
        assertNull(app.nextStartedActivity)
    }

    @Test fun normalSessionUsesTheStandardPanelEvenOnKeyguard() {
        prefs.edit().putBoolean("lockDemand", true).commit()
        for (locked in listOf(false, true)) {
            guard.setKeyguardLocked(locked)
            service.openSystemPanel(false)
            assertEquals(AssistantPanel::class.java.name, app.nextStartedActivity.component?.className)
        }
    }

    @Test fun systemServicesRequireAndroidBindingPermission() {
        for (type in listOf(MentorVoiceService::class.java, MentorSessionService::class.java)) {
            val info = service.packageManager.getServiceInfo(ComponentName(service, type), PackageManager.GET_META_DATA)
            assertEquals("android.permission.BIND_VOICE_INTERACTION", info.permission)
            if (type == MentorVoiceService::class.java) {
                val xml = info.loadXmlMetaData(service.packageManager, VoiceInteractionService.SERVICE_META_DATA)!!
                xml.use {
                    while (it.next() != org.xmlpull.v1.XmlPullParser.START_TAG) {
                        check(it.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT)
                    }
                    assertEquals("voice-interaction-service", it.name)
                    val ns = "http://schemas.android.com/apk/res/android"
                    assertTrue(it.getAttributeBooleanValue(ns, "supportsLaunchVoiceAssistFromKeyguard", false))
                    assertTrue(it.getAttributeBooleanValue(ns, "supportsAssist", false))
                    assertEquals(MentorSessionService::class.java.name, it.getAttributeValue(ns, "sessionService"))
                    assertNotNull(it.getAttributeValue(ns, "recognitionService"))
                }
            }
        }
    }
}
