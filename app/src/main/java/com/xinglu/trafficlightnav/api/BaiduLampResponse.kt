package com.xinglu.trafficlightnav.api

import com.google.gson.annotations.SerializedName

/**
 * 百度地图 probe_lamp 接口响应。
 */
data class ProbeLampResponse(
    @SerializedName("status") val status: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("latest_point") val latestPoint: String?,
    @SerializedName("crossing") val crossing: CrossingInfo?,
    @SerializedName("mm_info") val mmInfo: MmInfo?,
    @SerializedName("result") val result: List<CrossingResult>?
)

data class CrossingInfo(
    @SerializedName("distance") val distance: Int,
    @SerializedName("location") val location: String?
)

data class MmInfo(
    @SerializedName("location") val location: String?,
    @SerializedName("distance") val distance: Int?,
    @SerializedName("road_grade") val roadGrade: Int?
)

data class CrossingResult(
    @SerializedName("crossing") val crossing: CrossingInfo?,
    @SerializedName("lamps") val lamps: List<LampData>?
)

data class LampData(
    @SerializedName("confidence") val confidence: Double?,
    @SerializedName("linkid") val linkid: String?,
    @SerializedName("outlinkids") val outLinkids: String?,
    @SerializedName("timestamp") val timestamp: Long?,
    @SerializedName("road_flow_direction") val roadFlowDirection: String?,
    @SerializedName("simple_eight_direction") val simpleEightDirection: String?,
    @SerializedName("lamp_status_1") val lampStatus1: Int?,
    @SerializedName("count_down_1") val countDown1: Int?,
    @SerializedName("period_1") val period1: Int?,
    @SerializedName("lamp_status_2") val lampStatus2: Int?,
    @SerializedName("count_down_2") val countDown2: Int?,
    @SerializedName("period_2") val period2: Int?,
    @SerializedName("lamp_status_3") val lampStatus3: Int?,
    @SerializedName("count_down_3") val countDown3: Int?,
    @SerializedName("period_3") val period3: Int?,
    @SerializedName("lamp_status_4") val lampStatus4: Int?,
    @SerializedName("count_down_4") val countDown4: Int?,
    @SerializedName("period_4") val period4: Int?
)

/**
 * 百度地图 dynamic_lamp_search 接口响应。
 */
data class DynamicLampResponse(
    @SerializedName("status") val status: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("result") val result: List<DynamicLampItem>?
)

data class DynamicLampItem(
    @SerializedName("linkid") val linkid: String?,
    @SerializedName("out_linkids") val outLinkids: String?,
    @SerializedName("timestamp") val timestamp: Long?,
    @SerializedName("road_flow_direction") val roadFlowDirection: String?,
    @SerializedName("lamp_status_1") val lampStatus1: Int?,
    @SerializedName("count_down_1") val countDown1: Int?,
    @SerializedName("period_1") val period1: Int?,
    @SerializedName("lamp_status_2") val lampStatus2: Int?,
    @SerializedName("count_down_2") val countDown2: Int?,
    @SerializedName("period_2") val period2: Int?,
    @SerializedName("lamp_status_3") val lampStatus3: Int?,
    @SerializedName("count_down_3") val countDown3: Int?,
    @SerializedName("period_3") val period3: Int?,
    @SerializedName("lamp_status_4") val lampStatus4: Int?,
    @SerializedName("count_down_4") val countDown4: Int?,
    @SerializedName("period_4") val period4: Int?
)
