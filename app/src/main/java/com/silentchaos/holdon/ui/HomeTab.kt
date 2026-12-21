package com.silentchaos.holdon.ui

/**
 * The three things HoldOn can do, as the home screen presents them.
 *
 * Only two of them are *engine modes*: the alarm watches the charger or it
 * watches for a grab, never both, which is why picking one of those also tells
 * [com.silentchaos.holdon.engine.SecurityEngine] which job it is on. Smart
 * Safety is a peer feature but not a peer mode — it runs alongside the alarm and
 * is never disarmed by looking at another tab. [engineMode] is null for exactly
 * that reason.
 */
enum class HomeTab(val label: String, val engineMode: ProtectionModeUI?) {
    CHARGER("Charging", ProtectionModeUI.CHARGER),
    PICKPOCKET("Pickpocket", ProtectionModeUI.PICKPOCKET),
    SAFETY("Smart Safety", null);

    companion object {
        fun of(mode: ProtectionModeUI): HomeTab = when (mode) {
            ProtectionModeUI.CHARGER -> CHARGER
            ProtectionModeUI.PICKPOCKET -> PICKPOCKET
        }
    }
}
