package com.xinglu.trafficlightnav

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.xinglu.trafficlightnav.databinding.ItemTrafficLightBinding
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.TrafficLight
import java.util.Locale

/**
 * 红绿灯列表适配器：卡片式布局，灯色圆点 + 距离 + 方向 + 状态 + 倒计时。
 */
class TrafficLightAdapter :
    RecyclerView.Adapter<TrafficLightAdapter.ViewHolder>() {

    private var items: List<TrafficLight> = emptyList()

    fun submitList(newItems: List<TrafficLight>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTrafficLightBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(private val binding: ItemTrafficLightBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(light: TrafficLight) {
            val context = binding.root.context
            val statusColor = ContextCompat.getColor(context, light.statusColorRes())

            binding.tvName.text = light.name
            binding.tvDistance.text = if (light.distanceMeters >= 1000) {
                String.format(Locale.US, "%.1fkm", light.distanceMeters / 1000.0)
            } else {
                "${light.distanceMeters}m"
            }
            binding.tvStatus.text = light.statusLabel(context)
            binding.tvStatus.setTextColor(statusColor)
            binding.tvCountdown.text = if (light.countdownSeconds >= 0) {
                context.getString(
                    com.xinglu.trafficlightnav.R.string.countdown_value_fmt,
                    light.countdownSeconds
                )
            } else {
                "--"
            }
            binding.tvCountdown.setTextColor(statusColor)

            val dotRes = when (light.status) {
                LightStatus.RED -> R.drawable.dot_red
                LightStatus.YELLOW, LightStatus.FLASH_YELLOW -> R.drawable.dot_yellow
                LightStatus.GREEN -> R.drawable.dot_green
                LightStatus.OFF, LightStatus.UNKNOWN -> R.drawable.dot_gray
            }
            binding.lightDot.setBackgroundResource(dotRes)

            // 当前匹配到的那一股车道高亮，其余弱化
            binding.root.alpha = if (light.selected) 1f else 0.6f
        }
    }
}
