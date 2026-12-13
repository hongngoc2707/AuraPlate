package com.example.auraplate.data.local

import android.content.Context
import com.example.auraplate.data.local.room.AuraPlateDatabase
import com.example.auraplate.data.local.room.WeightRecordEntity
import com.example.auraplate.data.model.WeightRecord

/** Lịch sử cân nặng thực sự đã nhập, lưu trực tiếp trong bảng weight_records của Room Database. */
object WeightHistoryStore {

    fun getRecords(context: Context): List<WeightRecord> {
        return AuraPlateDatabase.getInstance(context)
            .weightRecordDao()
            .getAll()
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
        AuraPlateDatabase.getInstance(context)
            .weightRecordDao()
            .insert(
                WeightRecordEntity(
                    date = record.date,
                    weightKg = record.weightKg,
                    bmi = record.bmi,
                    note = record.note
                )
            )
    }

    /** Không thêm lại dữ liệu khởi đầu khi cùng ngày đã có bản ghi. */
    fun addRecordIfDateAbsent(context: Context, record: WeightRecord) {
        val dao = AuraPlateDatabase.getInstance(context).weightRecordDao()
        if (dao.countByDate(record.date) == 0) {
            addRecord(context, record)
        }
    }
}
