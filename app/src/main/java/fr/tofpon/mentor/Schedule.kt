package fr.tofpon.mentor

import fr.tofpon.mentor.Command.Schedule
import fr.tofpon.mentor.Command.Schedule.Kind.*
import java.time.LocalDate
import java.time.LocalTime

private val dayRequest = Regex(
    """(?:(?:dis[- ]moi,? |montre[- ]moi |donne[- ]moi )?(?:qu['’]est[- ]ce que j['’]ai|j['’]ai quoi|""" +
        """qu['’]ai[- ]je|(?:quels sont )?mes (?:rendez[- ]vous|événements|évènements|rdv)|(?:mon |l['’])?agenda)""" +
        """(?: de| pour| au programme| dans mon agenda)? |(?:mon )?agenda d['’])(aujourd['’]hui|demain)"""
)
private val changeRequest = Regex(
    """(supprimer?|annuler?|effacer?|décaler?|déplacer?|reporter?|repousser?|avancer?) (?:le |la |mon |ma |un |une )?(prochaine? )?(?:rendez[- ]vous|rdv|réunion)(?: (.+))?"""
)
private val offset = Regex("""(?:(.*) )?(?:de |d['’])(.+?) *(minutes?|min|heures?|h)""")
private val sourceDay = Regex("""(?:^| )(?:de |d['’])?(demain|aujourd['’]hui)$""")

internal fun scheduleRequest(text: String, today: LocalDate): Schedule? {
    fun day(value: String) = if (value == "demain") today.plusDays(1) else today
    dayRequest.matchEntire(text)?.let { return Schedule(DAY, day(it.groupValues[1])) }
    val (verb, next, rest) = changeRequest.matchEntire(text)?.destructured ?: return null
    if (Regex("""[?!;]|\b(?:puis|ensuite|et (?:appelle|ouvre|supprime|déplace|décale))\b""").containsMatchIn(rest)) return null
    fun request(name: String, kind: Schedule.Kind, at: LocalTime? = null,
                date: LocalDate? = null, shift: Int? = null): Schedule? {
        val source = if (kind == DELETE) Regex("""(?:^| )à (.+)$""").find(name) else null
        val sourceTime = source?.let { Commands.time(it.groupValues[1]) ?: return null }
        val subject = name.removeSuffix(source?.value.orEmpty())
        val filter = sourceDay.find(subject)
        val exact = Commands.scheduleDate.find(subject)
        if (exact != null && exact.range.last != subject.lastIndex) return null
        val sourceDate = exact?.let {
            val (_, d, m, y) = it.destructured
            Commands.calendarDate(d, m, y, today) ?: return null
        } ?: filter?.let { day(it.groupValues[1]) }
        val title = subject.removeSuffix((exact ?: filter)?.value.orEmpty()).trim()
        return Schedule(kind, sourceDate, title, at, date, shift, next.isNotEmpty(), sourceTime)
    }
    if (verb.removeSuffix("r") in listOf("annule", "supprime", "efface")) return request(rest, DELETE)
    offset.matchEntire(rest)?.let {
        val (name, count, unit) = it.destructured
        if (unit.startsWith("heure") && count.trimEnd('-', ' ') == "une demi")
            return request(name, MOVE, shift = if (verb.startsWith("avance")) -30 else 30)
        val n = Commands.number(count)?.takeIf { value -> value in 1..1440 }
        if (n != null) {
            val minutes = n * if (unit.startsWith("h")) 60 else 1
            if (minutes > 1440) return null
            return request(name, MOVE, shift = if (verb.startsWith("avance")) -minutes else minutes)
        }
    }
    val exact = Commands.scheduleDate.find(rest)
    if (exact != null && exact.groupValues[1] != "du ") {
        val (_, d, m, y) = exact.destructured
        val date = Commands.calendarDate(d, m, y, today) ?: return null
        val time = Commands.time(rest.drop(exact.range.last + 1).trim().removePrefix("à ")) ?: return null
        return request(rest.take(exact.range.first).removeSuffix(" pour"), MOVE, time, date)
    }
    val relative = Regex("""(?:^| )(?:(?:pour|à) )?(demain|aujourd['’]hui) (?:à )?(.+)""").find(rest)
    if (relative != null && !rest.take(relative.range.first).endsWith(" de")) {
        val (date, time) = relative.destructured
        return request(rest.take(relative.range.first), MOVE, Commands.time(time) ?: return null, day(date))
    }
    val clock = Regex("""(?:^| )à (.+)""").find(rest) ?: return null
    return request(rest.take(clock.range.first), MOVE, Commands.time(clock.groupValues[1]) ?: return null)
}
