package com.example.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * جدول العمليات / المعاملات (Transactions):
 * يربط كل عملية بحساب وعملة ويحفظ المبلغ، نوع العملية (له/عليه)، التاريخ والوقت، والتفاصيل.
 */
@Entity(
  tableName = "transactions",
  foreignKeys = [
    ForeignKey(
      entity = AccountEntity::class,
      parentColumns = ["id"],
      childColumns = ["accountId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = CurrencyEntity::class,
      parentColumns = ["id"],
      childColumns = ["currencyId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["accountId"]),
    Index(value = ["currencyId"]),
    Index(value = ["timestamp"]),
    Index(value = ["type"]),
  ],
)
data class TransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val accountId: Long,
  val currencyId: Long,
  val amount: Double,
  val type: TransactionType,
  val timestamp: Long = System.currentTimeMillis(),
  val details: String = "",
  val attachmentUri: String? = null,
  val isArchived: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)
