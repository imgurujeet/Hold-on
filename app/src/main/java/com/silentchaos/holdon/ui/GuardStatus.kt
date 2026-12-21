package com.silentchaos.holdon.ui

/**
 * The two lines of text under the guard on the home screen: what state
 * protection is in, and what to do about it.
 *
 * Pure and unit-tested, because this is the one piece of copy that has to be
 * right. A person glances at this screen for half a second before putting the
 * phone down on a cafe counter; if it says the wrong thing they walk away
 * believing they are protected when they are not.
 *
 * Every idle state names the next move rather than the absence of one. "Not
 * watching" told people what the app was failing to do; "Needs a charger" tells
 * them how to fix it, in the same breath and the same space.
 */
data class GuardStatus(
    /** What is happening, in three or four words. */
    val headline: String,
    /** The next thing the person can do, or what being armed means. */
    val support: String
)

object GuardCopy {

    /** The alarm's headline when it is armed, in either of its two jobs. */
    const val ON_GUARD = "On guard"

    /** Smart Safety's headline while a check-in is open and it is watching. */
    const val LOOKING_OUT = "Looking out for you"

    fun describe(
        mode: ProtectionModeUI,
        armed: Boolean,
        charging: Boolean
    ): GuardStatus = when (mode) {

        ProtectionModeUI.CHARGER -> when {
            armed -> GuardStatus(
                ON_GUARD,
                "Pull the cable out and the alarm goes off."
            )
            charging -> GuardStatus(
                "Ready to arm",
                "Tap Hold On, then leave the phone charging."
            )
            else -> GuardStatus(
                "Needs a charger",
                "Plug one in first — this mode listens for the cable coming out."
            )
        }

        ProtectionModeUI.PICKPOCKET -> when {
            armed -> GuardStatus(
                ON_GUARD,
                "Lock the screen. A sudden grab or pull sets off the alarm."
            )
            charging -> GuardStatus(
                "Unplug first",
                "Pocket mode needs the phone loose, not on a cable."
            )
            else -> GuardStatus(
                "Ready to arm",
                "Tap Hold On before the phone goes in your pocket or bag."
            )
        }
    }

    /**
     * Smart Safety's version of the same two lines.
     *
     * A separate function because Smart Safety is not an alarm mode: it runs
     * alongside the alarm and is never disarmed by it. It is also not a thing
     * that runs — being armed is a stored setting, and its monitor starts only
     * when a check-in opens — so "armed and waiting" and "looking out for you"
     * are different states and the screen says which one it is in. The honesty
     * rule stands: it may claim to be looking out only while a check-in is
     * really open and an alert would have somewhere to go.
     */
    fun describeSafety(
        enabled: Boolean,
        checkInOpen: Boolean,
        blockingCount: Int,
        limited: Boolean
    ): GuardStatus = when {
        !enabled -> GuardStatus(
            "Ready to set up",
            "Turn Smart Safety on for check-ins and trusted contacts."
        )
        blockingCount > 0 -> GuardStatus(
            "Can't alert anyone",
            if (blockingCount == 1) "One thing to fix first — open Smart Safety."
            else "$blockingCount things to fix first — open Smart Safety."
        )
        checkInOpen -> GuardStatus(
            LOOKING_OUT,
            "Answer the check-in, or your contacts are told where you are."
        )
        limited -> GuardStatus(
            "Armed and waiting",
            "Working, with limits. Open Smart Safety to see what's missing."
        )
        else -> GuardStatus(
            "Armed and waiting",
            "Nothing runs in the background. It wakes up when a check-in starts."
        )
    }
}
