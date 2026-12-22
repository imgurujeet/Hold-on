package com.silentchaos.holdon.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

val navConfig = SavedStateConfiguration {

    serializersModule = SerializersModule {

        polymorphic(NavKey ::class) {

            subclass(Home::class,Home.serializer())
            subclass(Setting::class,Setting.serializer())
            subclass(Info::class,Info.serializer())
            subclass(Schedule::class,Schedule.serializer())
            subclass(AutoProtection::class,AutoProtection.serializer())
            subclass(SmartSafety::class,SmartSafety.serializer())
            subclass(TrustedContacts::class,TrustedContacts.serializer())
            subclass(NightGuardian::class, NightGuardian.serializer())
            subclass(Journey::class, Journey.serializer())
            subclass(Helpline::class, Helpline.serializer())

        }
    }
}