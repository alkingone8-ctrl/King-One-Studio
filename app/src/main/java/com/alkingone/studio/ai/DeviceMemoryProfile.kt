package com.alkingone.studio.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import kotlin.math.max
import kotlin.math.min

data class DeviceMemoryProfile(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val appMemoryClassMb: Int,
    val largeAppMemoryClassMb: Int,
    val suggestedModelContextTokens: Int,
    val suggestedThreads: Int
) {
    companion object {
        fun read(context: Context): DeviceMemoryProfile {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            // Android's reported RAM/available memory is authoritative for safe budgeting.
            // Vendor "RAM expansion" may be swap-backed and is not treated as physical RAM.
            val usableMb = (info.availMem / (1024L * 1024L)).toInt()
            val tokens = when {
                usableMb >= 6000 -> 4096
                usableMb >= 4000 -> 3072
                usableMb >= 2500 -> 2048
                else -> 1024
            }
            return DeviceMemoryProfile(
                totalRamBytes = info.totalMem,
                availableRamBytes = info.availMem,
                appMemoryClassMb = am.memoryClass,
                largeAppMemoryClassMb = am.largeMemoryClass,
                suggestedModelContextTokens = tokens,
                suggestedThreads = min(cores, 6)
            )
        }
    }
}
