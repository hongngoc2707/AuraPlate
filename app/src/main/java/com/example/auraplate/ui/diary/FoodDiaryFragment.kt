package com.example.auraplate.ui.diary

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CalendarView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.auraplate.MainActivity
import com.example.auraplate.R
import com.example.auraplate.ui.food.AddFoodActivity
import com.example.auraplate.ui.linh.LinhDataStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Màn hình 07: Nhật ký ăn uống.
 * Đọc nhật ký bữa ăn và kế hoạch dự tính calo hằng ngày từ Room Database.
 */
class FoodDiaryFragment : Fragment() {

    private val selectedDay: Calendar = Calendar.getInstance()
    private var page: View? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_food_diary, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        page = view

        savedInstanceState?.getLong(KEY_SELECTED_DATE)?.let { savedTime ->
            selectedDay.timeInMillis = savedTime
        }

        view.findViewById<View>(R.id.diaryBack).setOnClickListener {
            (activity as? MainActivity)?.selectTab(0)
        }

        setupCalendar(view)
        setupMealButtons(view)
        refresh()
    }

    /** Lịch hiển thị ngay bên dưới thanh chọn ngày; chạm ngày sẽ tự thu gọn. */
    private fun setupCalendar(root: View) {
        val calendarCard = root.findViewById<View>(R.id.diaryCalendarCard)
        val calendar = root.findViewById<CalendarView>(R.id.diaryCalendar)
        val dateLabel = root.findViewById<TextView>(R.id.diaryDateText)

        dateLabel.setOnClickListener {
            if (calendarCard.visibility == View.VISIBLE) {
                calendarCard.visibility = View.GONE
            } else {
                calendar.date = selectedDay.timeInMillis
                calendarCard.visibility = View.VISIBLE
            }
        }

        calendar.setOnDateChangeListener { _, year, month, dayOfMonth ->
            selectedDay.set(year, month, dayOfMonth)
            calendarCard.visibility = View.GONE
            refresh()
        }

        root.findViewById<View>(R.id.diaryDateToday).setOnClickListener {
            selectedDay.timeInMillis = System.currentTimeMillis()
            calendarCard.visibility = View.GONE
            refresh()
        }

        root.findViewById<View>(R.id.diaryPrevDate).setOnClickListener {
            selectedDay.add(Calendar.DAY_OF_MONTH, -1)
            calendarCard.visibility = View.GONE
            refresh()
        }

        root.findViewById<View>(R.id.diaryNextDate).setOnClickListener {
            selectedDay.add(Calendar.DAY_OF_MONTH, 1)
            calendarCard.visibility = View.GONE
            refresh()
        }
    }

    private fun setupMealButtons(root: View) {
        val mealButtons = mapOf(
            R.id.diaryBreakfastAdd to LinhDataStore.BREAKFAST,
            R.id.diaryLunchAdd to LinhDataStore.LUNCH,
            R.id.diaryDinnerAdd to LinhDataStore.DINNER,
            R.id.diarySnackAdd to LinhDataStore.SNACK
        )

        mealButtons.forEach { (buttonId, mealType) ->
            root.findViewById<View>(buttonId).setOnClickListener {
                val intent = Intent(requireContext(), AddFoodActivity::class.java).apply {
                    putExtra(AddFoodActivity.EXTRA_MEAL_TYPE, mealType)
                    putExtra(AddFoodActivity.EXTRA_DATE, dateKey())
                }
                startActivity(intent)
            }
        }
    }

    private fun dateKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedDay.time)
    }

    private fun refresh() {
        val root = page ?: return
        val ctx = requireContext()
        val dayKey = dateKey()
        val dateLabel = if (dayKey == LinhDataStore.todayKey()) {
            "Hôm nay, ${LinhDataStore.showDate(dayKey)} ▾"
        } else {
            "${LinhDataStore.showDate(dayKey)} ▾"
        }
        root.findViewById<TextView>(R.id.diaryDateText).text = dateLabel

        val meals = LinhDataStore.mealsFor(ctx, dayKey)
        val plan = LinhDataStore.currentCaloriePlan(ctx)
        val totalCalories = meals.sumOf { it.kcal }
        val targetCalories = plan.dailyCalorieTarget.coerceAtLeast(1200)
        val remaining = targetCalories - totalCalories

        root.findViewById<TextView>(R.id.diaryTotalKcal).text = "$totalCalories kcal"
        val remainText = if (remaining >= 0) {
            "Còn lại: ${LinhDataStore.formatKcalNumber(remaining)} kcal"
        } else {
            "Vượt mức: ${LinhDataStore.formatKcalNumber(-remaining)} kcal"
        }
        root.findViewById<TextView>(R.id.tvDiaryCaloriePlan).text =
            "Dự tính: ${LinhDataStore.formatKcalNumber(targetCalories)} kcal/ngày · $remainText\n" +
                "Đạm ${plan.proteinG}g · Tinh bột ${plan.carbsG}g · Chất béo ${plan.fatG}g"

        val progressBar = root.findViewById<ProgressBar>(R.id.diaryProgress)
        progressBar.max = targetCalories
        progressBar.progress = totalCalories.coerceIn(0, targetCalories)

        val mealRows = listOf(
            LinhDataStore.BREAKFAST to R.id.diaryBreakfastInfo,
            LinhDataStore.LUNCH to R.id.diaryLunchInfo,
            LinhDataStore.DINNER to R.id.diaryDinnerInfo,
            LinhDataStore.SNACK to R.id.diarySnackInfo
        )

        mealRows.forEach { (type, textId) ->
            val items = meals.filter { it.mealType == type }
            val info = if (items.isEmpty()) {
                "Chưa ghi nhận món"
            } else {
                val quantity = items.sumOf { it.quantity }
                val kcal = items.sumOf { it.kcal }
                val foodNames = items.joinToString(", ") { it.name }
                "$quantity khẩu phần · $kcal kcal\n$foodNames"
            }
            root.findViewById<TextView>(textId).text = info
        }

        val recordedMealTypes = meals.map { it.mealType }.distinct().size
        val tip = when {
            meals.isEmpty() ->
                "Mục tiêu hôm nay là ${LinhDataStore.formatKcalNumber(targetCalories)} kcal (${plan.goalType}). " +
                    "Chọn dấu (+) ở bữa phù hợp để thêm từ 36 món trong CSDL."
            remaining < 0 ->
                "Lượng năng lượng đã vượt mức dự tính ${LinhDataStore.formatKcalNumber(-remaining)} kcal. " +
                    "Bạn có thể cân bằng lại bằng bữa nhẹ hơn hoặc vận động thêm."
            recordedMealTypes < 3 ->
                "Đã ghi $recordedMealTypes bữa ($totalCalories/${LinhDataStore.formatKcalNumber(targetCalories)} kcal). " +
                    "Bạn còn ${LinhDataStore.formatKcalNumber(remaining)} kcal cho các bữa còn lại."
            else ->
                "Bạn đã ghi $recordedMealTypes bữa rất đều đặn! Còn ${LinhDataStore.formatKcalNumber(remaining)} kcal " +
                    "so với mức dự tính hằng ngày."
        }
        root.findViewById<TextView>(R.id.diaryTipText).text = tip
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_SELECTED_DATE, selectedDay.timeInMillis)
    }

    override fun onResume() {
        super.onResume()
        if (page != null) refresh()
    }

    override fun onDestroyView() {
        page = null
        super.onDestroyView()
    }

    companion object {
        private const val KEY_SELECTED_DATE = "diary_selected_date"
    }
}
