package com.example.auraplate.ui.auth

import android.content.Intent
import android.util.Patterns
import androidx.activity.OnBackPressedCallback
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.auraplate.MainActivity
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.databinding.ActivityLoginBinding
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

        if (!preferences.hasRegisteredAccount() || !preferences.isEmailRegistered(email)) {
            binding.edtEmail.error = "Tài khoản chưa được đăng ký"
            binding.edtEmail.requestFocus()
            Toast.makeText(this, "Tài khoản chưa tồn tại. Vui lòng đăng ký trước!", Toast.LENGTH_LONG).show()
            return
        }

        if (!preferences.verifyCredentials(email, password)) {
            binding.edtPassword.error = "Mật khẩu không chính xác"
            binding.edtPassword.requestFocus()
            Toast.makeText(this, "Email hoặc mật khẩu không chính xác", Toast.LENGTH_SHORT).show()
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
