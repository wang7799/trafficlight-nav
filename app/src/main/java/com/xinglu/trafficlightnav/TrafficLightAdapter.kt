package com.xinglu.trafficlightnav

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.xinglu.trafficlightnav.databinding.ItemTrafficLightBinding
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.TrafficLight

/**
 * 红绿灯列表适配器：卡片式布局，灯色圆点 + 距离 + 名称 + 状态 + 倒计时。
 */
class TrafficLightAdapter :
    RecyclerView.Adapter<TrafficLightAdapter.ViewHolder>() {

    private var items: List<TrafficLight> = emptyList()

    fun submitList(newItems: List<TrafficLight>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTrafficLightBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(private val binding: ItemTrafficLightBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(light: TrafficLight) {
            val context = binding.root.context
            binding.tvName.text = light.name
            binding.tvDistance.text = if (light.distanceMeters >= 1000) {
                String.format("%.1fkm", light.distanceMeters / 1000.0)
            } else {
                "${light.distanceMeters}m"
            }
            binding.tvStatus.text = light.statusLabel(context)
            binding.tvStatus.setTextColor(context.resources.getColor(light.statusColorRes(), null))
            binding.tvCountdown.text = if (light.countdownSeconds > 0) {
                "${light.countdownSeconds}秒"
            } else {
                "--"
            }

            // 灯色圆点
            val dotRes = when (light.status) {
                LightStatus.RED -> R.drawable.dot_red
                LightStatus.YELLOW -> R.drawable.dot_yellow
                LightStatus.GREEN -> R.drawable.dot_green
                LightStatus.UNKNOWN -> R.drawable.dot_gray
            }
            binding.lightDot.setBackgroundResource(dotRes)
        }
    }
}
