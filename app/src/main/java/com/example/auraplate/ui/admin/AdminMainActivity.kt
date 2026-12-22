package com.example.auraplate.ui.admin

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.auraplate.R
import com.example.auraplate.data.local.AppPreferences
import com.example.auraplate.data.sync.CloudSyncManager
import com.example.auraplate.databinding.ActivityAdminMainBinding
import com.example.auraplate.ui.auth.LoginActivity
import com.example.auraplate.utils.applySystemBars

class AdminMainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ADMIN_TAB = "admin_tab"
        private const val KEY_ADMIN_TAB = "key_admin_tab"
    }

    private lateinit var binding: ActivityAdminMainBinding
    private var currentTabIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = AppPreferences(this)
        if (!prefs.isLoggedIn || !prefs.isAdmin() || prefs.isCurrentUserLocked()) {
            prefs.logout()
            Toast.makeText(this, "Vui lòng đăng nhập bằng tài khoản quản trị", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
            return
        }

        binding = ActivityAdminMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBars(binding.root)

        setupListeners()
        val requestedTab = savedInstanceState?.getInt(KEY_ADMIN_TAB)
            ?: intent.getIntExtra(EXTRA_ADMIN_TAB, 0)

        if (savedInstanceState == null) {
            selectTab(requestedTab)
        } else {
            currentTabIndex = requestedTab.coerceIn(0, 3)
            updateTabStyles(currentTabIndex)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentTabIndex != 0) {
                    selectTab(0)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        CloudSyncManager.syncAll(this) { result ->
            if (isFinishing || isDestroyed) return@syncAll
            if (result.success) {
                reloadCurrentTab()
            }
        }
    }

    private fun reloadCurrentTab() {
        val fragment: Fragment = when (currentTabIndex) {
            1 -> AdminUsersFragment()
            2 -> AdminFoodsFragment()
            3 -> AdminActivitiesFragment()
            else -> AdminDashboardFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.adminFragmentContainer, fragment)
            .commitAllowingStateLoss()
    }

    private fun setupListeners() {
        binding.adminTabDashboard.setOnClickListener { selectTab(0) }
        binding.adminTabUsers.setOnClickListener { selectTab(1) }
        binding.adminTabFoods.setOnClickListener { selectTab(2) }
        binding.adminTabActivities.setOnClickListener { selectTab(3) }
    }

    fun selectTab(index: Int) {
        val target = index.coerceIn(0, 3)
        if (currentTabIndex == target &&
            supportFragmentManager.findFragmentById(R.id.adminFragmentContainer) != null
        ) {
            updateTabStyles(target)
            return
        }

        currentTabIndex = target
        val fragment: Fragment = when (target) {
            1 -> AdminUsersFragment()
            2 -> AdminFoodsFragment()
            3 -> AdminActivitiesFragment()
            else -> AdminDashboardFragment()
        }

        supportFragmentManager.beginTransaction()
            .replace(R.id.adminFragmentContainer, fragment)
            .commit()

        updateTabStyles(target)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_ADMIN_TAB, currentTabIndex)
    }

    private fun updateTabStyles(activeIndex: Int) {
        val activeColor = ContextCompat.getColor(this, R.color.primary_green)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_muted)

        val tabs = listOf(
            Triple(0, binding.ivAdminTabDashboard, binding.tvAdminTabDashboard),
            Triple(1, binding.ivAdminTabUsers, binding.tvAdminTabUsers),
            Triple(2, binding.ivAdminTabFoods, binding.tvAdminTabFoods),
            Triple(3, binding.ivAdminTabActivities, binding.tvAdminTabActivities)
        )
        tabs.forEach { (index, icon, label) ->
            val selected = index == activeIndex
            icon.setColorFilter(if (selected) activeColor else inactiveColor)
            label.setTextColor(if (selected) activeColor else inactiveColor)
            label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }
}
