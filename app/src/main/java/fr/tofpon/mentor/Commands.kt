package fr.tofpon.mentor

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

sealed class Command(val label: String) {
    class Alarm(val time: LocalTime) : Command("Alarme à $time")
    class Timer(val minutes: Int) : Command("Minuteur · $minutes min")
    class Search(val query: String) : Command("Recherche web · $query")
    class Meeting(val title: String, val date: LocalDate, val time: LocalTime) :
        Command("$title · ${date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} à $time")
}

object Commands {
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
    }

    val clockGrammar = buildList {
        for ((word, value) in numbers) {
            val n = word.replace('-', ' ')
            if (value < 24) {
                val unit = if (value == 1) "heure" else "heures"
                add("alarme à $n $unit et demie")
                add("réveille moi à $n $unit et quart")
            }
            if (value > 0) add("minuteur de $n minutes")
        }
        addAll(listOf("mets une alarme à", "lance un minuteur de", "minute", "demi", "[unk]"))
    }

    private fun number(s: String) = s.toIntOrNull() ?: numbers[s.replace(' ', '-')]
    private fun time(value: String): LocalTime? {
        val match = Regex("""(.+?) *(?:heures?|h|:) *(.*)""").matchEntire(value) ?: return null
        val hour = number(match.groupValues[1]) ?: return null
        val minutes = when (val end = match.groupValues[2]) {
            "" -> 0
            "et demie", "et demi" -> 30
            "et quart" -> 15
            else -> number(end) ?: return null
        }
        return if (hour in 0..23 && minutes in 0..59) LocalTime.of(hour, minutes) else null
    }

    fun parse(input: String, today: LocalDate = LocalDate.now()): Command? {
        val raw = input.trim().replace(Regex("""\s+"""), " ")
        val s = raw.lowercase()
        Regex("""(?:recherche|cherche) (.+)""").matchEntire(s)?.let {
            return Command.Search(raw.substringAfter(' '))
        }
        Regex("""(?:mets? |lance )?(?:un )?minuteur (?:de )?(.+) minutes?""").matchEntire(s)?.let {
            return number(it.groupValues[1])?.takeIf { n -> n in 1..1440 }?.let(Command::Timer)
        }
        Regex("""(?:(?:mets? |crée )?(?:une )?alarme|réveille[- ]moi) à (.+)""").matchEntire(s)?.let {
            return time(it.groupValues[1])?.let(Command::Alarm)
        }
        Regex("""(?:(?:ajoute|crée) (?:un )?)?rendez[- ]vous (.+?) (demain|aujourd'hui|aujourd’hui) à (.+)""")
            .matchEntire(s)?.let {
                val date = if (it.groupValues[2] == "demain") today.plusDays(1) else today
                return Command.Meeting(raw.substring(it.groups[1]!!.range), date, time(it.groupValues[3]) ?: return null)
            }
        return null
    }
}
