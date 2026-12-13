package com.example.auraplate.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.auraplate.MainActivity
import com.example.auraplate.R
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.databinding.FragmentHomeBinding
import com.example.auraplate.ui.food.AddFoodActivity
import com.example.auraplate.ui.goal.GoalSettingActivity
import com.example.auraplate.ui.goal.WeightProgressActivity
import com.example.auraplate.ui.linh.LinhDataStore

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        binding.ivHomeAvatar.setOnClickListener { (activity as? MainActivity)?.selectTab(3) }
        binding.quickDiet.setOnClickListener { (activity as? MainActivity)?.selectTab(1) }
        binding.quickExercise.setOnClickListener { (activity as? MainActivity)?.selectTab(2) }
        binding.quickGoal.setOnClickListener { startActivity(Intent(requireContext(), GoalSettingActivity::class.java)) }
        binding.quickProgress.setOnClickListener { startActivity(Intent(requireContext(), WeightProgressActivity::class.java)) }
        binding.btnHomeAddFood.setOnClickListener { startActivity(Intent(requireContext(), AddFoodActivity::class.java)) }
        render()
        return binding.root
    }

    private fun render() {
        if (_binding == null) return
        val ctx = requireContext()
        val prefs = AppPreferences(ctx)
        val user = prefs.getUser()
        val plan = LinhDataStore.currentCaloriePlan(ctx)

        binding.tvHomeGreeting.text = "Xin chào, ${user.name.substringAfterLast(' ')}!"
        binding.tvLatestWeight.text = if (prefs.hasSavedProfile()) "${user.currentWeightKg} kg" else "-- kg"

        val loggedMeals = LinhDataStore.mealsFor(ctx, LinhDataStore.todayKey())
        val loggedExercises = LinhDataStore.exercisesFor(ctx, LinhDataStore.todayKey())
        val calories = loggedMeals.sumOf { it.kcal }
        val burned = loggedExercises.sumOf { it.kcal }
        val targetKcal = plan.dailyCalorieTarget.coerceAtLeast(1200)
        val remaining = targetKcal - calories

        binding.tvHomeDate.text = if (prefs.hasSavedProfile()) {
            val targetStr = LinhDataStore.formatKcalNumber(targetKcal)
            if (remaining >= 0) {
                "Dự tính: $targetStr kcal/ngày · Còn lại: ${LinhDataStore.formatKcalNumber(remaining)} kcal"
            } else {
                "Dự tính: $targetStr kcal/ngày · Vượt: ${LinhDataStore.formatKcalNumber(-remaining)} kcal"
            }
        } else {
            "Hãy xây dựng hành trình sống khỏe"
        }

        binding.tvCaloriesConsumed.text = "$calories"
        binding.tvCalorieCircleSubtitle.text = "/ ${LinhDataStore.formatKcalNumber(targetKcal)} kcal"
        binding.tvCaloriesBurned.text = "$burned / ${plan.dailyBurnTarget} kcal"
        binding.progressCalorieCircle.progress =
            ((calories.toFloat() / targetKcal) * 100f).toInt().coerceIn(0, 100)

        val recentMeal = loggedMeals.lastOrNull()
        binding.tvLatestFood.text = recentMeal?.let { "Bữa ${it.mealType.lowercase()} · ${it.name}" }
            ?: "Chưa có bữa ăn nào"
        binding.tvLatestFoodKcal.text = recentMeal?.let { "${it.kcal} kcal · ${it.quantity} khẩu phần" }
            ?: "-- kcal"
        binding.ivLatestFoodIcon.setImageResource(
            recentMeal?.let { LinhDataStore.foodImage(it.foodId) } ?: R.drawable.ap_meal_recent
        )

        val recentActivity = loggedExercises.lastOrNull()
        binding.tvLatestExercise.text = recentActivity?.let { "${it.name} · ${it.minutes} phút" }
            ?: "Chưa có hoạt động"
        binding.tvLatestExerciseKcal.text = recentActivity?.let { "${it.kcal} kcal tiêu hao" }
            ?: "-- kcal"
        binding.ivLatestExerciseIcon.setImageResource(
            recentActivity?.let { LinhDataStore.activityImage(it.name) } ?: R.drawable.ap_fitness_icon
        )
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
