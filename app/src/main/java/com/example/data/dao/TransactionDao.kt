package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.model.LedgerTotals
import com.example.model.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
  @Query(
    """
    SELECT * FROM transactions
    WHERE accountId = :accountId
      AND isArchived = 0
      AND (:currencyId IS NULL OR currencyId = :currencyId)
    ORDER BY timestamp DESC, id DESC
    """
  )
  fun getTransactionsForAccount(accountId: Long, currencyId: Long?): Flow<List<TransactionEntity>>

  @Query(
    """
    SELECT * FROM transactions
    WHERE accountId = :accountId
      AND isArchived = 0
      AND (:currencyId IS NULL OR currencyId = :currencyId)
    ORDER BY timestamp ASC, id ASC
    """
  )
  fun getTransactionsChronological(accountId: Long, currencyId: Long?): Flow<List<TransactionEntity>>

  @Query(
    """
    SELECT * FROM transactions
    WHERE accountId = :accountId
      AND isArchived = 0
      AND timestamp BETWEEN :startTimestamp AND :endTimestamp
    ORDER BY timestamp DESC, id DESC
    """
  )
  fun searchTransactionsByDateRange(
    accountId: Long,
    startTimestamp: Long,
    endTimestamp: Long,
  ): Flow<List<TransactionEntity>>

  @Query(
    """
    SELECT
      (
        (CASE WHEN (:currencyId IS NULL OR :currencyId = a.currencyId) AND a.openingBalanceType = 'CREDIT' THEN a.openingBalance ELSE 0.0 END)
        + COALESCE(SUM(CASE WHEN t.type = 'CREDIT' THEN t.amount ELSE 0.0 END), 0.0)
      ) AS totalCredit,
      (
        (CASE WHEN (:currencyId IS NULL OR :currencyId = a.currencyId) AND a.openingBalanceType = 'DEBIT' THEN a.openingBalance ELSE 0.0 END)
        + COALESCE(SUM(CASE WHEN t.type = 'DEBIT' THEN t.amount ELSE 0.0 END), 0.0)
      ) AS totalDebit,
      (
        (
          (CASE WHEN (:currencyId IS NULL OR :currencyId = a.currencyId) AND a.openingBalanceType = 'CREDIT' THEN a.openingBalance ELSE 0.0 END)
          + COALESCE(SUM(CASE WHEN t.type = 'CREDIT' THEN t.amount ELSE 0.0 END), 0.0)
        ) - (
          (CASE WHEN (:currencyId IS NULL OR :currencyId = a.currencyId) AND a.openingBalanceType = 'DEBIT' THEN a.openingBalance ELSE 0.0 END)
          + COALESCE(SUM(CASE WHEN t.type = 'DEBIT' THEN t.amount ELSE 0.0 END), 0.0)
        )
      ) AS netBalance,
      1 AS accountCount
    FROM accounts a
    LEFT JOIN transactions t
      ON t.accountId = a.id
      AND t.isArchived = 0
      AND t.currencyId = COALESCE(:currencyId, a.currencyId)
    WHERE a.id = :accountId
    GROUP BY a.id
    """
  )
  fun getAccountTotals(accountId: Long, currencyId: Long?): Flow<LedgerTotals?>

  @Query(
    """
    SELECT
      COALESCE(SUM(CASE WHEN t.type = 'CREDIT' THEN t.amount ELSE 0.0 END), 0.0) AS totalCredit,
      COALESCE(SUM(CASE WHEN t.type = 'DEBIT' THEN t.amount ELSE 0.0 END), 0.0) AS totalDebit,
      COALESCE(SUM(CASE WHEN t.type = 'CREDIT' THEN t.amount ELSE -t.amount END), 0.0) AS netBalance,
      COUNT(DISTINCT t.accountId) AS accountCount
    FROM transactions t
    WHERE t.isArchived = 0
      AND (:currencyId IS NULL OR t.currencyId = :currencyId)
    """
  )
  fun getGlobalTransactionTotals(currencyId: Long?): Flow<LedgerTotals>

  @Query(
    """
    SELECT * FROM transactions
    WHERE isArchived = 0
      AND (:startTimestamp IS NULL OR timestamp >= :startTimestamp)
      AND (:endTimestamp IS NULL OR timestamp <= :endTimestamp)
    ORDER BY timestamp DESC, id DESC
    """
  )
  suspend fun getTransactionsForReport(
    startTimestamp: Long?,
    endTimestamp: Long?,
  ): List<TransactionEntity>

  @Query(
    """
    SELECT * FROM transactions
    WHERE accountId = :accountId
      AND isArchived = 0
      AND (:currencyId IS NULL OR currencyId = :currencyId)
      AND (:startTimestamp IS NULL OR timestamp >= :startTimestamp)
      AND (:endTimestamp IS NULL OR timestamp <= :endTimestamp)
    ORDER BY timestamp DESC, id DESC
    """
  )
  suspend fun getAccountTransactionsForReport(
    accountId: Long,
    currencyId: Long?,
    startTimestamp: Long?,
    endTimestamp: Long?,
  ): List<TransactionEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTransaction(transaction: TransactionEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTransactions(transactions: List<TransactionEntity>): List<Long>

  @Query("SELECT * FROM transactions WHERE isArchived = 0 AND timestamp BETWEEN :startTimestamp AND :endTimestamp")
  suspend fun getTransactionsBetween(startTimestamp: Long, endTimestamp: Long): List<TransactionEntity>

  @Update
  suspend fun updateTransaction(transaction: TransactionEntity)

  @Delete
  suspend fun deleteTransaction(transaction: TransactionEntity)

  @Query("SELECT * FROM transactions WHERE isArchived = 0 AND timestamp <= :cutoffTimestamp")
  suspend fun getNonArchivedTransactionsBefore(cutoffTimestamp: Long): List<TransactionEntity>

  @Query("UPDATE transactions SET isArchived = 1 WHERE timestamp <= :cutoffTimestamp AND isArchived = 0")
  suspend fun archiveTransactionsBefore(cutoffTimestamp: Long): Int
}
