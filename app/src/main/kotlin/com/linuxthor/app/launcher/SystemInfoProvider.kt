package com.linuxthor.app.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SystemTelemetry(
    val clockText: String = "00:00",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val usedRamGb: Float = 0f,
    val totalRamGb: Float = 0f,
    val usedStorageGb: Float = 0f,
    val totalStorageGb: Float = 0f,
    val freeStorageGb: Float = 0f
)

/**
 * Reads live device telemetry (battery, temperature, RAM, storage, clock) for the Linux status bar.
 */
object SystemInfoProvider {

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun read(context: Context): SystemTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRam = memInfo.totalMem / (1024f * 1024f * 1024f)
        val usedRam = (memInfo.totalMem - memInfo.availMem) / (1024f * 1024f * 1024f)

        val (usedStorageGb, totalStorageGb, freeStorageGb) = runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val total = (stat.blockCountLong * stat.blockSizeLong) / (1024f * 1024f * 1024f)
            val free = (stat.availableBlocksLong * stat.blockSizeLong) / (1024f * 1024f * 1024f)
            Triple((total - free).coerceAtLeast(0f), total, free)
        }.getOrDefault(Triple(0f, 0f, 0f))

        return SystemTelemetry(
            clockText = timeFormat.format(Date()),
            batteryPercent = pct,
            isCharging = charging,
            batteryTempC = tempTenths / 10f,
            usedRamGb = usedRam,
            totalRamGb = totalRam,
            usedStorageGb = usedStorageGb,
            totalStorageGb = totalStorageGb,
            freeStorageGb = freeStorageGb
        )
    }
}
