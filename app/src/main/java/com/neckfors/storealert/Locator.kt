package com.neckfors.storealert

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Looper
import android.util.Log

fun Context.granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

fun battery(c: Context): Int =
    c.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

/** Position from Android itself (GPS and network), without Google Play services. */
@SuppressLint("MissingPermission")
object Locator {
    private var best: Location? = null
    private var running = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = offer(location)
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Needed before API 30")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    /** Newer wins, unless it is much less accurate than a recent one. */
    private fun offer(l: Location) {
        val old = best
        if (old == null || l.time - old.time > 60_000 || l.accuracy <= old.accuracy * 2) best = l
    }

    fun allowed(c: Context) = c.granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
        c.granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    fun start(c: Context) {
        if (running || !allowed(c)) return
        val manager = c.getSystemService(LocationManager::class.java)
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                manager.requestLocationUpdates(provider, 15_000L, 0f, listener, Looper.getMainLooper())
                running = true
            } catch (e: Exception) {
                Log.w("Alert", "No $provider", e)
            }
        }
    }

    fun stop(c: Context) {
        if (!running) return
        c.getSystemService(LocationManager::class.java).removeUpdates(listener)
        running = false
    }

    fun current(c: Context): Pos? {
        if (!allowed(c)) return null
        val manager = c.getSystemService(LocationManager::class.java)
        manager.getProviders(true).forEach { p ->
            try {
                manager.getLastKnownLocation(p)?.let { l -> if (best == null || l.time > best!!.time) offer(l) }
            } catch (e: SecurityException) {
                Log.w("Alert", "No last position from $p", e)
            }
        }
        return best?.let { Pos(it.latitude, it.longitude, it.accuracy.toInt()) }
    }

    fun metres(a: Pos, b: Pos): Int {
        val out = FloatArray(1)
        Location.distanceBetween(a.lat, a.lon, b.lat, b.lon, out)
        return out[0].toInt()
    }
}
