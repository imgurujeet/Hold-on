package com.silentchaos.holdon.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.silentchaos.holdon.schedule.ScheduleManager
import com.silentchaos.holdon.auto.AutoProtectionManager
import com.silentchaos.holdon.safety.SmartSafetyController
import kotlinx.coroutines.launch
import com.silentchaos.holdon.ui.navigation.AppNavigation
import com.silentchaos.holdon.ui.theme.HoldOnTheme

class MainActivity : FragmentActivity() {
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Self-heal the schedule alarm (e.g. after a force-stop cleared it)
        lifecycleScope.launch {
            ScheduleManager.reschedule(applicationContext)
            AutoProtectionManager.sync(applicationContext)
            SmartSafetyController.sync(applicationContext)
        }
        setContent {
            enableEdgeToEdge()
            HoldOnTheme {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                    ) {
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
                    }
                }

                AppNavigation()
            }
        }
    }
}