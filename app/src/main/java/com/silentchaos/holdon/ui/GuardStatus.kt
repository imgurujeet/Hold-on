package com.silentchaos.holdon.ui

/**
 * The two lines of text under the guard on the home screen: what state
 * protection is in, and what to do about it.
 *
 * Pure and unit-tested, because this is the one piece of copy that has to be
 * right. A person glances at this screen for half a second before putting the
 * phone down on a café counter; if it says the wrong thing they walk away
 * believing they are protected when they are not.
 */
data class GuardStatus(
    /** What is happening, in three or four words. */
    val headline: String,
    /** The next thing the person can do, or what arming means. */
    val support: String
)

object GuardCopy {

    fun describe(
        mode: ProtectionModeUI,
        armed: Boolean,
        charging: Boolean
    ): GuardStatus = when (mode) {

        ProtectionModeUI.CHARGER -> when {
            armed -> GuardStatus(
                "Watching the charger",
                "Pull the cable out and the alarm goes off."
            )
            charging -> GuardStatus(
                "Ready to watch",
                "Tap Hold On, then leave the phone charging."
            )
            else -> GuardStatus(
                "Not watching",
                "Plug in a charger first — this mode listens for the cable coming out."
            )
        }

        ProtectionModeUI.PICKPOCKET -> when {
            armed -> GuardStatus(
                "Watching your pocket",
                "Lock the screen. A sudden grab or pull sets off the alarm."
            )
            charging -> GuardStatus(
                "Not watching",
                "Unplug the charger — pocket mode needs the phone loose."
            )
            else -> GuardStatus(
                "Not watching",
                "Tap Hold On before the phone goes in your pocket or bag."
            )
        }
    }
}
