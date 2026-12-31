package fr.tofpon.mentor

/**
 * Decides whether a text may leave the phone (web search, weather lookup) without the user
 * having seen it. Personal requests and questions about the phone itself stay local: they
 * are shown for review and only a confirmation of that exact text sends them.
 *
 * False positives are accepted on purpose (« Mon voisin Totoro »): they cost one tap.
 */
internal object Privacy {
    // The text is normalized first: lowercase, « ’ » as « ' », hyphens as spaces. Dictation writes
    // « est-ce que » or « est ce que », « rendez-vous » or « rendez vous »: every rule below uses spaces.

    // Request openers that only address Mentor: removed before looking for personal words,
    // so « tu peux me dire » or « donne-moi » do not count as « me » or « tu ».
    private val opener = Regex(
        """^(?:est ce que |par hasard |dis moi,? |s'il te plaît,? |""" +
            """(?:tu (?:peux|pourrais|sais|saurais)|(?:peux|pourrais|sais|saurais) tu)""" +
            """(?: me (?:dire|donner|trouver|rappeler|chercher|expliquer))? |""" +
            """(?:dis|donne|trouve|rappelle|explique|montre|cherche|recherche) moi,? |""" +
            """(?:je (?:voudrais|veux|aimerais|souhaite)|j'aimerais) (?:savoir|connaître) )"""
    )
    private const val W = """(?<![\p{L}\p{N}])"""
    private const val E = """(?![\p{L}\p{N}])"""
    // First person (« mon adresse », « où suis-je », « notre adresse ») and Mentor itself (« tu m'entends ? »).
    private val own = Regex(
        "$W(?:mon|ma|mes|je|me|moi|nous|nos)$E|${W}notre (?!dame$E)|$W[jm]'|$W(?:tu|toi)$E|${W}t'"
    )
    // The phone's own state, personal even without a possessive (« quelle est la prochaine alarme ? »).
    private val phoneState = Regex(
        "$W(?:batterie|alarmes?|réveils?|minuteurs?|agenda|prochain (?:anniversaire|év[èé]nement|evenement)|rendez vous|réunions?|contacts|" +
            "mot de passe|code pin|solde|traitement|médicaments?)$E|" +
            "${W}volume (?:actuel|du téléphone|sonore)$E|" +
            "${W}(?:quelle heure est il|il est quelle heure|quel jour sommes nous|on est quel jour|quel jour on est|" +
            "quelle est la date d'aujourd'hui|quelle date sommes nous|on est le combien)$E"
    )

    // « Est-ce que tu peux appeler Julie ? » asks Mentor to act, it is no question for the web.
    // Only « tu peux me dire / donner … » introduces a question.
    private val request = Regex(
        """^(?:est ce que )?(?:par hasard )?(?:tu (?:peux|pourrais|voudrais)|(?:peux|pourrais|voudrais) tu)""" +
            """(?! me (?:dire|donner|trouver|chercher|expliquer|rappeler)$E)$E"""
    )

    private fun normalized(text: String) = text.lowercase()
        .replace('’', '\'').replace(Regex("""[-‐‑–]"""), " ")
        .replace(Regex("""[\s\p{Zs}]+"""), " ")
        .trim().trimEnd('?', '!', '.', ' ')

    /** The text with Mentor's own openers removed, as seen by the privacy check. */
    internal fun core(text: String): String {
        var s = normalized(text)
        while (true) {
            val next = opener.find(s)?.let { s.substring(it.range.last + 1) } ?: return s
            s = next
        }
    }

    /**
     * [explicit]: the user asked for a web search (« cherche … »). Words about the phone are then
     * search terms (« cherche l'application Minuteur »); only the first person still holds it back.
     */
    fun isPersonal(text: String, explicit: Boolean = false): Boolean {
        if (request.containsMatchIn(normalized(text))) return true
        val core = core(text)
        return own.containsMatchIn(core) || !explicit && phoneState.containsMatchIn(core)
    }

    fun mayLeave(text: String, explicit: Boolean = false) = !isPersonal(text, explicit)

    private val token = Regex("""[\p{L}\p{N}-]+""")
    private val articles = setOf("l", "le", "la", "les", "du", "des", "un", "une", "au", "aux", "ce", "cet", "cette", "ces")
    private val titles = setOf("dr", "docteur", "m", "mr", "monsieur", "mme", "madame", "mlle", "maitre", "professeur")
    private val saints = setOf("saint", "sainte", "st", "ste")
    private val towards = setOf("a", "en", "au", "aux", "vers", "sur")

    /** [after]: the word before, [starts]: first word of a hyphenated token, « Martin » is not in « Saint-Martin ». */
    private class Word(val text: String, val capital: Boolean, val after: String, val starts: Boolean)

    private fun words(text: String) = text.key().split(' ').filter { it.isNotEmpty() }

    /**
     * Whether a question names someone from the contacts: their full [names] and their [firstNames].
     * Dictation capitalizes names: « Victor Hugo » is not the contact « Victor Martin », while « Victor » alone may be.
     * Without a capital, only a full name or a first name counts (« où habite léa »), never after an article:
     * « Quels sont les horaires du garage » is not about « Garage du Port ».
     * For a [place] (forecast, destination), « à Florence » is a city, « chez Florence » is someone.
     * A title is no name: « Mme Morel » is Morel.
     */
    fun namesContact(question: String, names: List<String>, firstNames: List<String>, place: Boolean = false): Boolean {
        val people = names.map(::words).map { all -> all.filter { it !in titles }.ifEmpty { all } }.filter { it.isNotEmpty() }
        val firsts = firstNames.map(::words).filter { it.isNotEmpty() && it.first() !in articles && it.first().length > 1 }
        val tokens = token.findAll(question).toList()
        val said = mutableListOf<Word>()
        for (item in tokens) words(item.value).forEachIndexed { index, word ->
            said.add(Word(word, item.value[0].isUpperCase(), said.lastOrNull()?.text.orEmpty(), index == 0))
        }
        fun found(name: List<String>, accept: (Word) -> Boolean) = said.windowed(name.size)
            .any { part -> part.map { it.text } == name && accept(part.first()) }

        val visited = said.dropWhile { it.text != "chez" }.drop(1).firstOrNull { it.text !in articles && it.text !in titles }
        if (visited != null && people.any { visited.text in it }) return true
        // « Mme Morel »: the word after a title. With a capital in a question, the whole name decides below (« Dr Martin Luther King »).
        if (said.any { word -> word.after in titles && word.text !in titles && word.text !in articles && word.text.length > 1 &&
                (place || !word.capital) && people.any { word.text in it } }) return true
        if (place) return people.any { it.size > 1 && found(it) { true } } ||
            (firsts + people.filter { it.size == 1 }).any { name ->
                found(name) { it.starts && it.after !in towards && it.after !in articles && it.after !in saints }
            }

        if (people.any { found(it) { true } }) return true
        if (firsts.any { name -> found(name) { it.starts && !it.capital && it.after !in articles && it.after !in saints } })
            return true
        val capitals = mutableListOf<MutableList<String>>()
        var previous = -2
        tokens.forEachIndexed { index, item ->
            if (index == 0 || !item.value[0].isUpperCase() || item.value.key() in titles) return@forEachIndexed
            // Two capitalized words in a row are one name, unless punctuation separates them.
            val joined = previous == index - 1 &&
                question.substring(tokens[previous].range.last + 1, item.range.first) == " "
            if (!joined) capitals.add(mutableListOf())
            capitals.last().addAll(words(item.value))
            previous = index
        }
        return capitals.any { name -> people.any { name.containsAll(it) || it.containsAll(name) } }
    }
}
