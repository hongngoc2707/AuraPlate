package com.example.auraplate.ui.dialog

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import com.example.auraplate.R
import com.example.auraplate.ui.linh.LinhDataStore
import java.util.Locale

/** Overlay_HoatDongKhac: chọn nhanh hoạt động mở rộng từ Room hoặc nhập tên mới (tự lưu vào Room activities). */
class OtherActivityDialog : DialogFragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.dialog_other_activity, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<View>(R.id.otherClose).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.otherCancel).setOnClickListener { dismiss() }
        val name = view.findViewById<EditText>(R.id.otherNameInput)

        populatePresets(view)

        view.findViewById<View>(R.id.otherConfirm).setOnClickListener {
            val value = name.text.toString().trim()
            if (value.isBlank()) {
                name.error = "Vui lòng nhập tên hoạt động"
                Toast.makeText(requireContext(), "Chưa nhập tên hoạt động", Toast.LENGTH_SHORT).show()
            } else {
                LinhDataStore.registerCustomActivity(requireContext(), value)
                returnSelection(value)
            }
        }
    }

    private fun populatePresets(root: View) {
        val container = root.findViewById<LinearLayout>(R.id.otherPresetContainer)
        container.removeAllViews()
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val padH = (12 * dp).toInt()
        val padV = (9 * dp).toInt()
        val marginBottom = (6 * dp).toInt()

        LinhDataStore.extraActivities(ctx).forEach { item ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_fgm_card)
                setPadding(padH, padV, padH, padV)
                isClickable = true
                isFocusable = true
                setOnClickListener { returnSelection(item.name) }
            }
            val iconSize = (36 * dp).toInt()
            val iconPad = (5 * dp).toInt()
            val iconView = ImageView(ctx).apply {
                setImageResource(LinhDataStore.activityImage(item.name))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundResource(R.drawable.bg_fgm_soft)
                setPadding(iconPad, iconPad, iconPad, iconPad)
                contentDescription = item.name
            }
            val titleView = TextView(ctx).apply {
                text = "${item.name} · ${item.category}"
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#1F3D2E"))
                setPadding((10 * dp).toInt(), 0, (6 * dp).toInt(), 0)
            }
            val metView = TextView(ctx).apply {
                text = String.format(Locale.US, "MET %.1f", item.metValue)
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#267D4C"))
            }
            row.addView(iconView, LinearLayout.LayoutParams(iconSize, iconSize))
            row.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(metView)
            container.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = marginBottom }
            )
        }
    }

    private fun returnSelection(activityName: String) {
        parentFragmentManager.setFragmentResult(
            LinhDataStore.RESULT_OTHER_ACTIVITY,
            Bundle().apply { putString("exercise_name", activityName) }
        )
        dismiss()
    }

    override fun onStart() {
        super.onStart()
        val width = (resources.displayMetrics.widthPixels * 0.90f).toInt()
        dialog?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog?.window?.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
        dialog?.window?.setDimAmount(0.35f)
        dialog?.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }
}
