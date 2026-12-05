package com.xinglu.trafficlightnav.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * 车辆位置提供者。
 *
 * 通过 LocationManager 获取最近一次已知位置，并可持续监听位置变更。
 * 定位权限需由调用方在 Activity/Fragment 中动态申请。
 */
class LocationProvider(private val context: Context) {

    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var locationListener: LocationListener? = null

    /** 是否已授予定位权限。 */
    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }

    /** 申请定位权限（需在 Activity 中调用）。 */
    fun requestLocationPermission(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            1001
        )
    }

    /** 获取最近一次已知位置。 */
    @Suppress("MissingPermission")
    fun getLastKnownLocation(): Location? {
        if (!hasLocationPermission()) return null
        var best: Location? = null
        val providers = locationManager.allProviders
        for (provider in providers) {
            val loc = locationManager.getLastKnownLocation(provider)
            if (loc != null) {
                if (best == null || loc.time > best.time) {
                    best = loc
                }
            }
        }
        return best
    }

    /** 当前位置的 Flow（首次发出最近已知位置，随后监听变更）。 */
    fun locationFlow(): Flow<Location> = callbackFlow {
        val last = getLastKnownLocation()
        if (last != null) trySend(last)

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(location)
            }

            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        locationListener = listener

        if (hasLocationPermission()) {
            try {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    5000,
                    10f,
                    listener
                )
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    5000,
                    10f,
                    listener
                )
            } catch (e: SecurityException) {
                // 权限不足，忽略
            }
        }

        awaitClose {
            locationManager.removeUpdates(listener)
            locationListener = null
        }
    }

    /** 停止监听。 */
    fun stop() {
        locationListener?.let { locationManager.removeUpdates(it) }
        locationListener = null
    }
}
