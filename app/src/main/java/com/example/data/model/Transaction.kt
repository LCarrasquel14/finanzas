package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val description: String,
    val amount: Double,
    val type: String, // "ingreso" or "egreso"
    val category: String, // from permitted categories list
    val date: String // "YYYY-MM-DD" style
)
