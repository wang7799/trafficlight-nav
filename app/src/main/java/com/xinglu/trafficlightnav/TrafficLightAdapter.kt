package com.xinglu.trafficlightnav

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xinglu.trafficlightnav.databinding.ItemTrafficLightBinding
import com.xinglu.trafficlightnav.model.TrafficLight

/**
 * 红绿灯列表适配器：展示前方2km内的红绿灯，状态灯色高亮，距离与倒计时同步。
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
                "${light.distanceMeters / 1000}km"
            } else {
                "${light.distanceMeters}m"
            }
            binding.tvStatus.text = light.statusLabel(context)
            binding.tvStatus.setTextColor(
                context.resources.getColor(light.statusColorRes(), null)
            )
            binding.tvCountdown.text = if (light.countdownSeconds > 0) {
                "${light.countdownSeconds}秒"
            } else {
                context.getString(com.xinglu.trafficlightnav.R.string.seconds_unit)
            }
        }
    }
}
