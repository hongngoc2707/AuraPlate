package com.example.auraplate.ui.admin

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.auraplate.R
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.UserEntity
import com.example.auraplate.data.sync.CloudSyncManager
import com.example.auraplate.databinding.DialogAdminUserDetailBinding
import com.example.auraplate.databinding.DialogAdminUserFormBinding
import com.example.auraplate.databinding.FragmentAdminUsersBinding
import com.example.auraplate.utils.BmiCalculator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

class AdminUsersFragment : Fragment() {

    private var _binding: FragmentAdminUsersBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPreferences
    private lateinit var db: AuraPlateDatabase
    private lateinit var adapter: AdminUserAdapter

    private val filterOptions = listOf("Tất cả", "Người dùng", "Quản trị", "Đang khóa")
    private var selectedFilter = "Tất cả"
    private var currentQuery = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminUsersBinding.inflate(inflater, container, false)
        prefs = AppPreferences(requireContext())
        db = AuraPlateDatabase.getInstance(requireContext())

        adapter = AdminUserAdapter(prefs.activeUserEmail()) { summary ->
            showUserDetailDialog(summary)
        }
        binding.rvAdminUsers.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAdminUsers.adapter = adapter

        binding.edtAdminSearchUsers.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentQuery = s?.toString().orEmpty()
                refreshList()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.fabAddUser.setOnClickListener { showCreateUserDialog() }

        renderFilterChips()
        refreshList()
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun renderFilterChips() {
        val container = binding.layoutUserFilterChips
        container.removeAllViews()
        val dp = resources.displayMetrics.density
        val padH = (13 * dp).toInt()
        val padV = (7 * dp).toInt()
        val marginEnd = (8 * dp).toInt()

        filterOptions.forEach { option ->
            val selected = option == selectedFilter
            val chip = TextView(requireContext()).apply {
                text = option
                textSize = 12.5f
                setPadding(padH, padV, padH, padV)
                setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#267D4C"))
                setBackgroundResource(if (selected) R.drawable.bg_fgm_button else R.drawable.bg_fgm_card)
                setOnClickListener {
                    if (selectedFilter != option) {
                        selectedFilter = option
                        renderFilterChips()
                        refreshList()
                    }
                }
            }
            container.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = marginEnd }
            )
        }
    }

    private fun refreshList() {
        if (_binding == null) return
        val allUsers = db.userDao().getAll()
        val q = AuraPlateDatabase.normalizeSearch(currentQuery)

        val filtered = allUsers.filter { user ->
            val matchesFilter = when (selectedFilter) {
                "Người dùng" -> user.role == UserEntity.ROLE_USER
                "Quản trị" -> user.role == UserEntity.ROLE_ADMIN
                "Đang khóa" -> user.isLocked
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                AuraPlateDatabase.normalizeSearch(user.fullName).contains(q) ||
                AuraPlateDatabase.normalizeSearch(user.email).contains(q)
            matchesFilter && matchesQuery
        }.map { user ->
            AdminUserSummary(
                user = user,
                mealCount = db.mealLogDao().countForUser(user.email),
                exerciseCount = db.exerciseLogDao().countForUser(user.email),
                weightCount = db.weightRecordDao().countForUser(user.email)
            )
        }

        binding.tvAdminUsersBadge.text = "${filtered.size}/${allUsers.size} tài khoản"
        adapter.submitList(filtered)
        binding.tvAdminUsersEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.rvAdminUsers.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showUserDetailDialog(summary: AdminUserSummary) {
        val ctx = requireContext()
        val user = summary.user
        val isSelf = user.email.equals(prefs.activeUserEmail(), ignoreCase = true)
        val isAdmin = user.role == UserEntity.ROLE_ADMIN

        val dialogBinding = DialogAdminUserDetailBinding.inflate(layoutInflater)
        dialogBinding.tvDetailUserName.text = user.fullName
        dialogBinding.tvDetailUserEmail.text = user.email

        val bmiText = if (user.heightCm > 0f && user.currentWeightKg > 0f) {
            String.format(Locale.US, "%.1f", BmiCalculator.calculateBmi(user.currentWeightKg, user.heightCm))
        } else {
            "--"
        }
        val statusText = if (user.isLocked) "Đang bị khóa" else "Hoạt động"
        val roleText = if (isAdmin) "Quản trị viên (ADMIN)" else "Người dùng (USER)"
        val profileText = if (user.profileConfirmed) {
            "${user.gender}, ${user.age} tuổi · ${user.heightCm} cm · ${user.currentWeightKg} kg (BMI $bmiText)"
        } else {
            "Chưa hoàn tất hồ sơ sức khỏe"
        }

        dialogBinding.tvDetailUserMetrics.text = buildString {
            appendLine("Vai trò: $roleText")
            appendLine("Trạng thái: $statusText")
            appendLine("Hồ sơ: $profileText")
            appendLine("Mục tiêu: ${user.goalType} (Mục tiêu ${user.targetWeightKg} kg)")
            appendLine("Mức vận động: ${user.activityLevel}")
            append("Dữ liệu: ${summary.mealCount} bữa ăn · ${summary.exerciseCount} buổi tập · ${summary.weightCount} bản ghi cân nặng")
        }

        dialogBinding.btnDetailToggleRole.text = if (isAdmin) {
            "Chuyển về Người dùng thường"
        } else {
            "Nâng quyền lên Quản trị viên"
        }
        dialogBinding.btnDetailToggleLock.text = if (user.isLocked) {
            "Mở khóa tài khoản"
        } else {
            "Khóa tài khoản"
        }

        if (isSelf) {
            dialogBinding.btnDetailToggleRole.isEnabled = false
            dialogBinding.btnDetailToggleLock.isEnabled = false
            dialogBinding.btnDetailDeleteUser.isEnabled = false
            dialogBinding.btnDetailToggleRole.alpha = 0.45f
            dialogBinding.btnDetailToggleLock.alpha = 0.45f
            dialogBinding.btnDetailDeleteUser.alpha = 0.45f
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setView(dialogBinding.root)
            .setPositiveButton("Đóng", null)
            .create()

        dialogBinding.btnDetailToggleRole.setOnClickListener {
            val nextRole = if (isAdmin) UserEntity.ROLE_USER else UserEntity.ROLE_ADMIN
            db.userDao().updateRole(user.email, nextRole)
            CloudSyncManager.pushUserAsync(ctx, user.email)
            val msg = if (nextRole == UserEntity.ROLE_ADMIN) {
                "Đã cấp quyền Quản trị viên cho ${user.fullName}"
            } else {
                "Đã chuyển ${user.fullName} về tài khoản Người dùng"
            }
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            refreshList()
        }

        dialogBinding.btnDetailToggleLock.setOnClickListener {
            val nextLock = !user.isLocked
            db.userDao().updateLocked(user.email, nextLock)
            CloudSyncManager.pushUserAsync(ctx, user.email)
            val msg = if (nextLock) "Đã khóa tài khoản ${user.email}" else "Đã mở khóa tài khoản ${user.email}"
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            refreshList()
        }

        dialogBinding.btnDetailResetPassword.setOnClickListener {
            dialog.dismiss()
            showResetPasswordDialog(user)
        }

        dialogBinding.btnDetailDeleteUser.setOnClickListener {
            dialog.dismiss()
            MaterialAlertDialogBuilder(ctx)
                .setTitle("Xóa tài khoản")
                .setMessage("Xóa vĩnh viễn tài khoản ${user.email} cùng toàn bộ nhật ký bữa ăn, vận động và cân nặng của người này?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa vĩnh viễn") { _, _ ->
                    prefs.deleteUserCascade(user.email)
                    Toast.makeText(ctx, "Đã xóa tài khoản ${user.email}", Toast.LENGTH_SHORT).show()
                    refreshList()
                }
                .show()
        }

        dialog.show()
    }

    private fun showResetPasswordDialog(user: UserEntity) {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * dp).toInt()
            setPadding(pad, (12 * dp).toInt(), pad, (4 * dp).toInt())
        }
        val edtPassword = EditText(ctx).apply {
            hint = "Nhập mật khẩu mới (>= 8 ký tự)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setBackgroundResource(R.drawable.bg_login_field)
            val p = (12 * dp).toInt()
            setPadding(p, p, p, p)
        }
        container.addView(edtPassword)

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Đặt lại mật khẩu cho ${user.fullName}")
            .setView(container)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Cập nhật", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pwd = edtPassword.text.toString().trim()
                if (pwd.length < 8) {
                    edtPassword.error = "Mật khẩu phải từ 8 ký tự trở lên"
                    return@setOnClickListener
                }
                prefs.resetPasswordForEmail(user.email, pwd)
                Toast.makeText(ctx, "Đã đặt lại mật khẩu cho ${user.email}", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showCreateUserDialog() {
        val ctx = requireContext()
        val formBinding = DialogAdminUserFormBinding.inflate(layoutInflater)

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setView(formBinding.root)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Tạo tài khoản", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = formBinding.edtNewUserName.text.toString().trim()
                val email = formBinding.edtNewUserEmail.text.toString().trim()
                val password = formBinding.edtNewUserPassword.text.toString().trim()
                val role = if (formBinding.swNewUserAdmin.isChecked) {
                    UserEntity.ROLE_ADMIN
                } else {
                    UserEntity.ROLE_USER
                }

                if (name.isEmpty()) {
                    formBinding.edtNewUserName.error = "Vui lòng nhập họ tên"
                    return@setOnClickListener
                }
                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    formBinding.edtNewUserEmail.error = "Email không hợp lệ"
                    return@setOnClickListener
                }
                if (password.length < 8) {
                    formBinding.edtNewUserPassword.error = "Mật khẩu phải từ 8 ký tự trở lên"
                    return@setOnClickListener
                }
                val created = prefs.createAccountByAdmin(name, email, password, role)
                if (!created) {
                    formBinding.edtNewUserEmail.error = "Email này đã tồn tại trong hệ thống"
                    return@setOnClickListener
                }
                Toast.makeText(ctx, "Đã tạo tài khoản $email ($role)", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                refreshList()
            }
        }
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
