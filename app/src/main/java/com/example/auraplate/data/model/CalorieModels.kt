package com.example.auraplate.data.model

import java.io.Serializable

data class ActivityCatalogItem(
    val id: String,
    val name: String,
    val category: String,
    val metValue: Double,
    val isPrimary: Boolean = false
) : Serializable

data class CaloriePlan(
    val id: Long = 0L,
    val updatedAt: String = "",
    val weightKg: Float = 0f,
    val heightCm: Float = 0f,
    val age: Int = 0,
    val gender: String = "Nam",
    val activityLevel: String = "Vận động nhẹ",
    val goalType: String = "Giảm cân",
    val targetWeightKg: Float = 0f,
    val bmrKcal: Int = 0,
    val tdeeKcal: Int = 0,
    val dailyCalorieTarget: Int = 1800,
    val dailyBurnTarget: Int = 300,
    val proteinG: Int = 113,
    val carbsG: Int = 225,
    val fatG: Int = 50,
    val summaryNote: String = ""
) : Serializable
