package com.example.model

import androidx.room.Embedded

/**
 * تصنيف مع عدد الحسابات المرتبطة به (للعرض في إدارة التصنيفات والشريط الجانبي).
 */
data class CategoryWithCount(
  @Embedded val category: CategoryEntity,
  val accountCount: Int,
)

/**
 * عملة مع عدد الحسابات المرتبطة بها (للعرض في إدارة العملات).
 */
data class CurrencyWithCount(
  @Embedded val currency: CurrencyEntity,
  val accountCount: Int,
)

/**
 * ملخص حساب كامل يشمل إجمالي له، إجمالي عليه، الرصيد الصافي، وعدد العمليات.
 * إذا كان netBalance > 0 فالرصيد "له" (دائن)، وإذا كان < 0 فالرصيد "عليه" (مدين).
 */
data class AccountSummary(
  val id: Long,
  val name: String,
  val categoryId: Long,
  val categoryName: String,
  val currencyId: Long,
  val currencyName: String,
  val phoneNumber: String,
  val creditCeiling: Double,
  val isCreditCeilingEnabled: Boolean,
  val debitCeiling: Double,
  val isDebitCeilingEnabled: Boolean,
  val openingBalance: Double,
  val openingBalanceType: TransactionType,
  val totalCredit: Double,
  val totalDebit: Double,
  val netBalance: Double,
  val transactionCount: Int,
)

/**
 * إجماليات كشف الحساب أو التصنيف للشريط السفلي (له / عليه / الرصيد الصافي).
 */
data class LedgerTotals(
  val totalCredit: Double = 0.0,
  val totalDebit: Double = 0.0,
  val netBalance: Double = 0.0,
  val accountCount: Int = 0,
)

/**
 * معاملة مالية مقترنة بالرصيد التراكمي عند لحظة حدوثها لجدول كشف الحساب.
 */
data class TransactionWithBalance(
  val transaction: TransactionEntity,
  val runningBalance: Double,
)
