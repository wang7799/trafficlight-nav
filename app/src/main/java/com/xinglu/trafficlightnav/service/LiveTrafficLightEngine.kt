package com.xinglu.trafficlightnav.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.location.Location
import android.os.SystemClock
import com.google.gson.Gson
import com.xinglu.trafficlightnav.BuildConfig
import com.xinglu.trafficlightnav.api.ProbeLampResponse
import com.xinglu.trafficlightnav.api.RetrofitClient
import com.xinglu.trafficlightnav.core.DirectionMatcher
import com.xinglu.trafficlightnav.core.LampMapper
import com.xinglu.trafficlightnav.core.LampTimeline
import com.xinglu.trafficlightnav.location.LocationProvider
import com.xinglu.trafficlightnav.model.CrossingState
import com.xinglu.trafficlightnav.model.DirectionLamp
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.Turner
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 实时红绿灯引擎（单例）。
 *
 * 工作流程：
 * 1. 持续监听系统定位（1Hz），拿到经纬度 / 航向 / 速度。
 * 2. 按设定间隔（默认 3s）调用百度 probe_lamp，上报车辆位置，由服务端向前探路 2km。
 * 3. 拿到路口各方向的灯态后，用 [LampTimeline] 在本地按秒插值，做到数字平滑递减、灯色自动切换。
 * 4. 通过 [state] 把结果推给界面，界面只负责渲染，不再关心网络和计时。
 *
 * 所有耗时操作都在协程里，方法本身可以从主线程直接调用。
 */
class LiveTrafficLightEngine private constructor(context: Context) {

    /** 引擎当前状态。 */
    data class UiState(
        val phase: Phase = Phase.IDLE,
        val message: String = "",
        val crossing: CrossingState? = null,
        val activeLamp: DirectionLamp? = null,
        val snapshot: LampTimeline.Snapshot? = null,
        val turner: Turner = Turner.STRAIGHT,
        /** 定位数据距今秒数，-1 表示还没有定位 */
        val locationAgeSec: Int = -1,
        val speedKmh: Int = 0,
        /** 当前方向灯态的整体置信度 0-100 */
        val confidence: Int = 0,
        /** 服务端返回的状态码，null 表示还没请求过 */
        val apiStatus: Int? = null,
        /** 灯态数据距今秒数，用于提示「数据延迟」 */
        val dataAgeSec: Int = -1,
        val coordType: String = "gcj02",
        /** 成功请求次数，便于确认链路是否真的在跑 */
        val pollCount: Int = 0
    ) {
        val countdown: Int get() = snapshot?.remainingSec ?: -1
        val status: LightStatus get() = snapshot?.status ?: LightStatus.UNKNOWN
        val distanceMeters: Int get() = crossing?.distanceMeters ?: -1
    }

    enum class Phase {
        /** 未启动 */
        IDLE,
        /** 没有定位权限 */
        NO_PERMISSION,
        /** 有权限但还没有有效定位 */
        LOCATING,
        /** 正在用实时数据 */
        LIVE,
        /** 接口通、但前方没探测到带灯态数据的路口 */
        NO_DATA,
        /** 请求失败 / AK 不可用 */
        ERROR
    }

    /** 坐标系校准结果。 */
    data class CalibrationResult(val coordType: String, val snapDistanceMeters: Double)

    private sealed class ProbeOutcome {
        data class Ok(val body: ProbeLampResponse) : ProbeOutcome()
        data class Fail(val message: String) : ProbeOutcome()
    }

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val locationProvider = LocationProvider(appContext)
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    @Volatile private var latestLocation: Location? = null
    @Volatile private var latestLocationElapsed: Long = 0L
    @Volatile private var crossing: CrossingState? = null
    @Volatile private var lastPollElapsed: Long = 0L
    @Volatile private var isPolling: Boolean = false
    @Volatile private var lastError: String? = null
    @Volatile private var lastApiStatus: Int? = null
    @Volatile private var lastRawJson: String = ""
    @Volatile private var pollCount: Int = 0
    @Volatile private var running: Boolean = false

    private var tickJob: Job? = null
    private var locationJob: Job? = null

    /** 最近一次原始响应（诊断页使用）。 */
    val rawJson: String get() = lastRawJson

    fun start() {
        if (running) return
        running = true

        locationJob = scope.launch {
            locationProvider.locationFlow().collect { loc ->
                latestLocation = loc
                latestLocationElapsed = SystemClock.elapsedRealtime()
            }
        }

        tickJob = scope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                if (locationProvider.hasLocationPermission() && latestLocation != null) {
                    if (!isPolling && now - lastPollElapsed >= pollIntervalMs()) {
                        lastPollElapsed = now
                        scope.launch { probeOnce() }
                    }
                }
                publish()
                delay(TICK_MS)
            }
        }
    }

    fun stop() {
        running = false
        tickJob?.cancel()
        locationJob?.cancel()
        tickJob = null
        locationJob = null
        locationProvider.stop()
        // 停止监听后把定位和路口都清掉，避免下次启动用过期坐标探路
        latestLocation = null
        latestLocationElapsed = 0L
        crossing = null
        lastPollElapsed = 0L
    }

    fun isRunning(): Boolean = running

    fun setTurner(turner: Turner) {
        prefs.edit().putString(KEY_TURNER, turner.name).apply()
        publish()
    }

    fun refreshNow() {
        lastPollElapsed = 0L
    }

    /**
     * 坐标系自校准：分别用 gcj02 / wgs84 / bd09ll 上报同一个点，
     * 取服务端「绑路距离 mm_info.distance」最小的那个。
     *
     * 车机的系统定位有的返回 WGS84、有的已经偏移成 GCJ02，
     * 选错会让上报的坐标偏 300~500 米，探到的是别的路口甚至探不到。
     *
     * @return 判定结果；无法判定时返回 null。
     */
    suspend fun calibrateCoordType(): CalibrationResult? {
        val loc = latestLocation ?: locationProvider.getLastKnownLocation() ?: return null
        val ak = resolveAk()
        if (ak.isBlank()) return null

        val results = mutableMapOf<String, Double>()
        for (coord in listOf("gcj02", "wgs84", "bd09ll")) {
            val fields = buildProbeParams(loc, ak, coord)
            when (val outcome = requestProbe(fields)) {
                is ProbeOutcome.Ok -> {
                    val d = outcome.body.mm_info?.distance
                    if (outcome.body.status == 0 && d != null && d >= 0) {
                        results[coord] = d
                    }
                }
                is ProbeOutcome.Fail -> Unit
            }
        }
        if (results.isEmpty()) return null
        val best = results.minByOrNull { it.value } ?: return null
        prefs.edit().putString(KEY_COORD_TYPE, best.key).apply()
        _state.update { it.copy(coordType = best.key) }
        return CalibrationResult(best.key, best.value)
    }

    // ================= 内部实现 =================

    private fun pollIntervalMs(): Long {
        val seconds = prefs.getString(KEY_POLL_INTERVAL, "3")?.toIntOrNull() ?: 3
        return (seconds.coerceIn(1, 30) * 1000L)
    }

    @SuppressLint("MissingPermission")
    private suspend fun probeOnce() {
        val loc = latestLocation ?: return
        val ak = resolveAk()
        if (ak.isBlank()) {
            lastError = "未配置百度 AK，请在设置中填写"
            lastApiStatus = null
            publish()
            return
        }

        isPolling = true
        try {
            val coordType = prefs.getString(KEY_COORD_TYPE, "gcj02") ?: "gcj02"
            val fields = buildProbeParams(loc, ak, coordType)
            when (val outcome = requestProbe(fields)) {
                is ProbeOutcome.Ok -> handleResponse(outcome.body)
                is ProbeOutcome.Fail -> {
                    lastError = outcome.message
                    publish()
                }
            }
        } finally {
            isPolling = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildProbeParams(
        loc: Location,
        ak: String,
        coordType: String
    ): Map<String, String> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val ageSec = ((nowElapsed - latestLocationElapsed) / 1000L).toInt()

        // loc_time 必须是「定位时刻」；定位过旧（比如隧道出来）时用当前时间兜底
        val locTimeSec = if (ageSec in 0..60 && loc.time > 0L) {
            loc.time / 1000L
        } else {
            System.currentTimeMillis() / 1000L
        }

        val params = linkedMapOf(
            "entity_name" to deviceId(),
            "lng" to String.format(Locale.US, "%.6f", loc.longitude),
            "lat" to String.format(Locale.US, "%.6f", loc.latitude),
            "loc_time" to locTimeSec.toString(),
            "coord_type" to coordType,
            // 0 = 只返回「真的有红绿灯」的路口，避免探到没灯的小路口
            "first_crossing" to "0",
            "ak" to ak
        )

        if (loc.hasSpeed()) {
            params["speed"] = String.format(Locale.US, "%.1f", loc.speed * 3.6f)
        }
        if (loc.hasBearing()) {
            val bearing = loc.bearing.toInt().coerceIn(0, 359)
            params["direction"] = bearing.toString()
        }
        if (loc.hasAccuracy()) {
            params["radius"] = loc.accuracy.toInt().coerceIn(1, 100).toString()
        }
        return params
    }

    private suspend fun requestProbe(fields: Map<String, String>): ProbeOutcome =
        withContext(Dispatchers.IO) {
            var lastMessage = "网络请求失败"
            for (useHttps in listOf(true, false)) {
                try {
                    val response = RetrofitClient.api(useHttps).probeLamp(fields).execute()
                    val body = response.body()
                    if (body != null) {
                        lastRawJson = gson.toJson(body)
                        return@withContext ProbeOutcome.Ok(body)
                    }
                    lastMessage = "HTTP ${response.code()}"
                } catch (e: Exception) {
                    lastMessage = e.message ?: e.javaClass.simpleName
                }
            }
            ProbeOutcome.Fail(lastMessage)
        }

    private fun handleResponse(body: ProbeLampResponse) {
        lastApiStatus = body.status
        if (body.status != 0) {
            lastError = "接口返回 ${body.status}：${body.message ?: statusHint(body.status)}"
            publish()
            return
        }

        val parsed = LampMapper.toCrossingState(body, SystemClock.elapsedRealtime())
        if (parsed == null) {
            crossing = null
            lastError = null
            publish()
            return
        }

        crossing = parsed
        lastError = null
        pollCount += 1
        publish()
    }

    private fun statusHint(status: Int): String = when (status) {
        1 -> "服务内部错误"
        2 -> "请求方式错误"
        3 -> "参数错误"
        4 -> "查询灯态失败，可能是 AK 未开通红绿灯高级服务"
        5 -> "上传轨迹点失败"
        6 -> "探路失败"
        else -> "未知错误"
    }

    /** 由本地时钟 + 时序状态机推出「此刻」应该显示什么，每次 tick 都调用。 */
    private fun publish() {
        val now = SystemClock.elapsedRealtime()
        val turner = Turner.fromName(prefs.getString(KEY_TURNER, null))
        val coordType = prefs.getString(KEY_COORD_TYPE, "gcj02") ?: "gcj02"

        val loc = latestLocation
        val locationAgeSec = if (loc == null) -1 else ((now - latestLocationElapsed) / 1000L).toInt()
        val speedKmh = if (loc != null && loc.hasSpeed()) (loc.speed * 3.6f).toInt() else 0

        val currentCrossing = crossing
        var activeLamp: DirectionLamp? = null
        var snapshot: LampTimeline.Snapshot? = null
        var dataAgeSec = -1

        if (currentCrossing != null) {
            dataAgeSec = ((now - currentCrossing.receivedAtElapsedMs) / 1000L).toInt()
            val elapsed = dataAgeSec.coerceAtLeast(0)
            activeLamp = DirectionMatcher.pick(currentCrossing.lamps, turner)
            snapshot = activeLamp?.let { LampTimeline.resolve(it.phases, elapsed) }
        }

        val hasPermission = locationProvider.hasLocationPermission()
        val phase: Phase
        val message: String
        when {
            !hasPermission -> {
                phase = Phase.NO_PERMISSION
                message = "未授予定位权限"
            }

            loc == null -> {
                phase = Phase.LOCATING
                message = "正在获取定位…"
            }

            currentCrossing != null -> {
                phase = Phase.LIVE
                message = if (dataAgeSec > STALE_DATA_SEC) {
                    "数据延迟 ${dataAgeSec}s"
                } else {
                    "实时数据 · 置信 ${activeLamp?.confidence ?: 0}%"
                }
            }

            lastError != null -> {
                phase = Phase.ERROR
                message = lastError ?: "未知错误"
            }

            else -> {
                phase = Phase.NO_DATA
                message = "前方 2km 未探测到带灯态数据的红绿灯"
            }
        }

        _state.update {
            it.copy(
                phase = phase,
                message = message,
                crossing = currentCrossing,
                activeLamp = activeLamp,
                snapshot = snapshot,
                turner = turner,
                locationAgeSec = locationAgeSec,
                speedKmh = speedKmh,
                confidence = activeLamp?.confidence ?: 0,
                apiStatus = lastApiStatus,
                dataAgeSec = dataAgeSec,
                coordType = coordType,
                pollCount = pollCount
            )
        }
    }

    /**
     * AK 优先级：设置页手填 > 构建时注入的 BuildConfig。
     */
    private fun resolveAk(): String {
        val fromPrefs = prefs.getString(KEY_AK, "")?.trim().orEmpty()
        if (fromPrefs.isNotEmpty()) return fromPrefs
        val fromBuild = BuildConfig.BAIDU_AK
        return if (fromBuild == "PLACEHOLDER_AK") "" else fromBuild
    }

    private fun deviceId(): String {
        prefs.getString(KEY_DEVICE_ID, null)?.let { if (it.isNotEmpty()) return it }
        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        prefs.edit().putString(KEY_DEVICE_ID, id).apply()
        return id
    }

    companion object {
        const val PREFS_NAME = "app_settings"
        const val KEY_AK = "pref_ak"
        const val KEY_COORD_TYPE = "pref_coord_type"
        const val KEY_POLL_INTERVAL = "pref_poll_interval"
        const val KEY_TURNER = "pref_turner"
        private const val KEY_DEVICE_ID = "pref_device_id"

        private const val TICK_MS = 400L
        private const val STALE_DATA_SEC = 15

        @Volatile private var instance: LiveTrafficLightEngine? = null

        fun getInstance(context: Context): LiveTrafficLightEngine =
            instance ?: synchronized(this) {
                instance ?: LiveTrafficLightEngine(context.applicationContext).also { instance = it }
            }
    }
}
