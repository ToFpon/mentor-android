package fr.tofpon.mentor

import android.app.SearchManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherSearchTest {
    private val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private val weather = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_WEATHER)
    private val pkg = "test.forecast"

    private fun register(intent: Intent, activity: String) {
        shadowOf(home.packageManager).addResolveInfoForIntent(intent, ResolveInfo().apply {
            isDefault = true
            activityInfo = ActivityInfo().apply {
                name = activity
                packageName = pkg
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
        })
    }

    private fun ask(text: String): Intent {
        home.perform(requireNotNull(Commands.parse(text))) {}
        val launched = requireNotNull(shadowOf(home).nextStartedActivity)
        assertNull(shadowOf(home).nextStartedActivity)
        return launched
    }

    @Test fun weatherWithoutLocationOpensWeatherApp() {
        register(weather, "Forecast")
        val intent = ask("Météo")
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_APP_WEATHER) || intent.selector?.hasCategory(Intent.CATEGORY_APP_WEATHER) == true || intent.component?.packageName == pkg)
    }

    @Test fun cityUsesSearchOnlyInsideWeatherApp() {
        register(weather, "Forecast")
        register(Intent(Intent.ACTION_SEARCH).setPackage(pkg), "Search")
        val target = ask("Quelle est la météo pour Brest ?")
        assertEquals(Intent.ACTION_SEARCH, target.action)
        assertEquals(pkg, target.component?.packageName ?: target.`package`)
        assertEquals("brest", target.getStringExtra(SearchManager.QUERY))
    }

    @Test fun launcherAloneCannotLookUpACity() {
        register(weather, "Forecast")
        assertEquals("météo brest", ask("Météo pour Brest").data?.getQueryParameter("q"))
    }

    @Test fun webFallbackKeepsCityAndDate() {
        register(Intent(Intent.ACTION_SEARCH).setPackage(pkg), "Search")
        register(weather, "Forecast")
        val target = ask("Quel temps fera-t-il demain à Lyon ?")
        assertEquals("duckduckgo.com", target.data?.host)
        assertEquals("météo demain à lyon", target.data?.getQueryParameter("q"))
    }

    @Test fun noWeatherAppUsesWeb() {
        assertEquals("météo", ask("Météo").data?.getQueryParameter("q"))
    }

    @Test fun questionsAndSearchTermsUseTheBrowser() {
        for (text in listOf("Quelle est la date de naissance de Jésus ?", "La date de naissance de Jésus",
            "Quand est né Jésus", "Qui a inventé le cinéma", "Pourquoi le ciel est bleu",
            "Combien font 2 + 2", "Où se trouve Saint-Malo", "Comment faire des crêpes", "Date de naissance d’Albert Einstein",
            "Qu’est-ce que Linux", "C’est quoi le solstice")) {
            assertEquals(text, text, ask(text).data?.getQueryParameter("q"))
        }
        assertEquals("A+B & C", ask("Recherche sur internet A+B & C").data?.getQueryParameter("q"))
        for (text in listOf("oui", "non", "du bruit", "appelle", "réveil à 25 h", "rendez-vous Paul", "ne cherche pas Jean")) {
            assertNull(text, Commands.parse(text))
        }
    }

    private fun nothingLeaves(command: Command): String {
        var message = ""
        home.perform(command) { message = it.text }
        assertNull(shadowOf(home).nextStartedActivity)
        return message
    }

    @Test fun personalSearchNeverLeavesWithoutConfirmation() {
        val search = requireNotNull(Commands.parse("Quel est mon solde bancaire")) as Command.Search
        assertFalse(search.quick)
        assertEquals("Demande personnelle : rien n’a été envoyé.", nothingLeaves(search))
        val sent = home.run { perform(search.confirmedByUser()) {}; shadowOf(this).nextStartedActivity }
        assertEquals("Quel est mon solde bancaire", sent.data?.getQueryParameter("q"))
    }

    @Test fun personalWeatherNeverReachesAnAppOrTheWeb() {
        val mixed = Command.Weather("et quels sont mes rendez-vous")
        nothingLeaves(mixed)
        register(weather, "Forecast")
        register(Intent(Intent.ACTION_SEARCH).setPackage(pkg), "Search")
        nothingLeaves(mixed)
        nothingLeaves(Command.Search("météo et ouvre mon agenda"))
    }
}
