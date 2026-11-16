package com.example.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * جدول الحسابات (Accounts):
 * يحتوي على المعرف، الاسم، التصنيف، العملة، رقم الهاتف، سقف الحساب (له/عليه)، والرصيد الافتتاحي.
 */
@Entity(
  tableName = "accounts",
  foreignKeys = [
    ForeignKey(
      entity = CategoryEntity::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = CurrencyEntity::class,
      parentColumns = ["id"],
      childColumns = ["currencyId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["categoryId"]),
    Index(value = ["currencyId"]),
    Index(value = ["name"]),
  ],
)
data class AccountEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val categoryId: Long,
  val currencyId: Long,
  val phoneNumber: String = "",
  val creditCeiling: Double = 0.0,
  val isCreditCeilingEnabled: Boolean = false,
  val debitCeiling: Double = 0.0,
  val isDebitCeilingEnabled: Boolean = false,
  val openingBalance: Double = 0.0,
  val openingBalanceType: TransactionType = TransactionType.DEBIT,
  val autoMessageMode: AutoMessageAccountMode = AutoMessageAccountMode.GLOBAL_DEFAULT,
  val reminderTimestamp: Long? = null,
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)
