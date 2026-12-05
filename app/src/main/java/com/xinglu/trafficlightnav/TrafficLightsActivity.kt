package com.xinglu.trafficlightnav

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.xinglu.trafficlightnav.databinding.ActivityTrafficLightsBinding
import com.xinglu.trafficlightnav.location.LocationProvider
import com.xinglu.trafficlightnav.model.TrafficLight
import com.xinglu.trafficlightnav.repository.RemoteTrafficLightRepository
import com.xinglu.trafficlightnav.repository.TrafficLightRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 绾㈢豢鐏鑸溅鏈虹増 - 瓒呰璺濇帰娴嬮〉銆? *
 * 灞曠ず鍓嶆柟2km鍐呯殑绾㈢豢鐏矾鍙ｏ細鍚嶇О銆佽窛绂汇€佺伅鑹层€佸€掕鏃躲€? * 浣嶇疆鏉ヨ嚜 LocationProvider锛圙PS/缃戠粶锛夛紱鏁版嵁鏉ヨ嚜 TrafficLightRepository锛堥粯璁ゆā鎷熸暟鎹紝
 * 鎺ュ叆鐪熷疄API鏃舵浛鎹负 RemoteTrafficLightRepository 鍗冲彲锛夈€? */
class TrafficLightsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTrafficLightsBinding
    private lateinit var adapter: TrafficLightAdapter
    private lateinit var locationProvider: LocationProvider
    private lateinit var repository: TrafficLightRepository

    private var currentLocation: Location? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )

        binding = ActivityTrafficLightsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = TrafficLightAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter

        locationProvider = LocationProvider(this)
        repository = RemoteTrafficLightRepository(this)

        // 鏉冮檺妫€鏌?        if (!locationProvider.hasLocationPermission()) {
            locationProvider.requestLocationPermission(this)
            binding.tvEmpty.text = "璇锋巿浜堝畾浣嶆潈闄愪互鏌ョ湅闄勮繎绾㈢豢鐏?
            binding.tvEmpty.visibility = View.VISIBLE
            binding.recyclerView.visibility = View.GONE
            return
        }

        startLocationUpdates()
        loadNearbyTrafficLights()
    }

    override fun onDestroy() {
        super.onDestroy()
        locationProvider.stop()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                binding.tvEmpty.visibility = View.GONE
                binding.recyclerView.visibility = View.VISIBLE
                startLocationUpdates()
                loadNearbyTrafficLights()
            } else {
                Toast.makeText(this, "鏈巿浜堝畾浣嶆潈闄愶紝鏃犳硶鏄剧ず闄勮繎绾㈢豢鐏?, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startLocationUpdates() {
        CoroutineScope(Dispatchers.Main).launch {
            locationProvider.locationFlow().collect { location ->
                currentLocation = location
                loadNearbyTrafficLights()
            }
        }
    }

    /** 鍔犺浇闄勮繎绾㈢豢鐏紝骞惰绠椾笌褰撳墠浣嶇疆鐨勭洿绾胯窛绂汇€?*/
    private fun loadNearbyTrafficLights() {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val lights = withContext(Dispatchers.Default) {
                    repository.getNearbyTrafficLights(2000).first()
                }

                val withDistance = lights.map { light ->
                    val distance = currentLocation?.let { loc ->
                        calculateDistanceMeters(
                            loc.latitude, loc.longitude, light.latitude, light.longitude
                        ).toInt()
                    } ?: light.distanceMeters
                    light.copy(distanceMeters = distance)
                }.sortedBy { it.distanceMeters }

                adapter.submitList(withDistance)

                binding.tvEmpty.visibility = if (withDistance.isEmpty()) View.VISIBLE else View.GONE
                binding.recyclerView.visibility = if (withDistance.isEmpty()) View.GONE else View.VISIBLE
            } catch (e: Exception) {
                binding.tvEmpty.text = "鍔犺浇绾㈢豢鐏暟鎹け璐?
                binding.tvEmpty.visibility = View.VISIBLE
                binding.recyclerView.visibility = View.GONE
            }
        }
    }

    /** 涓ょ粡绾害鐐归棿鐨勭洿绾胯窛绂伙紙绫筹紝Haversine鍏紡锛夈€?*/
    private fun calculateDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val R = 6371000.0 // 鍦扮悆鍗婂緞锛岀背
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaPhi = Math.toRadians(lat2 - lat1)
        val deltaLambda = Math.toRadians(lng2 - lng1)

        val a = Math.sin(deltaPhi / 2) * Math.sin(deltaPhi / 2) +
            Math.cos(phi1) * Math.cos(phi2) *
            Math.sin(deltaLambda / 2) * Math.sin(deltaLambda / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))

        return (R * c).toInt().toDouble()
    }
}
