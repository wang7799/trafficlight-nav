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
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * 杞﹁締浣嶇疆鎻愪緵鑰呫€? *
 * 閫氳繃 LocationManager 鑾峰彇鏈€杩戜竴娆″凡鐭ヤ綅缃紝骞跺彲鎸佺画鐩戝惉浣嶇疆鍙樻洿銆? * 瀹氫綅鏉冮檺闇€鐢辫皟鐢ㄦ柟鍦?Activity/Fragment 涓姩鎬佺敵璇枫€? */
class LocationProvider(private val context: Context) {

    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var locationListener: LocationListener? = null

    /** 鏄惁宸叉巿浜堝畾浣嶆潈闄愩€?*/
    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }

    /** 鐢宠瀹氫綅鏉冮檺锛堥渶鍦?Activity 涓皟鐢級銆?*/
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

    /** 鑾峰彇鏈€杩戜竴娆″凡鐭ヤ綅缃€?*/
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

    /** 褰撳墠浣嶇疆鐨?Flow锛堥娆″彂鍑烘渶杩戝凡鐭ヤ綅缃紝闅忓悗鐩戝惉鍙樻洿锛夈€?*/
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
                // 鏉冮檺涓嶈冻锛屽拷鐣?            }
        }

        awaitClose {
            locationManager.removeUpdates(listener)
            locationListener = null
        }
    }

    /** 鍋滄鐩戝惉銆?*/
    fun stop() {
        locationListener?.let { locationManager.removeUpdates(it) }
        locationListener = null
    }
}
