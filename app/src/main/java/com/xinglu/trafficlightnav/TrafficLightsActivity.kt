package com.xinglu.trafficlightnav

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.xinglu.trafficlightnav.core.DirectionMatcher
import com.xinglu.trafficlightnav.core.LampTimeline
import com.xinglu.trafficlightnav.databinding.ActivityTrafficLightsBinding
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.TrafficLight
import com.xinglu.trafficlightnav.service.LiveTrafficLightEngine
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 路口诊断页。
 *
 * 车机上排查「为什么没有倒计时」时最需要看到的三件事：
 * 1. 接口到底返回了什么（原始 JSON）；
 * 2. 服务端状态码、用的哪个坐标系、请求成功了几次；
 * 3. 解析出来的每个方向灯态。
 */
class TrafficLightsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTrafficLightsBinding
    private lateinit var adapter: TrafficLightAdapter
    private lateinit var engine: LiveTrafficLightEngine

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var renderJob: Job? = null
    private val prettyGson = GsonBuilder().setPrettyPrinting().create()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )

        binding = ActivityTrafficLightsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = TrafficLightAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter

        engine = LiveTrafficLightEngine.getInstance(this)
        findViewById<Button>(R.id.btnClose).setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        engine.start()
        renderJob?.cancel()
        renderJob = uiScope.launch {
            engine.state.collect { state -> render(state) }
        }
    }

    override fun onPause() {
        renderJob?.cancel()
        renderJob = null
        engine.stop()
        super.onPause()
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }

    private fun render(state: LiveTrafficLightEngine.UiState) {
        val crossing = state.crossing
        val lamps = if (crossing == null) {
            emptyList()
        } else {
            DirectionMatcher.sortForDisplay(crossing.lamps, state.turner)
        }
        val elapsed = state.dataAgeSec.coerceAtLeast(0)

        val lights = lamps.map { lamp ->
            val snapshot = LampTimeline.resolve(lamp.phases, elapsed)
            TrafficLight(
                id = lamp.linkId ?: lamp.directionCode ?: lamp.label,
                name = lamp.label,
                latitude = crossing?.latitude ?: 0.0,
                longitude = crossing?.longitude ?: 0.0,
                status = snapshot?.status ?: LightStatus.UNKNOWN,
                countdownSeconds = snapshot?.remainingSec ?: -1,
                distanceMeters = crossing?.distanceMeters ?: 0,
                directionCode = lamp.directionCode,
                confidence = lamp.confidence,
                selected = lamp == state.activeLamp
            )
        }
        adapter.submitList(lights)

        binding.emptyLayout.visibility = if (lights.isEmpty()) View.VISIBLE else View.GONE
        binding.recyclerView.visibility = if (lights.isEmpty()) View.GONE else View.VISIBLE

        binding.tvSubtitle.text = if (crossing == null) {
            getString(R.string.traffic_lights_subtitle)
        } else {
            String.format(
                Locale.US,
                "路口 %dm · %d 个方向 · %s",
                crossing.distanceMeters,
                crossing.lamps.size,
                state.activeLamp?.label ?: "--"
            )
        }

        binding.tvMeta.text = String.format(
            Locale.US,
            "状态码 %s · 坐标系 %s · 刷新 %d 次 · 延迟 %ss · %s",
            state.apiStatus?.toString() ?: "-",
            state.coordType,
            state.pollCount,
            if (state.dataAgeSec < 0) "-" else state.dataAgeSec.toString(),
            state.message
        )

        binding.tvRaw.text = prettyJson(engine.rawJson)
    }

    private fun prettyJson(raw: String): String {
        if (raw.isBlank()) return "(暂无响应)"
        return try {
            prettyGson.toJson(JsonParser.parseString(raw))
        } catch (e: Exception) {
            raw
        }
    }
}
