package com.xpander.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager

class LocationSpeedManager(
    context: Context,
    private val onUpdate: (speedKmh: Int, isBraking: Boolean, distanceAddedKm: Double) -> Unit
) : LocationListener {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var lastLocation: Location? = null
    private var lastSpeedKmh: Int = 0

    @SuppressLint("MissingPermission")
    fun start() {
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                500L,
                1f,
                this
            )
        } catch (_: Exception) { }
    }

    fun stop() {
        locationManager.removeUpdates(this)
    }

    override fun onLocationChanged(location: Location) {
        val currentSpeedKmh = (location.speed * 3.6f).toInt().let { if (it < 3) 0 else it }
        val isBraking = currentSpeedKmh < lastSpeedKmh - 2 && lastSpeedKmh > 5

        val distanceKm = lastLocation?.let { prev ->
            location.distanceTo(prev) / 1000.0
        } ?: 0.0

        lastLocation = location
        lastSpeedKmh = currentSpeedKmh
        onUpdate(currentSpeedKmh, isBraking, distanceKm)
    }
}
