package com.andle.platform.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Resolves the device's city from Android's location services for the weather widget.
 *
 * It uses only the permission the user granted (coarse or fine) and the last known fix from any
 * enabled provider; it never requests background location. When location is denied or no fix is
 * available the caller keeps the manually entered city and explains what to do.
 */
object LocationResolver {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    /** Blocking call (use on an IO dispatcher). Returns the city name or null. */
    @SuppressLint("MissingPermission")
    fun lastKnownCity(context: Context): String? {
        if (!hasLocationPermission(context)) return null
        val manager = runCatching { context.getSystemService(LocationManager::class.java) }.getOrNull() ?: return null
        val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        val location = providers.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time } ?: return null

        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                geocoder.getFromLocation(location.latitude, location.longitude, 1)
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(location.latitude, location.longitude, 1)
            }
        }.getOrNull() ?: return null
        val address = addresses.firstOrNull() ?: return null
        return address.locality
            ?: address.subAdminArea
            ?: address.adminArea
            ?: address.countryName
    }
}
