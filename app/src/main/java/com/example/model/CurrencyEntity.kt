package com.example.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * جدول العملات (Currencies):
 * يدعم العملة الافتراضية (ريال) والعملات الأخرى مثل: محلي، أجنبي، محطة الكامل.
 */
@Entity(
  tableName = "currencies",
  indices = [Index(value = ["name"], unique = true)],
)
data class CurrencyEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val symbol: String = "",
  val exchangeRate: Double = 1.0,
  val isDefault: Boolean = false,
  val sortOrder: Int = 0,
  val createdAt: Long = System.currentTimeMillis(),
)
