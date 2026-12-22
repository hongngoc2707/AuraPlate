package com.example.auraplate.data.local.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.auraplate.data.model.CaloriePlan
import com.example.auraplate.data.model.User
import com.example.auraplate.utils.BmiCalculator
import org.json.JSONArray
import java.security.MessageDigest
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Database(
    entities = [
        UserEntity::class,
        FoodEntity::class,
        ActivityEntity::class,
        CaloriePlanEntity::class,
        MealLogEntity::class,
        ExerciseLogEntity::class,
        WeightRecordEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AuraPlateDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun foodDao(): FoodDao
    abstract fun activityDao(): ActivityDao
    abstract fun caloriePlanDao(): CaloriePlanDao
    abstract fun mealLogDao(): MealLogDao
    abstract fun exerciseLogDao(): ExerciseLogDao
    abstract fun weightRecordDao(): WeightRecordDao

    companion object {
        const val DATABASE_NAME = "auraplate_room.db"
        const val DEFAULT_ADMIN_EMAIL = "admin@auraplate.vn"
        const val DEFAULT_ADMIN_PASSWORD = "Admin@123"
        private const val MIGRATION_PREF = "auraplate_room_meta"
        private const val KEY_LEGACY_MIGRATED = "legacy_prefs_migrated_v1"
        private const val KEY_CATALOG_SEEDED = "catalog_seeded_v2"
        private const val KEY_TEAM_USERS_SEEDED = "team_users_seeded_v1"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE meal_logs ADD COLUMN user_email TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exercise_logs ADD COLUMN user_email TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE weight_records ADD COLUMN user_email TEXT NOT NULL DEFAULT ''")
                // Gan cac ban ghi cu (v1) cho tai khoan da co san dau tien trong bang users (neu co)
                val fallbackEmail = db.query("SELECT email FROM users ORDER BY updated_at ASC LIMIT 1").use { c ->
                    if (c.moveToFirst()) c.getString(0).orEmpty() else ""
                }
                if (fallbackEmail.isNotBlank()) {
                    db.execSQL("UPDATE meal_logs SET user_email = ? WHERE user_email = ''", arrayOf(fallbackEmail))
                    db.execSQL("UPDATE exercise_logs SET user_email = ? WHERE user_email = ''", arrayOf(fallbackEmail))
                    db.execSQL("UPDATE weight_records SET user_email = ? WHERE user_email = ''", arrayOf(fallbackEmail))
                }
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN role TEXT NOT NULL DEFAULT 'USER'")
                db.execSQL("ALTER TABLE users ADD COLUMN is_locked INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE calorie_plans ADD COLUMN sync_id TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE meal_logs ADD COLUMN sync_id TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exercise_logs ADD COLUMN sync_id TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE weight_records ADD COLUMN sync_id TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE calorie_plans SET sync_id = 'legacy_plan_' || id WHERE sync_id = ''")
                db.execSQL("UPDATE meal_logs SET sync_id = 'legacy_meal_' || id WHERE sync_id = ''")
                db.execSQL("UPDATE exercise_logs SET sync_id = 'legacy_ex_' || id WHERE sync_id = ''")
                db.execSQL("UPDATE weight_records SET sync_id = 'legacy_weight_' || id WHERE sync_id = ''")
            }
        }

        @Volatile
        private var INSTANCE: AuraPlateDatabase? = null

        @Volatile
        private var seededInProcess: Boolean = false

        fun getInstance(context: Context): AuraPlateDatabase {
            val appContext = context.applicationContext
            val db = INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    appContext,
                    AuraPlateDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .allowMainThreadQueries()
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
            if (!seededInProcess) {
                synchronized(this) {
                    if (!seededInProcess) {
                        ensureSeeded(appContext, db)
                        migrateLegacyPrefsOnce(appContext, db)
                        ensureInitialCaloriePlan(appContext, db)
                        seededInProcess = true
                    }
                }
            }
            return db
        }

        val ACTIVITY_CATEGORIES: List<String> = listOf(
            "Tất cả", "Cardio", "Sức mạnh", "Thư giãn", "Thể thao", "Tùy chỉnh"
        )

        val FOOD_CATEGORIES: List<String> = listOf(
            "Tất cả", "Món chính", "Đạm", "Rau củ", "Trái cây", "Đồ uống", "Ăn nhẹ"
        )

        val DEFAULT_FOODS: List<FoodEntity> = listOf(
            // 13 món nguyên bản của dự án
            FoodEntity("rice", "Cơm trắng", "Món chính", 130, 2.7f, 28.2f, 0.3f, "100 g", "🍚", "rice", true),
            FoodEntity("egg", "Trứng luộc", "Đạm", 78, 6.3f, 0.6f, 5.3f, "1 quả", "🥚", "egg", true),
            FoodEntity("broccoli", "Bông cải xanh", "Rau củ", 34, 2.8f, 6.6f, 0.4f, "100 g", "🥦", "broccoli", true),
            FoodEntity("sweet_potato", "Khoai lang", "Món chính", 86, 1.6f, 20.1f, 0.1f, "100 g", "🍠", "sweet_potato", true),
            FoodEntity("chicken", "Ức gà nướng", "Đạm", 165, 31.0f, 0.0f, 3.6f, "100 g", "🍗", "chicken", true),
            FoodEntity("avocado", "Bơ", "Trái cây", 160, 2.0f, 8.5f, 14.7f, "100 g", "🥑", "avocado", true),
            FoodEntity("bread", "Bánh mì", "Món chính", 265, 9.0f, 49.0f, 3.2f, "100 g", "🍞", "bread", true),
            FoodEntity("milk", "Sữa tươi", "Đồ uống", 61, 3.2f, 4.8f, 3.3f, "100 ml", "🥛", "milk", true),
            FoodEntity("salmon", "Cá hồi", "Đạm", 208, 20.4f, 0.0f, 13.4f, "100 g", "🐟", "salmon", true),
            FoodEntity("apple", "Táo", "Trái cây", 52, 0.3f, 13.8f, 0.2f, "100 g", "🍎", "apple", true),
            FoodEntity("banana", "Chuối", "Trái cây", 89, 1.1f, 22.8f, 0.3f, "100 g", "🍌", "banana", true),
            FoodEntity("oat", "Yến mạch đã nấu", "Món chính", 71, 2.5f, 12.0f, 1.5f, "100 g", "🥣", "oat", true),
            FoodEntity("yogurt", "Sữa chua", "Đồ uống", 60, 3.5f, 7.0f, 1.8f, "100 g", "🥛", "yogurt", true),
            // 23 món Việt & thực phẩm lành mạnh bổ sung (tổng 36 món — mỗi món 1 ảnh riêng)
            FoodEntity("brown_rice", "Cơm gạo lứt", "Món chính", 112, 2.6f, 23.5f, 0.9f, "100 g", "🍚", "brown_rice", true),
            FoodEntity("pho_bo", "Phở bò tái", "Món chính", 430, 25.0f, 52.0f, 12.0f, "1 tô", "🍜", "pho_bo", true),
            FoodEntity("bun_cha", "Bún chả Hà Nội", "Món chính", 480, 24.0f, 56.0f, 17.0f, "1 phần", "🍜", "bun_cha", false),
            FoodEntity("com_tam", "Cơm tấm sườn nướng", "Món chính", 620, 30.0f, 74.0f, 22.0f, "1 đĩa", "🍛", "com_tam", true),
            FoodEntity("banh_mi_trung", "Bánh mì ốp la", "Món chính", 380, 16.0f, 46.0f, 14.0f, "1 ổ", "🥖", "banh_mi_trung", true),
            FoodEntity("xoi_ga", "Xôi gà xé", "Món chính", 410, 21.0f, 58.0f, 10.0f, "1 gói", "🍚", "xoi_ga", false),
            FoodEntity("chao_ga", "Cháo gà nấm", "Món chính", 220, 16.0f, 28.0f, 4.5f, "1 tô", "🥣", "chao_ga", false),
            FoodEntity("beef_lean", "Thịt bò nạc áp chảo", "Đạm", 185, 26.0f, 0.0f, 8.5f, "100 g", "🥩", "beef_lean", true),
            FoodEntity("shrimp", "Tôm hấp", "Đạm", 99, 24.0f, 0.2f, 0.3f, "100 g", "🦐", "shrimp", true),
            FoodEntity("tofu", "Đậu phụ hấp", "Đạm", 76, 8.0f, 1.9f, 4.8f, "100 g", "🧈", "tofu", false),
            FoodEntity("pork_lean", "Thịt heo nạc luộc", "Đạm", 143, 26.0f, 0.0f, 3.5f, "100 g", "🍖", "pork_lean", false),
            FoodEntity("mackerel", "Cá thu sốt cà", "Đạm", 205, 19.0f, 3.5f, 13.0f, "100 g", "🐟", "mackerel", false),
            FoodEntity("salad_mix", "Salad rau trộn", "Rau củ", 65, 2.2f, 7.5f, 3.0f, "1 đĩa", "🥗", "salad", true),
            FoodEntity("morning_glory", "Rau muống luộc", "Rau củ", 25, 2.6f, 3.1f, 0.2f, "100 g", "🥬", "morning_glory", false),
            FoodEntity("cucumber", "Dưa leo", "Rau củ", 16, 0.7f, 3.6f, 0.1f, "100 g", "🥒", "cucumber", false),
            FoodEntity("tomato", "Cà chua bi", "Rau củ", 18, 0.9f, 3.9f, 0.2f, "100 g", "🍅", "tomato", false),
            FoodEntity("watermelon", "Dưa hấu", "Trái cây", 30, 0.6f, 7.6f, 0.2f, "100 g", "🍉", "watermelon", false),
            FoodEntity("orange", "Cam tươi", "Trái cây", 47, 0.9f, 11.8f, 0.1f, "100 g", "🍊", "orange", false),
            FoodEntity("dragon_fruit", "Thanh long", "Trái cây", 50, 1.1f, 11.0f, 0.4f, "100 g", "🍈", "dragon_fruit", false),
            FoodEntity("soy_milk", "Sữa đậu nành không đường", "Đồ uống", 45, 3.3f, 3.0f, 1.8f, "100 ml", "🥛", "soy_milk", false),
            FoodEntity("black_coffee", "Cà phê đen không đường", "Đồ uống", 5, 0.3f, 0.0f, 0.0f, "1 ly", "☕", "black_coffee", false),
            FoodEntity("almonds", "Hạt hạnh nhân rang", "Ăn nhẹ", 170, 6.0f, 6.0f, 15.0f, "30 g", "🥜", "almonds", true),
            FoodEntity("granola", "Granola ngũ cốc", "Ăn nhẹ", 145, 4.2f, 20.0f, 5.5f, "30 g", "🥣", "granola", false)
        )

        val DEFAULT_ACTIVITIES: List<ActivityEntity> = listOf(
            // 7 hoạt động chính trên lưới AddExerciseActivity
            ActivityEntity("walking", "Đi bộ", "Cardio", 3.5, true),
            ActivityEntity("running", "Chạy bộ", "Cardio", 8.5, true),
            ActivityEntity("yoga", "Yoga", "Thư giãn", 3.0, true),
            ActivityEntity("gym", "Tập gym", "Sức mạnh", 6.0, true),
            ActivityEntity("cycling", "Đạp xe", "Cardio", 7.5, true),
            ActivityEntity("dancing", "Nhảy múa", "Cardio", 6.5, true),
            ActivityEntity("swimming", "Bơi lội", "Cardio", 8.0, true),
            // 8 hoạt động gợi ý mở rộng trong hộp thoại Khác
            ActivityEntity("badminton", "Cầu lông", "Thể thao", 5.5, false),
            ActivityEntity("football", "Bóng đá", "Thể thao", 7.0, false),
            ActivityEntity("basketball", "Bóng rổ", "Thể thao", 6.5, false),
            ActivityEntity("jump_rope", "Nhảy dây", "Cardio", 10.0, false),
            ActivityEntity("stair_climb", "Leo cầu thang", "Cardio", 8.0, false),
            ActivityEntity("hiit", "HIIT / Cardio", "Cardio", 9.5, false),
            ActivityEntity("pilates", "Pilates", "Thư giãn", 3.5, false),
            ActivityEntity("table_tennis", "Bóng bàn", "Thể thao", 4.0, false)
        )

        fun sha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            return digest.digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }

        private fun ensureSeeded(context: Context, db: AuraPlateDatabase) {
            val meta = context.getSharedPreferences(MIGRATION_PREF, Context.MODE_PRIVATE)
            val alreadySeeded = meta.getBoolean(KEY_CATALOG_SEEDED, false)
            if (!alreadySeeded || db.foodDao().count() == 0) {
                db.foodDao().upsertAll(DEFAULT_FOODS)
            }
            if (!alreadySeeded || db.activityDao().count() == 0) {
                db.activityDao().upsertAll(DEFAULT_ACTIVITIES)
            }
            if (!alreadySeeded) {
                meta.edit().putBoolean(KEY_CATALOG_SEEDED, true).apply()
            }
            ensureDefaultAdmin(db)
            if (!meta.getBoolean(KEY_TEAM_USERS_SEEDED, false)) {
                ensureTeamMemberAccounts(db)
                meta.edit().putBoolean(KEY_TEAM_USERS_SEEDED, true).apply()
            }
        }

        private fun ensureTeamMemberAccounts(db: AuraPlateDatabase) {
            val today = SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN")).format(Date())
            val now = System.currentTimeMillis()
            val teamUsers = listOf(
                UserEntity(
                    email = "quy.ngovo@auraplate.vn",
                    fullName = "Ngô Võ Quý",
                    passwordHash = sha256("Quy@1234"),
                    age = 21,
                    gender = "Nam",
                    heightCm = 172f,
                    currentWeightKg = 65f,
                    initialWeightKg = 65f,
                    initialWeightDate = today,
                    activityLevel = "Vận động vừa",
                    goalType = "Duy trì",
                    targetWeightKg = 65f,
                    goalDuration = "3 tháng",
                    waterIntakeMl = 1800,
                    streakDays = 3,
                    profileConfirmed = true,
                    goalConfirmed = true,
                    role = UserEntity.ROLE_USER,
                    isLocked = false,
                    updatedAt = now
                ),
                UserEntity(
                    email = "linh.vothiphuong@auraplate.vn",
                    fullName = "Võ Thị Phương Linh",
                    passwordHash = sha256("Linh@1234"),
                    age = 21,
                    gender = "Nữ",
                    heightCm = 160f,
                    currentWeightKg = 52f,
                    initialWeightKg = 52f,
                    initialWeightDate = today,
                    activityLevel = "Vận động nhẹ",
                    goalType = "Giảm cân",
                    targetWeightKg = 49f,
                    goalDuration = "2 tháng",
                    waterIntakeMl = 1500,
                    streakDays = 2,
                    profileConfirmed = true,
                    goalConfirmed = true,
                    role = UserEntity.ROLE_USER,
                    isLocked = false,
                    updatedAt = now
                ),
                UserEntity(
                    email = "ngoc.nguyenphanhong@auraplate.vn",
                    fullName = "Nguyễn Phan Hồng Ngọc",
                    passwordHash = sha256("Ngoc@1234"),
                    age = 21,
                    gender = "Nữ",
                    heightCm = 158f,
                    currentWeightKg = 47f,
                    initialWeightKg = 47f,
                    initialWeightDate = today,
                    activityLevel = "Vận động nhẹ",
                    goalType = "Tăng cân",
                    targetWeightKg = 50f,
                    goalDuration = "3 tháng",
                    waterIntakeMl = 1600,
                    streakDays = 2,
                    profileConfirmed = true,
                    goalConfirmed = true,
                    role = UserEntity.ROLE_USER,
                    isLocked = false,
                    updatedAt = now
                )
            )
            teamUsers.forEach { entity ->
                if (db.userDao().getByEmail(entity.email) == null) {
                    db.userDao().upsert(entity)
                    val bmi = BmiCalculator.calculateBmi(entity.currentWeightKg, entity.heightCm)
                    val safePrefix = entity.email.substringBefore('@').replace('.', '_')
                    if (db.weightRecordDao().countByUserAndDate(entity.email, today) == 0) {
                        db.weightRecordDao().insert(
                            WeightRecordEntity(
                                syncId = "seed_weight_$safePrefix",
                                userEmail = entity.email,
                                date = today,
                                weightKg = entity.currentWeightKg,
                                bmi = bmi,
                                note = "Thiết lập hồ sơ"
                            )
                        )
                    }
                    if (db.caloriePlanDao().getLatestForEmail(entity.email) == null) {
                        val userModel = User(
                            name = entity.fullName,
                            email = entity.email,
                            age = entity.age,
                            gender = entity.gender,
                            heightCm = entity.heightCm,
                            currentWeightKg = entity.currentWeightKg,
                            targetWeightKg = entity.targetWeightKg
                        )
                        val plan = computeCaloriePlan(userModel, entity.activityLevel, entity.goalType)
                        db.caloriePlanDao().insert(
                            plan.toEntity(entity.email).copy(
                                syncId = "seed_plan_$safePrefix"
                            )
                        )
                    }
                }
            }
        }

        private fun ensureDefaultAdmin(db: AuraPlateDatabase) {
            val existingAdmin = db.userDao().getByEmail(DEFAULT_ADMIN_EMAIL)
            if (existingAdmin == null) {
                db.userDao().upsert(
                    UserEntity(
                        email = DEFAULT_ADMIN_EMAIL,
                        fullName = "Quản trị viên AuraPlate",
                        passwordHash = sha256(DEFAULT_ADMIN_PASSWORD),
                        age = 25,
                        gender = "Nam",
                        heightCm = 172f,
                        currentWeightKg = 65f,
                        initialWeightKg = 65f,
                        initialWeightDate = SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN")).format(Date()),
                        activityLevel = "Vận động vừa",
                        goalType = "Duy trì",
                        targetWeightKg = 65f,
                        goalDuration = "Ổn định",
                        waterIntakeMl = 2000,
                        streakDays = 1,
                        profileConfirmed = true,
                        goalConfirmed = true,
                        role = UserEntity.ROLE_ADMIN,
                        isLocked = false,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

        /** Khôi phục lại danh sách món ăn & hoạt động mặc định (giữ nguyên các mục tùy chỉnh của Admin). */
        fun restoreDefaultCatalog(context: Context) {
            val db = getInstance(context)
            db.foodDao().upsertAll(DEFAULT_FOODS)
            db.activityDao().upsertAll(DEFAULT_ACTIVITIES)
        }

        private fun migrateLegacyPrefsOnce(context: Context, db: AuraPlateDatabase) {
            val meta = context.getSharedPreferences(MIGRATION_PREF, Context.MODE_PRIVATE)
            if (meta.getBoolean(KEY_LEGACY_MIGRATED, false)) return

            val legacyUserPrefs = context.getSharedPreferences("AuraPlatePrefs", Context.MODE_PRIVATE)
            val regEmail = legacyUserPrefs.getString("registered_email", "").orEmpty()
                .trim().lowercase(Locale.ROOT)
            val regHash = legacyUserPrefs.getString("registered_password_hash", "").orEmpty()

            if (regEmail.isNotBlank() && db.userDao().getByEmail(regEmail) == null) {
                db.userDao().upsert(
                    UserEntity(
                        email = regEmail,
                        fullName = legacyUserPrefs.getString("user_name", "bạn") ?: "bạn",
                        passwordHash = regHash,
                        age = legacyUserPrefs.getInt("user_age", 0),
                        gender = legacyUserPrefs.getString("user_gender", "Nam") ?: "Nam",
                        heightCm = legacyUserPrefs.getFloat("user_height", 0f),
                        currentWeightKg = legacyUserPrefs.getFloat("user_weight", 0f),
                        initialWeightKg = legacyUserPrefs.getFloat("initial_weight_kg", 0f),
                        initialWeightDate = legacyUserPrefs.getString("initial_weight_date", "") ?: "",
                        activityLevel = legacyUserPrefs.getString("user_activity_level", "Vận động nhẹ") ?: "Vận động nhẹ",
                        goalType = legacyUserPrefs.getString("goal_type", "Giảm cân") ?: "Giảm cân",
                        targetWeightKg = legacyUserPrefs.getFloat("target_weight", 0f),
                        goalDuration = legacyUserPrefs.getString("goal_duration", "") ?: "",
                        waterIntakeMl = legacyUserPrefs.getInt("water_intake_ml", 0),
                        streakDays = legacyUserPrefs.getInt("streak_days", 0),
                        profileConfirmed = legacyUserPrefs.getBoolean("profile_confirmed", false),
                        goalConfirmed = legacyUserPrefs.getBoolean("goal_confirmed", false)
                    )
                )
            }

            // Migrate legacy meals & exercises from auraplate_linh_demo scoped to regEmail
            val legacyLinh = context.getSharedPreferences("auraplate_linh_demo", Context.MODE_PRIVATE)
            if (db.mealLogDao().count() == 0) {
                val mealsRaw = legacyLinh.getString("meals", "[]") ?: "[]"
                val arr = try { JSONArray(mealsRaw) } catch (_: Exception) { JSONArray() }
                val entities = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    MealLogEntity(
                        userEmail = regEmail,
                        date = o.optString("date"),
                        mealType = o.optString("type"),
                        foodId = o.optString("foodId"),
                        foodName = o.optString("name"),
                        quantity = o.optInt("quantity", 1),
                        kcal = o.optInt("kcal", 0)
                    )
                }
                if (entities.isNotEmpty()) db.mealLogDao().insertAll(entities)
            }
            if (db.exerciseLogDao().count() == 0) {
                val exRaw = legacyLinh.getString("exercises", "[]") ?: "[]"
                val arr = try { JSONArray(exRaw) } catch (_: Exception) { JSONArray() }
                val entities = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val name = o.optString("name")
                    val met = db.activityDao().getByName(name)?.metValue ?: 5.0
                    ExerciseLogEntity(
                        userEmail = regEmail,
                        date = o.optString("date"),
                        activityName = name,
                        minutes = o.optInt("minutes", 0),
                        intensity = o.optString("intensity", "Vừa"),
                        metValue = met,
                        kcal = o.optInt("kcal", 0)
                    )
                }
                if (entities.isNotEmpty()) db.exerciseLogDao().insertAll(entities)
            }

            // Migrate legacy weight records from auraplate_weight_history_v2 scoped to regEmail
            if (db.weightRecordDao().count() == 0) {
                val weightRaw = context.getSharedPreferences("auraplate_weight_history_v2", Context.MODE_PRIVATE)
                    .getString("records", "[]") ?: "[]"
                val arr = try { JSONArray(weightRaw) } catch (_: Exception) { JSONArray() }
                val entities = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val w = o.optDouble("weight", 0.0).toFloat()
                    if (w <= 0f) return@mapNotNull null
                    WeightRecordEntity(
                        userEmail = regEmail,
                        date = o.optString("date", ""),
                        weightKg = w,
                        bmi = o.optDouble("bmi", 0.0).toFloat(),
                        note = o.optString("note", "")
                    )
                }
                if (entities.isNotEmpty()) db.weightRecordDao().insertAll(entities)
            }

            meta.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
        }

        private fun ensureInitialCaloriePlan(context: Context, db: AuraPlateDatabase) {
            if (db.caloriePlanDao().count() > 0) return
            val prefs = context.getSharedPreferences("AuraPlatePrefs", Context.MODE_PRIVATE)
            val user = User(
                name = prefs.getString("user_name", "bạn") ?: "bạn",
                email = prefs.getString("user_email", "") ?: "",
                age = prefs.getInt("user_age", 0),
                gender = prefs.getString("user_gender", "Nam") ?: "Nam",
                heightCm = prefs.getFloat("user_height", 0f),
                currentWeightKg = prefs.getFloat("user_weight", 0f),
                targetWeightKg = prefs.getFloat("target_weight", 0f)
            )
            val activityLevel = prefs.getString("user_activity_level", "Vận động nhẹ") ?: "Vận động nhẹ"
            val goalType = prefs.getString("goal_type", "Giảm cân") ?: "Giảm cân"
            val plan = computeCaloriePlan(user, activityLevel, goalType)
            db.caloriePlanDao().insert(plan.toEntity(user.email.trim().lowercase(Locale.ROOT)))
        }

        fun normalizeSearch(input: String): String {
            val normalized = Normalizer.normalize(input.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            return normalized
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace('đ', 'd')
        }

        fun computeCaloriePlan(
            user: User,
            activityLevel: String,
            goalType: String
        ): CaloriePlan {
            val now = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")).format(Date())
            val hasBodyMetrics = user.currentWeightKg > 0f && user.heightCm > 0f
            val ageSafe = if (user.age in 10..100) user.age else 22

            val bmr: Int
            val tdee: Int
            if (hasBodyMetrics) {
                bmr = BmiCalculator.calculateBmr(user.currentWeightKg, user.heightCm, ageSafe, user.gender)
                    .coerceAtLeast(1100)
                val multiplier = when (activityLevel.trim()) {
                    "Ít vận động" -> 1.2
                    "Vận động nhẹ" -> 1.375
                    "Vận động vừa" -> 1.55
                    "Vận động nhiều" -> 1.725
                    else -> 1.375
                }
                tdee = (bmr * multiplier).roundToInt()
            } else {
                bmr = 1480
                tdee = 2000
            }

            val targetKcal: Int
            val burnTarget: Int
            val proteinPct: Double
            val carbsPct: Double
            val fatPct: Double
            val note: String

            when (goalType.trim()) {
                "Giảm cân" -> {
                    targetKcal = (tdee - 400).coerceAtLeast(1200)
                    burnTarget = 350
                    proteinPct = 0.30
                    carbsPct = 0.40
                    fatPct = 0.30
                    note = if (hasBodyMetrics) {
                        "Thâm hụt khoảng 400 kcal/ngày (~0,35–0,4 kg/tuần)"
                    } else {
                        "Mức giảm cân tham khảo — cập nhật hồ sơ để tính chính xác"
                    }
                }
                "Tăng cân" -> {
                    targetKcal = (tdee + 350).coerceAtMost(3600)
                    burnTarget = 220
                    proteinPct = 0.25
                    carbsPct = 0.50
                    fatPct = 0.25
                    note = if (hasBodyMetrics) {
                        "Dư khoảng 350 kcal/ngày giúp tăng cân lành mạnh"
                    } else {
                        "Mức tăng cân tham khảo — cập nhật hồ sơ để tính chính xác"
                    }
                }
                else -> {
                    targetKcal = tdee.coerceIn(1300, 3200)
                    burnTarget = 280
                    proteinPct = 0.25
                    carbsPct = 0.45
                    fatPct = 0.30
                    note = if (hasBodyMetrics) {
                        "Cân bằng năng lượng nạp và tiêu hao để duy trì vóc dáng"
                    } else {
                        "Mức duy trì tham khảo — cập nhật hồ sơ để tính chính xác"
                    }
                }
            }

            val proteinG = (targetKcal * proteinPct / 4.0).roundToInt()
            val carbsG = (targetKcal * carbsPct / 4.0).roundToInt()
            val fatG = (targetKcal * fatPct / 9.0).roundToInt()

            return CaloriePlan(
                updatedAt = now,
                weightKg = user.currentWeightKg,
                heightCm = user.heightCm,
                age = if (hasBodyMetrics) ageSafe else 0,
                gender = user.gender,
                activityLevel = activityLevel,
                goalType = goalType,
                targetWeightKg = user.targetWeightKg,
                bmrKcal = bmr,
                tdeeKcal = tdee,
                dailyCalorieTarget = targetKcal,
                dailyBurnTarget = burnTarget,
                proteinG = proteinG,
                carbsG = carbsG,
                fatG = fatG,
                summaryNote = note
            )
        }

        fun syncCaloriePlan(
            context: Context,
            user: User,
            activityLevel: String,
            goalType: String
        ): CaloriePlan {
            val db = getInstance(context)
            val normalizedEmail = user.email.trim().lowercase(Locale.ROOT)
            val computed = computeCaloriePlan(user, activityLevel, goalType)
            val latest = if (normalizedEmail.isNotBlank()) {
                db.caloriePlanDao().getLatestForEmail(normalizedEmail)
            } else {
                db.caloriePlanDao().getLatest()
            }
            val unchanged = latest != null &&
                latest.weightKg == computed.weightKg &&
                latest.heightCm == computed.heightCm &&
                latest.age == computed.age &&
                latest.gender == computed.gender &&
                latest.activityLevel == computed.activityLevel &&
                latest.goalType == computed.goalType &&
                latest.targetWeightKg == computed.targetWeightKg &&
                latest.dailyCalorieTarget == computed.dailyCalorieTarget &&
                latest.dailyBurnTarget == computed.dailyBurnTarget
            if (unchanged) {
                return latest.toModel()
            }
            val newId = db.caloriePlanDao().insert(computed.toEntity(normalizedEmail))
            return computed.copy(id = newId)
        }

        fun CaloriePlan.toEntity(email: String): CaloriePlanEntity = CaloriePlanEntity(
            id = id,
            userEmail = email,
            updatedAt = updatedAt,
            weightKg = weightKg,
            heightCm = heightCm,
            age = age,
            gender = gender,
            activityLevel = activityLevel,
            goalType = goalType,
            targetWeightKg = targetWeightKg,
            bmrKcal = bmrKcal,
            tdeeKcal = tdeeKcal,
            dailyCalorieTarget = dailyCalorieTarget,
            dailyBurnTarget = dailyBurnTarget,
            proteinG = proteinG,
            carbsG = carbsG,
            fatG = fatG,
            summaryNote = summaryNote
        )

        fun CaloriePlanEntity.toModel(): CaloriePlan = CaloriePlan(
            id = id,
            updatedAt = updatedAt,
            weightKg = weightKg,
            heightCm = heightCm,
            age = age,
            gender = gender,
            activityLevel = activityLevel,
            goalType = goalType,
            targetWeightKg = targetWeightKg,
            bmrKcal = bmrKcal,
            tdeeKcal = tdeeKcal,
            dailyCalorieTarget = dailyCalorieTarget,
            dailyBurnTarget = dailyBurnTarget,
            proteinG = proteinG,
            carbsG = carbsG,
            fatG = fatG,
            summaryNote = summaryNote
        )
    }
}
