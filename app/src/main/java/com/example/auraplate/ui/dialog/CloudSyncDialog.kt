package com.example.auraplate.ui.dialog

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.auraplate.R
import com.example.auraplate.data.sync.CloudSyncConfig
import com.example.auraplate.data.sync.CloudSyncManager
import com.example.auraplate.databinding.DialogCloudSyncBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Hộp thoại cấu hình URL Firebase Realtime Database, kiểm tra kết nối và kích hoạt đồng bộ 2 chiều ngay lập tức.
 */
object CloudSyncDialog {

    fun show(
        context: Context,
        onSynced: (() -> Unit)? = null
    ) {
        val binding = DialogCloudSyncBinding.inflate(LayoutInflater.from(context))

        fun refreshStatusViews() {
            val configured = CloudSyncConfig.isConfigured(context)
            binding.tvCloudSyncStatus.text = if (configured) {
                "Trạng thái: Đã kết nối Firebase"
            } else {
                "Trạng thái: Chưa cấu hình (chỉ lưu cục bộ)"
            }
            val lastTime = CloudSyncConfig.formatLastSyncTime(CloudSyncConfig.getLastSyncTime(context))
            val lastMsg = CloudSyncConfig.getLastSyncMessage(context)
            binding.tvCloudLastSync.text = if (lastMsg.isNotBlank()) {
                "Gần nhất: $lastTime · $lastMsg"
            } else {
                "Lần đồng bộ gần nhất: $lastTime"
            }
        }

        binding.edtFirebaseUrl.setText(CloudSyncConfig.getDatabaseUrl(context))
        binding.edtFirebaseAuth.setText(CloudSyncConfig.getAuthToken(context))
        binding.swAutoSync.isChecked = CloudSyncConfig.isAutoSyncEnabled(context)
        refreshStatusViews()

        fun showFeedback(message: String, isError: Boolean) {
            binding.tvCloudSyncFeedback.visibility = View.VISIBLE
            binding.tvCloudSyncFeedback.text = message
            binding.tvCloudSyncFeedback.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (isError) R.color.accent_red else R.color.primary_green
                )
            )
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setView(binding.root)
            .setNegativeButton("Đóng", null)
            .setPositiveButton("Lưu cấu hình") { _, _ ->
                val url = binding.edtFirebaseUrl.text.toString().trim()
                val auth = binding.edtFirebaseAuth.text.toString().trim()
                val autoSync = binding.swAutoSync.isChecked
                CloudSyncConfig.saveConfig(context, url, auth, autoSync)
                val msg = if (CloudSyncConfig.isValidFirebaseUrl(url)) {
                    "Đã lưu cấu hình đồng bộ Firebase"
                } else {
                    "Đã tắt đồng bộ đám mây (URL trống)"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onSynced?.invoke()
            }
            .create()

        binding.btnTestFirebase.setOnClickListener {
            val url = binding.edtFirebaseUrl.text.toString().trim()
            val auth = binding.edtFirebaseAuth.text.toString().trim()
            binding.btnTestFirebase.isEnabled = false
            binding.btnTestFirebase.text = "Đang kiểm tra..."
            showFeedback("Đang kết nối tới Firebase...", false)

            CloudSyncManager.testConnection(url, auth) { ok, message ->
                binding.btnTestFirebase.isEnabled = true
                binding.btnTestFirebase.text = "Kiểm tra kết nối"
                showFeedback(message, !ok)
            }
        }

        binding.btnSyncNow.setOnClickListener {
            val url = binding.edtFirebaseUrl.text.toString().trim()
            val auth = binding.edtFirebaseAuth.text.toString().trim()
            val autoSync = binding.swAutoSync.isChecked

            if (!CloudSyncConfig.isValidFirebaseUrl(url)) {
                binding.edtFirebaseUrl.error = "Vui lòng nhập đường dẫn Firebase hợp lệ"
                showFeedback("Đường dẫn Firebase không hợp lệ (phải bắt đầu bằng https://)", true)
                return@setOnClickListener
            }

            CloudSyncConfig.saveConfig(context, url, auth, autoSync)
            binding.btnSyncNow.isEnabled = false
            binding.btnSyncNow.text = "Đang đồng bộ..."
            showFeedback("Đang đồng bộ dữ liệu 2 chiều với Firebase...", false)

            CloudSyncManager.syncAll(context, force = true) { result ->
                binding.btnSyncNow.isEnabled = true
                binding.btnSyncNow.text = "Lưu & Đồng bộ ngay"
                showFeedback(result.message, !result.success)
                refreshStatusViews()
                if (result.success) {
                    Toast.makeText(context, "Đồng bộ đám mây thành công!", Toast.LENGTH_SHORT).show()
                    onSynced?.invoke()
                }
            }
        }

        dialog.show()
    }
}
