package com.example.auraplate.ui.exercise

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CalendarView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.auraplate.MainActivity
import com.example.auraplate.R
import com.example.auraplate.ui.linh.LinhDataStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Màn hình 09: Nhật ký vận động.
 * Đọc hoạt động và mục tiêu tiêu hao calo hằng ngày từ Room Database.
 */
class ExerciseFragment : Fragment() {

    private val selectedDay: Calendar = Calendar.getInstance()
    private var page: View? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_exercise, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        page = view

        savedInstanceState?.getLong(KEY_SELECTED_DATE)?.let { savedTime ->
            selectedDay.timeInMillis = savedTime
        }

        view.findViewById<View>(R.id.exerciseBack).setOnClickListener {
            (activity as? MainActivity)?.selectTab(0)
        }

        setupCalendar(view)
        view.findViewById<View>(R.id.exerciseAdd).setOnClickListener {
            val intent = Intent(requireContext(), AddExerciseActivity::class.java).apply {
                putExtra(AddExerciseActivity.EXTRA_DATE, dateKey())
            }
            startActivity(intent)
        }
        refresh()
    }

    private fun setupCalendar(root: View) {
        val calendarCard = root.findViewById<View>(R.id.exerciseCalendarCard)
        val calendar = root.findViewById<CalendarView>(R.id.exerciseCalendar)
        val dateLabel = root.findViewById<TextView>(R.id.exerciseDateText)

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

        root.findViewById<View>(R.id.exerciseDateToday).setOnClickListener {
            selectedDay.timeInMillis = System.currentTimeMillis()
            calendarCard.visibility = View.GONE
            refresh()
        }

        root.findViewById<View>(R.id.exercisePrevDate).setOnClickListener {
            selectedDay.add(Calendar.DAY_OF_MONTH, -1)
            calendarCard.visibility = View.GONE
            refresh()
        }

        root.findViewById<View>(R.id.exerciseNextDate).setOnClickListener {
            selectedDay.add(Calendar.DAY_OF_MONTH, 1)
            calendarCard.visibility = View.GONE
            refresh()
        }
    }

    private fun dateKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedDay.time)
    }

    private fun refresh() {
        val root = page ?: return
        val dayKey = dateKey()
        val exercises = LinhDataStore.exercisesFor(requireContext(), dayKey)
        val plan = LinhDataStore.currentCaloriePlan(requireContext())
        val minutes = exercises.sumOf { it.minutes }
        val kcal = exercises.sumOf { it.kcal }

        val dateLabel = if (dayKey == LinhDataStore.todayKey()) {
            "Hôm nay, ${LinhDataStore.showDate(dayKey)} ▾"
        } else {
            "${LinhDataStore.showDate(dayKey)} ▾"
        }
        root.findViewById<TextView>(R.id.exerciseDateText).text = dateLabel
        root.findViewById<TextView>(R.id.exerciseTotalMinutes).text = "$minutes phút"
        root.findViewById<TextView>(R.id.exerciseTotalKcal).text =
            "🔥  $kcal / ${plan.dailyBurnTarget} kcal tiêu hao"
        val progress = root.findViewById<ProgressBar>(R.id.exerciseProgress)
        progress.max = plan.dailyBurnTarget.coerceAtLeast(100)
        progress.progress = kcal.coerceIn(0, progress.max)

        val remainingBurn = (plan.dailyBurnTarget - kcal).coerceAtLeast(0)
        val tip = when {
            exercises.isEmpty() ->
                "Mục tiêu vận động dự tính: ${plan.dailyBurnTarget} kcal/ngày (${plan.goalType}). " +
                    "Hãy chọn một hoạt động phù hợp trong danh mục để bắt đầu."
            kcal < plan.dailyBurnTarget ->
                "Bạn đã tiêu hao $kcal kcal ($minutes phút), còn $remainingBurn kcal để đạt mục tiêu ngày."
            else ->
                "Tuyệt vời! Bạn đã đạt mục tiêu vận động ${plan.dailyBurnTarget} kcal/ngày ($minutes phút). " +
                    "Hãy giãn cơ và nghỉ ngơi đầy đủ."
        }
        root.findViewById<TextView>(R.id.exerciseTipText).text = tip

        val list = root.findViewById<LinearLayout>(R.id.exerciseListContainer)
        list.removeAllViews()

        if (exercises.isEmpty()) {
            val emptyText = TextView(requireContext()).apply {
                text = "Chưa ghi nhận vận động trong ngày.\nBấm '+ Thêm hoạt động' để chọn từ ${LinhDataStore.activities(requireContext()).size} hoạt động trong CSDL."
                textSize = 14f
                setTextColor(Color.parseColor("#6B8272"))
                setPadding(dp(18), dp(22), dp(18), dp(22))
                setBackgroundResource(R.drawable.bg_fgm_card)
            }
            list.addView(emptyText)
        } else {
            exercises.asReversed().forEach { item ->
                val metFormatted = String.format(Locale.US, "%.1f", item.metValue)
                val row = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    setBackgroundResource(R.drawable.bg_fgm_card)
                }
                val iconView = ImageView(requireContext()).apply {
                    setImageResource(LinhDataStore.activityImage(item.name))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setBackgroundResource(R.drawable.bg_fgm_soft)
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    contentDescription = item.name
                }
                row.addView(iconView, LinearLayout.LayoutParams(dp(48), dp(48)))

                val textCol = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, 0, 0)
                }
                textCol.addView(TextView(requireContext()).apply {
                    text = "${item.name} (MET $metFormatted)"
                    textSize = 14.5f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#1F3D2E"))
                })
                textCol.addView(TextView(requireContext()).apply {
                    text = "${item.minutes} phút · ${item.kcal} kcal · ${item.intensity}"
                    textSize = 13f
                    setTextColor(Color.parseColor("#5B7364"))
                    setPadding(0, dp(2), 0, 0)
                })
                row.addView(
                    textCol,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )

                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                list.addView(row, params)
            }
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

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
        private const val KEY_SELECTED_DATE = "exercise_selected_date"
    }
}
