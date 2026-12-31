package fr.tofpon.mentor

import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.ZoneId
import java.time.format.DateTimeFormatter

sealed class Command(val label: String) {
    class Torch(val on: Boolean) : Command(if (on) "Allumer la lampe torche" else "Éteindre la lampe torche")
    class Volume(val percent: Int) : Command("Volume multimédia à $percent pour cent")
    class App(val name: String) : Command("Ouvrir $name")
    class Dial(val name: String, val demand: Boolean = false) :
        Command(spokenNumber(name)?.let { "Composer le $it" } ?: if (demand) "Appeler $name" else "Préparer un appel à $name") {
        /** A number said instead of a contact: shown in the dialer, never called by Mentor. */
        val number = spokenNumber(name)
    }
    /** [aboutContact]: « chez Julie Morel », set by [parseRequest]. */
    class Navigate(val place: String, val aboutContact: Boolean = false) : Command("Itinéraire vers $place")
    class AddNote(val body: String) : Command("Nouvelle note")
    class Board(val id: String, val days: Int? = null) : Command("Tableau de bord")
    class Widget(val id: Int) : Command("Afficher le widget")
    class Weather(val location: String) : Command("Rechercher la météo $location".trim())
    class Alarm(val time: LocalTime) : Command("Alarme à $time")
    class Timer(val minutes: Int) : Command("Minuteur · $minutes min")
    /**
     * [confirmed]: the user approved this exact query on screen (see [Privacy]).
     * [aboutContact]: the question names someone from the contacts, set by [parseRequest].
     */
    class Search(val query: String, val origin: Origin = Origin.EXPLICIT, val confirmed: Boolean = false,
                 val aboutContact: Boolean = false) :
        Command("Recherche web · $query") {
        enum class Origin { EXPLICIT, IMPLIED }
    }
    sealed class CalendarRequest(label: String) : Command(label)
    class Schedule(val kind: Kind, val day: LocalDate? = null, val title: String = "",
                   val at: LocalTime? = null, val destination: LocalDate? = null,
                   val shiftMinutes: Int? = null, val first: Boolean = false,
                   val sourceTime: LocalTime? = null) : CalendarRequest(
        if (kind == Kind.DAY && day != null) "Agenda du " + day.format(DateTimeFormatter.ofPattern("dd/MM")) else kind.caption
    ) {
        enum class Kind(val caption: String) {
            EVENT("Prochain événement"), BIRTHDAY("Prochain anniversaire"), DAY("Agenda du jour"),
            DELETE("Supprimer un rendez-vous"), MOVE("Déplacer un rendez-vous")
        }
        val editing get() = kind == Kind.DELETE || kind == Kind.MOVE
    }
    object NextMeeting : CalendarRequest("Prochain rendez-vous")
    class Meeting(val title: String, val date: LocalDate, val time: LocalTime) :
        Command("$title · ${date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} à $time")
}

// French emergency services by name. Any other name is looked up in the contacts.
private val emergencies = mapOf("samu" to "15", "police" to "17", "police secours" to "17", "gendarmerie" to "17",
    "pompiers" to "18", "urgences" to "112", "quinze" to "15", "dix sept" to "17", "dix huit" to "18", "cent douze" to "112")

private fun spokenNumber(name: String): String? {
    val said = name.trim().replace(Regex("""^(?:l[ea]s? |au )""", RegexOption.IGNORE_CASE), "")
    emergencies[said.key()]?.let { return it }
    return said.replace(Regex("""[\s\p{Zs}.-]"""), "").takeIf { it.matches(Regex("""\+?[0-9]{2,15}""")) }
}

object Commands {
    // Only positive search cues: a failed alarm, contact or appointment must stay local.
    private val webQuestion = Regex(
        """(?:(?:qui|quoi|quand|comment|pourquoi|combien|où|quels?|quelles?|que|est[- ]ce que|c['’]est quoi|qu['’]est[- ]ce que) +""" +
            """|qu['’](?:est[- ]ce qu['’]|a\b|est\b)|(?:la )?date de (?:naissance|décès|création|sortie) (?:de |du |des |d['’])).+""",
        RegexOption.IGNORE_CASE
    )
    private val explicitSearch = Regex(
        """(?:cherche[- ]moi|trouve[- ]moi|recherche|cherche|rechercher)(?: sur (?:internet|le web))? (.+)""",
        RegexOption.IGNORE_CASE
    )
    // « Quel temps » alone or with a weather verb; « quel temps de cuisson… » is not a forecast.
    private val weather = Regex(
        """(?:(?:(?:quelle est |donne[- ]moi )?la )?météo|quel temps( (?:fait[- ]il|fait il|il fait|fera[- ]t[- ]il|il fera|va[- ]t[- ]il faire))?)(?: (.+))?"""
    )
    // A second instruction after a forecast or a question (« …, appelle Paul », « … et ouvre mon agenda »,
    // « … ? Appelle Paul »: the dictation keeps the inner punctuation, « … et après appelle Paul »):
    // nothing is guessed and nothing leaves automatically, the text goes back to the user.
    private val secondInstruction = Regex(
        """(?: *[,;.!?]| et(?: après| puis| ensuite)?| puis| ensuite| après) +(?:appelle|ouvre|lance|mets|allume|éteins|cherche|recherche|navigue|ajoute|""" +
            """crée|réveille|envoie|emmène|guide|rappelle|joue|trouve|annule|ferme|arrête|démarre|active|""" +
            """désactive|programme|règle|note|écris|dis|donne)(?![\p{L}])""",
        RegexOption.IGNORE_CASE
    )
    private val bareTemps = Regex("""^quel temps(?: |$)""")
    private val momentOrPlace = Regex("""(?:à|a|au|aux|en|pour|sur|dans|demain|ce|cet|cette|aujourd['’]hui)(?: |$).*""")

    // A place and a moment: a few words, a single clause, nothing personal.
    private fun forecastPlace(location: String) = location.isEmpty() ||
        location.split(' ').size <= 7 && !Regex("""[?!;:]| et |\bpuis\b""").containsMatchIn(location) &&
        Privacy.mayLeave(location)

    private val route = Regex(
        """(?:(?:lance (?:un |le )?)?(?:itinéraire|trajet) (?:vers|pour)(?: aller(?= chez)| aller (?:à|au|en))?|navigu(?:e|er) vers|emmène[- ]moi (?:à|au)|guide[- ]moi vers) (.+)""",
        RegexOption.IGNORE_CASE
    )

    private val small = "zéro un deux trois quatre cinq six sept huit neuf dix onze douze treize quatorze quinze seize dix-sept dix-huit dix-neuf".split(" ")
    private val numbers = buildMap {
        small.forEachIndexed { index, word -> put(word, index) }
        put("une", 1)
        listOf("vingt", "trente", "quarante", "cinquante").forEachIndexed { i, tens ->
            for (unit in 0..9) {
                val suffix = when (unit) {
                    0 -> ""
                    1 -> "-et-un"
                    else -> "-" + small[unit]
                }
                put(tens + suffix, 20 + i * 10 + unit)
            }
        }
        put("vingt-et-une", 21)
        for (i in 0..19) {
            val suffix = if (i == 1) "et-un" else small[i]
            put(if (i == 0) "soixante" else "soixante-$suffix", 60 + i)
            put(if (i == 0) "quatre-vingts" else "quatre-vingt-" + small[i], 80 + i)
        }
        put("soixante-et-onze", 71)
        put("quatre-vingt", 80)
        put("cent", 100)
    }

    internal fun number(s: String) = s.toIntOrNull() ?: numbers[s.replace(' ', '-')]
    private fun minutesPart(end: String): Int? = when (end) {
        "" -> 0
        "et demie", "et demi" -> 30
        "et quart" -> 15
        else -> number(end.removeSuffix(" minutes").removeSuffix(" minute").removeSuffix(" min"))
    }

    // "sept heures du soir", "trois heures de l'après-midi", "six heures du matin".
    private val period = Regex(""" +(du matin|du soir|de l['’] ?après[- ]midi|de l['’] ?aprem)$""")

    /** A time with at most ONE part of the day: "sept heures du matin du soir" is refused, not 19 h. */
    internal fun time(value: String): LocalTime? {
        val part = period.find(value) ?: return clock(value)
        val words = value.substring(0, part.range.first)
        val plain = clock(words) ?: return null
        if (part.groupValues[1] != "du matin" && beforeNoon(words, plain)) return null
        if (plain.hour !in 1..11) return null       // "midi du soir", "quinze heures du matin": ambiguous
        return if (part.groupValues[1] == "du matin") plain else plain.plusHours(12)
    }

    /** « midi moins le quart », « 12 h moins dix »: 11:45 has no evening twin, unlike « 11 h 45 ». */
    private fun beforeNoon(words: String, at: LocalTime) = at.hour == 11 && " moins " in words

    /** « huit heures moins le quart », « minuit moins cinq ». */
    private fun before(hour: Int, end: String): LocalTime? {
        val minutes = when (val value = end.removePrefix("moins ").removeSuffix(" minutes")) {
            "le quart", "un quart" -> 15
            else -> number(value) ?: return null
        }
        return if (minutes in 1..30) LocalTime.of(hour, 0).minusMinutes(minutes.toLong()) else null
    }

    // The « h » of « dix-huit » is no hour sign.
    private const val HOUR = """heures?|[hH](?!\p{L})"""

    private fun clock(value: String): LocalTime? {
        val noon = Regex("""(midi|minuit) *(.*)""").matchEntire(value)
        val hour: Int
        val minutes: Int
        if (noon != null) {
            hour = if (noon.groupValues[1] == "midi") 12 else 0
            if (noon.groupValues[2].startsWith("moins ")) return before(hour, noon.groupValues[2])
            minutes = minutesPart(noon.groupValues[2]) ?: return null
        } else {
            val match = Regex("""(.+?) *(?:$HOUR|:) *(.*)""").matchEntire(value) ?: return null
            hour = number(match.groupValues[1]) ?: return null
            // « une heure moins dix » is 0:50 or 12:50: refused, never guessed.
            if (match.groupValues[2].startsWith("moins ")) return if (hour in 2..23) before(hour, match.groupValues[2]) else null
            minutes = minutesPart(match.groupValues[2]) ?: return null
        }
        return if (hour in 0..23 && minutes in 0..59) LocalTime.of(hour, minutes) else null
    }

    /** Timer length in minutes: "5 minutes", "une heure", "1 h 30", "une heure et demie", "une demi-heure". */
    private fun duration(value: String): Int? {
        val v = value.trim()
        when (v) {
            "une demi-heure", "une demi heure", "demi-heure" -> return 30
            "un quart d'heure", "un quart d’heure" -> return 15
            "trois quarts d'heure", "trois quarts d’heure" -> return 45
        }
        // "une heure trente minutes": not minutes alone, the hours branch below reads it.
        Regex("""(.+?) *(?:minutes?|min)""").matchEntire(v)?.let { m -> number(m.groupValues[1])?.let { return it } }
        val match = Regex("""(.+?) *(?:$HOUR) *(.*)""").matchEntire(v) ?: return null
        val hours = number(match.groupValues[1]) ?: return null
        val minutes = minutesPart(match.groupValues[2]) ?: return null
        return if (minutes in 0..59) hours * 60 + minutes else null
    }

    /**
     * Horloge sets the NEXT occurrence of an alarm: "demain" is only accepted when that occurrence is
     * indeed tomorrow (the time has already passed today), otherwise the alarm would ring today.
     */
    private fun alarm(value: String, now: LocalTime): Command.Alarm? {
        val tomorrow = Regex("""(?:demain(?: (matin|soir))? (?:(?:à|a|pour) )?(.+)|(.+?) demain(?: (matin|soir))?)""")
            .matchEntire(value)
        if (tomorrow == null) return time(value)?.let(Command::Alarm)
        val g = tomorrow.groupValues
        val spoken = g[2].ifEmpty { g[3] }
        val at = when (val moment = g[1].ifEmpty { g[4] }) {
            "" -> time(spoken)
            // A quick action can run without confirmation: a contradiction is refused, never guessed
            // (Codex review: "demain matin à 19 h", "demain soir à 7 h du matin", "demain soir à midi").
            else -> when (period.find(spoken)?.groupValues?.get(1)) {
                null -> clock(spoken)?.let { plain ->
                    when {
                        moment == "soir" && beforeNoon(spoken, plain) -> null
                        moment == "matin" && plain.hour in 1..11 -> plain
                        moment == "soir" && plain.hour in 5..11 -> plain.plusHours(12)   // neuf heures → 21 h
                        moment == "soir" && plain.hour in 17..23 -> plain                // 21 h stays 21 h
                        else -> null
                    }
                }
                "du $moment" -> time(spoken)?.takeIf { moment != "soir" || it.hour in 17..23 }
                else -> null
            }
        } ?: return null
        return if (at.isBefore(now)) Command.Alarm(at) else null
    }

    private const val MEETING_START = """(?:(?:ajoute|crée) (?:un )?)?rendez[- ]vous (.+?) """
    private const val RELATIVE = """(après[- ]demain|demain|aujourd'hui|aujourd’hui)"""
    private val weekDays = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
    private val weekDayMeeting = Regex(MEETING_START + "(${weekDays.joinToString("|")})( prochain)?,? (?:à )?(.+)")

    /** The next such day. Said on that very day without « prochain », it may mean today: refused. */
    private fun weekDay(name: String, next: Boolean, today: LocalDate): LocalDate? {
        val days = (weekDays.indexOf(name) + 1 - today.dayOfWeek.value + 7) % 7
        return if (days > 0) today.plusDays(days.toLong()) else if (next) today.plusDays(7) else null
    }
    private val meetingWithAt = Regex(MEETING_START + RELATIVE + " à (.+)")
    private val meetingWithoutAt = Regex(MEETING_START + RELATIVE + " (.+)")

    private val months = mapOf(
        "janvier" to 1, "février" to 2, "fevrier" to 2, "mars" to 3, "avril" to 4,
        "mai" to 5, "juin" to 6, "juillet" to 7, "août" to 8, "aout" to 8,
        "septembre" to 9, "octobre" to 10, "novembre" to 11, "décembre" to 12, "decembre" to 12
    )
    private val monthNames = months.keys.joinToString("|")
    private val dayWords = numbers.filterValues { it in 1..31 }.keys.joinToString("|") { it.replace("-", "[- ]") }
    private val calendarDay = """(?:le (?:premier|$dayWords)|(?:le )?(?:1er|[0-9]{1,2}))"""
    private val datedMeetingPattern = Regex(
        MEETING_START + """($calendarDay) ($monthNames)(?: ([0-9]{4}))?,? (?:à )?(.+)""",
        RegexOption.IGNORE_CASE
    )
    private val dateInTitle = Regex("""(?:^| )$calendarDay (?:$monthNames)(?= |,|$)""")
    private val relativeInTitle = Regex("""(?:^| )$RELATIVE(?= |,|$)""")

    internal val scheduleDate = Regex("""(?:^| )((?:du |au )?)($calendarDay) ($monthNames)(?: ([0-9]{4}))?(?= |$)""")
    internal fun calendarDate(dayText: String, monthText: String, yearText: String, today: LocalDate): LocalDate? {
        val day = when (val word = dayText.lowercase().removePrefix("le ")) {
            "1er", "premier" -> 1
            else -> number(word) ?: return null
        }
        val month = months[monthText.lowercase()] ?: return null
        val md = try { MonthDay.of(month, day) } catch (_: java.time.DateTimeException) { return null }
        var year = yearText.toIntOrNull() ?: today.year
        if (yearText.isEmpty()) {
            if (md < MonthDay.from(today)) year++
            // MonthDay.atYear would silently turn 29 February into 28 February.
            while (!md.isValidYear(year)) year++
        }
        if (!md.isValidYear(year)) return null
        return md.atYear(year).takeUnless { it < today }
    }

    private fun upcoming(date: LocalDate, at: LocalTime, today: LocalDate, now: LocalTime) =
        (date > today || date == today && at > now) &&
            // Do not let Android shift a nonexistent local time during the spring clock change.
            ZoneId.systemDefault().rules.getValidOffsets(date.atTime(at)).isNotEmpty()

    private fun datedMeeting(match: MatchResult, today: LocalDate, now: LocalTime): Command.Meeting? {
        val (title, dayText, monthText, yearText, clock) = match.destructured
        val name = title.trimEnd(',', ' ')
        val lower = name.lowercase()
        if (lower == "le" || name.none(Char::isLetterOrDigit) ||
            dateInTitle.containsMatchIn(lower) || relativeInTitle.containsMatchIn(lower)) return null
        val date = calendarDate(dayText, monthText, yearText, today) ?: return null
        val at = time(clock.lowercase()) ?: return null
        if (!upcoming(date, at, today, now)) return null
        return Command.Meeting(name, date, at)
    }

    // « lance une alarme à 7 h » is no application. « lance Réveil » still is.
    private val clockWord = Regex("""minuteur|timer|^une? (?:alarme|réveil) """)

    // Match the entire request. A title, a search or a second action is not a lookup.
    private val nextMeeting = Regex(
        """(?:(?:dis[- ]moi,?|(?:est[- ]ce que )?tu peux me dire|peux[- ]tu me dire) )?""" +
            """(?:(?:quel(?:le)? est|quand (?:est|a lieu)|c['’]est quand|à quelle heure est|""" +
            """(?:donne[- ]moi )?(?:la date|l['’]heure) de) )?""" +
            """(?:(?:mon|le) prochain (?:rendez[- ]vous|rdv|év[èé]nement|evenement|anniversaire)|(?:ma|la) prochaine réunion)"""
    )

    // « …, merci » ends a request, unless the words are the content itself: see [parse].
    private val courtesyFirst = Regex("""^s['’]il (?:te|vous) pla[iî]t,? """, RegexOption.IGNORE_CASE)
    private val courtesyLast = Regex(""",? (?:s['’]il (?:te|vous) pla[iî]t|merci)[ .!]*$""", RegexOption.IGNORE_CASE)
    // « mets-moi un réveil », « ouvre-moi Firefox ». Not « appelle-moi un taxi ».
    private val forMe = Regex("""^(mets?|ouvre|lance|fais)[- ]moi (?=.)""", RegexOption.IGNORE_CASE)

    fun parse(input: String, today: LocalDate = LocalDate.now(), now: LocalTime = LocalTime.now()): Command? {
        // Before the request it is never content.
        val said = input.trim().replace(Regex("""[\s\p{Zs}]+"""), " ").replace(courtesyFirst, "")
            .replace(forMe) { it.groupValues[1] + " " }
        val whole = understand(said, today, now)
        val short = said.replace(courtesyLast, "").trim()
        val plain = short.trimEnd('.', '!', '…', ' ')
        // A dictated note is content: « Note Paul a dit non annule » is kept.
        if (refusal.matches(plain) || whole !is Command.AddNote && cancelled.matches(plain)) return null
        if (short == said) return whole
        // At the end it may be: « cherche le mot merci », « que veut dire merci ». The whole text decides first.
        if (whole is Command.AddNote || whole is Command.Search && whole.origin == Command.Search.Origin.EXPLICIT) return whole
        val polite = understand(short, today, now)
        return if (whole is Command.Search && (polite == null || polite is Command.Search)) whole else polite
    }

    // « cherche pas ça », « ouvre pas Firefox », « cherche une recette, non annule ». Not « cherche Pas de printemps ».
    private val refusal = Regex(
        """(?:cherche|recherche|trouve)(?:[- ]moi)? (?:(?:pas|plus) (?:ça|cela)(?: .*)?|rien(?: du tout)?)|""" +
            """(?:appelle|ouvre|lance|navigue)(?:[- ]moi)? (?:pas|plus|jamais|rien)(?: .*)?|note (?:pas|rien)(?: ça| cela)?""",
        RegexOption.IGNORE_CASE
    )
    // Dictation adds its own punctuation: « … de Julie. Non. Annule. »
    private val cancelled = Regex(""".+(?:[,.;:!?…] *| non[ ,.;:!?…]+)(?:non[ ,.;:!?…]+)?""" +
        """(?:annule[rz]?(?: (?:tout|ça|cela))?|laisse tomber)""", RegexOption.IGNORE_CASE)

    private fun understand(raw: String, today: LocalDate, now: LocalTime): Command? {
        Regex("""(?:note|prends (?:une )?note|ajoute (?:une )?note)[ ,:]+([^ ,:].*)""", RegexOption.IGNORE_CASE)
            .matchEntire(raw)?.let { return Command.AddNote(it.groupValues[1]) }
        val s = raw.lowercase()
        val question = s.trimEnd('?', '!', '.', ' ')
        scheduleRequest(question, today)?.let { return it }
        if (nextMeeting.matches(question)) return when {
            question.endsWith("anniversaire") -> Command.Schedule(Command.Schedule.Kind.BIRTHDAY)
            question.endsWith("nement") -> Command.Schedule(Command.Schedule.Kind.EVENT)
            else -> Command.NextMeeting
        }
        Regex("""(allumer?|éteins|éteint|éteindre) (?:la )?(?:lampe torche|torche)""").matchEntire(s)?.let {
            return Command.Torch(it.groupValues[1].startsWith("allume"))
        }
        Regex("""(?:mets? )?(?:le )?(?:volume|son) (?:à )?(.+?) *(?:%|pour cent)""").matchEntire(s)?.let {
            return number(it.groupValues[1])?.takeIf { n -> n in 0..100 }?.let(Command::Volume)
        }
        weather.matchEntire(s.removeSuffix("?").trim())?.let {
            if (secondInstruction.containsMatchIn(s)) return null
            val location = it.groupValues[2].removePrefix("pour ")
            val bare = bareTemps.containsMatchIn(s) && it.groupValues[1].isEmpty()
            // « Quel temps fait-il et quels sont mes rendez-vous ? » is not a place: never sent as weather.
            if ((!bare || it.groupValues[2].isEmpty() || momentOrPlace.matches(it.groupValues[2])) &&
                forecastPlace(location)) return Command.Weather(location)
        }
        Regex("""(?:lance |fais )une recherche (?:sur |de |pour )?(.+)""").matchEntire(s)?.let {
            return Command.Search(raw.substring(it.groups[1]!!.range))
        }
        route.matchEntire(raw)?.let {
            val place = it.groupValues[1].trimEnd('.', '!', '?').trim()
            return place.takeIf { name -> name.any(Char::isLetterOrDigit) }?.let { name -> Command.Navigate(name) }
        }
        Regex("""(ouvre|lance|appelle) (.+)""").matchEntire(s)?.let {
            val target = raw.substring(it.groups[2]!!.range)
            when (it.groupValues[1]) {
                "appelle" -> return Command.Dial(target)
                "ouvre" -> return Command.App(target)
                "lance" -> if (!clockWord.containsMatchIn(it.groupValues[2])) return Command.App(target)
            }
        }
        explicitSearch.matchEntire(raw)?.let {
            return Command.Search(it.groupValues[1])
        }
        Regex("""(?:mets? |lance )?(?:un )?(?:minuteur|timer) (?:de |d'|d’|pour |dans )?(.+)""").matchEntire(s.trimEnd('.', '!'))?.let {
            return duration(it.groupValues[1])?.takeIf { n -> n in 1..1440 }?.let(Command::Timer)
        }
        Regex("""(?:(?:mets? |crée |lance |programme |règle )?(?:une )?alarme|(?:mets? |lance |programme |règle )?(?:un )?réveil(?:le)?|réveille[- ]moi) *(?:,|:)? +(?:(?:à|a|pour) )?(.+)""")
            .matchEntire(s.trimEnd('.', '!', '?').trim())?.let {
            // A delay is a timer: Horloge has no alarm « in twenty minutes ».
            val value = it.groupValues[1]
            if (value.startsWith("dans ")) return duration(value.removePrefix("dans "))?.takeIf { n -> n in 1..1440 }?.let(Command::Timer)
            return alarm(value, now)
        }
        datedMeetingPattern.matchEntire(raw.trimEnd('.', '!', '?', ' '))?.let {
            return datedMeeting(it, today, now)
        }
        // Prefer an explicit date + "à" even if the title itself contains "demain".
        val meeting = meetingWithAt.matchEntire(s) ?: meetingWithoutAt.matchEntire(s)
        if (meeting != null) {
            if (dateInTitle.containsMatchIn(meeting.groupValues[1])) return null
            val date = when {
                meeting.groupValues[2].startsWith("après") -> today.plusDays(2)
                meeting.groupValues[2] == "demain" -> today.plusDays(1)
                else -> today
            }
            val at = time(meeting.groupValues[3]) ?: return null
            if (!upcoming(date, at, today, now)) return null
            return Command.Meeting(raw.substring(meeting.groups[1]!!.range), date, at)
        }
        weekDayMeeting.matchEntire(s)?.let {
            val title = it.groupValues[1]
            if (dateInTitle.containsMatchIn(title) || relativeInTitle.containsMatchIn(title)) return null
            val date = weekDay(it.groupValues[2], it.groupValues[3].isNotEmpty(), today) ?: return null
            val at = time(it.groupValues[4]) ?: return null
            return if (upcoming(date, at, today, now)) Command.Meeting(raw.substring(it.groups[1]!!.range), date, at) else null
        }
        if (webQuestion.matches(raw))
            return if (secondInstruction.containsMatchIn(raw)) null else Command.Search(raw, Command.Search.Origin.IMPLIED)
        return null
    }
}
