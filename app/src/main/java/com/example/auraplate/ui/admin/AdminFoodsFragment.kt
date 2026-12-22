package com.example.auraplate.ui.admin

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.auraplate.R
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.FoodEntity
import com.example.auraplate.data.sync.CloudSyncManager
import com.example.auraplate.databinding.DialogAdminFoodFormBinding
import com.example.auraplate.databinding.FragmentAdminFoodsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class AdminFoodsFragment : Fragment() {

    private var _binding: FragmentAdminFoodsBinding? = null
    private val binding get() = _binding!!

    private lateinit var db: AuraPlateDatabase
    private lateinit var adapter: AdminFoodAdapter

    private var selectedCategory = "Tất cả"
    private var currentQuery = ""

    private val editableCategories = AuraPlateDatabase.FOOD_CATEGORIES.filter { it != "Tất cả" }

    private val imageChoices: List<Pair<String, String>> = listOf(
        "food_bowl" to "Mặc định (Tô thức ăn)",
        "rice" to "Cơm trắng",
        "brown_rice" to "Cơm gạo lứt",
        "pho_bo" to "Phở bò",
        "bun_cha" to "Bún chả",
        "com_tam" to "Cơm tấm",
        "bread" to "Bánh mì",
        "banh_mi_trung" to "Bánh mì ốp la",
        "xoi_ga" to "Xôi gà",
        "chao_ga" to "Cháo gà",
        "oat" to "Yến mạch",
        "sweet_potato" to "Khoai lang",
        "chicken" to "Ức gà nướng",
        "beef_lean" to "Thịt bò nạc",
        "pork_lean" to "Thịt heo nạc",
        "salmon" to "Cá hồi",
        "mackerel" to "Cá thu",
        "shrimp" to "Tôm hấp",
        "egg" to "Trứng luộc",
        "tofu" to "Đậu phụ",
        "broccoli" to "Bông cải xanh",
        "salad" to "Salad rau trộn",
        "morning_glory" to "Rau muống",
        "cucumber" to "Dưa leo",
        "tomato" to "Cà chua",
        "avocado" to "Bơ",
        "apple" to "Táo",
        "banana" to "Chuối",
        "orange" to "Cam tươi",
        "watermelon" to "Dưa hấu",
        "dragon_fruit" to "Thanh long",
        "milk" to "Sữa tươi",
        "yogurt" to "Sữa chua",
        "soy_milk" to "Sữa đậu nành",
        "black_coffee" to "Cà phê đen",
        "almonds" to "Hạt hạnh nhân",
        "granola" to "Granola"
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminFoodsBinding.inflate(inflater, container, false)
        db = AuraPlateDatabase.getInstance(requireContext())

        adapter = AdminFoodAdapter(
            onEdit = { food -> showFoodFormDialog(food) },
            onDelete = { food -> confirmDeleteFood(food) }
        )
        binding.rvAdminFoods.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAdminFoods.adapter = adapter

        binding.edtAdminSearchFoods.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentQuery = s?.toString().orEmpty()
                refreshList()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.fabAddFood.setOnClickListener { showFoodFormDialog(null) }

        renderCategoryChips()
        refreshList()
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun renderCategoryChips() {
        val container = binding.layoutFoodCategoryChips
        container.removeAllViews()
        val dp = resources.displayMetrics.density
        val padH = (12 * dp).toInt()
        val padV = (7 * dp).toInt()
        val marginEnd = (7 * dp).toInt()

        AuraPlateDatabase.FOOD_CATEGORIES.forEach { category ->
            val selected = category == selectedCategory
            val chip = TextView(requireContext()).apply {
                text = category
                textSize = 12.5f
                setPadding(padH, padV, padH, padV)
                setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#267D4C"))
                setBackgroundResource(if (selected) R.drawable.bg_fgm_button else R.drawable.bg_fgm_card)
                setOnClickListener {
                    if (selectedCategory != category) {
                        selectedCategory = category
                        renderCategoryChips()
                        refreshList()
                    }
                }
            }
            container.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = marginEnd }
            )
        }
    }

    private fun refreshList() {
        if (_binding == null) return
        val total = db.foodDao().count()
        val base = if (selectedCategory == "Tất cả") {
            db.foodDao().getAll()
        } else {
            db.foodDao().getByCategory(selectedCategory)
        }
        val q = AuraPlateDatabase.normalizeSearch(currentQuery)
        val filtered = if (q.isEmpty()) {
            base
        } else {
            base.filter {
                AuraPlateDatabase.normalizeSearch(it.name).contains(q) ||
                    AuraPlateDatabase.normalizeSearch(it.category).contains(q)
            }
        }

        binding.tvAdminFoodsBadge.text = "${filtered.size}/$total món"
        adapter.submitList(filtered)
        binding.tvAdminFoodsEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.rvAdminFoods.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showFoodFormDialog(existing: FoodEntity?) {
        val ctx = requireContext()
        val formBinding = DialogAdminFoodFormBinding.inflate(layoutInflater)
        val isEditing = existing != null
        formBinding.tvFoodFormTitle.text = if (isEditing) "Chỉnh sửa món ăn" else "Thêm món ăn mới"

        formBinding.spFoodCategory.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            editableCategories
        )
        formBinding.spFoodImageKey.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            imageChoices.map { it.second }
        )

        if (existing != null) {
            formBinding.edtFoodName.setText(existing.name)
            formBinding.edtFoodKcal.setText(existing.kcal.toString())
            formBinding.edtFoodUnit.setText(existing.unit)
            formBinding.edtFoodProtein.setText(existing.proteinG.toString())
            formBinding.edtFoodCarbs.setText(existing.carbsG.toString())
            formBinding.edtFoodFat.setText(existing.fatG.toString())
            formBinding.swFoodPopular.isChecked = existing.isPopular

            val catIdx = editableCategories.indexOf(existing.category).coerceAtLeast(0)
            formBinding.spFoodCategory.setSelection(catIdx)

            val imgIdx = imageChoices.indexOfFirst { it.first == existing.imageKey }.coerceAtLeast(0)
            formBinding.spFoodImageKey.setSelection(imgIdx)
        } else {
            formBinding.edtFoodUnit.setText("100 g")
            formBinding.edtFoodProtein.setText("0")
            formBinding.edtFoodCarbs.setText("0")
            formBinding.edtFoodFat.setText("0")
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setView(formBinding.root)
            .setNegativeButton("Hủy", null)
            .setPositiveButton(if (isEditing) "Lưu thay đổi" else "Thêm món", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = formBinding.edtFoodName.text.toString().trim()
                val kcal = formBinding.edtFoodKcal.text.toString().trim().toIntOrNull()
                val unit = formBinding.edtFoodUnit.text.toString().trim()
                val protein = formBinding.edtFoodProtein.text.toString().trim().toFloatOrNull() ?: 0f
                val carbs = formBinding.edtFoodCarbs.text.toString().trim().toFloatOrNull() ?: 0f
                val fat = formBinding.edtFoodFat.text.toString().trim().toFloatOrNull() ?: 0f

                if (name.isEmpty()) {
                    formBinding.edtFoodName.error = "Vui lòng nhập tên món ăn"
                    return@setOnClickListener
                }
                if (kcal == null || kcal < 0 || kcal > 5000) {
                    formBinding.edtFoodKcal.error = "Calo phải từ 0 đến 5000"
                    return@setOnClickListener
                }
                if (unit.isEmpty()) {
                    formBinding.edtFoodUnit.error = "Vui lòng nhập đơn vị khẩu phần"
                    return@setOnClickListener
                }

                val category = editableCategories.getOrElse(formBinding.spFoodCategory.selectedItemPosition) { "Món chính" }
                val imageKey = imageChoices.getOrElse(formBinding.spFoodImageKey.selectedItemPosition) { imageChoices.first() }.first
                val isPopular = formBinding.swFoodPopular.isChecked

                val id = existing?.id ?: generateFoodId(name)
                val icon = existing?.icon ?: defaultIconForCategory(category)

                val savedFood = FoodEntity(
                    id = id,
                    name = name,
                    category = category,
                    kcal = kcal,
                    proteinG = protein.coerceAtLeast(0f),
                    carbsG = carbs.coerceAtLeast(0f),
                    fatG = fat.coerceAtLeast(0f),
                    unit = unit,
                    icon = icon,
                    imageKey = imageKey,
                    isPopular = isPopular
                )
                db.foodDao().upsert(savedFood)
                CloudSyncManager.pushFoodAsync(ctx, savedFood)
                Toast.makeText(
                    ctx,
                    if (isEditing) "Đã cập nhật món \"$name\"" else "Đã thêm món \"$name\"",
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
                refreshList()
            }
        }
        dialog.show()
    }

    private fun confirmDeleteFood(food: FoodEntity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Xóa món ăn")
            .setMessage("Bạn có chắc muốn xóa \"${food.name}\" khỏi danh mục món ăn của hệ thống?")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                db.foodDao().deleteById(food.id)
                CloudSyncManager.deleteFoodAsync(requireContext(), food.id)
                Toast.makeText(requireContext(), "Đã xóa món \"${food.name}\"", Toast.LENGTH_SHORT).show()
                refreshList()
            }
            .show()
    }

    private fun generateFoodId(name: String): String {
        val slug = AuraPlateDatabase.normalizeSearch(name)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "food" }
        val candidate = "admin_$slug"
        return if (db.foodDao().getById(candidate) == null) {
            candidate
        } else {
            "${candidate}_${System.currentTimeMillis() % 10000}"
        }
    }

    private fun defaultIconForCategory(category: String): String = when (category) {
        "Đạm" -> "🍗"
        "Rau củ" -> "🥦"
        "Trái cây" -> "🍎"
        "Đồ uống" -> "🥛"
        "Ăn nhẹ" -> "🥜"
        else -> "🍽️"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
