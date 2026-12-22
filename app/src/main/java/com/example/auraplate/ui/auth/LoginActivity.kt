package com.example.auraplate.ui.auth

import android.content.Intent
import android.util.Patterns
import androidx.activity.OnBackPressedCallback
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.auraplate.MainActivity
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.sync.CloudSyncConfig
import com.example.auraplate.data.sync.CloudSyncManager
import com.example.auraplate.databinding.ActivityLoginBinding
import com.example.auraplate.ui.admin.AdminMainActivity
import com.example.auraplate.ui.dialog.CloudSyncDialog
import com.example.auraplate.ui.splash.SplashActivity
import com.example.auraplate.ui.profile.SetupProfileActivity
import com.example.auraplate.utils.applySystemBars

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var preferences: AppPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBars(binding.root)

        preferences = AppPreferences(this)
        setupListeners()
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = returnToSplash()
            }
        )
    }

    private fun setupListeners() {
        binding.btnBackLogin.setOnClickListener { returnToSplash() }
        binding.btnLoginCloudSync.setOnClickListener {
            CloudSyncDialog.show(this)
        }
        binding.btnLogin.setOnClickListener { performLogin() }

        binding.btnSkipDemo.setOnClickListener {
            Toast.makeText(this, "Vui lòng đăng ký, điền thông tin và đăng nhập để sử dụng ứng dụng", Toast.LENGTH_LONG).show()
        }

        binding.tvGoToRegister.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            startActivity(intent)
        }

        binding.tvForgotPassword.setOnClickListener {
            Toast.makeText(this, "Chức năng gửi email khôi phục sẽ được tích hợp sau", Toast.LENGTH_SHORT).show()
        }

        binding.btnAdminQuickFill.setOnClickListener {
            binding.edtEmail.setText(AuraPlateDatabase.DEFAULT_ADMIN_EMAIL)
            binding.edtEmail.error = null
            binding.edtPassword.requestFocus()
            Toast.makeText(
                this,
                "Đã điền email quản trị · Mật khẩu mặc định: ${AuraPlateDatabase.DEFAULT_ADMIN_PASSWORD}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun returnToSplash() {
        val intent = Intent(this, SplashActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        finish()
    }

    private fun performLogin() {
        val email = binding.edtEmail.text?.toString()?.trim().orEmpty()
        val password = binding.edtPassword.text?.toString()?.trim().orEmpty()

        if (email.isEmpty()) {
            binding.edtEmail.error = "Vui lòng nhập email"
            binding.edtEmail.requestFocus()
            return
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.edtEmail.error = "Địa chỉ email không hợp lệ"
            binding.edtEmail.requestFocus()
            return
        }

        if (password.isEmpty()) {
            binding.edtPassword.error = "Vui lòng nhập mật khẩu"
            binding.edtPassword.requestFocus()
            return
        }

        if (password.length < 8) {
            binding.edtPassword.error = "Mật khẩu phải từ 8 ký tự trở lên"
            binding.edtPassword.requestFocus()
            return
        }

        // Nếu đã cấu hình Firebase, kéo tài khoản & dữ liệu mới nhất trước khi xác thực
        // để người dùng tạo tài khoản ở máy khác có thể đăng nhập ngay trên máy này.
        if (CloudSyncConfig.isConfigured(this)) {
            binding.btnLogin.isEnabled = false
            binding.btnLogin.text = "Đang đồng bộ dữ liệu..."
            CloudSyncManager.syncAll(this, force = true) { _ ->
                if (isFinishing || isDestroyed) return@syncAll
                binding.btnLogin.isEnabled = true
                binding.btnLogin.text = "Đăng nhập"
                completeLocalLogin(email, password)
            }
        } else {
            completeLocalLogin(email, password)
        }
    }

    private fun completeLocalLogin(email: String, password: String) {
        if (!preferences.hasRegisteredAccount() || !preferences.isEmailRegistered(email)) {
            binding.edtEmail.error = "Tài khoản chưa được đăng ký"
            binding.edtEmail.requestFocus()
            Toast.makeText(this, "Tài khoản chưa tồn tại. Vui lòng đăng ký trước!", Toast.LENGTH_LONG).show()
            return
        }

        if (preferences.isAccountLocked(email)) {
            binding.edtEmail.error = "Tài khoản đã bị khóa"
            binding.edtEmail.requestFocus()
            Toast.makeText(this, "Tài khoản này đã bị quản trị viên khóa. Vui lòng liên hệ hỗ trợ.", Toast.LENGTH_LONG).show()
            return
        }

        if (!preferences.verifyCredentials(email, password)) {
            binding.edtPassword.error = "Mật khẩu không chính xác"
            binding.edtPassword.requestFocus()
            Toast.makeText(this, "Email hoặc mật khẩu không chính xác", Toast.LENGTH_SHORT).show()
            return
        }

        if (preferences.isAdmin()) {
            val user = preferences.getUser()
            preferences.isLoggedIn = true
            Toast.makeText(this, "Đăng nhập Quản trị thành công! Xin chào ${user.name}", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, AdminMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
            return
        }

        if (!preferences.hasSavedProfile()) {
            Toast.makeText(this, "Vui lòng hoàn tất thiết lập hồ sơ trước khi đăng nhập", Toast.LENGTH_LONG).show()
            val intent = Intent(this, SetupProfileActivity::class.java).apply {
                putExtra(SetupProfileActivity.EXTRA_FROM_REGISTER, false)
            }
            startActivity(intent)
            return
        }

        val user = preferences.getUser()
        preferences.isLoggedIn = true
        Toast.makeText(this, "Đăng nhập thành công! Chào mừng ${user.name}!", Toast.LENGTH_SHORT).show()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}
