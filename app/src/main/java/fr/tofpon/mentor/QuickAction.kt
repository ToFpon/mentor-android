package fr.tofpon.mentor

// Make every future command choose its confirmation policy explicitly.
internal val Command.quick: Boolean
    get() = when (this) {
        // The dialer opens on the number and waits for the user: nothing to confirm twice.
        is Command.Dial -> number != null
        is Command.Navigate -> !aboutContact && !streetAddress.containsMatchIn(place)
        // A personal question never leaves the phone before the user has read it.
        is Command.Search -> confirmed || !personal
        is Command.Alarm, is Command.Timer, is Command.Torch,
        is Command.AddNote, is Command.Board, is Command.Widget, is Command.Weather, is Command.App, is Command.Volume,
        is Command.CalendarRequest, is Command.Meeting -> true
    }

/** The same command, approved by a gesture on the exact text shown to the user. */
internal fun Command.confirmedByUser(): Command =
    if (this is Command.Search && !confirmed) Command.Search(query, origin, confirmed = true, aboutContact = aboutContact) else this

/** Shown above a destination waiting for review. */
internal fun Command.Navigate.reviewMessage() =
    if (aboutContact) "Cette destination cite un de tes contacts · Vérifie avant l’envoi" else "Vérifie l’adresse"

/** Held back by [Privacy] until the user confirms this exact query. */
internal val Command.Search.personal: Boolean
    get() = aboutContact || Privacy.isPersonal(query, explicit = origin == Command.Search.Origin.EXPLICIT)

/** Confirmation button: a personal search names where it goes, « Confirmer » reads like a local lookup. */
internal fun Command.confirmLabel(default: String) =
    if (this is Command.Search && !quick) "Rechercher sur le Web" else default

/** Shown above a personal search waiting for review. */
internal fun Command.Search.reviewMessage() =
    if (aboutContact) "Cette question cite un de tes contacts · Rien n’est envoyé sans ton accord"
    else if (origin == Command.Search.Origin.IMPLIED) "Demande personnelle · Rien n’est envoyé sans ton accord"
    else "Recherche personnelle · Vérifie avant l’envoi"

// A leading house number or a French street type also covers numbers dictated in words.
private val streetAddress = Regex(
    """^(?:au |le |n[°º] ?)?[0-9]{1,4}(?:[a-z]|bis|ter)?(?:[ ,/-]|$)|(?:^|[ ,])(?:rue|avenue|av|boulevard|bd|chemin|impasse|allée|allee|place|quai|route|passage|square|cours|voie|résidence|lotissement|faubourg|promenade|chaussée)\.? +\S""",
    RegexOption.IGNORE_CASE
)
