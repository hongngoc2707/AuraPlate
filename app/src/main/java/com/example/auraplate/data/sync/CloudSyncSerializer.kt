package com.example.auraplate.data.sync

import com.example.auraplate.data.local.room.ActivityEntity
import com.example.auraplate.data.local.room.CaloriePlanEntity
import com.example.auraplate.data.local.room.ExerciseLogEntity
import com.example.auraplate.data.local.room.FoodEntity
import com.example.auraplate.data.local.room.MealLogEntity
import com.example.auraplate.data.local.room.UserEntity
import com.example.auraplate.data.local.room.WeightRecordEntity
import org.json.JSONObject
import java.util.Locale

/** Chuyển đổi qua lại giữa các Room Entity và JSONObject dùng cho Firebase Realtime Database. */
object CloudSyncSerializer {

    fun userToJson(user: UserEntity): JSONObject = JSONObject().apply {
        put("email", user.email)
        put("full_name", user.fullName)
        put("password_hash", user.passwordHash)
        put("age", user.age)
        put("gender", user.gender)
        put("height_cm", user.heightCm.toDouble())
        put("current_weight_kg", user.currentWeightKg.toDouble())
        put("initial_weight_kg", user.initialWeightKg.toDouble())
        put("initial_weight_date", user.initialWeightDate)
        put("activity_level", user.activityLevel)
        put("goal_type", user.goalType)
        put("target_weight_kg", user.targetWeightKg.toDouble())
        put("goal_duration", user.goalDuration)
        put("water_intake_ml", user.waterIntakeMl)
        put("streak_days", user.streakDays)
        put("profile_confirmed", user.profileConfirmed)
        put("goal_confirmed", user.goalConfirmed)
        put("role", user.role)
        put("is_locked", user.isLocked)
        put("updated_at", user.updatedAt)
    }

    fun jsonToUser(obj: JSONObject): UserEntity? {
        val email = obj.optString("email").trim().lowercase(Locale.ROOT)
        if (email.isBlank()) return null
        return UserEntity(
            email = email,
            fullName = obj.optString("full_name", "Người dùng"),
            passwordHash = obj.optString("password_hash", ""),
            age = obj.optInt("age", 0),
            gender = obj.optString("gender", "Nam"),
            heightCm = obj.optDouble("height_cm", 0.0).toFloat(),
            currentWeightKg = obj.optDouble("current_weight_kg", 0.0).toFloat(),
            initialWeightKg = obj.optDouble("initial_weight_kg", 0.0).toFloat(),
            initialWeightDate = obj.optString("initial_weight_date", ""),
            activityLevel = obj.optString("activity_level", "Vận động nhẹ"),
            goalType = obj.optString("goal_type", "Giảm cân"),
            targetWeightKg = obj.optDouble("target_weight_kg", 0.0).toFloat(),
            goalDuration = obj.optString("goal_duration", ""),
            waterIntakeMl = obj.optInt("water_intake_ml", 0),
            streakDays = obj.optInt("streak_days", 0),
            profileConfirmed = obj.optBoolean("profile_confirmed", false),
            goalConfirmed = obj.optBoolean("goal_confirmed", false),
            role = obj.optString("role", UserEntity.ROLE_USER),
            isLocked = obj.optBoolean("is_locked", false),
            updatedAt = obj.optLong("updated_at", 0L)
        )
    }

    fun foodToJson(food: FoodEntity): JSONObject = JSONObject().apply {
        put("id", food.id)
        put("name", food.name)
        put("category", food.category)
        put("kcal", food.kcal)
        put("protein_g", food.proteinG.toDouble())
        put("carbs_g", food.carbsG.toDouble())
        put("fat_g", food.fatG.toDouble())
        put("unit", food.unit)
        put("icon", food.icon)
        put("image_key", food.imageKey)
        put("is_popular", food.isPopular)
    }

    fun jsonToFood(obj: JSONObject, fallbackId: String): FoodEntity? {
        val id = obj.optString("id", fallbackId).trim()
        val name = obj.optString("name").trim()
        if (id.isBlank() || name.isBlank()) return null
        return FoodEntity(
            id = id,
            name = name,
            category = obj.optString("category", "Món chính"),
            kcal = obj.optInt("kcal", 0),
            proteinG = obj.optDouble("protein_g", 0.0).toFloat(),
            carbsG = obj.optDouble("carbs_g", 0.0).toFloat(),
            fatG = obj.optDouble("fat_g", 0.0).toFloat(),
            unit = obj.optString("unit", "100 g"),
            icon = obj.optString("icon", "🍽️"),
            imageKey = obj.optString("image_key", "food_bowl"),
            isPopular = obj.optBoolean("is_popular", false)
        )
    }

    fun activityToJson(activity: ActivityEntity): JSONObject = JSONObject().apply {
        put("id", activity.id)
        put("name", activity.name)
        put("category", activity.category)
        put("met_value", activity.metValue)
        put("is_primary", activity.isPrimary)
    }

    fun jsonToActivity(obj: JSONObject, fallbackId: String): ActivityEntity? {
        val id = obj.optString("id", fallbackId).trim()
        val name = obj.optString("name").trim()
        if (id.isBlank() || name.isBlank()) return null
        return ActivityEntity(
            id = id,
            name = name,
            category = obj.optString("category", "Cardio"),
            metValue = obj.optDouble("met_value", 5.0),
            isPrimary = obj.optBoolean("is_primary", false)
        )
    }

    fun mealToJson(meal: MealLogEntity): JSONObject = JSONObject().apply {
        put("sync_id", meal.syncId)
        put("user_email", meal.userEmail)
        put("date", meal.date)
        put("meal_type", meal.mealType)
        put("food_id", meal.foodId)
        put("food_name", meal.foodName)
        put("quantity", meal.quantity)
        put("kcal", meal.kcal)
        put("created_at", meal.createdAt)
    }

    fun jsonToMeal(obj: JSONObject, fallbackSyncId: String): MealLogEntity? {
        val syncId = obj.optString("sync_id", fallbackSyncId).trim()
        val date = obj.optString("date").trim()
        val foodName = obj.optString("food_name").trim()
        if (syncId.isBlank() || date.isBlank() || foodName.isBlank()) return null
        return MealLogEntity(
            syncId = syncId,
            userEmail = obj.optString("user_email", "").trim().lowercase(Locale.ROOT),
            date = date,
            mealType = obj.optString("meal_type", "Sáng"),
            foodId = obj.optString("food_id", ""),
            foodName = foodName,
            quantity = obj.optInt("quantity", 1),
            kcal = obj.optInt("kcal", 0),
            createdAt = obj.optLong("created_at", System.currentTimeMillis())
        )
    }

    fun exerciseToJson(ex: ExerciseLogEntity): JSONObject = JSONObject().apply {
        put("sync_id", ex.syncId)
        put("user_email", ex.userEmail)
        put("date", ex.date)
        put("activity_name", ex.activityName)
        put("minutes", ex.minutes)
        put("intensity", ex.intensity)
        put("met_value", ex.metValue)
        put("kcal", ex.kcal)
        put("created_at", ex.createdAt)
    }

    fun jsonToExercise(obj: JSONObject, fallbackSyncId: String): ExerciseLogEntity? {
        val syncId = obj.optString("sync_id", fallbackSyncId).trim()
        val date = obj.optString("date").trim()
        val activityName = obj.optString("activity_name").trim()
        if (syncId.isBlank() || date.isBlank() || activityName.isBlank()) return null
        return ExerciseLogEntity(
            syncId = syncId,
            userEmail = obj.optString("user_email", "").trim().lowercase(Locale.ROOT),
            date = date,
            activityName = activityName,
            minutes = obj.optInt("minutes", 0),
            intensity = obj.optString("intensity", "Vừa phải"),
            metValue = obj.optDouble("met_value", 5.0),
            kcal = obj.optInt("kcal", 0),
            createdAt = obj.optLong("created_at", System.currentTimeMillis())
        )
    }

    fun weightToJson(record: WeightRecordEntity): JSONObject = JSONObject().apply {
        put("sync_id", record.syncId)
        put("user_email", record.userEmail)
        put("date", record.date)
        put("weight_kg", record.weightKg.toDouble())
        put("bmi", record.bmi.toDouble())
        put("note", record.note)
        put("created_at", record.createdAt)
    }

    fun jsonToWeight(obj: JSONObject, fallbackSyncId: String): WeightRecordEntity? {
        val syncId = obj.optString("sync_id", fallbackSyncId).trim()
        val date = obj.optString("date").trim()
        val weight = obj.optDouble("weight_kg", 0.0).toFloat()
        if (syncId.isBlank() || date.isBlank() || weight <= 0f) return null
        return WeightRecordEntity(
            syncId = syncId,
            userEmail = obj.optString("user_email", "").trim().lowercase(Locale.ROOT),
            date = date,
            weightKg = weight,
            bmi = obj.optDouble("bmi", 0.0).toFloat(),
            note = obj.optString("note", ""),
            createdAt = obj.optLong("created_at", System.currentTimeMillis())
        )
    }

    fun planToJson(plan: CaloriePlanEntity): JSONObject = JSONObject().apply {
        put("sync_id", plan.syncId)
        put("user_email", plan.userEmail)
        put("updated_at", plan.updatedAt)
        put("weight_kg", plan.weightKg.toDouble())
        put("height_cm", plan.heightCm.toDouble())
        put("age", plan.age)
        put("gender", plan.gender)
        put("activity_level", plan.activityLevel)
        put("goal_type", plan.goalType)
        put("target_weight_kg", plan.targetWeightKg.toDouble())
        put("bmr_kcal", plan.bmrKcal)
        put("tdee_kcal", plan.tdeeKcal)
        put("daily_calorie_target", plan.dailyCalorieTarget)
        put("daily_burn_target", plan.dailyBurnTarget)
        put("protein_g", plan.proteinG)
        put("carbs_g", plan.carbsG)
        put("fat_g", plan.fatG)
        put("summary_note", plan.summaryNote)
    }

    fun jsonToPlan(obj: JSONObject, fallbackSyncId: String): CaloriePlanEntity? {
        val syncId = obj.optString("sync_id", fallbackSyncId).trim()
        val email = obj.optString("user_email", "").trim().lowercase(Locale.ROOT)
        if (syncId.isBlank() || email.isBlank()) return null
        return CaloriePlanEntity(
            syncId = syncId,
            userEmail = email,
            updatedAt = obj.optString("updated_at", ""),
            weightKg = obj.optDouble("weight_kg", 0.0).toFloat(),
            heightCm = obj.optDouble("height_cm", 0.0).toFloat(),
            age = obj.optInt("age", 0),
            gender = obj.optString("gender", "Nam"),
            activityLevel = obj.optString("activity_level", "Vận động nhẹ"),
            goalType = obj.optString("goal_type", "Giảm cân"),
            targetWeightKg = obj.optDouble("target_weight_kg", 0.0).toFloat(),
            bmrKcal = obj.optInt("bmr_kcal", 0),
            tdeeKcal = obj.optInt("tdee_kcal", 0),
            dailyCalorieTarget = obj.optInt("daily_calorie_target", 1800),
            dailyBurnTarget = obj.optInt("daily_burn_target", 300),
            proteinG = obj.optInt("protein_g", 113),
            carbsG = obj.optInt("carbs_g", 225),
            fatG = obj.optInt("fat_g", 50),
            summaryNote = obj.optString("summary_note", "")
        )
    }
}
