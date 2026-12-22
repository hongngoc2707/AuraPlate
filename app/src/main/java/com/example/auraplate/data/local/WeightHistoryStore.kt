package com.example.auraplate.data.local

import android.content.Context
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.WeightRecordEntity
import com.example.auraplate.data.model.WeightRecord
import com.example.auraplate.data.sync.CloudSyncManager

/** Lịch sử cân nặng tách riêng theo từng tài khoản (user_email) trong bảng weight_records của Room Database. */
object WeightHistoryStore {

    private fun currentEmail(context: Context): String =
        AppPreferences(context).activeUserEmail()

    fun getRecords(context: Context): List<WeightRecord> {
        val email = currentEmail(context)
        return AuraPlateDatabase.getInstance(context)
            .weightRecordDao()
            .getAllForUser(email)
            .filter { it.weightKg > 0f }
            .map { entity ->
                WeightRecord(
                    date = entity.date,
                    weightKg = entity.weightKg,
                    bmi = entity.bmi,
                    note = entity.note
                )
            }
    }

    fun addRecord(context: Context, record: WeightRecord) {
        if (record.weightKg <= 0f) return
        val email = currentEmail(context)
        val entity = WeightRecordEntity(
            userEmail = email,
            date = record.date,
            weightKg = record.weightKg,
            bmi = record.bmi,
            note = record.note
        )
        AuraPlateDatabase.getInstance(context)
            .weightRecordDao()
            .insert(entity)
        CloudSyncManager.pushWeightRecordAsync(context, entity)
    }

    /** Không thêm lại dữ liệu khởi đầu khi cùng tài khoản và cùng ngày đã có bản ghi. */
    fun addRecordIfDateAbsent(context: Context, record: WeightRecord) {
        val email = currentEmail(context)
        val dao = AuraPlateDatabase.getInstance(context).weightRecordDao()
        if (dao.countByUserAndDate(email, record.date) == 0) {
            addRecord(context, record)
        }
    }
}
