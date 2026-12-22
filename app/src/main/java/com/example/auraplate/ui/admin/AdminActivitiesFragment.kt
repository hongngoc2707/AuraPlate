package com.example.auraplate.ui.admin

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.auraplate.R
import com.example.auraplate.data.local.room.ActivityEntity
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.sync.CloudSyncManager
import com.example.auraplate.databinding.DialogAdminActivityFormBinding
import com.example.auraplate.databinding.FragmentAdminActivitiesBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class AdminActivitiesFragment : Fragment() {

    private var _binding: FragmentAdminActivitiesBinding? = null
    private val binding get() = _binding!!

    private lateinit var db: AuraPlateDatabase
    private lateinit var adapter: AdminActivityAdapter

    private var selectedCategory = "Tất cả"
    private var currentQuery = ""
    private val editableCategories = AuraPlateDatabase.ACTIVITY_CATEGORIES.filter { it != "Tất cả" }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminActivitiesBinding.inflate(inflater, container, false)
        db = AuraPlateDatabase.getInstance(requireContext())

        adapter = AdminActivityAdapter(
            onEdit = { activity -> showActivityFormDialog(activity) },
            onDelete = { activity -> confirmDeleteActivity(activity) }
        )
        binding.rvAdminActivities.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAdminActivities.adapter = adapter

        binding.edtAdminSearchActivities.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentQuery = s?.toString().orEmpty()
                refreshList()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.fabAddActivity.setOnClickListener { showActivityFormDialog(null) }

        renderCategoryChips()
        refreshList()
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun renderCategoryChips() {
        val container = binding.layoutActivityCategoryChips
        container.removeAllViews()
        val dp = resources.displayMetrics.density
        val padH = (12 * dp).toInt()
        val padV = (7 * dp).toInt()
        val marginEnd = (7 * dp).toInt()

        AuraPlateDatabase.ACTIVITY_CATEGORIES.forEach { category ->
            val selected = category == selectedCategory
            val chip = TextView(requireContext()).apply {
                text = category
                textSize = 12.5f
                setPadding(padH, padV, padH, padV)
                setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#267D4C"))
                setBackgroundResource(if (selected) R.drawable.bg_fgm_button else R.drawable.bg_fgm_card)
                setOnClickListener {
                    if (selectedCategory != category) {
                        selectedCategory = category
                        renderCategoryChips()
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
        val all = db.activityDao().getAll()
        val q = AuraPlateDatabase.normalizeSearch(currentQuery)
        val filtered = all.filter { item ->
            val matchesCat = selectedCategory == "Tất cả" || item.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                AuraPlateDatabase.normalizeSearch(item.name).contains(q) ||
                AuraPlateDatabase.normalizeSearch(item.category).contains(q)
            matchesCat && matchesQuery
        }

        binding.tvAdminActivitiesBadge.text = "${filtered.size}/${all.size} hoạt động"
        adapter.submitList(filtered)
        binding.tvAdminActivitiesEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.rvAdminActivities.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showActivityFormDialog(existing: ActivityEntity?) {
        val ctx = requireContext()
        val formBinding = DialogAdminActivityFormBinding.inflate(layoutInflater)
        val isEditing = existing != null
        formBinding.tvActivityFormTitle.text = if (isEditing) "Chỉnh sửa hoạt động" else "Thêm hoạt động mới"

        formBinding.spActivityCategory.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            editableCategories
        )

        if (existing != null) {
            formBinding.edtActivityName.setText(existing.name)
            formBinding.edtActivityMet.setText(existing.metValue.toString())
            formBinding.swActivityPrimary.isChecked = existing.isPrimary
            val idx = editableCategories.indexOf(existing.category).coerceAtLeast(0)
            formBinding.spActivityCategory.setSelection(idx)
        } else {
            formBinding.edtActivityMet.setText("5.0")
            formBinding.swActivityPrimary.isChecked = false
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setView(formBinding.root)
            .setNegativeButton("Hủy", null)
            .setPositiveButton(if (isEditing) "Lưu thay đổi" else "Thêm hoạt động", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = formBinding.edtActivityName.text.toString().trim()
                val met = formBinding.edtActivityMet.text.toString().trim().toDoubleOrNull()

                if (name.isEmpty()) {
                    formBinding.edtActivityName.error = "Vui lòng nhập tên hoạt động"
                    return@setOnClickListener
                }
                if (met == null || met < 1.0 || met > 25.0) {
                    formBinding.edtActivityMet.error = "Chỉ số MET phải từ 1.0 đến 25.0"
                    return@setOnClickListener
                }

                val category = editableCategories.getOrElse(formBinding.spActivityCategory.selectedItemPosition) { "Cardio" }
                val isPrimary = formBinding.swActivityPrimary.isChecked
                val id = existing?.id ?: generateActivityId(name)

                val savedActivity = ActivityEntity(
                    id = id,
                    name = name,
                    category = category,
                    metValue = met,
                    isPrimary = isPrimary
                )
                db.activityDao().upsert(savedActivity)
                CloudSyncManager.pushActivityAsync(ctx, savedActivity)
                Toast.makeText(
                    ctx,
                    if (isEditing) "Đã cập nhật hoạt động \"$name\"" else "Đã thêm hoạt động \"$name\"",
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
                refreshList()
            }
        }
        dialog.show()
    }

    private fun confirmDeleteActivity(activity: ActivityEntity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Xóa hoạt động vận động")
            .setMessage("Bạn có chắc muốn xóa \"${activity.name}\" khỏi danh mục vận động?")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                db.activityDao().deleteById(activity.id)
                CloudSyncManager.deleteActivityAsync(requireContext(), activity.id)
                Toast.makeText(requireContext(), "Đã xóa hoạt động \"${activity.name}\"", Toast.LENGTH_SHORT).show()
                refreshList()
            }
            .show()
    }

    private fun generateActivityId(name: String): String {
        val slug = AuraPlateDatabase.normalizeSearch(name)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "activity" }
        val candidate = "admin_$slug"
        return if (db.activityDao().getById(candidate) == null) {
            candidate
        } else {
            "${candidate}_${System.currentTimeMillis() % 10000}"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
