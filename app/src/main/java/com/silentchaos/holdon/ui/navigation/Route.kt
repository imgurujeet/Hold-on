package com.silentchaos.holdon.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable


@Serializable
data object Home : NavKey

@Serializable
data object  Setting : NavKey

@Serializable
data object Info : NavKey

@Serializable
data object Schedule : NavKey

@Serializable
data object AutoProtection : NavKey

@Serializable
data object SmartSafety : NavKey

@Serializable
data object TrustedContacts : NavKey

@Serializable
data object NightGuardian : NavKey

@Serializable
data object Journey : NavKey

@Serializable
data object Helpline : NavKey
