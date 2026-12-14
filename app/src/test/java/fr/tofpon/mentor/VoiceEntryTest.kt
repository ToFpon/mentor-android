package fr.tofpon.mentor

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Intent
import android.service.voice.VoiceInteractionSession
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
        assertEquals(LockedVoicePanel::class.java.name, target.component?.className)
        assertFalse(service.packageManager.getActivityInfo(target.component!!, 0).exported)
        assertNull(target.extras)
        prefs.edit().putString("mode", ListeningMode.ALWAYS.name).commit()
        service.onLaunchVoiceAssistFromKeyguard()
        assertNull(app.nextStartedActivity)
        prefs.edit().putString("mode", ListeningMode.DEMAND.name).commit()
        shadowOf(service.getSystemService(PowerManager::class.java)!!).setIsInteractive(false)
        service.onLaunchVoiceAssistFromKeyguard()
        assertNull(app.nextStartedActivity)
    }

    @Test fun lockedSessionUsesAssistantLayerWithPrivatePanel() {
        guard.setKeyguardLocked(true)
        var target: Intent? = null
        service.openSystemPanel(false) { target = it }
        assertNull(target)
        prefs.edit().putBoolean("lockDemand", true).commit()
        service.openSystemPanel(false) { target = it }
        assertNull(app.nextStartedActivity)
        val intent = requireNotNull(target)
        assertEquals(LockedAssistPanel::class.java.name, intent.component?.className)
        assertFalse(service.packageManager.getActivityInfo(intent.component!!, 0).exported)
        assertNull(intent.extras)
        shadowOf(service.application).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val controller = Robolectric.buildActivity(LockedAssistPanel::class.java, intent).setup()
        try {
            val panel = controller.get()
            assertFalse(panel.isFinishing)
            val views = arrayListOf<android.view.View>()
            panel.window.decorView.findViewsWithText(views, "Parler à Mentor", android.view.View.FIND_VIEWS_WITH_TEXT)
            assertTrue(views.single().isShown)
            assertEquals("Panneau au premier plan", MentorVoiceService.lockStatus)
        } finally {
            controller.pause().destroy()
        }
        guard.setKeyguardLocked(false)
        assertTrue(Robolectric.buildActivity(LockedAssistPanel::class.java, intent).create().get().isFinishing)
        service.openSystemPanel(false) { fail("Unexpected locked launch") }
        assertEquals(AssistantPanel::class.java.name, app.nextStartedActivity.component?.className)
    }

    @Test fun lockedGestureRequiresOptInAndUnambiguousSystemSource() {
        guard.setKeyguardLocked(true)
        val gesture = VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE
        service.openSystemPanel(false, gesture) { fail("Unexpected launch without opt-in") }
        prefs.edit().putBoolean("lockDemand", true).commit()
        fun panel(flags: Int): String? {
            var target: Intent? = null
            service.openSystemPanel(false, flags) { target = it }
            return requireNotNull(target).component?.className
        }
        assertEquals(LockedVoicePanel::class.java.name, panel(gesture))
        val button = VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK
        val context = VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT
        for (flags in listOf(button, button or context, button or gesture)) {
            assertEquals(LockedVoicePanel::class.java.name, panel(flags))
        }
        assertEquals(LockedAssistPanel::class.java.name, panel(context))
        assertEquals("Session · code $context", MentorVoiceService.lockSource)
        prefs.edit().putBoolean("lockUnspecifiedSession", true).commit()
        assertEquals(LockedVoicePanel::class.java.name, panel(0))
        assertEquals(LockedVoicePanel::class.java.name, panel(context))
        for (flags in listOf(256, 259, 263 or VoiceInteractionSession.SHOW_SOURCE_APPLICATION,
            263 or VoiceInteractionSession.SHOW_SOURCE_ACTIVITY, 263 or (1 shl 30),
            VoiceInteractionSession.SHOW_SOURCE_APPLICATION,
            button or VoiceInteractionSession.SHOW_SOURCE_ACTIVITY, VoiceInteractionSession.SHOW_SOURCE_NOTIFICATION,
            VoiceInteractionSession.SHOW_SOURCE_ACTIVITY, gesture or VoiceInteractionSession.SHOW_SOURCE_APPLICATION,
            gesture or (1 shl 30))) {
            assertEquals(LockedAssistPanel::class.java.name, panel(flags))
        }
        shadowOf(service.getSystemService(PowerManager::class.java)!!).setIsInteractive(false)
        service.openSystemPanel(false, gesture) { fail("Unexpected launch with screen off") }
    }

    @Test fun blockedLaunchExplainsWhyWithoutStartingAnotherPanel() {
        guard.setKeyguardLocked(true)
        service.openSystemPanel(false) { fail("Unexpected launch") }
        assertTrue(MentorVoiceService.lockStatus.contains("Active"))
        prefs.edit().putBoolean("lockDemand", true).commit()
        service.openSystemPanel(false) { throw SecurityException() }
        assertTrue(MentorVoiceService.lockStatus.contains("refusée"))
        assertNull(app.nextStartedActivity)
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
