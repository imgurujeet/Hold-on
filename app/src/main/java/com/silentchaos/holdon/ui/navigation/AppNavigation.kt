package com.silentchaos.holdon.ui.navigation

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.silentchaos.holdon.ui.HomeScreen
import com.silentchaos.holdon.ui.InfoScreen
import com.silentchaos.holdon.ui.ScheduleScreen
import com.silentchaos.holdon.ui.AutoProtectionScreen
import com.silentchaos.holdon.ui.SettingScreen
import com.silentchaos.holdon.ui.SmartSafetyScreen
import com.silentchaos.holdon.ui.HelplineScreen
import com.silentchaos.holdon.ui.JourneyScreen
import com.silentchaos.holdon.ui.NightGuardianScreen
import com.silentchaos.holdon.ui.TrustedContactsScreen


@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
@Composable
fun AppNavigation() {

    val backStack = rememberNavBackStack(
        navConfig,
        Home
    )

    NavDisplay(
        backStack = backStack,
        entryProvider = { key ->

            when (key) {
                Home -> NavEntry(key) {
                    HomeScreen(
                        onInfoClick = { backStack.add(Info) },
                        onSettingClick = { backStack.add(Setting) },
                        onScheduleClick = { backStack.add(Schedule) },
                        onAutoProtectionClick = { backStack.add(AutoProtection) },
                        onSmartSafetyClick = { backStack.add(SmartSafety) },
                        onNightGuardianClick = { backStack.add(NightGuardian) },
                        onJourneyClick = { backStack.add(Journey) },
                        onHelplineClick = { backStack.add(Helpline) }
                    )
                }

                Info -> NavEntry(key) {
                    InfoScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        }
                    )
                }

                Setting -> NavEntry(key) {
                    SettingScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        },
                        onScheduleClick = { backStack.add(Schedule) },
                        onAutoProtectionClick = { backStack.add(AutoProtection) },
                        onSmartSafetyClick = { backStack.add(SmartSafety) }
                    )
                }

                AutoProtection -> NavEntry(key) {
                    AutoProtectionScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        }
                    )
                }

                SmartSafety -> NavEntry(key) {
                    SmartSafetyScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        },
                        onContactsClick = { backStack.add(TrustedContacts) },
                        onNightGuardianClick = { backStack.add(NightGuardian) },
                        onJourneyClick = { backStack.add(Journey) }
                    )
                }

                Helpline -> NavEntry(key) {
                    HelplineScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        }
                    )
                }

                Journey -> NavEntry(key) {
                    JourneyScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        },
                        onContactsClick = { backStack.add(TrustedContacts) }
                    )
                }

                NightGuardian -> NavEntry(key) {
                    NightGuardianScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        },
                        onContactsClick = { backStack.add(TrustedContacts) }
                    )
                }

                TrustedContacts -> NavEntry(key) {
                    TrustedContactsScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        }
                    )
                }

                Schedule -> NavEntry(key) {
                    ScheduleScreen(
                        onBackClick = {
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        }
                    )
                }

                else -> throw IllegalArgumentException("Unknown key: $key")
            }
        }
    )
}
