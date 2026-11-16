package com.example.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * جدول التصنيفات (Categories):
 * يشمل التصنيفات الافتراضية: عام، العملاء، الموردين، محطة ابو كامل، نقاط البيع، الأساسي
 * بالإضافة إلى أي تصنيفات مخصصة يضيفها المستخدم لاحقاً مع إمكانية التفعيل/التعطيل.
 */
@Entity(
  tableName = "categories",
  indices = [Index(value = ["name"], unique = true)],
)
data class CategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 0,
  val isSystemDefault: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)
