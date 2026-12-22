package com.example.auraplate.data.local.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    fun getByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users ORDER BY updated_at DESC LIMIT 1")
    fun getLatest(): UserEntity?

    @Query("SELECT * FROM users ORDER BY CASE WHEN role = 'ADMIN' THEN 0 ELSE 1 END, updated_at DESC")
    fun getAll(): List<UserEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(user: UserEntity)

    @Query("UPDATE users SET role = :role, updated_at = :updatedAt WHERE email = :email")
    fun updateRole(email: String, role: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE users SET is_locked = :isLocked, updated_at = :updatedAt WHERE email = :email")
    fun updateLocked(email: String, isLocked: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE users SET password_hash = :passwordHash, updated_at = :updatedAt WHERE email = :email")
    fun updatePasswordHash(email: String, passwordHash: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM users WHERE email = :email")
    fun deleteByEmail(email: String)

    @Query("SELECT COUNT(*) FROM users")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM users WHERE role = :role")
    fun countByRole(role: String): Int

    @Query("SELECT COUNT(*) FROM users WHERE is_locked = 1")
    fun countLocked(): Int
}

@Dao
interface FoodDao {
    @Query("SELECT * FROM foods ORDER BY is_popular DESC, name ASC")
    fun getAll(): List<FoodEntity>

    @Query("SELECT * FROM foods WHERE is_popular = 1 ORDER BY name ASC")
    fun getPopular(): List<FoodEntity>

    @Query("SELECT * FROM foods WHERE category = :category ORDER BY is_popular DESC, name ASC")
    fun getByCategory(category: String): List<FoodEntity>

    @Query("SELECT * FROM foods WHERE id = :id LIMIT 1")
    fun getById(id: String): FoodEntity?

    @Query("SELECT COUNT(*) FROM foods")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM foods WHERE is_popular = 1")
    fun countPopular(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(foods: List<FoodEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(food: FoodEntity)

    @Query("DELETE FROM foods WHERE id = :id")
    fun deleteById(id: String)

    @Query("DELETE FROM foods")
    fun deleteAll()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activities ORDER BY is_primary DESC, name ASC")
    fun getAll(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE is_primary = 1 ORDER BY id ASC")
    fun getPrimary(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE is_primary = 0 ORDER BY name ASC")
    fun getExtra(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    fun getByName(name: String): ActivityEntity?

    @Query("SELECT * FROM activities WHERE id = :id LIMIT 1")
    fun getById(id: String): ActivityEntity?

    @Query("SELECT COUNT(*) FROM activities")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM activities WHERE is_primary = 1")
    fun countPrimary(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(activities: List<ActivityEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(activity: ActivityEntity)

    @Query("DELETE FROM activities WHERE id = :id")
    fun deleteById(id: String)

    @Query("DELETE FROM activities")
    fun deleteAll()
}

@Dao
interface CaloriePlanDao {
    @Query("SELECT * FROM calorie_plans ORDER BY id DESC LIMIT 1")
    fun getLatest(): CaloriePlanEntity?

    @Query("SELECT * FROM calorie_plans WHERE user_email = :email ORDER BY id DESC LIMIT 1")
    fun getLatestForEmail(email: String): CaloriePlanEntity?

    @Query("SELECT * FROM calorie_plans ORDER BY id DESC")
    fun getAll(): List<CaloriePlanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(plan: CaloriePlanEntity): Long

    @Query("SELECT * FROM calorie_plans WHERE sync_id = :syncId LIMIT 1")
    fun getBySyncId(syncId: String): CaloriePlanEntity?

    @Query("SELECT COUNT(*) FROM calorie_plans")
    fun count(): Int

    @Query("DELETE FROM calorie_plans WHERE user_email = :email")
    fun deleteByUserEmail(email: String)
}

data class TopStatRow(
    val label: String,
    val totalCount: Int,
    val totalKcal: Int
)

@Dao
interface MealLogDao {
    @Query("SELECT * FROM meal_logs ORDER BY id ASC")
    fun getAll(): List<MealLogEntity>

    @Query("SELECT * FROM meal_logs ORDER BY created_at DESC, id DESC LIMIT :limit")
    fun getRecent(limit: Int = 20): List<MealLogEntity>

    @Query("SELECT * FROM meal_logs WHERE user_email = :userEmail ORDER BY id ASC")
    fun getAllForUser(userEmail: String): List<MealLogEntity>

    @Query("SELECT * FROM meal_logs WHERE user_email = :userEmail AND date = :date ORDER BY id ASC")
    fun getByUserAndDate(userEmail: String, date: String): List<MealLogEntity>

    @Query("SELECT food_name AS label, SUM(quantity) AS totalCount, SUM(kcal) AS totalKcal FROM meal_logs GROUP BY food_name ORDER BY totalCount DESC, totalKcal DESC LIMIT :limit")
    fun getTopFoods(limit: Int = 5): List<TopStatRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(meal: MealLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(meals: List<MealLogEntity>)

    @Query("SELECT * FROM meal_logs WHERE id = :id LIMIT 1")
    fun getById(id: Long): MealLogEntity?

    @Query("SELECT * FROM meal_logs WHERE sync_id = :syncId LIMIT 1")
    fun getBySyncId(syncId: String): MealLogEntity?

    @Query("DELETE FROM meal_logs WHERE id = :id")
    fun deleteById(id: Long)

    @Query("DELETE FROM meal_logs WHERE sync_id = :syncId")
    fun deleteBySyncId(syncId: String)

    @Query("DELETE FROM meal_logs WHERE user_email = :userEmail")
    fun deleteByUserEmail(userEmail: String)

    @Query("SELECT COUNT(*) FROM meal_logs")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM meal_logs WHERE user_email = :userEmail")
    fun countForUser(userEmail: String): Int
}

@Dao
interface ExerciseLogDao {
    @Query("SELECT * FROM exercise_logs ORDER BY id ASC")
    fun getAll(): List<ExerciseLogEntity>

    @Query("SELECT * FROM exercise_logs ORDER BY created_at DESC, id DESC LIMIT :limit")
    fun getRecent(limit: Int = 20): List<ExerciseLogEntity>

    @Query("SELECT * FROM exercise_logs WHERE user_email = :userEmail ORDER BY id ASC")
    fun getAllForUser(userEmail: String): List<ExerciseLogEntity>

    @Query("SELECT * FROM exercise_logs WHERE user_email = :userEmail AND date = :date ORDER BY id ASC")
    fun getByUserAndDate(userEmail: String, date: String): List<ExerciseLogEntity>

    @Query("SELECT activity_name AS label, COUNT(*) AS totalCount, SUM(kcal) AS totalKcal FROM exercise_logs GROUP BY activity_name ORDER BY totalCount DESC, totalKcal DESC LIMIT :limit")
    fun getTopActivities(limit: Int = 5): List<TopStatRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(exercise: ExerciseLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(exercises: List<ExerciseLogEntity>)

    @Query("SELECT * FROM exercise_logs WHERE id = :id LIMIT 1")
    fun getById(id: Long): ExerciseLogEntity?

    @Query("SELECT * FROM exercise_logs WHERE sync_id = :syncId LIMIT 1")
    fun getBySyncId(syncId: String): ExerciseLogEntity?

    @Query("DELETE FROM exercise_logs WHERE id = :id")
    fun deleteById(id: Long)

    @Query("DELETE FROM exercise_logs WHERE sync_id = :syncId")
    fun deleteBySyncId(syncId: String)

    @Query("DELETE FROM exercise_logs WHERE user_email = :userEmail")
    fun deleteByUserEmail(userEmail: String)

    @Query("SELECT COUNT(*) FROM exercise_logs")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM exercise_logs WHERE user_email = :userEmail")
    fun countForUser(userEmail: String): Int
}

@Dao
interface WeightRecordDao {
    @Query("SELECT * FROM weight_records ORDER BY id ASC")
    fun getAll(): List<WeightRecordEntity>

    @Query("SELECT * FROM weight_records WHERE user_email = :userEmail ORDER BY id ASC")
    fun getAllForUser(userEmail: String): List<WeightRecordEntity>

    @Query("SELECT COUNT(*) FROM weight_records WHERE user_email = :userEmail AND date = :date")
    fun countByUserAndDate(userEmail: String, date: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(record: WeightRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(records: List<WeightRecordEntity>)

    @Query("SELECT * FROM weight_records WHERE sync_id = :syncId LIMIT 1")
    fun getBySyncId(syncId: String): WeightRecordEntity?

    @Query("DELETE FROM weight_records WHERE user_email = :userEmail")
    fun deleteByUserEmail(userEmail: String)

    @Query("SELECT COUNT(*) FROM weight_records")
    fun count(): Int

    @Query("SELECT COUNT(*) FROM weight_records WHERE user_email = :userEmail")
    fun countForUser(userEmail: String): Int
}
