package fr.tofpon.mentor

// Make every future command choose its confirmation policy explicitly.
internal val Command.quick: Boolean
    get() = when (this) {
        is Command.Dial -> false
        is Command.Alarm, is Command.Timer, is Command.Torch, is Command.Search,
        is Command.Weather, is Command.Navigate, is Command.App, is Command.Volume,
        is Command.Meeting -> true
    }
