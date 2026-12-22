package com.example.auraplate.data.sync

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.data.local.room.ActivityEntity
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.CaloriePlanEntity
import com.example.auraplate.data.local.room.ExerciseLogEntity
import com.example.auraplate.data.local.room.FoodEntity
import com.example.auraplate.data.local.room.MealLogEntity
import com.example.auraplate.data.local.room.UserEntity
import com.example.auraplate.data.local.room.WeightRecordEntity
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/**
 * Bộ điều phối đồng bộ 2 chiều (Offline-first) giữa Room Database cục bộ và Firebase Realtime Database.
 * - Mọi thao tác ghi cục bộ thực thi tức thì trên Room, sau đó tự đẩy nền lên Firebase.
 * - Đồng bộ toàn bộ (syncAll) hợp nhất tài khoản, danh mục món ăn/vận động Admin, nhật ký và kế hoạch calo.
 */
object CloudSyncManager {

    private const val ROOT_NODE = "auraplate"

    data class SyncResult(
        val success: Boolean,
        val message: String,
        val usersSynced: Int = 0,
        val foodsSynced: Int = 0,
        val activitiesSynced: Int = 0,
        val logsSynced: Int = 0
    )

    fun interface SyncListener {
        fun onSyncCompleted(result: SyncResult)
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<SyncListener>()

    fun addSyncListener(listener: SyncListener) {
        listeners.add(listener)
    }

    fun removeSyncListener(listener: SyncListener) {
        listeners.remove(listener)
    }

    private fun notifyListeners(result: SyncResult) {
        mainHandler.post {
            listeners.forEach { it.onSyncCompleted(result) }
        }
    }

    private fun canAutoSync(context: Context): Boolean =
        CloudSyncConfig.isConfigured(context) && CloudSyncConfig.isAutoSyncEnabled(context)

    /** Kiểm tra kết nối trực tiếp với URL Firebase Realtime Database trước khi lưu. */
    fun testConnection(
        databaseUrl: String,
        authToken: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val normalized = CloudSyncConfig.normalizeDatabaseUrl(databaseUrl)
        if (!CloudSyncConfig.isValidFirebaseUrl(normalized)) {
            mainHandler.post {
                onResult(false, "URL không hợp lệ. Ví dụ: https://ten-du-an-default-rtdb.asia-southeast1.firebasedatabase.app")
            }
            return
        }
        executor.execute {
            val res = FirebaseRestClient.get(normalized, "$ROOT_NODE/meta", authToken.trim())
            val msg = if (res.success) {
                "Kết nối Firebase Realtime Database thành công!"
            } else {
                res.errorMessage
            }
            mainHandler.post { onResult(res.success, msg) }
        }
    }

    /**
     * Đồng bộ toàn bộ dữ liệu 2 chiều giữa máy hiện tại và Firebase Realtime Database.
     * @param force bỏ qua cờ autoSyncEnabled (dùng khi người dùng bấm Đồng bộ ngay hoặc đăng nhập).
     */
    fun syncAll(
        context: Context,
        force: Boolean = false,
        onComplete: ((SyncResult) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        if (!CloudSyncConfig.isConfigured(appContext)) {
            val res = SyncResult(false, "Chưa cấu hình URL Firebase Realtime Database")
            mainHandler.post { onComplete?.invoke(res) }
            return
        }
        if (!force && !CloudSyncConfig.isAutoSyncEnabled(appContext)) {
            val res = SyncResult(false, "Tự động đồng bộ đang tắt")
            mainHandler.post { onComplete?.invoke(res) }
            return
        }

        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)

        executor.execute {
            val result = performFullSyncBlocking(appContext, baseUrl, authToken)
            CloudSyncConfig.recordSyncResult(appContext, result.success, result.message)
            mainHandler.post {
                onComplete?.invoke(result)
            }
            notifyListeners(result)
        }
    }

    private fun performFullSyncBlocking(
        context: Context,
        baseUrl: String,
        authToken: String
    ): SyncResult {
        return try {
            val db = AuraPlateDatabase.getInstance(context)
            val rootRes = FirebaseRestClient.get(baseUrl, ROOT_NODE, authToken)
            if (!rootRes.success) {
                return SyncResult(false, rootRes.errorMessage)
            }

            val trimmed = rootRes.body.trim()
            val rootJson = if (trimmed.isEmpty() || trimmed == "null") {
                JSONObject()
            } else {
                JSONObject(trimmed)
            }

            val deletedUsersMap = parseLongMap(rootJson.optJSONObject("deleted_users"))
            val deletedLogsMap = parseLongMap(rootJson.optJSONObject("deleted_logs"))

            // 1. Reconcile Users (last-write-wins by updated_at + tombstones)
            val usersSynced = reconcileUsers(context, db, rootJson.optJSONObject("users"), deletedUsersMap, baseUrl, authToken)

            // 2. Reconcile Catalog (Foods & Activities)
            val metaJson = rootJson.optJSONObject("meta")
            val catalogInitialized = metaJson?.optBoolean("catalog_initialized", false) == true
            val (foodsSynced, activitiesSynced) = reconcileCatalog(
                db = db,
                remoteFoodsJson = rootJson.optJSONObject("foods"),
                remoteActivitiesJson = rootJson.optJSONObject("activities"),
                catalogInitialized = catalogInitialized,
                baseUrl = baseUrl,
                authToken = authToken
            )

            // 3. Reconcile Meal Logs, Exercise Logs, Weight Records & Calorie Plans
            val mealsSynced = reconcileMeals(db, rootJson.optJSONObject("meal_logs"), deletedLogsMap, baseUrl, authToken)
            val exercisesSynced = reconcileExercises(db, rootJson.optJSONObject("exercise_logs"), deletedLogsMap, baseUrl, authToken)
            val weightsSynced = reconcileWeights(db, rootJson.optJSONObject("weight_records"), baseUrl, authToken)
            reconcileCaloriePlans(db, rootJson.optJSONObject("calorie_plans"), baseUrl, authToken)

            // 4. Refresh active SharedPreferences session from updated Room User
            AppPreferences(context).refreshActiveSessionFromRoom()

            val totalLogs = mealsSynced + exercisesSynced + weightsSynced
            val summary = "Đồng bộ thành công: $usersSynced tài khoản · $foodsSynced món · $activitiesSynced vận động · $totalLogs nhật ký"
            SyncResult(
                success = true,
                message = summary,
                usersSynced = usersSynced,
                foodsSynced = foodsSynced,
                activitiesSynced = activitiesSynced,
                logsSynced = totalLogs
            )
        } catch (e: Exception) {
            SyncResult(false, "Lỗi xử lý dữ liệu đồng bộ: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    private fun reconcileUsers(
        context: Context,
        db: AuraPlateDatabase,
        remoteUsersJson: JSONObject?,
        deletedUsers: Map<String, Long>,
        baseUrl: String,
        authToken: String
    ): Int {
        val localUsersByEmail = db.userDao().getAll().associateBy { it.email.lowercase() }
        val remoteUsersByEmail = linkedMapOf<String, UserEntity>()

        if (remoteUsersJson != null) {
            val keys = remoteUsersJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = remoteUsersJson.optJSONObject(key) ?: continue
                val entity = CloudSyncSerializer.jsonToUser(obj) ?: continue
                remoteUsersByEmail[entity.email.lowercase()] = entity
            }
        }

        val toPush = JSONObject()
        val allEmails = (localUsersByEmail.keys + remoteUsersByEmail.keys).toSet()

        db.runInTransaction {
            allEmails.forEach { email ->
                val emailKey = CloudSyncConfig.encodeEmailKey(email)
                val deletedAt = deletedUsers[emailKey] ?: 0L
                val local = localUsersByEmail[email]
                val remote = remoteUsersByEmail[email]

                // If deleted remotely after local last update -> remove locally (unless default admin)
                if (remote == null && local != null && deletedAt > local.updatedAt && email != AuraPlateDatabase.DEFAULT_ADMIN_EMAIL) {
                    db.mealLogDao().deleteByUserEmail(email)
                    db.exerciseLogDao().deleteByUserEmail(email)
                    db.weightRecordDao().deleteByUserEmail(email)
                    db.caloriePlanDao().deleteByUserEmail(email)
                    db.userDao().deleteByEmail(email)
                    return@forEach
                }

                when {
                    local == null && remote != null -> {
                        db.userDao().upsert(remote)
                    }
                    local != null && remote == null -> {
                        toPush.put(emailKey, CloudSyncSerializer.userToJson(local))
                    }
                    local != null && remote != null -> {
                        if (remote.updatedAt >= local.updatedAt) {
                            db.userDao().upsert(remote)
                        } else {
                            toPush.put(emailKey, CloudSyncSerializer.userToJson(local))
                        }
                    }
                }
            }
        }

        if (toPush.length() > 0) {
            FirebaseRestClient.patch(baseUrl, "$ROOT_NODE/users", toPush.toString(), authToken)
        }
        return db.userDao().count()
    }

    private fun reconcileCatalog(
        db: AuraPlateDatabase,
        remoteFoodsJson: JSONObject?,
        remoteActivitiesJson: JSONObject?,
        catalogInitialized: Boolean,
        baseUrl: String,
        authToken: String
    ): Pair<Int, Int> {
        val hasRemoteFoods = remoteFoodsJson != null && remoteFoodsJson.length() > 0
        val hasRemoteActivities = remoteActivitiesJson != null && remoteActivitiesJson.length() > 0

        if (!catalogInitialized && !hasRemoteFoods && !hasRemoteActivities) {
            // First device connecting to empty Firebase -> seed cloud from local catalog
            val foodsObj = JSONObject()
            db.foodDao().getAll().forEach { f ->
                foodsObj.put(CloudSyncConfig.encodeNodeKey(f.id), CloudSyncSerializer.foodToJson(f))
            }
            val activitiesObj = JSONObject()
            db.activityDao().getAll().forEach { a ->
                activitiesObj.put(CloudSyncConfig.encodeNodeKey(a.id), CloudSyncSerializer.activityToJson(a))
            }
            val metaObj = JSONObject().apply {
                put("catalog_initialized", true)
                put("updated_at", System.currentTimeMillis())
            }
            FirebaseRestClient.put(baseUrl, "$ROOT_NODE/foods", foodsObj.toString(), authToken)
            FirebaseRestClient.put(baseUrl, "$ROOT_NODE/activities", activitiesObj.toString(), authToken)
            FirebaseRestClient.put(baseUrl, "$ROOT_NODE/meta", metaObj.toString(), authToken)
            return db.foodDao().count() to db.activityDao().count()
        }

        val remoteFoods = mutableListOf<FoodEntity>()
        if (remoteFoodsJson != null) {
            val keys = remoteFoodsJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = remoteFoodsJson.optJSONObject(key) ?: continue
                CloudSyncSerializer.jsonToFood(obj, key)?.let { remoteFoods.add(it) }
            }
        }

        val remoteActivities = mutableListOf<ActivityEntity>()
        if (remoteActivitiesJson != null) {
            val keys = remoteActivitiesJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = remoteActivitiesJson.optJSONObject(key) ?: continue
                CloudSyncSerializer.jsonToActivity(obj, key)?.let { remoteActivities.add(it) }
            }
        }

        db.runInTransaction {
            if (catalogInitialized || remoteFoods.isNotEmpty()) {
                db.foodDao().deleteAll()
                if (remoteFoods.isNotEmpty()) db.foodDao().upsertAll(remoteFoods)
            }
            if (catalogInitialized || remoteActivities.isNotEmpty()) {
                db.activityDao().deleteAll()
                if (remoteActivities.isNotEmpty()) db.activityDao().upsertAll(remoteActivities)
            }
        }

        return db.foodDao().count() to db.activityDao().count()
    }

    private fun reconcileMeals(
        db: AuraPlateDatabase,
        remoteMealsRoot: JSONObject?,
        deletedLogs: Map<String, Long>,
        baseUrl: String,
        authToken: String
    ): Int {
        val remoteMealsBySyncId = linkedMapOf<String, MealLogEntity>()
        if (remoteMealsRoot != null) {
            val userKeys = remoteMealsRoot.keys()
            while (userKeys.hasNext()) {
                val userKey = userKeys.next()
                val userBucket = remoteMealsRoot.optJSONObject(userKey) ?: continue
                val syncKeys = userBucket.keys()
                while (syncKeys.hasNext()) {
                    val syncKey = syncKeys.next()
                    val obj = userBucket.optJSONObject(syncKey) ?: continue
                    val entity = CloudSyncSerializer.jsonToMeal(obj, syncKey) ?: continue
                    remoteMealsBySyncId[entity.syncId] = entity
                }
            }
        }

        val localMeals = db.mealLogDao().getAll()
        val localBySyncId = localMeals.associateBy { it.syncId }
        val toPushByUser = linkedMapOf<String, JSONObject>()

        db.runInTransaction {
            // Apply deletions recorded on other devices
            deletedLogs.keys.forEach { deletedSyncId ->
                if (localBySyncId.containsKey(deletedSyncId)) {
                    db.mealLogDao().deleteBySyncId(deletedSyncId)
                }
            }

            // Pull missing remote meals
            remoteMealsBySyncId.forEach { (syncId, remoteMeal) ->
                if (!deletedLogs.containsKey(syncId) && !localBySyncId.containsKey(syncId)) {
                    db.mealLogDao().insert(remoteMeal)
                }
            }

            // Collect local meals missing on remote
            localMeals.forEach { localMeal ->
                if (!deletedLogs.containsKey(localMeal.syncId) && !remoteMealsBySyncId.containsKey(localMeal.syncId)) {
                    val userKey = CloudSyncConfig.encodeEmailKey(localMeal.userEmail)
                    val bucket = toPushByUser.getOrPut(userKey) { JSONObject() }
                    bucket.put(CloudSyncConfig.encodeNodeKey(localMeal.syncId), CloudSyncSerializer.mealToJson(localMeal))
                }
            }
        }

        toPushByUser.forEach { (userKey, bucket) ->
            FirebaseRestClient.patch(baseUrl, "$ROOT_NODE/meal_logs/$userKey", bucket.toString(), authToken)
        }
        return db.mealLogDao().count()
    }

    private fun reconcileExercises(
        db: AuraPlateDatabase,
        remoteExercisesRoot: JSONObject?,
        deletedLogs: Map<String, Long>,
        baseUrl: String,
        authToken: String
    ): Int {
        val remoteBySyncId = linkedMapOf<String, ExerciseLogEntity>()
        if (remoteExercisesRoot != null) {
            val userKeys = remoteExercisesRoot.keys()
            while (userKeys.hasNext()) {
                val userKey = userKeys.next()
                val userBucket = remoteExercisesRoot.optJSONObject(userKey) ?: continue
                val syncKeys = userBucket.keys()
                while (syncKeys.hasNext()) {
                    val syncKey = syncKeys.next()
                    val obj = userBucket.optJSONObject(syncKey) ?: continue
                    val entity = CloudSyncSerializer.jsonToExercise(obj, syncKey) ?: continue
                    remoteBySyncId[entity.syncId] = entity
                }
            }
        }

        val localList = db.exerciseLogDao().getAll()
        val localBySyncId = localList.associateBy { it.syncId }
        val toPushByUser = linkedMapOf<String, JSONObject>()

        db.runInTransaction {
            deletedLogs.keys.forEach { deletedSyncId ->
                if (localBySyncId.containsKey(deletedSyncId)) {
                    db.exerciseLogDao().deleteBySyncId(deletedSyncId)
                }
            }

            remoteBySyncId.forEach { (syncId, remoteEx) ->
                if (!deletedLogs.containsKey(syncId) && !localBySyncId.containsKey(syncId)) {
                    db.exerciseLogDao().insert(remoteEx)
                }
            }

            localList.forEach { localEx ->
                if (!deletedLogs.containsKey(localEx.syncId) && !remoteBySyncId.containsKey(localEx.syncId)) {
                    val userKey = CloudSyncConfig.encodeEmailKey(localEx.userEmail)
                    val bucket = toPushByUser.getOrPut(userKey) { JSONObject() }
                    bucket.put(CloudSyncConfig.encodeNodeKey(localEx.syncId), CloudSyncSerializer.exerciseToJson(localEx))
                }
            }
        }

        toPushByUser.forEach { (userKey, bucket) ->
            FirebaseRestClient.patch(baseUrl, "$ROOT_NODE/exercise_logs/$userKey", bucket.toString(), authToken)
        }
        return db.exerciseLogDao().count()
    }

    private fun reconcileWeights(
        db: AuraPlateDatabase,
        remoteWeightsRoot: JSONObject?,
        baseUrl: String,
        authToken: String
    ): Int {
        val remoteBySyncId = linkedMapOf<String, WeightRecordEntity>()
        if (remoteWeightsRoot != null) {
            val userKeys = remoteWeightsRoot.keys()
            while (userKeys.hasNext()) {
                val userKey = userKeys.next()
                val userBucket = remoteWeightsRoot.optJSONObject(userKey) ?: continue
                val syncKeys = userBucket.keys()
                while (syncKeys.hasNext()) {
                    val syncKey = syncKeys.next()
                    val obj = userBucket.optJSONObject(syncKey) ?: continue
                    val entity = CloudSyncSerializer.jsonToWeight(obj, syncKey) ?: continue
                    remoteBySyncId[entity.syncId] = entity
                }
            }
        }

        val localList = db.weightRecordDao().getAll()
        val localBySyncId = localList.associateBy { it.syncId }
        val toPushByUser = linkedMapOf<String, JSONObject>()

        db.runInTransaction {
            remoteBySyncId.forEach { (syncId, remoteRec) ->
                if (!localBySyncId.containsKey(syncId)) {
                    db.weightRecordDao().insert(remoteRec)
                }
            }

            localList.forEach { localRec ->
                if (!remoteBySyncId.containsKey(localRec.syncId)) {
                    val userKey = CloudSyncConfig.encodeEmailKey(localRec.userEmail)
                    val bucket = toPushByUser.getOrPut(userKey) { JSONObject() }
                    bucket.put(CloudSyncConfig.encodeNodeKey(localRec.syncId), CloudSyncSerializer.weightToJson(localRec))
                }
            }
        }

        toPushByUser.forEach { (userKey, bucket) ->
            FirebaseRestClient.patch(baseUrl, "$ROOT_NODE/weight_records/$userKey", bucket.toString(), authToken)
        }
        return db.weightRecordDao().count()
    }

    private fun reconcileCaloriePlans(
        db: AuraPlateDatabase,
        remotePlansRoot: JSONObject?,
        baseUrl: String,
        authToken: String
    ) {
        val remotePlansByEmail = linkedMapOf<String, CaloriePlanEntity>()
        if (remotePlansRoot != null) {
            val keys = remotePlansRoot.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = remotePlansRoot.optJSONObject(key) ?: continue
                val plan = CloudSyncSerializer.jsonToPlan(obj, key) ?: continue
                remotePlansByEmail[plan.userEmail.lowercase()] = plan
            }
        }

        val toPush = JSONObject()
        val users = db.userDao().getAll()
        db.runInTransaction {
            users.forEach { user ->
                val email = user.email.lowercase()
                val localLatest = db.caloriePlanDao().getLatestForEmail(email)
                val remoteLatest = remotePlansByEmail[email]
                when {
                    localLatest == null && remoteLatest != null -> {
                        db.caloriePlanDao().insert(remoteLatest)
                    }
                    localLatest != null && remoteLatest == null -> {
                        toPush.put(CloudSyncConfig.encodeEmailKey(email), CloudSyncSerializer.planToJson(localLatest))
                    }
                    localLatest != null && remoteLatest != null && localLatest.syncId != remoteLatest.syncId -> {
                        if (db.caloriePlanDao().getBySyncId(remoteLatest.syncId) == null) {
                            db.caloriePlanDao().insert(remoteLatest)
                        }
                    }
                }
            }
        }
        if (toPush.length() > 0) {
            FirebaseRestClient.patch(baseUrl, "$ROOT_NODE/calorie_plans", toPush.toString(), authToken)
        }
    }

    private fun parseLongMap(obj: JSONObject?): Map<String, Long> {
        if (obj == null) return emptyMap()
        val map = linkedMapOf<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = obj.optLong(key, 0L)
        }
        return map
    }

    // ==================== Incremental Instant Background Push Helpers ====================

    fun pushUserAsync(context: Context, email: String) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext) || email.isBlank()) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        executor.execute {
            val user = AuraPlateDatabase.getInstance(appContext).userDao().getByEmail(email.trim().lowercase()) ?: return@execute
            val key = CloudSyncConfig.encodeEmailKey(user.email)
            val res = FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/users/$key",
                CloudSyncSerializer.userToJson(user).toString(),
                authToken
            )
            if (res.success) {
                FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/deleted_users/$key", authToken)
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ tài khoản ${user.email}")
            }
        }
    }

    fun deleteUserCascadeAsync(context: Context, email: String) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext) || email.isBlank()) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val key = CloudSyncConfig.encodeEmailKey(email)
        executor.execute {
            FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/users/$key", authToken)
            FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/meal_logs/$key", authToken)
            FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/exercise_logs/$key", authToken)
            FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/weight_records/$key", authToken)
            FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/calorie_plans/$key", authToken)
            FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/deleted_users/$key",
                System.currentTimeMillis().toString(),
                authToken
            )
            CloudSyncConfig.recordSyncResult(appContext, true, "Đã xóa đồng bộ tài khoản $email")
        }
    }

    fun pushCaloriePlanAsync(context: Context, email: String) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext) || email.isBlank()) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        executor.execute {
            val plan = AuraPlateDatabase.getInstance(appContext).caloriePlanDao()
                .getLatestForEmail(email.trim().lowercase()) ?: return@execute
            val key = CloudSyncConfig.encodeEmailKey(email)
            FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/calorie_plans/$key",
                CloudSyncSerializer.planToJson(plan).toString(),
                authToken
            )
        }
    }

    fun pushMealLogAsync(context: Context, meal: MealLogEntity) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val userKey = CloudSyncConfig.encodeEmailKey(meal.userEmail)
        val logKey = CloudSyncConfig.encodeNodeKey(meal.syncId)
        executor.execute {
            val res = FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/meal_logs/$userKey/$logKey",
                CloudSyncSerializer.mealToJson(meal).toString(),
                authToken
            )
            if (res.success) {
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ bữa ăn")
            }
        }
    }

    fun deleteMealLogAsync(context: Context, userEmail: String, syncId: String) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext) || syncId.isBlank()) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val userKey = CloudSyncConfig.encodeEmailKey(userEmail)
        val logKey = CloudSyncConfig.encodeNodeKey(syncId)
        executor.execute {
            FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/meal_logs/$userKey/$logKey", authToken)
            FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/deleted_logs/$logKey",
                System.currentTimeMillis().toString(),
                authToken
            )
        }
    }

    fun pushExerciseLogAsync(context: Context, ex: ExerciseLogEntity) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val userKey = CloudSyncConfig.encodeEmailKey(ex.userEmail)
        val logKey = CloudSyncConfig.encodeNodeKey(ex.syncId)
        executor.execute {
            val res = FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/exercise_logs/$userKey/$logKey",
                CloudSyncSerializer.exerciseToJson(ex).toString(),
                authToken
            )
            if (res.success) {
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ buổi tập")
            }
        }
    }

    fun deleteExerciseLogAsync(context: Context, userEmail: String, syncId: String) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext) || syncId.isBlank()) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val userKey = CloudSyncConfig.encodeEmailKey(userEmail)
        val logKey = CloudSyncConfig.encodeNodeKey(syncId)
        executor.execute {
            FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/exercise_logs/$userKey/$logKey", authToken)
            FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/deleted_logs/$logKey",
                System.currentTimeMillis().toString(),
                authToken
            )
        }
    }

    fun pushWeightRecordAsync(context: Context, record: WeightRecordEntity) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val userKey = CloudSyncConfig.encodeEmailKey(record.userEmail)
        val logKey = CloudSyncConfig.encodeNodeKey(record.syncId)
        executor.execute {
            val res = FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/weight_records/$userKey/$logKey",
                CloudSyncSerializer.weightToJson(record).toString(),
                authToken
            )
            if (res.success) {
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ cân nặng")
            }
        }
    }

    fun pushFoodAsync(context: Context, food: FoodEntity) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val key = CloudSyncConfig.encodeNodeKey(food.id)
        executor.execute {
            val res = FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/foods/$key",
                CloudSyncSerializer.foodToJson(food).toString(),
                authToken
            )
            if (res.success) {
                markCatalogInitialized(baseUrl, authToken)
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ món ăn ${food.name}")
            }
        }
    }

    fun deleteFoodAsync(context: Context, foodId: String) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val key = CloudSyncConfig.encodeNodeKey(foodId)
        executor.execute {
            val res = FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/foods/$key", authToken)
            if (res.success) {
                markCatalogInitialized(baseUrl, authToken)
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ xóa món ăn")
            }
        }
    }

    fun pushActivityAsync(context: Context, activity: ActivityEntity) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val key = CloudSyncConfig.encodeNodeKey(activity.id)
        executor.execute {
            val res = FirebaseRestClient.put(
                baseUrl,
                "$ROOT_NODE/activities/$key",
                CloudSyncSerializer.activityToJson(activity).toString(),
                authToken
            )
            if (res.success) {
                markCatalogInitialized(baseUrl, authToken)
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ hoạt động ${activity.name}")
            }
        }
    }

    fun deleteActivityAsync(context: Context, activityId: String) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        val key = CloudSyncConfig.encodeNodeKey(activityId)
        executor.execute {
            val res = FirebaseRestClient.delete(baseUrl, "$ROOT_NODE/activities/$key", authToken)
            if (res.success) {
                markCatalogInitialized(baseUrl, authToken)
                CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ xóa hoạt động")
            }
        }
    }

    fun pushFullCatalogAsync(context: Context) {
        val appContext = context.applicationContext
        if (!canAutoSync(appContext)) return
        val baseUrl = CloudSyncConfig.getDatabaseUrl(appContext)
        val authToken = CloudSyncConfig.getAuthToken(appContext)
        executor.execute {
            val db = AuraPlateDatabase.getInstance(appContext)
            val foodsObj = JSONObject()
            db.foodDao().getAll().forEach { f ->
                foodsObj.put(CloudSyncConfig.encodeNodeKey(f.id), CloudSyncSerializer.foodToJson(f))
            }
            val activitiesObj = JSONObject()
            db.activityDao().getAll().forEach { a ->
                activitiesObj.put(CloudSyncConfig.encodeNodeKey(a.id), CloudSyncSerializer.activityToJson(a))
            }
            FirebaseRestClient.put(baseUrl, "$ROOT_NODE/foods", foodsObj.toString(), authToken)
            FirebaseRestClient.put(baseUrl, "$ROOT_NODE/activities", activitiesObj.toString(), authToken)
            markCatalogInitialized(baseUrl, authToken)
            CloudSyncConfig.recordSyncResult(appContext, true, "Đã đồng bộ toàn bộ danh mục chuẩn")
        }
    }

    private fun markCatalogInitialized(baseUrl: String, authToken: String) {
        val meta = JSONObject().apply {
            put("catalog_initialized", true)
            put("updated_at", System.currentTimeMillis())
        }
        FirebaseRestClient.patch(baseUrl, "$ROOT_NODE/meta", meta.toString(), authToken)
    }
}
