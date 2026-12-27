package com.arafeh.crew

import com.arafeh.myapps.sdk.CloudStatus

/** How the PC is, as far as this phone can tell. */
enum class Reach { NoPc, Checking, On, Off, NoInternet }

/**
 * Follows "Is the PC there?" of the contract: the PC answers every `phone` record with a new `pc`. It is off when it said so, or when
 * [PATIENCE] passed without an answer. Times are this phone's own; the PC's clock never counts.
 */
class PcWatch {
    private var asked = 0L // the first one that is still without an answer
    private var heard = 0L
    private var old = 0

    fun ping(now: Long) { if (asked == 0L) asked = now }
    /**
     * A `pc` record came. One that is much older than now was only waiting on the server and is no answer; when the PC's clock is wrong
     * every answer looks like that, so the second one of a visit counts.
     */
    fun heard(pc: Pc, before: Pc?, now: Long) {
        if (before != null && before.id == pc.id && pc.seenAt <= before.seenAt) return
        if (now - pc.seenAt !in -RECENT..RECENT && old++ == 0) return
        heard = now; asked = 0
    }
    /** Back on the screen: what was waiting for an answer before says nothing now. */
    fun again() { asked = 0; old = 0 }

    fun reach(pc: Pc?, cloud: CloudStatus, now: Long): Reach = when {
        pc == null -> Reach.NoPc
        cloud == CloudStatus.Offline && asked != 0L -> Reach.NoInternet
        !pc.on -> Reach.Off
        asked != 0L && now - asked > PATIENCE -> Reach.Off
        now - heard < FRESH -> Reach.On
        else -> Reach.Checking
    }

    companion object { const val PATIENCE = 20_000L; const val FRESH = 90_000L; private const val RECENT = 120_000L }
}
