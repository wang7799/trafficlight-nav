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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 红绿灯领航车机版 - 超视距探测页。
 *
 * 展示前方2km内的红绿灯路口：名称、距离、灯色、倒计时。
 * 位置来自 LocationProvider（GPS/网络）；数据来自 TrafficLightRepository（默认模拟数据，
 * 接入真实API时替换为 RemoteTrafficLightRepository 即可）。
 */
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

        // 权限检查
        if (!locationProvider.hasLocationPermission()) {
            locationProvider.requestLocationPermission(this)
            binding.tvEmpty.text = "请授予定位权限以查看附近红绿灯"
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
                Toast.makeText(this, "未授予定位权限，无法显示附近红绿灯", Toast.LENGTH_LONG).show()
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

    /** 加载附近红绿灯，并计算与当前位置的直线距离。 */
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
                        )
                    } ?: light.distanceMeters
                    light.copy(distanceMeters = distance)
                }.sortedBy { it.distanceMeters }

                adapter.submitList(withDistance)

                binding.tvEmpty.visibility = if (withDistance.isEmpty()) View.VISIBLE else View.GONE
                binding.recyclerView.visibility = if (withDistance.isEmpty()) View.GONE else View.VISIBLE
            } catch (e: Exception) {
                binding.tvEmpty.text = "加载红绿灯数据失败"
                binding.tvEmpty.visibility = View.VISIBLE
                binding.recyclerView.visibility = View.GONE
            }
        }
    }

    /** 两经纬度点间的直线距离（米，Haversine公式）。 */
    private fun calculateDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val R = 6371000.0 // 地球半径，米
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
