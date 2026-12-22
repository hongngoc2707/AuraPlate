package com.example.auraplate.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.UserEntity
import com.example.auraplate.data.model.User
import com.example.auraplate.data.sync.CloudSyncManager
import java.util.Locale
import kotlin.math.min

class AppPreferences(context: Context) {
    private val prefsContext = context.applicationContext
    private val prefs: SharedPreferences = prefsContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val db: AuraPlateDatabase
        get() = AuraPlateDatabase.getInstance(prefsContext)

    companion object {
        private const val PREF_NAME = "AuraPlatePrefs"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_REGISTERED_EMAIL = "registered_email"
        private const val KEY_REGISTERED_PASSWORD_HASH = "registered_password_hash"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_AGE = "user_age"
        private const val KEY_USER_GENDER = "user_gender"
        private const val KEY_HEIGHT = "user_height"
        private const val KEY_WEIGHT = "user_weight"
        private const val KEY_TARGET_WEIGHT = "target_weight"
        private const val KEY_WATER_ML = "water_intake_ml"
        private const val KEY_STREAK_DAYS = "streak_days"
        private const val KEY_PROFILE_CONFIRMED = "profile_confirmed"
        private const val KEY_GOAL_CONFIRMED = "goal_confirmed"
        private const val KEY_INITIAL_WEIGHT = "initial_weight_kg"
        private const val KEY_INITIAL_WEIGHT_DATE = "initial_weight_date"
        private const val KEY_GOAL_DURATION = "goal_duration"
        private const val KEY_ACTIVITY_LEVEL = "user_activity_level"
        private const val KEY_GOAL_TYPE = "goal_type"
        private const val KEY_USER_ROLE = "user_role"

        fun hashPassword(password: String): String = AuraPlateDatabase.sha256(password)
    }

    var isLoggedIn: Boolean
        get() = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
        set(value) {
            prefs.edit().putBoolean(KEY_IS_LOGGED_IN, value).commit()
        }

    fun getUserRole(): String {
        val email = activeUserEmail()
        val roomRole = if (email.isNotBlank()) db.userDao().getByEmail(email)?.role else null
        return roomRole ?: (prefs.getString(KEY_USER_ROLE, UserEntity.ROLE_USER) ?: UserEntity.ROLE_USER)
    }

    fun isAdmin(): Boolean = getUserRole() == UserEntity.ROLE_ADMIN

    fun isAccountLocked(email: String): Boolean {
        val normalized = normalizeEmail(email)
        if (normalized.isBlank()) return false
        return db.userDao().getByEmail(normalized)?.isLocked == true
    }

    fun isCurrentUserLocked(): Boolean {
        val email = activeUserEmail()
        if (email.isBlank()) return false
        return db.userDao().getByEmail(email)?.isLocked == true
    }

    fun logout() {
        prefs.edit().putBoolean(KEY_IS_LOGGED_IN, false).commit()
    }

    private fun normalizeEmail(email: String): String =
        email.trim().lowercase(Locale.ROOT)

    /** Email chuẩn hóa của tài khoản đang hoạt động (dùng tách biệt lịch sử cân nặng, bữa ăn, vận động & calo). */
    fun activeUserEmail(): String =
        normalizeEmail(
            prefs.getString(KEY_REGISTERED_EMAIL, "").orEmpty()
                .ifBlank { prefs.getString(KEY_USER_EMAIL, "").orEmpty() }
        )

    private fun hashPassword(password: String): String = Companion.hashPassword(password)

    /** Kiểm tra email đã tồn tại trong Room hay chưa (bao gồm cả tài khoản admin và tài khoản đã hoàn tất hồ sơ). */
    fun isCompletedAccount(email: String): Boolean {
        val normalized = normalizeEmail(email)
        if (normalized.isBlank()) return false
        val user = db.userDao().getByEmail(normalized) ?: return false
        return user.profileConfirmed || user.role == UserEntity.ROLE_ADMIN
    }

    /**
     * Lưu tài khoản mới đăng ký vào Room Database (`users`) và làm sạch toàn bộ phiên của tài khoản cũ.
     * Chưa đăng nhập ngay — người dùng cần hoàn tất Thiết lập hồ sơ rồi mới đăng nhập để vào ứng dụng.
     */
    fun registerAccount(name: String, email: String, password: String) {
        val normalizedEmail = normalizeEmail(email)
        val cleanName = name.trim()
        val pwdHash = hashPassword(password)

        prefs.edit()
            .putString(KEY_USER_NAME, cleanName)
            .putString(KEY_USER_EMAIL, normalizedEmail)
            .putString(KEY_REGISTERED_EMAIL, normalizedEmail)
            .putString(KEY_REGISTERED_PASSWORD_HASH, pwdHash)
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .putBoolean(KEY_PROFILE_CONFIRMED, false)
            .putBoolean(KEY_GOAL_CONFIRMED, false)
            .putString(KEY_USER_ROLE, UserEntity.ROLE_USER)
            .putInt(KEY_USER_AGE, 0)
            .putString(KEY_USER_GENDER, "Nam")
            .putFloat(KEY_HEIGHT, 0f)
            .putFloat(KEY_WEIGHT, 0f)
            .putFloat(KEY_TARGET_WEIGHT, 0f)
            .putString(KEY_ACTIVITY_LEVEL, "Vận động nhẹ")
            .putString(KEY_GOAL_TYPE, "Giảm cân")
            .putInt(KEY_WATER_ML, 0)
            .putInt(KEY_STREAK_DAYS, 0)
            .remove(KEY_INITIAL_WEIGHT)
            .remove(KEY_INITIAL_WEIGHT_DATE)
            .remove(KEY_GOAL_DURATION)
            .commit()

        db.userDao().upsert(
            UserEntity(
                email = normalizedEmail,
                fullName = cleanName,
                passwordHash = pwdHash,
                age = 0,
                gender = "Nam",
                heightCm = 0f,
                currentWeightKg = 0f,
                initialWeightKg = 0f,
                initialWeightDate = "",
                activityLevel = "Vận động nhẹ",
                goalType = "Giảm cân",
                targetWeightKg = 0f,
                goalDuration = "",
                waterIntakeMl = 0,
                streakDays = 0,
                profileConfirmed = false,
                goalConfirmed = false,
                updatedAt = System.currentTimeMillis()
            )
        )
        CloudSyncManager.pushUserAsync(prefsContext, normalizedEmail)
    }

    fun hasRegisteredAccount(): Boolean {
        val savedEmail = prefs.getString(KEY_REGISTERED_EMAIL, "").orEmpty()
        val savedHash = prefs.getString(KEY_REGISTERED_PASSWORD_HASH, "").orEmpty()
        if (savedEmail.isNotBlank() && savedHash.isNotBlank()) return true
        return db.userDao().count() > 0
    }

    fun isEmailRegistered(email: String): Boolean {
        val normalized = normalizeEmail(email)
        if (normalized.isBlank()) return false
        val savedEmail = prefs.getString(KEY_REGISTERED_EMAIL, "").orEmpty()
        if (savedEmail.isNotBlank() && savedEmail == normalized) return true
        return db.userDao().getByEmail(normalized) != null
    }

    fun verifyCredentials(email: String, password: String): Boolean {
        val normalized = normalizeEmail(email)
        if (normalized.isBlank()) return false
        val inputHash = hashPassword(password)

        val roomUser = db.userDao().getByEmail(normalized)
        if (roomUser != null) {
            val matched = roomUser.passwordHash.isNotBlank() && roomUser.passwordHash == inputHash
            if (matched) {
                restoreSessionFromEntity(roomUser)
            }
            return matched
        }

        val savedEmail = prefs.getString(KEY_REGISTERED_EMAIL, "").orEmpty()
        val savedHash = prefs.getString(KEY_REGISTERED_PASSWORD_HASH, "").orEmpty()
        return savedEmail == normalized && savedHash.isNotBlank() && savedHash == inputHash
    }

    /** Cập nhật lại SharedPreferences từ Room sau khi kéo dữ liệu mới từ Firebase về. */
    fun refreshActiveSessionFromRoom() {
        val email = activeUserEmail()
        if (email.isBlank()) return
        val entity = db.userDao().getByEmail(email) ?: return
        restoreSessionFromEntity(entity)
    }

    private fun restoreSessionFromEntity(entity: UserEntity) {
        val editor = prefs.edit()
            .putString(KEY_USER_NAME, entity.fullName)
            .putString(KEY_USER_EMAIL, entity.email)
            .putString(KEY_REGISTERED_EMAIL, entity.email)
            .putString(KEY_REGISTERED_PASSWORD_HASH, entity.passwordHash)
            .putInt(KEY_USER_AGE, entity.age)
            .putString(KEY_USER_GENDER, entity.gender)
            .putFloat(KEY_HEIGHT, entity.heightCm)
            .putFloat(KEY_WEIGHT, entity.currentWeightKg)
            .putFloat(KEY_TARGET_WEIGHT, entity.targetWeightKg)
            .putString(KEY_ACTIVITY_LEVEL, entity.activityLevel)
            .putString(KEY_GOAL_TYPE, entity.goalType)
            .putInt(KEY_WATER_ML, entity.waterIntakeMl)
            .putInt(KEY_STREAK_DAYS, entity.streakDays)
            .putBoolean(KEY_PROFILE_CONFIRMED, entity.profileConfirmed)
            .putBoolean(KEY_GOAL_CONFIRMED, entity.goalConfirmed)
            .putString(KEY_USER_ROLE, entity.role)

        if (entity.initialWeightKg > 0f) {
            editor.putFloat(KEY_INITIAL_WEIGHT, entity.initialWeightKg)
            editor.putString(KEY_INITIAL_WEIGHT_DATE, entity.initialWeightDate)
        } else {
            editor.remove(KEY_INITIAL_WEIGHT)
            editor.remove(KEY_INITIAL_WEIGHT_DATE)
        }

        if (entity.goalDuration.isNotBlank()) {
            editor.putString(KEY_GOAL_DURATION, entity.goalDuration)
        } else {
            editor.remove(KEY_GOAL_DURATION)
        }
        editor.commit()
    }

    private fun syncUserToRoom(refreshCaloriePlan: Boolean) {
        val activeEmail = activeUserEmail()
        if (activeEmail.isNotBlank()) {
            val existing = db.userDao().getByEmail(activeEmail)
            val passwordHash = prefs.getString(KEY_REGISTERED_PASSWORD_HASH, "").orEmpty()
                .ifBlank { existing?.passwordHash.orEmpty() }
            db.userDao().upsert(
                UserEntity(
                    email = activeEmail,
                    fullName = prefs.getString(KEY_USER_NAME, "bạn") ?: "bạn",
                    passwordHash = passwordHash,
                    age = prefs.getInt(KEY_USER_AGE, 0),
                    gender = prefs.getString(KEY_USER_GENDER, "Nam") ?: "Nam",
                    heightCm = prefs.getFloat(KEY_HEIGHT, 0f),
                    currentWeightKg = prefs.getFloat(KEY_WEIGHT, 0f),
                    initialWeightKg = prefs.getFloat(KEY_INITIAL_WEIGHT, 0f),
                    initialWeightDate = prefs.getString(KEY_INITIAL_WEIGHT_DATE, "") ?: "",
                    activityLevel = getActivityLevel(),
                    goalType = getGoalType(),
                    targetWeightKg = prefs.getFloat(KEY_TARGET_WEIGHT, 0f),
                    goalDuration = goalDuration(),
                    waterIntakeMl = getWaterIntakeMl(),
                    streakDays = getStreakDays(),
                    profileConfirmed = hasSavedProfile(),
                    goalConfirmed = hasSavedGoal(),
                    role = existing?.role ?: (prefs.getString(KEY_USER_ROLE, UserEntity.ROLE_USER) ?: UserEntity.ROLE_USER),
                    isLocked = existing?.isLocked ?: false,
                    updatedAt = System.currentTimeMillis()
                )
            )
            CloudSyncManager.pushUserAsync(prefsContext, activeEmail)
        }
        if (refreshCaloriePlan) {
            AuraPlateDatabase.syncCaloriePlan(
                prefsContext,
                getUser(),
                getActivityLevel(),
                getGoalType()
            )
            if (activeEmail.isNotBlank()) {
                CloudSyncManager.pushCaloriePlanAsync(prefsContext, activeEmail)
            }
        }
    }

    fun getUser(): User {
        return User(
            name = prefs.getString(KEY_USER_NAME, "bạn") ?: "bạn",
            email = prefs.getString(KEY_USER_EMAIL, "") ?: "",
            age = prefs.getInt(KEY_USER_AGE, 0),
            gender = prefs.getString(KEY_USER_GENDER, "Nam") ?: "Nam",
            heightCm = prefs.getFloat(KEY_HEIGHT, 0f),
            currentWeightKg = prefs.getFloat(KEY_WEIGHT, 0f),
            targetWeightKg = prefs.getFloat(KEY_TARGET_WEIGHT, 0f)
        )
    }

    fun saveUser(user: User) {
        prefs.edit()
            .putString(KEY_USER_NAME, user.name)
            .putString(KEY_USER_EMAIL, user.email)
            .putInt(KEY_USER_AGE, user.age)
            .putString(KEY_USER_GENDER, user.gender)
            .putFloat(KEY_HEIGHT, user.heightCm)
            .putFloat(KEY_WEIGHT, user.currentWeightKg)
            .putFloat(KEY_TARGET_WEIGHT, user.targetWeightKg)
            .commit()
        syncUserToRoom(refreshCaloriePlan = true)
    }

    /** Chỉ hiện chỉ số cá nhân khi người dùng đã chủ động lưu hồ sơ. */
    fun hasSavedProfile(): Boolean = prefs.getBoolean(KEY_PROFILE_CONFIRMED, false)

    /** Ghi nhận cân nặng ban đầu duy nhất cho tài khoản hiện tại khi hoàn thành hồ sơ lần đầu. */
    fun markProfileCompleted(weightKg: Float, heightCm: Float) {
        if (!hasSavedProfile() && weightKg > 0f && heightCm > 0f) {
            val today = java.text.SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN"))
                .format(java.util.Date())
            prefs.edit()
                .putFloat(KEY_INITIAL_WEIGHT, weightKg)
                .putString(KEY_INITIAL_WEIGHT_DATE, today)
                .commit()
            val bmi = com.example.auraplate.utils.BmiCalculator.calculateBmi(weightKg, heightCm)
            WeightHistoryStore.addRecordIfDateAbsent(
                prefsContext,
                com.example.auraplate.data.model.WeightRecord(today, weightKg, bmi, "Thiết lập hồ sơ")
            )
        }
        prefs.edit().putBoolean(KEY_PROFILE_CONFIRMED, true).commit()
        syncUserToRoom(refreshCaloriePlan = true)
    }

    fun initialWeightKg(): Float? =
        if (prefs.contains(KEY_INITIAL_WEIGHT)) prefs.getFloat(KEY_INITIAL_WEIGHT, 0f).takeIf { it > 0f } else null

    fun initialWeightDate(): String = prefs.getString(KEY_INITIAL_WEIGHT_DATE, "") ?: ""

    fun hasSavedGoal(): Boolean = prefs.getBoolean(KEY_GOAL_CONFIRMED, false)

    fun goalDuration(): String = prefs.getString(KEY_GOAL_DURATION, "") ?: ""

    fun saveGoalDuration(value: String) {
        prefs.edit().putString(KEY_GOAL_DURATION, value).commit()
        syncUserToRoom(refreshCaloriePlan = false)
    }

    /** Mức độ vận động dùng chung cho Thiết lập và Chỉnh sửa hồ sơ. */
    fun getActivityLevel(): String =
        prefs.getString(KEY_ACTIVITY_LEVEL, "Vận động nhẹ") ?: "Vận động nhẹ"

    fun saveActivityLevel(value: String) {
        prefs.edit().putString(KEY_ACTIVITY_LEVEL, value).commit()
        syncUserToRoom(refreshCaloriePlan = true)
    }

    fun getGoalType(): String = prefs.getString(KEY_GOAL_TYPE, "Giảm cân") ?: "Giảm cân"

    fun saveGoalType(goalType: String) {
        prefs.edit().putString(KEY_GOAL_TYPE, goalType).putBoolean(KEY_GOAL_CONFIRMED, true).commit()
        syncUserToRoom(refreshCaloriePlan = true)
    }

    fun getWaterIntakeMl(): Int = prefs.getInt(KEY_WATER_ML, 0)

    fun addWater(amountMl: Int) {
        val current = getWaterIntakeMl()
        prefs.edit().putInt(KEY_WATER_ML, min(4000, current + amountMl)).commit()
        syncUserToRoom(refreshCaloriePlan = false)
    }

    fun getStreakDays(): Int = prefs.getInt(KEY_STREAK_DAYS, 0)

    /** Tạo tài khoản mới trực tiếp từ Bảng điều khiển Quản trị. */
    fun createAccountByAdmin(
        fullName: String,
        email: String,
        password: String,
        role: String = UserEntity.ROLE_USER
    ): Boolean {
        val normalized = normalizeEmail(email)
        if (normalized.isBlank() || db.userDao().getByEmail(normalized) != null) return false
        db.userDao().upsert(
            UserEntity(
                email = normalized,
                fullName = fullName.trim().ifBlank { "Người dùng mới" },
                passwordHash = hashPassword(password),
                age = 22,
                gender = "Nam",
                heightCm = 170f,
                currentWeightKg = 60f,
                initialWeightKg = 60f,
                initialWeightDate = java.text.SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN"))
                    .format(java.util.Date()),
                activityLevel = "Vận động nhẹ",
                goalType = "Duy trì",
                targetWeightKg = 60f,
                goalDuration = "Ổn định",
                profileConfirmed = true,
                goalConfirmed = true,
                role = role,
                isLocked = false,
                updatedAt = System.currentTimeMillis()
            )
        )
        CloudSyncManager.pushUserAsync(prefsContext, normalized)
        return true
    }

    /** Đặt lại mật khẩu cho tài khoản (và cập nhật phiên nếu là tài khoản hiện tại). */
    fun resetPasswordForEmail(email: String, newPassword: String) {
        val normalized = normalizeEmail(email)
        val newHash = hashPassword(newPassword)
        db.userDao().updatePasswordHash(normalized, newHash)
        if (normalized == activeUserEmail()) {
            prefs.edit().putString(KEY_REGISTERED_PASSWORD_HASH, newHash).commit()
        }
        CloudSyncManager.pushUserAsync(prefsContext, normalized)
    }

    /** Xóa tài khoản cùng toàn bộ nhật ký bữa ăn, vận động, cân nặng và kế hoạch calo của tài khoản đó. */
    fun deleteUserCascade(email: String) {
        val normalized = normalizeEmail(email)
        if (normalized.isBlank()) return
        db.mealLogDao().deleteByUserEmail(normalized)
        db.exerciseLogDao().deleteByUserEmail(normalized)
        db.weightRecordDao().deleteByUserEmail(normalized)
        db.caloriePlanDao().deleteByUserEmail(normalized)
        db.userDao().deleteByEmail(normalized)
        CloudSyncManager.deleteUserCascadeAsync(prefsContext, normalized)
    }
}
