package fr.tofpon.mentor

import android.Manifest.permission.RECORD_AUDIO
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Looper
import android.provider.AlarmClock
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.time.Duration
import java.util.concurrent.CompletableFuture

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PixelDictationTest {
    private val main = shadowOf(Looper.getMainLooper())
    private val controller = Robolectric.buildActivity(AssistantPanel::class.java, Intent(Intent.ACTION_ASSIST))
    private val panel = controller.get()
    private val shadow = shadowOf(panel)
    private val prefs = panel.getSharedPreferences("prefs", 0)

    private fun waitFor(condition: () -> Boolean) {
        repeat(1000) {
            main.idle()
            if (condition()) return
            Thread.sleep(5)
        }
        fail("No callback from dictation")
    }

    private fun results(text: String, score: Float? = null) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
        if (score != null) putFloatArray(SpeechRecognizer.CONFIDENCE_SCORES, floatArrayOf(score))
    }

    @Test fun finalAnswerOnlyApprovesThePendingDialRequest() {
        val text = "appelle Paul"
        val call = Commands.parse(text) as Command.Dial
        assertEquals("Tu veux appeler Paul ?", Dialogue.prompt(call))
        for (answer in listOf("Oui !", "Confirmer", "Confirmé.")) {
            assertEquals(TurnResult.Accepted(call), call.confirmCall(text, results(answer, .42f).dictation()))
        }
        assertEquals(TurnResult.Cancelled, call.confirmCall(text, results("Non").dictation()))
        for (answer in listOf(null, "oui mais non", "oui appelle Marie", Dialogue.prompt(call))) {
            val result = call.confirmCall(text, answer?.let { results(it, 1f).dictation() })
            assertEquals(text, (result as TurnResult.Review).text)
        }
    }

    private fun recognizer(): ShadowSpeechRecognizer {
        waitFor { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        return shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    }

    private fun dictate(text: String, score: Float? = null, expected: String = "Envoi à Horloge") {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        shadowOf(panel.application).grantPermissions(RECORD_AUDIO)
        prefs.edit().putBoolean("nativeSpeech", false).putBoolean("quick", false)
            .putBoolean("spoken", false).apply()
        controller.setup()
        val speech = recognizer()
        speech.triggerOnReadyForSpeech(Bundle())
        speech.triggerOnPartialResults(results("Réveil à 3h", 1f))
        main.idleFor(Duration.ofSeconds(1))
        assertNull(shadow.nextStartedActivity)
        speech.triggerOnResults(results(text, score))
        waitFor {
            val views = arrayListOf<View>()
            panel.window.decorView.findViewsWithText(views, expected,
                View.FIND_VIEWS_WITH_TEXT)
            views.isNotEmpty()
        }
        main.idleFor(Duration.ofMillis(1000))
        controller.pause().destroy()
    }

    @Test fun exactAlarmWithHomeOpenNeedsNoAnswer() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        dictate("alarme à 15h30")
        val clock = shadow.nextStartedActivity
        assertEquals(15, clock.getIntExtra(AlarmClock.EXTRA_HOUR,-1))
        assertEquals(30, clock.getIntExtra(AlarmClock.EXTRA_MINUTES,-1))
        assertNull(shadow.nextStartedActivity)
        home.pause().destroy()
    }

    @Test fun permanentAlarmUsesQuickSettingEvenWithSpokenResponsesEnabled() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        prefs.edit().putString("mode", "ALWAYS").putString("name", "Lola")
            .putBoolean("spoken",true).putBoolean("quick",true).apply()
        val service = Robolectric.buildService(ListeningService::class.java).create().get()
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        val result = CompletableFuture.supplyAsync {
            SpeechTurn(service, { true }, {}).run(tone, ShortArray(1600))
        }
        val speech = recognizer()
        speech.triggerOnResults(results("Lola, alarme à 15h30"))
        waitFor { result.isDone }
        val command = (result.get() as TurnResult.Accepted).command as Command.Alarm
        assertEquals(java.time.LocalTime.of(15,30), command.time)
        tone.release()
    }

    @Test fun missingScoreDoesNotPromptOrUsePartialTime() {
        dictate("Réveil à 07:30.")
        val clock = shadow.nextStartedActivity
        assertEquals(7, clock.getIntExtra(AlarmClock.EXTRA_HOUR,-1))
        assertEquals(30, clock.getIntExtra(AlarmClock.EXTRA_MINUTES,-1))
        assertNull(shadow.nextStartedActivity)
    }

    @Test fun lowScoreStillRunsSimpleTimer() {
        dictate("Minuteur de 5 minutes", 0.1f)
        assertEquals(300, shadow.nextStartedActivity.getIntExtra(AlarmClock.EXTRA_LENGTH,-1))
    }

    @Test fun spokenQuestionOpensOneWebSearch() {
        dictate("Quelle est la date de naissance de Jésus ?", expected = "Ouverture du navigateur")
        val web = shadow.nextStartedActivity
        assertEquals("Quelle est la date de naissance de Jésus", web.data?.getQueryParameter("q"))
        assertNull(shadow.nextStartedActivity)
    }

    @Test fun weatherIgnoresLegacyQuickSwitchAndOpensOnce() {
        dictate("Météo pour Brest", expected = "Ouverture de la météo")
        val web = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, web.action)
        assertEquals("météo brest", web.data!!.getQueryParameter("q"))
        assertNull(shadow.nextStartedActivity)
    }

    @Test fun voiceRoutesOnlyReviewStreetAddresses() {
        prefs.edit().putBoolean("confirmation", true).apply()
        val city = wakeClip("Lola, navigue vers Nantes") as TurnResult.Accepted
        assertEquals("Nantes", (city.command as Command.Navigate).place)
        val address = wakeClip("Lola, naviguer vers 34 rue du Potager à Lalaland") as TurnResult.Review
        assertEquals("Vérifie l’adresse", address.message)
        assertNull(shadow.nextStartedActivity)
    }

    private fun paulContact(second: String = "0639980001") {
        shadowOf(panel.application).grantPermissions(android.Manifest.permission.READ_CONTACTS)
        val phone = android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val provider = object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: android.net.Uri, projection: Array<out String>?, selection: String?,
                args: Array<out String>?, sort: String?) = android.database.MatrixCursor(projection!!).apply {
                addRow(arrayOf("Paul Dupont", "06 39 98 00 01"))
                addRow(arrayOf("Paul Dupont", second))
            }
            override fun getType(uri: android.net.Uri): String? = null
            override fun insert(uri: android.net.Uri, values: android.content.ContentValues?) = error("write")
            override fun update(uri: android.net.Uri, values: android.content.ContentValues?, s: String?, a: Array<out String>?) = error("write")
            override fun delete(uri: android.net.Uri, s: String?, a: Array<out String>?) = error("write")
        }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(phone.authority!!, provider)
    }

    @Test fun demandCallsUniqueContactWithoutExtraConfirmation() = assertDirectCall("Appelle Paul", 1f)

    private fun assertDirectCall(text: String, score: Float) {
        paulContact()
        shadowOf(panel.application).grantPermissions(android.Manifest.permission.CALL_PHONE)
        dictate(text, score, expected = "Appel en cours")
        val call = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_CALL, call.action)
        assertEquals("tel:0639980001", call.dataString)
        assertNull(shadow.nextStartedActivity)
    }

    private fun permissionFlow(granted: Boolean) {
        paulContact()
        val permission = android.Manifest.permission.CALL_PHONE
        shadowOf(panel.application).denyPermissions(permission)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        shadowOf(panel.application).grantPermissions(RECORD_AUDIO)
        controller.setup()
        recognizer().triggerOnResults(results("Appelle Paul", 1f))
        waitFor { shadow.lastRequestedPermission != null }
        val request = shadow.lastRequestedPermission
        assertArrayEquals(arrayOf(permission), request.requestedPermissions)
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadow.nextStartedActivity.action)
        controller.pause()
        if (granted) shadowOf(panel.application).grantPermissions(permission)
        panel.onRequestPermissionsResult(request.requestCode, arrayOf(permission), intArrayOf(if (granted) 0 else -1))
        assertNull(shadow.nextStartedActivity)
        controller.resume()
        assertEquals(if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL, shadow.nextStartedActivity.action)
        controller.pause().resume()
        assertNull(shadow.nextStartedActivity)
        controller.pause().destroy()
    }

    @Test fun phonePermissionGrantedCallsOnce() = permissionFlow(true)
    @Test fun phonePermissionRefusedOnlyPreparesNumber() = permissionFlow(false)

    @Test fun uniqueFirstNameWithLowScoreCallsOnce() = assertDirectCall("Appelle Paul", 0.41f)

    /** A last name alone may be someone else's: the contact is shown, then called once touched. */
    @Test fun uniqueSurnameIsShownThenCalledOnce() {
        paulContact()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        shadowOf(panel.application).grantPermissions(RECORD_AUDIO, android.Manifest.permission.CALL_PHONE)
        controller.setup()
        recognizer().triggerOnResults(results("Appelle Dupont", 1f))
        waitFor { org.robolectric.shadows.ShadowDialog.getLatestDialog()?.isShowing == true }
        assertNull(shadow.nextStartedActivity)
        val choices = arrayListOf<View>()
        org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            .findViewsWithText(choices, "Paul Dupont", View.FIND_VIEWS_WITH_TEXT)
        choices.single().performClick()
        assertEquals(Intent.ACTION_CALL, shadow.nextStartedActivity.action)
        assertNull(shadow.nextStartedActivity)
        controller.pause().destroy()
    }

    @Test fun demandPicksOneNumberThenCallsOnce() {
        paulContact("0639980002")
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        shadowOf(panel.application).grantPermissions(RECORD_AUDIO, android.Manifest.permission.CALL_PHONE)
        controller.setup()
        recognizer().triggerOnResults(results("Appelle Paul", 1f))
        waitFor { org.robolectric.shadows.ShadowDialog.getLatestDialog()?.isShowing == true }
        assertNull(shadow.nextStartedActivity)
        val choices = arrayListOf<View>()
        org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            .findViewsWithText(choices, "0639980002", View.FIND_VIEWS_WITH_TEXT)
        choices.single().performClick()
        val call = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_CALL, call.action)
        assertEquals("tel:0639980002", call.dataString)
        assertNull(shadow.nextStartedActivity)
        controller.pause().destroy()
    }

    @Test fun hybridCallStillNeedsConfirmationWhenVoiceIsOff() {
        prefs.edit().putString("mode", "HYBRID").apply()
        dictate("Appelle Paul", 1f, expected = "Confirmer")
        assertNull(shadow.nextStartedActivity)
    }

    @Test fun unsupportedWakeClipRetriesWithLocalMicrophone() {
        prefs.edit().putBoolean("spoken", false).apply()
        val messages = java.util.concurrent.ConcurrentLinkedQueue<String>()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        val result = CompletableFuture.supplyAsync {
            SpeechTurn(panel, { true }) { messages.add(it) }.run(tone, ShortArray(1600))
        }
        val replay = recognizer()
        val previous = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        // A service that cannot read the clip fails: the name cannot be checked, the old flow stays.
        replay.triggerOnError(SpeechRecognizer.ERROR_CLIENT)
        waitFor { ShadowSpeechRecognizer.getLatestSpeechRecognizer() !== previous }
        assertTrue(messages.contains("Répète la commande après le bip."))
        val live = recognizer()
        assertFalse(live.lastRecognizerIntent.hasExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE))
        live.triggerOnResults(results("Minuteur de 2 minutes"))
        waitFor { result.isDone }
        assertEquals(2, ((result.get() as TurnResult.Accepted).command as Command.Timer).minutes)
        tone.release()
    }

    @Test fun wakeClipUsesAndroidAudioInputAndSameQuickPolicy() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        val result = CompletableFuture.supplyAsync {
            SpeechTurn(panel, { true }, {}).run(tone, ShortArray(1600))
        }
        val speech = recognizer()
        val intent = speech.lastRecognizerIntent
        assertTrue(intent.hasExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE))
        assertEquals(16000, intent.getIntExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,0))
        speech.triggerOnResults(results("Mentor, allume la torche", -1f))
        waitFor { result.isDone }
        assertTrue(((result.get() as TurnResult.Accepted).command as Command.Torch).on)
        tone.release()
    }

    private fun wakeClip(transcript: String?): TurnResult {
        prefs.edit().putString("name", "Lola").putBoolean("spoken", false).putBoolean("quick", true).apply()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        val previous = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        val result = CompletableFuture.supplyAsync {
            SpeechTurn(panel, { true }, {}).run(tone, ShortArray(1600))
        }
        waitFor { ShadowSpeechRecognizer.getLatestSpeechRecognizer().let { it != null && it !== previous } }
        val speech = recognizer()
        if (transcript == null) speech.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        else speech.triggerOnResults(results(transcript, 1f))
        waitFor { result.isDone }
        tone.release()
        return result.get()
    }

    // Vosk took the TV or a conversation for the name: Android hears the real words, nothing runs.
    @Test fun falseWakeRunsNothing() {
        assertEquals(TurnResult.Cancelled, wakeClip("maintenant minuteur de cinq minutes"))
        assertEquals(TurnResult.Cancelled, wakeClip("allô la recherche crêpes"))
        assertEquals(TurnResult.Cancelled, wakeClip(null))
        assertNull(shadow.nextStartedActivity)
    }

    @Test fun confirmedWakeRunsTheCommandAfterTheName() {
        val timer = (wakeClip("Lola, minuteur d'une heure et demie") as TurnResult.Accepted).command as Command.Timer
        assertEquals(90, timer.minutes)
    }

    @Test fun isolatedLolaStartsLiveDictationWithoutReplay() {
        prefs.edit().putString("name", "Lola").putBoolean("quick", true).apply()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val service = Robolectric.buildService(ListeningService::class.java).create().get()
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        val messages = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val result = CompletableFuture.supplyAsync {
            SpeechTurn(service, { true }, { messages.add(it) }).run(tone)
        }
        val live = recognizer()
        assertFalse(live.lastRecognizerIntent.hasExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE))
        live.triggerOnReadyForSpeech(Bundle())
        assertTrue(messages.contains("Je t’écoute · Android"))
        assertFalse(result.isDone)
        live.triggerOnResults(results("Alarme à 15h30"))
        waitFor { result.isDone }
        val alarm = (result.get() as TurnResult.Accepted).command as Command.Alarm
        assertEquals(java.time.LocalTime.of(15, 30), alarm.time)
        tone.release()
    }

    @Test fun replayWithOnlyNameThenLiveDictation() {
        prefs.edit().putString("name", "Lola").putBoolean("spoken", false).putBoolean("quick", true).apply()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        val result = CompletableFuture.supplyAsync {
            SpeechTurn(panel, { true }, {}).run(tone, ShortArray(1600))
        }
        val replay = recognizer()
        val previous = ShadowSpeechRecognizer.getLatestSpeechRecognizer()
        replay.triggerOnResults(results("Lola", 1f))
        waitFor { ShadowSpeechRecognizer.getLatestSpeechRecognizer() !== previous }
        val live = recognizer()
        assertFalse(live.lastRecognizerIntent.hasExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE))
        live.triggerOnResults(results("réveil à midi"))
        waitFor { result.isDone }
        assertEquals(java.time.LocalTime.NOON, ((result.get() as TurnResult.Accepted).command as Command.Alarm).time)
        tone.release()
    }
}
