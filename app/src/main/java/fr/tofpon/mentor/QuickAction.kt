package fr.tofpon.mentor

// Make every future command choose its confirmation policy explicitly.
internal val Command.quick: Boolean
    get() = when (this) {
        is Command.Dial -> false
        is Command.Navigate -> !streetAddress.containsMatchIn(place)
        is Command.Alarm, is Command.Timer, is Command.Torch, is Command.Search,
        is Command.Weather, is Command.App, is Command.Volume,
        is Command.Meeting -> true
    }

// A leading house number or a French street type also covers numbers dictated in words.
private val streetAddress = Regex(
    """^(?:au |le |n[°º] ?)?[0-9]{1,4}(?:[a-z]|bis|ter)?(?:[ ,/-]|$)|(?:^|[ ,])(?:rue|avenue|av|boulevard|bd|chemin|impasse|allée|allee|place|quai|route|passage|square|cours|voie|résidence|lotissement|faubourg|promenade|chaussée)\.? +\S""",
    RegexOption.IGNORE_CASE
)
