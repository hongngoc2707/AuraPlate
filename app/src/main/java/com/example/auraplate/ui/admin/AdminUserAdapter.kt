package com.example.auraplate.ui.admin

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.auraplate.R
import com.example.auraplate.data.local.room.UserEntity
import com.example.auraplate.databinding.ItemAdminUserBinding
import java.util.Locale

data class AdminUserSummary(
    val user: UserEntity,
    val mealCount: Int,
    val exerciseCount: Int,
    val weightCount: Int
)

class AdminUserAdapter(
    private val currentAdminEmail: String,
    private val onUserClick: (AdminUserSummary) -> Unit
) : RecyclerView.Adapter<AdminUserAdapter.ViewHolder>() {

    private val items = mutableListOf<AdminUserSummary>()

    fun submitList(newItems: List<AdminUserSummary>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAdminUserBinding.inflate(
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
        private val binding: ItemAdminUserBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(summary: AdminUserSummary) {
            val ctx = binding.root.context
            val user = summary.user
            val isSelf = user.email.equals(currentAdminEmail, ignoreCase = true)
            val isAdmin = user.role == UserEntity.ROLE_ADMIN

            val initial = user.fullName.trim().firstOrNull()?.uppercaseChar()?.toString()
                ?: user.email.firstOrNull()?.uppercaseChar()?.toString()
                ?: "U"
            binding.tvUserAvatarInitial.text = initial

            binding.tvAdminUserName.text = if (isSelf) "${user.fullName} (Bạn)" else user.fullName
            binding.tvAdminUserEmail.text = user.email

            if (isAdmin) {
                binding.tvAdminUserRoleBadge.text = "ADMIN"
                binding.tvAdminUserRoleBadge.setBackgroundResource(R.drawable.bg_badge_admin)
                binding.tvAdminUserRoleBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_purple))
            } else {
                binding.tvAdminUserRoleBadge.text = "USER"
                binding.tvAdminUserRoleBadge.setBackgroundResource(R.drawable.bg_pill_badge)
                binding.tvAdminUserRoleBadge.setTextColor(ContextCompat.getColor(ctx, R.color.primary_green))
            }

            binding.tvAdminUserLockedBadge.visibility = if (user.isLocked) View.VISIBLE else View.GONE

            val weightStr = if (user.currentWeightKg > 0f) {
                String.format(Locale.US, "%.1f kg", user.currentWeightKg)
            } else {
                "Chưa thiết lập"
            }
            binding.tvAdminUserMeta.text =
                "${user.goalType} · $weightStr · ${summary.mealCount} bữa · ${summary.exerciseCount} tập"

            binding.root.setOnClickListener { onUserClick(summary) }
        }
    }
}
