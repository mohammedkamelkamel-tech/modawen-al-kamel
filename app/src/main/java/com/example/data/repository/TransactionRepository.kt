package com.example.data.repository

import com.example.data.dao.AccountDao
import com.example.data.dao.TransactionDao
import com.example.model.AccountEntity
import com.example.model.LedgerTotals
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import com.example.model.TransactionWithBalance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

class TransactionRepository(
  private val transactionDao: TransactionDao,
  private val accountDao: AccountDao,
) {

  fun getTransactionsForAccount(
    accountId: Long,
    currencyId: Long? = null,
  ): Flow<List<TransactionEntity>> {
    return transactionDao.getTransactionsForAccount(accountId = accountId, currencyId = currencyId)
  }

  /**
   * إرجاع قائمة المعاملات مع الرصيد التراكمي المحسوب لكل عملية مرتبة من الأحدث إلى الأقدم
   * للعرض في جدول كشف الحساب (التاريخ | المبلغ | التفاصيل | الرصيد).
   */
  fun getTransactionsWithRunningBalance(
    accountId: Long,
    currencyId: Long? = null,
  ): Flow<List<TransactionWithBalance>> {
    return combine(
      accountDao.getAccountById(accountId),
      transactionDao.getTransactionsChronological(accountId = accountId, currencyId = currencyId),
    ) { account: AccountEntity?, chronological: List<TransactionEntity> ->
      computeRunningBalances(
        account = account,
        currencyId = currencyId,
        chronological = chronological,
      ).reversed()
    }
  }

  /**
   * إرجاع خريطة الرصيد التراكمي اللحظي لكل معاملة (transactionId -> runningBalance)
   * بنفس الترتيب الزمني المعتمد في جدول كشف الحساب (timestamp ASC, id ASC).
   */
  suspend fun getRunningBalancesMap(
    accountId: Long,
    currencyId: Long? = null,
  ): Map<Long, Double> {
    return getTransactionsWithRunningBalance(
      accountId = accountId,
      currencyId = currencyId,
    ).first().associate { it.transaction.id to it.runningBalance }
  }

  fun searchTransactionsByDateRange(
    accountId: Long,
    startTimestamp: Long,
    endTimestamp: Long,
  ): Flow<List<TransactionEntity>> {
    return transactionDao.searchTransactionsByDateRange(
      accountId = accountId,
      startTimestamp = startTimestamp,
      endTimestamp = endTimestamp,
    )
  }

  fun getAccountTotals(accountId: Long, currencyId: Long? = null): Flow<LedgerTotals?> {
    return transactionDao.getAccountTotals(accountId = accountId, currencyId = currencyId)
  }

  fun getGlobalTransactionTotals(currencyId: Long? = null): Flow<LedgerTotals> {
    return transactionDao.getGlobalTransactionTotals(currencyId = currencyId)
  }

  suspend fun getTransactionsForReport(
    startTimestamp: Long? = null,
    endTimestamp: Long? = null,
  ): List<TransactionEntity> {
    return transactionDao.getTransactionsForReport(
      startTimestamp = startTimestamp,
      endTimestamp = endTimestamp,
    )
  }

  suspend fun getAccountTransactionsForReport(
    accountId: Long,
    currencyId: Long? = null,
    startTimestamp: Long? = null,
    endTimestamp: Long? = null,
  ): List<TransactionEntity> {
    return transactionDao.getAccountTransactionsForReport(
      accountId = accountId,
      currencyId = currencyId,
      startTimestamp = startTimestamp,
      endTimestamp = endTimestamp,
    )
  }

  suspend fun insertTransaction(transaction: TransactionEntity): Long {
    val id = transactionDao.insertTransaction(transaction)
    accountDao.touchAccount(transaction.accountId)
    return id
  }

  suspend fun insertTransactionsBatch(transactions: List<TransactionEntity>): Int {
    if (transactions.isEmpty()) return 0
    val ids = transactionDao.insertTransactions(transactions)
    val now = System.currentTimeMillis()
    transactions.map { it.accountId }.distinct().forEach { accountId ->
      accountDao.touchAccount(accountId, now)
    }
    return ids.size
  }

  suspend fun insertTransactionsBatchReturningSaved(
    transactions: List<TransactionEntity>,
  ): List<TransactionEntity> {
    if (transactions.isEmpty()) return emptyList()
    val ids = transactionDao.insertTransactions(transactions)
    val now = System.currentTimeMillis()
    transactions.map { it.accountId }.distinct().forEach { accountId ->
      accountDao.touchAccount(accountId, now)
    }
    return transactions.mapIndexed { index, tx ->
      tx.copy(id = ids.getOrElse(index) { tx.id })
    }
  }

  suspend fun getTransactionsBetween(startTimestamp: Long, endTimestamp: Long): List<TransactionEntity> {
    return transactionDao.getTransactionsBetween(startTimestamp, endTimestamp)
  }

  suspend fun updateTransaction(transaction: TransactionEntity) {
    transactionDao.updateTransaction(transaction)
    accountDao.touchAccount(transaction.accountId)
  }

  suspend fun deleteTransaction(transaction: TransactionEntity) {
    transactionDao.deleteTransaction(transaction)
    accountDao.touchAccount(transaction.accountId)
  }

  suspend fun transferBetweenAccounts(
    fromAccountId: Long,
    fromAccountName: String,
    toAccountId: Long,
    toAccountName: String,
    currencyId: Long,
    amount: Double,
    details: String,
    timestamp: Long = System.currentTimeMillis(),
  ): Boolean {
    if (fromAccountId == toAccountId || amount <= 0.0) return false
    val cleanNote = details.trim()
    val fromDetails = if (cleanNote.isNotEmpty()) {
      "تحويل إلى $toAccountName — $cleanNote"
    } else {
      "تحويل إلى $toAccountName"
    }
    val toDetails = if (cleanNote.isNotEmpty()) {
      "تحويل من $fromAccountName — $cleanNote"
    } else {
      "تحويل من $fromAccountName"
    }

    val debitTx = TransactionEntity(
      accountId = fromAccountId,
      currencyId = currencyId,
      amount = amount,
      type = TransactionType.DEBIT,
      timestamp = timestamp,
      details = fromDetails,
    )
    val creditTx = TransactionEntity(
      accountId = toAccountId,
      currencyId = currencyId,
      amount = amount,
      type = TransactionType.CREDIT,
      timestamp = timestamp,
      details = toDetails,
    )
    transactionDao.insertTransactions(listOf(debitTx, creditTx))
    val now = System.currentTimeMillis()
    accountDao.touchAccount(fromAccountId, now)
    accountDao.touchAccount(toAccountId, now)
    return true
  }

  suspend fun archiveTransactionsBefore(cutoffTimestamp: Long): Int {
    return transactionDao.archiveTransactionsBefore(cutoffTimestamp)
  }

  /**
   * الإغلاق السنوي للحسابات:
   * يدمج صافي العمليات غير المؤرشفة قبل تاريخ الإغلاق في الرصيد الافتتاحي لكل حساب
   * للحفاظ على الرصيد الصافي بدقة، ثم يؤرشف العمليات القديمة.
   */
  suspend fun performAnnualClosing(cutoffTimestamp: Long): Int {
    val accounts = accountDao.getAllAccountsList()
    val transactions = transactionDao.getNonArchivedTransactionsBefore(cutoffTimestamp)
    if (transactions.isEmpty()) return 0

    val byAccount = transactions.groupBy { it.accountId }
    val now = System.currentTimeMillis()
    for (account in accounts) {
      val accountTxs = byAccount[account.id].orEmpty()
      if (accountTxs.isEmpty()) continue

      var signedOpening = if (account.openingBalanceType == TransactionType.CREDIT) {
        account.openingBalance
      } else {
        -account.openingBalance
      }
      for (tx in accountTxs) {
        if (tx.currencyId == account.currencyId) {
          signedOpening += if (tx.type == TransactionType.CREDIT) tx.amount else -tx.amount
        }
      }
      val newType = if (signedOpening >= 0.0) TransactionType.CREDIT else TransactionType.DEBIT
      val newBalance = kotlin.math.abs(signedOpening)
      accountDao.updateOpeningBalance(
        accountId = account.id,
        openingBalance = newBalance,
        openingBalanceType = newType,
        updatedAt = now,
      )
    }
    return transactionDao.archiveTransactionsBefore(cutoffTimestamp)
  }

  companion object {
    /**
     * احتساب الرصيد التراكمي اللحظي لكل معاملة وفق الترتيب الزمني (timestamp ASC, id ASC).
     */
    fun computeRunningBalances(
      account: AccountEntity?,
      currencyId: Long?,
      chronological: List<TransactionEntity>,
    ): List<TransactionWithBalance> {
      val openingSigned = computeSignedOpeningBalance(account, currencyId)
      var running = openingSigned
      return chronological.map { tx ->
        running += if (tx.type == TransactionType.CREDIT) tx.amount else -tx.amount
        TransactionWithBalance(transaction = tx, runningBalance = running)
      }
    }

    private fun computeSignedOpeningBalance(account: AccountEntity?, currencyId: Long?): Double {
      if (account == null) return 0.0
      if (currencyId != null && currencyId != account.currencyId) return 0.0
      return if (account.openingBalanceType == TransactionType.CREDIT) {
        account.openingBalance
      } else {
        -account.openingBalance
      }
    }
  }
}
