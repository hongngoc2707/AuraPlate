package com.example.auraplate.ui.admin

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.auraplate.R
import com.example.auraplate.data.local.room.ActivityEntity
import com.example.auraplate.databinding.ItemAdminActivityBinding
import com.example.auraplate.ui.linh.LinhDataStore
import java.util.Locale

class AdminActivityAdapter(
    private val onEdit: (ActivityEntity) -> Unit,
    private val onDelete: (ActivityEntity) -> Unit
) : RecyclerView.Adapter<AdminActivityAdapter.ViewHolder>() {

    private val items = mutableListOf<ActivityEntity>()

    fun submitList(newItems: List<ActivityEntity>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAdminActivityBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(
        private val binding: ItemAdminActivityBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(activity: ActivityEntity) {
            val ctx = binding.root.context
            binding.ivAdminActivityIcon.setImageResource(LinhDataStore.activityImage(activity.name))
            binding.tvAdminActivityName.text = activity.name
            binding.tvAdminActivityMeta.text = String.format(
                Locale.US,
                "%s · MET %.1f",
                activity.category,
                activity.metValue
            )

            if (activity.isPrimary) {
                binding.tvAdminActivityTypeBadge.text = "Chính"
                binding.tvAdminActivityTypeBadge.setBackgroundResource(R.drawable.bg_pill_badge)
                binding.tvAdminActivityTypeBadge.setTextColor(ContextCompat.getColor(ctx, R.color.primary_green))
            } else {
                binding.tvAdminActivityTypeBadge.text = "Mở rộng"
                binding.tvAdminActivityTypeBadge.setBackgroundResource(R.drawable.bg_pill_badge_orange)
                binding.tvAdminActivityTypeBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange))
            }

            binding.root.setOnClickListener { onEdit(activity) }
            binding.btnAdminEditActivity.setOnClickListener { onEdit(activity) }
            binding.btnAdminDeleteActivity.setOnClickListener { onDelete(activity) }
        }
    }
}
