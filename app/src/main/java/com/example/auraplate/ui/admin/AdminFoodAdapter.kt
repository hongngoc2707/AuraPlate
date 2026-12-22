package com.example.auraplate.ui.admin

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.auraplate.data.local.room.FoodEntity
import com.example.auraplate.databinding.ItemAdminFoodBinding
import com.example.auraplate.ui.linh.LinhDataStore
import java.util.Locale

class AdminFoodAdapter(
    private val onEdit: (FoodEntity) -> Unit,
    private val onDelete: (FoodEntity) -> Unit
) : RecyclerView.Adapter<AdminFoodAdapter.ViewHolder>() {

    private val items = mutableListOf<FoodEntity>()

    fun submitList(newItems: List<FoodEntity>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAdminFoodBinding.inflate(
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
        private val binding: ItemAdminFoodBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(food: FoodEntity) {
            binding.ivAdminFoodImage.setImageResource(LinhDataStore.foodImage(food.imageKey))
            binding.tvAdminFoodName.text = food.name
            binding.tvAdminFoodPopular.visibility = if (food.isPopular) View.VISIBLE else View.GONE
            binding.tvAdminFoodKcal.text = "${food.kcal} kcal / ${food.unit} · ${food.category}"
            binding.tvAdminFoodMacros.text = String.format(
                Locale("vi", "VN"),
                "Đạm %.1fg · Tinh bột %.1fg · Béo %.1fg",
                food.proteinG,
                food.carbsG,
                food.fatG
            )
            binding.root.setOnClickListener { onEdit(food) }
            binding.btnAdminEditFood.setOnClickListener { onEdit(food) }
            binding.btnAdminDeleteFood.setOnClickListener { onDelete(food) }
        }
    }
}
