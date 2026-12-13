package fr.tofpon.mentor

import java.text.Normalizer

/**
 * Second opinion on the wake word. Vosk with the grammar ["lola", "[unk]"] files any similar sound
 * under the name with full confidence: on the desktop Mentor, ten conversation sentences out of ten
 * ("maintenant", "mon tort", "monte"…) woke it up. The on-device dictation hears the whole utterance,
 * name included, and only accepts it when the transcript starts with the name.
 */
internal object WakeCheck {
    enum class Input { IGNORE, LIVE, REPLAY }

    // Only replay a possible command. Android can return NO_MATCH for a short isolated name.
    fun input(text: String, word: String): Input = when {
        text == word -> Input.LIVE
        text.startsWith("$word [unk]") -> Input.REPLAY
        else -> Input.IGNORE
    }

    // Forms seen on the desktop Mentor, accents and case ignored. Under a loud TV the first
    // syllable of Athéna is often lost ("téna"). "Athènes" stays out: it is the usual false alarm.
    private val variants = mapOf(
        "mentor" to setOf("mentor", "mentors", "mentore", "menteur", "menteurs"),
        "lola" to setOf("lola", "lolla", "lolah", "lolas"),
        "athena" to setOf("athena", "atena", "athenas", "tena", "thena")
    )
    private val interjections = setOf("he", "eh", "hey", "oh", "ok", "okay", "dis", "allo")
    private val words = Regex("""[\p{L}\p{N}'’-]+""")

    fun fold(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("""\p{M}+"""), "").replace(Regex("""[^a-z0-9]"""), "")

    private fun forms(name: String): Set<String> = fold(name).let { variants[it] ?: setOf(it) }

    /**
     * What follows the name when the transcript starts with it, after at most one interjection
     * ("hé Lola"): "" for the name alone, null when the name is not there.
     */
    fun rest(transcript: String, name: String): String? {
        val accepted = forms(name)
        val tokens = words.findAll(transcript).toList()
        var i = 0
        if (tokens.size > 1 && fold(tokens[0].value) in interjections) i = 1
        if (i >= tokens.size) return null
        val end = when {
            fold(tokens[i].value) in accepted -> tokens[i].range.last
            // Split forms: "à téna", "men tor".
            i + 1 < tokens.size && fold(tokens[i].value + tokens[i + 1].value) in accepted -> tokens[i + 1].range.last
            else -> return null
        }
        return transcript.substring(end + 1).trimStart { it.isWhitespace() || it in ",:;!.-" }.trim()
    }
}
