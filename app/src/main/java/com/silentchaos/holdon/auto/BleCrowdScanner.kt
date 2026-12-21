package com.silentchaos.holdon.auto

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/**
 * One short Bluetooth LE scan that counts nearby devices.
 *
 * - Only counts, never stores identities. Addresses are thrown away after the scan.
 * - Uses filters because Android stops *unfiltered* scans while the screen is
 *   off (i.e. exactly when the phone is in a pocket). The filters match the
 *   advertising formats that phones, earbuds and watches use constantly.
 * - Requires Android 12+ so we can use BLUETOOTH_SCAN with neverForLocation
 *   (no location permission).
 */
object BleCrowdScanner {

    sealed interface Outcome {
        data class Success(val nearby: Int, val total: Int) : Outcome
        data object Unsupported : Outcome
        data object NoPermission : Outcome
        data object BluetoothOff : Outcome
        data class Failed(val code: Int) : Outcome
    }

    /** ~2–3 m in a pocket/bag. Stronger (closer to 0) = closer. */
    const val NEARBY_RSSI = -75

    const val SCAN_DURATION_MS = 5_000L

    private val MANUFACTURER_IDS = listOf(
        0x004C, // Apple (iPhone, AirPods, Watch – continuity adverts)
        0x0075, // Samsung
        0x0006, // Microsoft (Swift Pair / Windows devices)
        0x00E0, // Google
        0x038F, // Xiaomi
        0x027D, // Huawei
        0x0157  // Huami / Amazfit wearables
    )

    private val SERVICE_UUIDS = listOf(
        "FE2C", // Google Fast Pair (Android phones' paired accessories)
        "FD5A", // Samsung SmartThings Find
        "FE9F", // Google
        "FEED"  // Tile trackers
    ).map { ParcelUuid.fromString("0000$it-0000-1000-8000-00805F9B34FB") }

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun hasPermission(context: Context): Boolean =
        isSupported() && ContextCompat.checkSelfPermission(
            context, Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun scan(context: Context, durationMs: Long = SCAN_DURATION_MS): Outcome {
        if (!isSupported()) return Outcome.Unsupported
        if (!hasPermission(context)) return Outcome.NoPermission

        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return Outcome.Unsupported
        if (!adapter.isEnabled) return Outcome.BluetoothOff
        val scanner = adapter.bluetoothLeScanner ?: return Outcome.BluetoothOff

        val strongest = HashMap<String, Int>()
        var failure: Int? = null

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                record(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach(::record)
            }

            override fun onScanFailed(errorCode: Int) {
                failure = errorCode
            }

            private fun record(result: ScanResult) {
                synchronized(strongest) {
                    val key = result.device.address
                    strongest[key] = maxOf(strongest[key] ?: Int.MIN_VALUE, result.rssi)
                }
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY) // short burst, then off
            .setReportDelay(0)
            .build()

        try {
            scanner.startScan(buildFilters(), settings, callback)
            delay(durationMs)
        } catch (e: SecurityException) {
            return Outcome.NoPermission
        } finally {
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {
            }
        }

        failure?.let { return Outcome.Failed(it) }

        val rssis = synchronized(strongest) { strongest.values.toList() }
        return Outcome.Success(
            nearby = rssis.count { it >= NEARBY_RSSI },
            total = rssis.size
        )
    }

    private fun buildFilters(): List<ScanFilter> =
        MANUFACTURER_IDS.map {
            ScanFilter.Builder().setManufacturerData(it, ByteArray(0)).build()
        } + SERVICE_UUIDS.flatMap {
            listOf(
                ScanFilter.Builder().setServiceUuid(it).build(),
                ScanFilter.Builder().setServiceData(it, ByteArray(0)).build()
            )
        }
}
