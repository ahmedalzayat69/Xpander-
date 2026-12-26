package com.xpander.launcher

import android.content.Context
import java.util.concurrent.TimeUnit

class OilTracker(context: Context) {
    private val prefs = context.getSharedPreferences("oil_prefs", Context.MODE_PRIVATE)

    var remainingKm: Double
        get() = prefs.getFloat("remaining_km", 10000f).toDouble()
        set(value) = prefs.edit().putFloat("remaining_km", value.toFloat().coerceAtLeast(0f)).apply()

    var targetKm: Double
        get() = prefs.getFloat("target_km", 10000f).toDouble()
        set(value) = prefs.edit().putFloat("target_km", value.toFloat()).apply()

    var lastChangeTimeMillis: Long
        get() = prefs.getLong("last_change_time", System.currentTimeMillis())
        set(value) = prefs.edit().putLong("last_change_time", value).apply()

    var targetMonths: Int
        get() = prefs.getInt("target_months", 6)
        set(value) = prefs.edit().putInt("target_months", value).apply()

    fun subtractDistanceKm(distanceKm: Double) {
        if (distanceKm in 0.005..2.0) {
            remainingKm = (remainingKm - distanceKm).coerceAtLeast(0.0)
        }
    }

    fun getRemainingMonths(): Int {
        val elapsedDays = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - lastChangeTimeMillis)
        val remainingDays = (targetMonths * 30L) - elapsedDays
        return (remainingDays / 30).toInt().coerceAtLeast(0)
    }

    fun resetOilChange(newTargetKm: Double = 10000.0, newTargetMonths: Int = 6) {
        targetKm = newTargetKm
        remainingKm = newTargetKm
        targetMonths = newTargetMonths
        lastChangeTimeMillis = System.currentTimeMillis()
    }
}
