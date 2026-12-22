package com.example.auraplate.ui.admin

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.auraplate.MainActivity
import com.example.auraplate.R
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.UserEntity
import com.example.auraplate.data.sync.CloudSyncConfig
import com.example.auraplate.data.sync.CloudSyncManager
import com.example.auraplate.databinding.FragmentAdminDashboardBinding
import com.example.auraplate.ui.auth.LoginActivity
import com.example.auraplate.ui.dialog.CloudSyncDialog
import com.example.auraplate.ui.linh.LinhDataStore
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class AdminDashboardFragment : Fragment() {

    private var _binding: FragmentAdminDashboardBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPreferences
    private lateinit var db: AuraPlateDatabase

    private data class RecentLogItem(
        val id: Long,
        val syncId: String,
        val userEmail: String,
        val isMeal: Boolean,
        val title: String,
        val subtitle: String,
        val kcalText: String,
        val createdAt: Long
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminDashboardBinding.inflate(inflater, container, false)
        prefs = AppPreferences(requireContext())
        db = AuraPlateDatabase.getInstance(requireContext())

        setupActions()
        loadDashboardData()
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        loadDashboardData()
    }

    private fun setupActions() {
        binding.cardKpiUsers.setOnClickListener {
            (activity as? AdminMainActivity)?.selectTab(1)
        }
        binding.cardKpiFoods.setOnClickListener {
            (activity as? AdminMainActivity)?.selectTab(2)
        }
        binding.cardKpiActivities.setOnClickListener {
            (activity as? AdminMainActivity)?.selectTab(3)
        }

        binding.btnSwitchToUserApp.setOnClickListener {
            val intent = Intent(requireContext(), MainActivity::class.java)
            startActivity(intent)
        }

        binding.btnAdminChangePassword.setOnClickListener {
            showChangeAdminPasswordDialog()
        }

        binding.btnAdminLogout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Đăng xuất Quản trị")
                .setMessage("Bạn muốn đăng xuất khỏi tài khoản quản trị AuraPlate?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất") { _, _ ->
                    prefs.logout()
                    Toast.makeText(requireContext(), "Đã đăng xuất khỏi chế độ Quản trị", Toast.LENGTH_SHORT).show()
                    val intent = Intent(requireContext(), LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                }
                .show()
        }

        binding.btnAdminCloudConfig.setOnClickListener {
            CloudSyncDialog.show(requireContext()) {
                loadDashboardData()
            }
        }

        binding.btnAdminCloudSyncNow.setOnClickListener {
            val ctx = requireContext()
            if (!CloudSyncConfig.isConfigured(ctx)) {
                CloudSyncDialog.show(ctx) {
                    loadDashboardData()
                }
                return@setOnClickListener
            }
            binding.btnAdminCloudSyncNow.isEnabled = false
            binding.btnAdminCloudSyncNow.text = "Đang đồng bộ..."
            CloudSyncManager.syncAll(ctx, force = true) { result ->
                if (_binding == null) return@syncAll
                binding.btnAdminCloudSyncNow.isEnabled = true
                binding.btnAdminCloudSyncNow.text = "Đồng bộ ngay"
                Toast.makeText(ctx, result.message, Toast.LENGTH_LONG).show()
                loadDashboardData()
            }
        }

        binding.btnRestoreDefaultCatalog.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Khôi phục danh mục mặc định")
                .setMessage("Hệ thống sẽ nạp lại 36 món ăn và 15 hoạt động chuẩn (giữ nguyên các mục bạn tự thêm mới). Tiếp tục?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Khôi phục") { _, _ ->
                    AuraPlateDatabase.restoreDefaultCatalog(requireContext())
                    CloudSyncManager.pushFullCatalogAsync(requireContext())
                    Toast.makeText(requireContext(), "Đã khôi phục danh mục chuẩn thành công", Toast.LENGTH_SHORT).show()
                    loadDashboardData()
                }
                .show()
        }
    }

    private fun loadDashboardData() {
        if (_binding == null) return

        val adminUser = prefs.getUser()
        binding.tvAdminGreeting.text = adminUser.name.ifBlank { "Quản trị viên AuraPlate" }
        binding.tvAdminEmail.text = adminUser.email.ifBlank { AuraPlateDatabase.DEFAULT_ADMIN_EMAIL }

        // KPI 1: Users
        val allUsers = db.userDao().getAll()
        val adminCount = db.userDao().countByRole(UserEntity.ROLE_ADMIN)
        val lockedCount = db.userDao().countLocked()
        binding.tvKpiUsersCount.text = allUsers.size.toString()
        binding.tvKpiUsersSub.text = "$adminCount quản trị · $lockedCount khóa"

        // KPI 2: Foods
        val foodCount = db.foodDao().count()
        val popularFoodCount = db.foodDao().countPopular()
        binding.tvKpiFoodsCount.text = foodCount.toString()
        binding.tvKpiFoodsSub.text = "$popularFoodCount món phổ biến"

        // KPI 3: Activities
        val activityCount = db.activityDao().count()
        val primaryCount = db.activityDao().countPrimary()
        val extraCount = (activityCount - primaryCount).coerceAtLeast(0)
        binding.tvKpiActivitiesCount.text = activityCount.toString()
        binding.tvKpiActivitiesSub.text = "$primaryCount chính · $extraCount mở rộng"

        // KPI 4: Logs
        val mealCount = db.mealLogDao().count()
        val exerciseCount = db.exerciseLogDao().count()
        val weightCount = db.weightRecordDao().count()
        binding.tvKpiLogsCount.text = (mealCount + exerciseCount + weightCount).toString()
        binding.tvKpiLogsSub.text = "$mealCount bữa · $exerciseCount tập · $weightCount cân"

        // Goal distribution
        val totalUsers = allUsers.size.coerceAtLeast(1)
        val loseCount = allUsers.count { it.goalType.trim() == "Giảm cân" }
        val gainCount = allUsers.count { it.goalType.trim() == "Tăng cân" }
        val maintainCount = allUsers.size - loseCount - gainCount

        val losePct = (loseCount * 100) / totalUsers
        val maintainPct = (maintainCount * 100) / totalUsers
        val gainPct = (gainCount * 100) / totalUsers

        binding.tvGoalLoseStat.text = "$loseCount ($losePct%)"
        binding.pbGoalLose.progress = losePct
        binding.tvGoalMaintainStat.text = "$maintainCount ($maintainPct%)"
        binding.pbGoalMaintain.progress = maintainPct
        binding.tvGoalGainStat.text = "$gainCount ($gainPct%)"
        binding.pbGoalGain.progress = gainPct

        renderTopStats()
        renderRecentLogs()
        renderCloudSyncCard()
    }

    private fun renderCloudSyncCard() {
        val ctx = requireContext()
        val configured = CloudSyncConfig.isConfigured(ctx)
        if (configured) {
            binding.tvAdminCloudBadge.text = "Đã kết nối"
            binding.tvAdminCloudBadge.setBackgroundResource(R.drawable.bg_pill_badge)
            binding.tvAdminCloudBadge.setTextColor(ContextCompat.getColor(ctx, R.color.primary_green))
            val lastTime = CloudSyncConfig.formatLastSyncTime(CloudSyncConfig.getLastSyncTime(ctx))
            val lastMsg = CloudSyncConfig.getLastSyncMessage(ctx)
            val urlHost = CloudSyncConfig.getDatabaseUrl(ctx).removePrefix("https://")
            binding.tvAdminCloudInfo.text = buildString {
                append("Firebase: $urlHost\n")
                append("Đồng bộ gần nhất: $lastTime")
                if (lastMsg.isNotBlank()) append("\n$lastMsg")
            }
        } else {
            binding.tvAdminCloudBadge.text = "Chưa cấu hình"
            binding.tvAdminCloudBadge.setBackgroundResource(R.drawable.bg_pill_badge_orange)
            binding.tvAdminCloudBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange))
            binding.tvAdminCloudInfo.text =
                "Chưa kết nối Firebase Realtime Database. Bấm \"Cấu hình Firebase\" và dán URL để đồng bộ dữ liệu giữa tất cả máy."
        }
    }

    private fun renderTopStats() {
        val container = binding.layoutTopStatsContainer
        container.removeAllViews()
        val ctx = requireContext()
        val dp = resources.displayMetrics.density

        val topFoods = db.mealLogDao().getTopFoods(3)
        val topActivities = db.exerciseLogDao().getTopActivities(3)

        if (topFoods.isEmpty() && topActivities.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "Chưa có nhật ký ăn uống hoặc vận động nào từ người dùng."
                textSize = 13f
                setTextColor(Color.parseColor("#738779"))
                setPadding(0, (6 * dp).toInt(), 0, (4 * dp).toInt())
            })
            return
        }

        if (topFoods.isNotEmpty()) {
            container.addView(sectionLabel("Món ăn ghi nhận nhiều nhất"))
            topFoods.forEachIndexed { idx, row ->
                container.addView(
                    statRow(
                        rank = "#${idx + 1}",
                        title = row.label,
                        detail = "${row.totalCount} khẩu phần · ${LinhDataStore.formatKcalNumber(row.totalKcal)} kcal",
                        accentHex = "#267D4C"
                    )
                )
            }
        }

        if (topActivities.isNotEmpty()) {
            container.addView(sectionLabel("Hoạt động tập luyện phổ biến").apply {
                setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
            })
            topActivities.forEachIndexed { idx, row ->
                container.addView(
                    statRow(
                        rank = "#${idx + 1}",
                        title = row.label,
                        detail = "${row.totalCount} buổi · ${LinhDataStore.formatKcalNumber(row.totalKcal)} kcal đốt",
                        accentHex = "#1685ED"
                    )
                )
            }
        }
    }

    private fun renderRecentLogs() {
        val container = binding.layoutRecentLogsContainer
        container.removeAllViews()
        val ctx = requireContext()
        val dp = resources.displayMetrics.density

        val recentMeals = db.mealLogDao().getRecent(8).map { m ->
            RecentLogItem(
                id = m.id,
                syncId = m.syncId,
                userEmail = m.userEmail,
                isMeal = true,
                title = "🍽️ ${m.foodName} (x${m.quantity})",
                subtitle = "${m.userEmail.ifBlank { "Ẩn danh" }} · Bữa ${m.mealType} · ${LinhDataStore.showDate(m.date)}",
                kcalText = "+${m.kcal} kcal",
                createdAt = m.createdAt
            )
        }
        val recentExercises = db.exerciseLogDao().getRecent(8).map { e ->
            RecentLogItem(
                id = e.id,
                syncId = e.syncId,
                userEmail = e.userEmail,
                isMeal = false,
                title = "🏃 ${e.activityName} (${e.minutes} phút)",
                subtitle = "${e.userEmail.ifBlank { "Ẩn danh" }} · ${e.intensity} · ${LinhDataStore.showDate(e.date)}",
                kcalText = "-${e.kcal} kcal",
                createdAt = e.createdAt
            )
        }

        val combined = (recentMeals + recentExercises)
            .sortedByDescending { it.createdAt }
            .take(10)

        if (combined.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "Chưa có hoạt động gần đây trong hệ thống."
                textSize = 13f
                setTextColor(Color.parseColor("#738779"))
                setPadding(0, (6 * dp).toInt(), 0, (4 * dp).toInt())
            })
            return
        }

        combined.forEach { item ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_fgm_card)
                val pad = (10 * dp).toInt()
                setPadding(pad, pad, pad, pad)
            }

            val info = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
            }
            info.addView(TextView(ctx).apply {
                text = item.title
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#1F3D2E"))
            })
            info.addView(TextView(ctx).apply {
                text = item.subtitle
                textSize = 11.5f
                setTextColor(Color.parseColor("#738779"))
            })
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            row.addView(TextView(ctx).apply {
                text = item.kcalText
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor(if (item.isMeal) "#267D4C" else "#F4A825"))
                setPadding((6 * dp).toInt(), 0, (8 * dp).toInt(), 0)
            })

            val deleteBtn = ImageButton(ctx).apply {
                setImageResource(R.drawable.ic_delete)
                setColorFilter(Color.parseColor("#F43F5E"))
                setBackgroundResource(R.drawable.bg_circle_button)
                backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#FCE4EB"))
                val p = (6 * dp).toInt()
                setPadding(p, p, p, p)
                contentDescription = "Xóa bản ghi"
                setOnClickListener { confirmDeleteLog(item) }
            }
            val btnSize = (32 * dp).toInt()
            row.addView(deleteBtn, LinearLayout.LayoutParams(btnSize, btnSize))

            container.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
            )
        }
    }

    private fun confirmDeleteLog(item: RecentLogItem) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Xóa bản ghi nhật ký")
            .setMessage("Bạn có chắc muốn xóa \"${item.title}\" khỏi cơ sở dữ liệu?")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                if (item.isMeal) {
                    db.mealLogDao().deleteById(item.id)
                    CloudSyncManager.deleteMealLogAsync(requireContext(), item.userEmail, item.syncId)
                } else {
                    db.exerciseLogDao().deleteById(item.id)
                    CloudSyncManager.deleteExerciseLogAsync(requireContext(), item.userEmail, item.syncId)
                }
                Toast.makeText(requireContext(), "Đã xóa bản ghi nhật ký", Toast.LENGTH_SHORT).show()
                loadDashboardData()
            }
            .show()
    }

    private fun showChangeAdminPasswordDialog() {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * dp).toInt()
            setPadding(pad, (12 * dp).toInt(), pad, (4 * dp).toInt())
        }
        val edtNewPass = EditText(ctx).apply {
            hint = "Mật khẩu mới (tối thiểu 8 ký tự)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setBackgroundResource(R.drawable.bg_login_field)
            val p = (12 * dp).toInt()
            setPadding(p, p, p, p)
        }
        val edtConfirmPass = EditText(ctx).apply {
            hint = "Xác nhận mật khẩu mới"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setBackgroundResource(R.drawable.bg_login_field)
            val p = (12 * dp).toInt()
            setPadding(p, p, p, p)
        }
        container.addView(edtNewPass)
        container.addView(
            edtConfirmPass,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * dp).toInt() }
        )

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Đổi mật khẩu Quản trị")
            .setView(container)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu mật khẩu", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val p1 = edtNewPass.text.toString().trim()
                val p2 = edtConfirmPass.text.toString().trim()
                if (p1.length < 8) {
                    edtNewPass.error = "Mật khẩu phải từ 8 ký tự trở lên"
                    return@setOnClickListener
                }
                if (p1 != p2) {
                    edtConfirmPass.error = "Mật khẩu xác nhận không khớp"
                    return@setOnClickListener
                }
                val activeEmail = prefs.activeUserEmail()
                prefs.resetPasswordForEmail(activeEmail, p1)
                Toast.makeText(ctx, "Đã cập nhật mật khẩu quản trị", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun sectionLabel(text: String): TextView {
        val dp = resources.displayMetrics.density
        return TextView(requireContext()).apply {
            this.text = text
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#738779"))
            setPadding(0, (2 * dp).toInt(), 0, (4 * dp).toInt())
        }
    }

    private fun statRow(rank: String, title: String, detail: String, accentHex: String): View {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (5 * dp).toInt(), 0, (5 * dp).toInt())
        }
        row.addView(TextView(ctx).apply {
            text = rank
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor(accentHex))
            width = (28 * dp).toInt()
        })
        row.addView(TextView(ctx).apply {
            text = title
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F3D2E"))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(ctx).apply {
            text = detail
            textSize = 12f
            setTextColor(Color.parseColor("#738779"))
        })
        return row
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
