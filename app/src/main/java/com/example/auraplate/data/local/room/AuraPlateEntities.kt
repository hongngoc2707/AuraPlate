package com.example.auraplate.data.local.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey
    val email: String,
    @ColumnInfo(name = "full_name")
    val fullName: String,
    @ColumnInfo(name = "password_hash")
    val passwordHash: String,
    val age: Int = 0,
    val gender: String = "Nam",
    @ColumnInfo(name = "height_cm")
    val heightCm: Float = 0f,
    @ColumnInfo(name = "current_weight_kg")
    val currentWeightKg: Float = 0f,
    @ColumnInfo(name = "initial_weight_kg")
    val initialWeightKg: Float = 0f,
    @ColumnInfo(name = "initial_weight_date")
    val initialWeightDate: String = "",
    @ColumnInfo(name = "activity_level")
    val activityLevel: String = "Vận động nhẹ",
    @ColumnInfo(name = "goal_type")
    val goalType: String = "Giảm cân",
    @ColumnInfo(name = "target_weight_kg")
    val targetWeightKg: Float = 0f,
    @ColumnInfo(name = "goal_duration")
    val goalDuration: String = "",
    @ColumnInfo(name = "water_intake_ml")
    val waterIntakeMl: Int = 0,
    @ColumnInfo(name = "streak_days")
    val streakDays: Int = 0,
    @ColumnInfo(name = "profile_confirmed")
    val profileConfirmed: Boolean = false,
    @ColumnInfo(name = "goal_confirmed")
    val goalConfirmed: Boolean = false,
    val role: String = ROLE_USER,
    @ColumnInfo(name = "is_locked")
    val isLocked: Boolean = false,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val ROLE_USER = "USER"
        const val ROLE_ADMIN = "ADMIN"
    }
}

@Entity(tableName = "foods")
data class FoodEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val category: String,
    val kcal: Int,
    @ColumnInfo(name = "protein_g")
    val proteinG: Float,
    @ColumnInfo(name = "carbs_g")
    val carbsG: Float,
    @ColumnInfo(name = "fat_g")
    val fatG: Float,
    val unit: String,
    val icon: String,
    @ColumnInfo(name = "image_key")
    val imageKey: String,
    @ColumnInfo(name = "is_popular")
    val isPopular: Boolean = false
)

@Entity(tableName = "activities")
data class ActivityEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val category: String,
    @ColumnInfo(name = "met_value")
    val metValue: Double,
    @ColumnInfo(name = "is_primary")
    val isPrimary: Boolean = false
)

@Entity(tableName = "calorie_plans")
data class CaloriePlanEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "sync_id")
    val syncId: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "user_email")
    val userEmail: String = "",
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = "",
    @ColumnInfo(name = "weight_kg")
    val weightKg: Float = 0f,
    @ColumnInfo(name = "height_cm")
    val heightCm: Float = 0f,
    val age: Int = 0,
    val gender: String = "Nam",
    @ColumnInfo(name = "activity_level")
    val activityLevel: String = "Vận động nhẹ",
    @ColumnInfo(name = "goal_type")
    val goalType: String = "Giảm cân",
    @ColumnInfo(name = "target_weight_kg")
    val targetWeightKg: Float = 0f,
    @ColumnInfo(name = "bmr_kcal")
    val bmrKcal: Int = 0,
    @ColumnInfo(name = "tdee_kcal")
    val tdeeKcal: Int = 0,
    @ColumnInfo(name = "daily_calorie_target")
    val dailyCalorieTarget: Int = 1800,
    @ColumnInfo(name = "daily_burn_target")
    val dailyBurnTarget: Int = 300,
    @ColumnInfo(name = "protein_g")
    val proteinG: Int = 113,
    @ColumnInfo(name = "carbs_g")
    val carbsG: Int = 225,
    @ColumnInfo(name = "fat_g")
    val fatG: Int = 50,
    @ColumnInfo(name = "summary_note")
    val summaryNote: String = ""
)

@Entity(tableName = "meal_logs")
data class MealLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "sync_id")
    val syncId: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "user_email")
    val userEmail: String = "",
    val date: String,
    @ColumnInfo(name = "meal_type")
    val mealType: String,
    @ColumnInfo(name = "food_id")
    val foodId: String,
    @ColumnInfo(name = "food_name")
    val foodName: String,
    val quantity: Int,
    val kcal: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "exercise_logs")
data class ExerciseLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "sync_id")
    val syncId: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "user_email")
    val userEmail: String = "",
    val date: String,
    @ColumnInfo(name = "activity_name")
    val activityName: String,
    val minutes: Int,
    val intensity: String,
    @ColumnInfo(name = "met_value")
    val metValue: Double = 5.0,
    val kcal: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "weight_records")
data class WeightRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "sync_id")
    val syncId: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "user_email")
    val userEmail: String = "",
    val date: String,
    @ColumnInfo(name = "weight_kg")
    val weightKg: Float,
    val bmi: Float,
    val note: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
