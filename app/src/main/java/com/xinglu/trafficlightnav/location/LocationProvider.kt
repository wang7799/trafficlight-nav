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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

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
    fun getLastKnownLocation(): Location? {
        var best: Location? = null
        val providers = locationManager.allProviders
        for (provider in providers) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) !=
                    PackageManager.PERMISSION_GRANTED
            ) {
                return null
            }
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
    fun locationFlow(): Flow<Location> = flow {
        val last = getLastKnownLocation()
        if (last != null) emit(last)

        locationListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                CoroutineScope(Dispatchers.Main).launch {
                    emit(location)
                }
            }

            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String?) {}
            override fun onProviderDisabled(provider: String?) {}
        }

        if (hasLocationPermission()) {
            try {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    5000,
                    10f,
                    locationListener
                )
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    5000,
                    10f,
                    locationListener
                )
            } catch (e: SecurityException) {
                // 权限不足，忽略
            }
        }

        awaitClose {
            locationListener?.let { locationManager.removeUpdates(it) }
            locationListener = null
        }
    }

    /** 停止监听。 */
    fun stop() {
        locationListener?.let { locationManager.removeUpdates(it) }
        locationListener = null
    }
}
