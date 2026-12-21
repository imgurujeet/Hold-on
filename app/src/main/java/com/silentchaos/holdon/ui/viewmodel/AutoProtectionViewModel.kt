package com.silentchaos.holdon.ui.viewmodel

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.auto.ActivityTracker
import com.silentchaos.holdon.auto.AutoLearning
import com.silentchaos.holdon.auto.AutoProtectionManager
import com.silentchaos.holdon.auto.AutoRepository
import com.silentchaos.holdon.auto.AutoRuntime
import com.silentchaos.holdon.auto.AutoSettings
import com.silentchaos.holdon.auto.BleCrowdScanner
import com.silentchaos.holdon.schedule.ScheduleManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AutoPermissions(
    val bleSupported: Boolean = true,
    val bluetooth: Boolean = true,
    val bluetoothOn: Boolean = true,
    val activity: Boolean = true,
    val exactAlarms: Boolean = true,
    val notifications: Boolean = true
)

sealed interface TestScanState {
    data object Idle : TestScanState
    data object Running : TestScanState
    data class Done(val message: String) : TestScanState
}

data class AutoUiState(
    val settings: AutoSettings = AutoSettings(),
    val runtime: AutoRuntime = AutoRuntime(),
    val learning: AutoLearning = AutoLearning(),
    val permissions: AutoPermissions = AutoPermissions(),
    val now: Long = System.currentTimeMillis(),
    val testScan: TestScanState = TestScanState.Idle
)

class AutoProtectionViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val repository = AutoRepository(app)
    private val permissions = MutableStateFlow(readPermissions())
    private val testScan = MutableStateFlow<TestScanState>(TestScanState.Idle)

    private val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(15_000)
        }
    }

    private val stored = combine(
        repository.settings, repository.runtime, repository.learning
    ) { settings, runtime, learning -> Triple(settings, runtime, learning) }

    val uiState: StateFlow<AutoUiState> = combine(
        stored, permissions, clock, testScan
    ) { (settings, runtime, learning), perms, now, scan ->
        AutoUiState(settings, runtime, learning, perms, now, scan)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutoUiState())

    /** Runtime permissions the current settings need and don't have yet. */
    fun missingPermissions(): Array<String> {
        val s = uiState.value.settings
        return buildList {
            if (s.useCrowd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !BleCrowdScanner.hasPermission(app)
            ) add(Manifest.permission.BLUETOOTH_SCAN)
            if (s.useMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !ActivityTracker.hasPermission(app)
            ) add(Manifest.permission.ACTIVITY_RECOGNITION)
        }.toTypedArray()
    }

    fun refresh() {
        permissions.value = readPermissions()
        sync()
    }

    fun acceptDisclosureAndEnable() = change(checkSoon = true) {
        it.copy(disclosureAccepted = true, enabled = true)
    }

    fun setEnabled(value: Boolean) = change(checkSoon = value) { it.copy(enabled = value) }

    fun update(transform: (AutoSettings) -> AutoSettings) = change(checkSoon = false, transform)

    fun resetLearning() {
        viewModelScope.launch { repository.resetLearning() }
    }

    fun resumeFromSnooze() {
        viewModelScope.launch {
            repository.clearSnooze()
            AutoProtectionManager.sync(app, checkSoon = true)
        }
    }

    fun runTestScan() {
        if (testScan.value == TestScanState.Running) return
        viewModelScope.launch {
            testScan.value = TestScanState.Running
            val message = when (val r = BleCrowdScanner.scan(app)) {
                is BleCrowdScanner.Outcome.Success -> {
                    val threshold = uiState.value.settings.crowdSensitivity.deviceThreshold
                    val verdict = if (r.nearby >= threshold) "That counts as a crowd at this sensitivity."
                    else "Needs $threshold nearby to count as a crowd."
                    "${r.nearby} devices nearby (${r.total} seen in total). $verdict"
                }
                BleCrowdScanner.Outcome.Unsupported -> "Crowd detection needs Android 12 or newer."
                BleCrowdScanner.Outcome.NoPermission -> "Allow \"Nearby devices\" first."
                BleCrowdScanner.Outcome.BluetoothOff -> "Turn on Bluetooth to scan."
                is BleCrowdScanner.Outcome.Failed -> "Scan failed (code ${r.code}). Try again."
            }
            testScan.value = TestScanState.Done(message)
            permissions.value = readPermissions()
        }
    }

    private fun change(checkSoon: Boolean, transform: (AutoSettings) -> AutoSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
            AutoProtectionManager.sync(app, checkSoon)
        }
    }

    private fun sync() {
        viewModelScope.launch { AutoProtectionManager.sync(app) }
    }

    private fun readPermissions(): AutoPermissions {
        val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter
        return AutoPermissions(
            bleSupported = BleCrowdScanner.isSupported() &&
                    app.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE),
            bluetooth = BleCrowdScanner.hasPermission(app),
            bluetoothOn = adapter?.isEnabled == true,
            activity = ActivityTracker.hasPermission(app),
            exactAlarms = ScheduleManager.canScheduleExactAlarms(app),
            notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
}
