package com.example.auraplate.ui.linh

import android.content.Context
import com.example.auraplate.R
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.data.local.room.ActivityEntity
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.AuraPlateDatabase.Companion.toModel
import com.example.auraplate.data.local.room.ExerciseLogEntity
import com.example.auraplate.data.local.room.FoodEntity
import com.example.auraplate.data.local.room.MealLogEntity
import com.example.auraplate.data.model.ActivityCatalogItem
import com.example.auraplate.data.model.CaloriePlan
import com.example.auraplate.data.sync.CloudSyncManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Mô hình dữ liệu hiển thị cho nhật ký ăn uống, vận động và dự tính calo, đọc/ghi trực tiếp qua Room Database. */
data class LinhFood(
    val id: String,
    val name: String,
    val kcal: Int,
    val unit: String,
    val icon: String,
    val category: String = "Món chính",
    val proteinG: Float = 0f,
    val carbsG: Float = 0f,
    val fatG: Float = 0f,
    val imageKey: String = id,
    val isPopular: Boolean = false
)

data class LinhMeal(
    val date: String,
    val mealType: String,
    val foodId: String,
    val name: String,
    val quantity: Int,
    val kcal: Int
)

data class LinhExercise(
    val date: String,
    val name: String,
    val minutes: Int,
    val intensity: String,
    val kcal: Int,
    val metValue: Double = 5.0
)

object LinhDataStore {
    const val BREAKFAST = "Sáng"
    const val LUNCH = "Trưa"
    const val DINNER = "Tối"
    const val SNACK = "Phụ"
    const val RESULT_FOOD = "linh_result_food"
    const val RESULT_OTHER_ACTIVITY = "linh_result_other_activity"

    val foods: List<LinhFood> = AuraPlateDatabase.DEFAULT_FOODS.map { it.toLinhFood() }

    fun foodCategories(): List<String> = AuraPlateDatabase.FOOD_CATEGORIES

    fun foods(context: Context): List<LinhFood> =
        AuraPlateDatabase.getInstance(context).foodDao().getAll().map { it.toLinhFood() }

    fun searchFoods(context: Context, query: String, category: String = "Tất cả"): List<LinhFood> {
        val dao = AuraPlateDatabase.getInstance(context).foodDao()
        val base = if (category.isBlank() || category == "Tất cả") {
            dao.getAll()
        } else {
            dao.getByCategory(category)
        }
        val normalizedQuery = AuraPlateDatabase.normalizeSearch(query)
        val filtered = if (normalizedQuery.isEmpty()) {
            base
        } else {
            base.filter { entity ->
                AuraPlateDatabase.normalizeSearch(entity.name).contains(normalizedQuery) ||
                    AuraPlateDatabase.normalizeSearch(entity.category).contains(normalizedQuery)
            }
        }
        return filtered.map { it.toLinhFood() }
    }

    fun foodById(context: Context, id: String): LinhFood? =
        AuraPlateDatabase.getInstance(context).foodDao().getById(id)?.toLinhFood()
            ?: foodById(id)

    fun foodById(id: String): LinhFood? = foods.firstOrNull { it.id == id }

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun showDate(key: String): String = try {
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(key)!!
        SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN")).format(d)
    } catch (_: Exception) {
        key
    }

    fun foodImage(imageKeyOrId: String): Int = when (imageKeyOrId) {
        "rice" -> R.drawable.ap_rice
        "egg" -> R.drawable.ap_egg
        "broccoli" -> R.drawable.ap_broccoli
        "sweet_potato" -> R.drawable.ap_sweet_potato
        "chicken" -> R.drawable.ap_chicken
        "avocado" -> R.drawable.ap_avocado
        "bread" -> R.drawable.ap_bread
        "milk" -> R.drawable.ap_milk
        "salmon" -> R.drawable.ap_salmon
        "apple" -> R.drawable.ap_apple
        "banana" -> R.drawable.ap_banana
        "oat" -> R.drawable.ap_oat
        "yogurt" -> R.drawable.ap_yogurt
        "brown_rice" -> R.drawable.ap_brown_rice
        "pho_bo" -> R.drawable.ap_pho_bo
        "bun_cha" -> R.drawable.ap_bun_cha
        "com_tam" -> R.drawable.ap_com_tam
        "banh_mi_trung" -> R.drawable.ap_banh_mi_trung
        "xoi_ga" -> R.drawable.ap_xoi_ga
        "chao_ga" -> R.drawable.ap_chao_ga
        "beef_lean" -> R.drawable.ap_beef_lean
        "shrimp" -> R.drawable.ap_shrimp
        "tofu" -> R.drawable.ap_tofu
        "pork_lean" -> R.drawable.ap_pork_lean
        "mackerel" -> R.drawable.ap_mackerel
        "salad", "salad_mix" -> R.drawable.ap_salad
        "morning_glory" -> R.drawable.ap_morning_glory
        "cucumber" -> R.drawable.ap_cucumber
        "tomato" -> R.drawable.ap_tomato
        "watermelon" -> R.drawable.ap_watermelon
        "orange" -> R.drawable.ap_orange
        "dragon_fruit" -> R.drawable.ap_dragon_fruit
        "soy_milk" -> R.drawable.ap_soy_milk
        "black_coffee" -> R.drawable.ap_black_coffee
        "almonds" -> R.drawable.ap_almonds
        "granola" -> R.drawable.ap_granola
        else -> R.drawable.ap_food_bowl
    }

    /** Trả về icon thể thao tương ứng cho toàn bộ 15 hoạt động (7 chính + 8 mở rộng) và hoạt động tùy chỉnh. */
    fun activityImage(nameOrId: String): Int {
        val key = AuraPlateDatabase.normalizeSearch(nameOrId)
        return when {
            key == "walking" || key.contains("di bo") -> R.drawable.ap_walking
            key == "running" || key.contains("chay") -> R.drawable.ap_running
            key == "yoga" || key.contains("yoga") -> R.drawable.ap_yoga
            key == "gym" || key.contains("gym") || key.contains("ta") -> R.drawable.ap_gym
            key == "cycling" || key.contains("dap xe") || key.contains("xe dap") -> R.drawable.ap_cycle
            key == "dancing" || key.contains("nhay mua") || key == "nhay" -> R.drawable.ap_dance
            key == "swimming" || key.contains("boi") -> R.drawable.ap_swim
            key == "badminton" || key.contains("cau long") -> R.drawable.ap_badminton
            key == "football" || key.contains("bong da") || key.contains("da banh") -> R.drawable.ap_football
            key == "basketball" || key.contains("bong ro") -> R.drawable.ap_basketball
            key == "jump_rope" || key.contains("nhay day") -> R.drawable.ap_jump_rope
            key == "stair_climb" || key.contains("cau thang") || key.contains("leo") -> R.drawable.ap_stair_climb
            key == "hiit" || key.contains("hiit") || key.contains("cardio") -> R.drawable.ap_hiit
            key == "pilates" || key.contains("pilates") -> R.drawable.ap_pilates
            key == "table_tennis" || key.contains("bong ban") || key.contains("ping pong") -> R.drawable.ap_table_tennis
            else -> R.drawable.ap_dumbbell
        }
    }

    fun activities(context: Context): List<ActivityCatalogItem> =
        AuraPlateDatabase.getInstance(context).activityDao().getAll().map { it.toCatalogItem() }

    fun extraActivities(context: Context): List<ActivityCatalogItem> =
        AuraPlateDatabase.getInstance(context).activityDao().getExtra().map { it.toCatalogItem() }

    fun metForActivity(context: Context, name: String): Double {
        val dao = AuraPlateDatabase.getInstance(context).activityDao()
        dao.getByName(name.trim())?.let { return it.metValue }
        val normalized = AuraPlateDatabase.normalizeSearch(name)
        return dao.getAll().firstOrNull {
            AuraPlateDatabase.normalizeSearch(it.name) == normalized
        }?.metValue ?: 5.0
    }

    fun registerCustomActivity(
        context: Context,
        name: String,
        metValue: Double = 5.0
    ): ActivityCatalogItem {
        val cleanName = name.trim()
        val dao = AuraPlateDatabase.getInstance(context).activityDao()
        dao.getByName(cleanName)?.let { return it.toCatalogItem() }
        val normalized = AuraPlateDatabase.normalizeSearch(cleanName)
        dao.getAll().firstOrNull {
            AuraPlateDatabase.normalizeSearch(it.name) == normalized
        }?.let { return it.toCatalogItem() }

        val slug = normalized
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "custom_${System.currentTimeMillis()}" }
        val entity = ActivityEntity(
            id = "custom_$slug",
            name = cleanName,
            category = "Tùy chỉnh",
            metValue = metValue,
            isPrimary = false
        )
        dao.upsert(entity)
        CloudSyncManager.pushActivityAsync(context, entity)
        return entity.toCatalogItem()
    }

    private fun currentEmail(context: Context): String =
        AppPreferences(context).activeUserEmail()

    fun saveMeal(context: Context, date: String, type: String, items: Map<String, Int>) {
        val db = AuraPlateDatabase.getInstance(context)
        val mealDao = db.mealLogDao()
        val email = currentEmail(context)
        items.forEach { (id, quantity) ->
            val f = foodById(context, id) ?: return@forEach
            if (quantity > 0) {
                val entity = MealLogEntity(
                    userEmail = email,
                    date = date,
                    mealType = type,
                    foodId = id,
                    foodName = f.name,
                    quantity = quantity,
                    kcal = f.kcal * quantity
                )
                mealDao.insert(entity)
                CloudSyncManager.pushMealLogAsync(context, entity)
            }
        }
    }

    /** Tất cả bữa đã lưu trong Room Database theo tài khoản hiện tại, dùng tổng hợp tuần/tháng và báo cáo tiến độ. */
    fun allMeals(context: Context): List<LinhMeal> =
        AuraPlateDatabase.getInstance(context).mealLogDao().getAllForUser(currentEmail(context)).map { entity ->
            LinhMeal(
                date = entity.date,
                mealType = entity.mealType,
                foodId = entity.foodId,
                name = entity.foodName,
                quantity = entity.quantity,
                kcal = entity.kcal
            )
        }

    /** Nhật ký ăn uống trong Room Database theo tài khoản hiện tại cho một ngày được chọn. */
    fun mealsFor(context: Context, date: String): List<LinhMeal> =
        AuraPlateDatabase.getInstance(context).mealLogDao().getByUserAndDate(currentEmail(context), date).map { entity ->
            LinhMeal(
                date = entity.date,
                mealType = entity.mealType,
                foodId = entity.foodId,
                name = entity.foodName,
                quantity = entity.quantity,
                kcal = entity.kcal
            )
        }

    fun saveExercise(context: Context, exercise: LinhExercise) {
        val db = AuraPlateDatabase.getInstance(context)
        val met = metForActivity(context, exercise.name)
        val entity = ExerciseLogEntity(
            userEmail = currentEmail(context),
            date = exercise.date,
            activityName = exercise.name,
            minutes = exercise.minutes,
            intensity = exercise.intensity,
            metValue = met,
            kcal = exercise.kcal
        )
        db.exerciseLogDao().insert(entity)
        CloudSyncManager.pushExerciseLogAsync(context, entity)
    }

    /** Tất cả buổi vận động đã lưu trong Room Database theo tài khoản hiện tại, dùng tổng hợp tuần/tháng. */
    fun allExercises(context: Context): List<LinhExercise> =
        AuraPlateDatabase.getInstance(context).exerciseLogDao().getAllForUser(currentEmail(context)).map { entity ->
            LinhExercise(
                date = entity.date,
                name = entity.activityName,
                minutes = entity.minutes,
                intensity = entity.intensity,
                kcal = entity.kcal,
                metValue = entity.metValue
            )
        }

    /** Nhật ký vận động trong Room Database theo tài khoản hiện tại cho một ngày được chọn. */
    fun exercisesFor(context: Context, date: String): List<LinhExercise> =
        AuraPlateDatabase.getInstance(context).exerciseLogDao().getByUserAndDate(currentEmail(context), date).map { entity ->
            LinhExercise(
                date = entity.date,
                name = entity.activityName,
                minutes = entity.minutes,
                intensity = entity.intensity,
                kcal = entity.kcal,
                metValue = entity.metValue
            )
        }

    /** Lấy kế hoạch dự tính calo hiện tại từ bảng calorie_plans của Room Database. */
    fun currentCaloriePlan(context: Context): CaloriePlan {
        val prefs = AppPreferences(context)
        val user = prefs.getUser()
        val activityLevel = prefs.getActivityLevel()
        val goalType = prefs.getGoalType()
        return AuraPlateDatabase.syncCaloriePlan(context, user, activityLevel, goalType)
    }

    /** Tính xem trước kế hoạch dự tính calo theo mục tiêu đang chọn (không ghi DB trước khi bấm Lưu). */
    fun previewCaloriePlan(
        context: Context,
        goalType: String,
        targetWeightKg: Float? = null
    ): CaloriePlan {
        val prefs = AppPreferences(context)
        val user = prefs.getUser().copy(
            targetWeightKg = targetWeightKg ?: prefs.getUser().targetWeightKg
        )
        return AuraPlateDatabase.computeCaloriePlan(user, prefs.getActivityLevel(), goalType)
    }

    fun formatKcalNumber(value: Int): String =
        String.format(Locale("vi", "VN"), "%,d", value)

    private fun FoodEntity.toLinhFood(): LinhFood = LinhFood(
        id = id,
        name = name,
        kcal = kcal,
        unit = unit,
        icon = icon,
        category = category,
        proteinG = proteinG,
        carbsG = carbsG,
        fatG = fatG,
        imageKey = imageKey,
        isPopular = isPopular
    )

    private fun ActivityEntity.toCatalogItem(): ActivityCatalogItem = ActivityCatalogItem(
        id = id,
        name = name,
        category = category,
        metValue = metValue,
        isPrimary = isPrimary
    )
}
