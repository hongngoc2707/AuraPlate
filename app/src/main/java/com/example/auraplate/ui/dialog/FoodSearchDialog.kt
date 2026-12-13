package com.example.auraplate.ui.dialog

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import com.example.auraplate.R
import com.example.auraplate.ui.linh.LinhDataStore
import com.example.auraplate.ui.linh.LinhFood
import java.util.Locale

/** Overlay_TimMonAn: lọc theo danh mục và từ khóa không dấu từ Room Database (36+ món); bấm (+) trả món đã chọn cho AddFoodActivity. */
class FoodSearchDialog : DialogFragment() {
    private var selectedCategory: String = "Tất cả"
    private var currentQuery: String = ""

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.dialog_food_search, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<View>(R.id.foodDialogClose).setOnClickListener { dismiss() }
        val input = view.findViewById<EditText>(R.id.foodDialogQuery)
        renderCategoryChips(view)
        showFoods(view)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentQuery = s?.toString().orEmpty()
                showFoods(view)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    override fun onStart() {
        super.onStart()
        val width = (resources.displayMetrics.widthPixels * 0.92f).toInt()
        dialog?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog?.window?.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
        dialog?.window?.setDimAmount(0.35f)
        dialog?.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }

    private fun renderCategoryChips(root: View) {
        val chipRow = root.findViewById<LinearLayout>(R.id.foodDialogCategories)
        chipRow.removeAllViews()
        val dp = resources.displayMetrics.density
        val padH = (12 * dp).toInt()
        val padV = (7 * dp).toInt()
        val marginEnd = (6 * dp).toInt()

        LinhDataStore.foodCategories().forEach { category ->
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
                        renderCategoryChips(root)
                        showFoods(root)
                    }
                }
            }
            chipRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = marginEnd }
            )
        }
    }

    private fun showFoods(root: View) {
        val list = root.findViewById<LinearLayout>(R.id.foodDialogResults)
        val countLabel = root.findViewById<TextView>(R.id.foodDialogCount)
        list.removeAllViews()

        val foods = LinhDataStore.searchFoods(requireContext(), currentQuery, selectedCategory)
        countLabel.text = if (selectedCategory == "Tất cả" && currentQuery.isBlank()) {
            "${foods.size} món trong CSDL Room · Bấm (+) để thêm"
        } else {
            "Tìm thấy ${foods.size} món ($selectedCategory) · Bấm (+) để thêm"
        }

        if (foods.isEmpty()) {
            list.addView(TextView(requireContext()).apply {
                text = "Không tìm thấy món ăn phù hợp"
                textSize = 14f
                setTextColor(Color.parseColor("#668471"))
                setPadding(12, 24, 12, 24)
            })
        } else {
            foods.forEach { food -> list.addView(createRow(food)) }
        }
    }

    private fun createRow(food: LinhFood): View {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_fgm_card)
            val px = (8 * dp).toInt()
            setPadding(px, px, px, px)
        }
        row.addView(ImageView(ctx).apply {
            setImageResource(LinhDataStore.foodImage(food.imageKey))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = food.name
        }, LinearLayout.LayoutParams((46 * dp).toInt(), (46 * dp).toInt()))

        val infoColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((10 * dp).toInt(), 0, (6 * dp).toInt(), 0)
        }
        infoColumn.addView(TextView(ctx).apply {
            text = "${food.name} · ${food.category}"
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F3D2E"))
        })
        infoColumn.addView(TextView(ctx).apply {
            text = "${food.kcal} kcal / ${food.unit}"
            textSize = 12.5f
            setTextColor(Color.parseColor("#267D4C"))
        })
        infoColumn.addView(TextView(ctx).apply {
            text = String.format(
                Locale("vi", "VN"),
                "Đạm %.1fg · Tinh bột %.1fg · Béo %.1fg",
                food.proteinG, food.carbsG, food.fatG
            )
            textSize = 11.5f
            setTextColor(Color.parseColor("#668471"))
        })
        row.addView(infoColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val add = TextView(ctx).apply {
            text = "+"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_fgm_button)
            contentDescription = "Thêm ${food.name}"
            setOnClickListener {
                parentFragmentManager.setFragmentResult(
                    LinhDataStore.RESULT_FOOD,
                    Bundle().apply { putString("food_id", food.id) }
                )
                dismiss()
            }
        }
        val px40 = (40 * dp).toInt()
        row.addView(add, LinearLayout.LayoutParams(px40, px40))
        val margin = (6 * dp).toInt()
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = margin }
        return row
    }
}
