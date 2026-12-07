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
 * 直接使用系统 LocationManager（不依赖 Google Play 服务，车机通常没有 GMS）。
 * 以 1Hz 频率同时监听 GPS 与网络定位，保证航向（bearing）和速度（speed）足够新，
 * 这两个字段是 probe_lamp 判断「朝哪个方向探路」的关键输入。
 */
class LocationProvider(private val context: Context) {

    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var locationListener: LocationListener? = null

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun requestLocationPermission(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            REQUEST_CODE
        )
    }

    /** 取所有 provider 里最新的一次定位。 */
    @Suppress("MissingPermission")
    fun getLastKnownLocation(): Location? {
        if (!hasLocationPermission()) return null
        var best: Location? = null
        val providers = try {
            locationManager.allProviders
        } catch (e: Exception) {
            emptyList<String>()
        }
        for (provider in providers) {
            val loc = try {
                locationManager.getLastKnownLocation(provider)
            } catch (e: Exception) {
                null
            } ?: continue
            val current = best
            if (current == null || loc.time > current.time) best = loc
        }
        return best
    }

    /** 位置流：先吐出最近已知位置，随后持续推送变更。 */
    @Suppress("MissingPermission")
    fun locationFlow(): Flow<Location> = callbackFlow {
        getLastKnownLocation()?.let { trySend(it) }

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
            val available = try {
                locationManager.allProviders
            } catch (e: Exception) {
                emptyList<String>()
            }
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                try {
                    if (available.contains(provider)) {
                        locationManager.requestLocationUpdates(provider, 1000L, 0f, listener)
                    }
                } catch (e: Exception) {
                    // 该 provider 不存在或被系统禁用，忽略
                }
            }
        }

        awaitClose {
            try {
                locationManager.removeUpdates(listener)
            } catch (e: Exception) {
                // ignore
            }
            locationListener = null
        }
    }

    fun stop() {
        locationListener?.let {
            try {
                locationManager.removeUpdates(it)
            } catch (e: Exception) {
                // ignore
            }
        }
        locationListener = null
    }

    companion object {
        const val REQUEST_CODE = 1001
    }
}
