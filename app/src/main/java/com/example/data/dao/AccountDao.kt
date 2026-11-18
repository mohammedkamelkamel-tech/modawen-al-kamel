package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.model.AccountEntity
import com.example.model.AccountSummary
import com.example.model.AutoMessageAccountMode
import com.example.model.LedgerTotals
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
  @Query(
    """
    SELECT
      a.id AS id,
      a.name AS name,
      a.categoryId AS categoryId,
      c.name AS categoryName,
      cur.id AS currencyId,
      cur.name AS currencyName,
      a.phoneNumber AS phoneNumber,
      a.creditCeiling AS creditCeiling,
      a.isCreditCeilingEnabled AS isCreditCeilingEnabled,
      a.debitCeiling AS debitCeiling,
      a.isDebitCeilingEnabled AS isDebitCeilingEnabled,
      a.openingBalance AS openingBalance,
      a.openingBalanceType AS openingBalanceType,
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
      COUNT(t.id) AS transactionCount
    FROM accounts a
    INNER JOIN categories c ON c.id = a.categoryId
    INNER JOIN currencies cur ON cur.id = COALESCE(:currencyId, a.currencyId)
    LEFT JOIN transactions t
      ON t.accountId = a.id
      AND t.isArchived = 0
      AND t.currencyId = COALESCE(:currencyId, a.currencyId)
    WHERE (:categoryId IS NULL OR a.categoryId = :categoryId)
      AND (:searchQuery = '' OR a.name LIKE '%' || :searchQuery || '%' OR a.phoneNumber LIKE '%' || :searchQuery || '%')
    GROUP BY a.id
    ORDER BY a.updatedAt DESC, a.id DESC
    """
  )
  fun getAccountSummaries(
    categoryId: Long?,
    currencyId: Long?,
    searchQuery: String,
  ): Flow<List<AccountSummary>>

  @Query(
    """
    SELECT
      a.id AS id,
      a.name AS name,
      a.categoryId AS categoryId,
      c.name AS categoryName,
      cur.id AS currencyId,
      cur.name AS currencyName,
      a.phoneNumber AS phoneNumber,
      a.creditCeiling AS creditCeiling,
      a.isCreditCeilingEnabled AS isCreditCeilingEnabled,
      a.debitCeiling AS debitCeiling,
      a.isDebitCeilingEnabled AS isDebitCeilingEnabled,
      a.openingBalance AS openingBalance,
      a.openingBalanceType AS openingBalanceType,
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
      COUNT(t.id) AS transactionCount
    FROM accounts a
    INNER JOIN categories c ON c.id = a.categoryId
    INNER JOIN currencies cur ON cur.id = COALESCE(:currencyId, a.currencyId)
    LEFT JOIN transactions t
      ON t.accountId = a.id
      AND t.isArchived = 0
      AND t.currencyId = COALESCE(:currencyId, a.currencyId)
    WHERE a.id = :accountId
    GROUP BY a.id
    LIMIT 1
    """
  )
  fun getAccountSummaryById(accountId: Long, currencyId: Long?): Flow<AccountSummary?>

  @Query(
    """
    SELECT
      COALESCE(SUM(totalCredit), 0.0) AS totalCredit,
      COALESCE(SUM(totalDebit), 0.0) AS totalDebit,
      COALESCE(SUM(totalCredit) - SUM(totalDebit), 0.0) AS netBalance,
      COUNT(*) AS accountCount
    FROM (
      SELECT
        a.id,
        (
          (CASE WHEN (:currencyId IS NULL OR :currencyId = a.currencyId) AND a.openingBalanceType = 'CREDIT' THEN a.openingBalance ELSE 0.0 END)
          + COALESCE(SUM(CASE WHEN t.type = 'CREDIT' THEN t.amount ELSE 0.0 END), 0.0)
        ) AS totalCredit,
        (
          (CASE WHEN (:currencyId IS NULL OR :currencyId = a.currencyId) AND a.openingBalanceType = 'DEBIT' THEN a.openingBalance ELSE 0.0 END)
          + COALESCE(SUM(CASE WHEN t.type = 'DEBIT' THEN t.amount ELSE 0.0 END), 0.0)
        ) AS totalDebit
      FROM accounts a
      LEFT JOIN transactions t
        ON t.accountId = a.id
        AND t.isArchived = 0
        AND t.currencyId = COALESCE(:currencyId, a.currencyId)
      WHERE (:categoryId IS NULL OR a.categoryId = :categoryId)
      GROUP BY a.id
    )
    """
  )
  fun getLedgerTotals(categoryId: Long?, currencyId: Long?): Flow<LedgerTotals>

  @Query("SELECT * FROM accounts WHERE id = :accountId LIMIT 1")
  fun getAccountById(accountId: Long): Flow<AccountEntity?>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAccount(account: AccountEntity): Long

  @Update
  suspend fun updateAccount(account: AccountEntity)

  @Query(
    """
    UPDATE accounts
    SET creditCeiling = :creditCeiling,
        isCreditCeilingEnabled = :isCreditCeilingEnabled,
        debitCeiling = :debitCeiling,
        isDebitCeilingEnabled = :isDebitCeilingEnabled,
        updatedAt = :updatedAt
    WHERE id = :accountId
    """
  )
  suspend fun updateAccountCeilings(
    accountId: Long,
    creditCeiling: Double,
    isCreditCeilingEnabled: Boolean,
    debitCeiling: Double,
    isDebitCeilingEnabled: Boolean,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE accounts SET autoMessageMode = :mode, updatedAt = :updatedAt WHERE id = :accountId")
  suspend fun updateAccountAutoMessageMode(
    accountId: Long,
    mode: AutoMessageAccountMode,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE accounts SET reminderTimestamp = :reminderTimestamp, updatedAt = :updatedAt WHERE id = :accountId")
  suspend fun updateAccountReminder(
    accountId: Long,
    reminderTimestamp: Long?,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE accounts SET updatedAt = :updatedAt WHERE id = :accountId")
  suspend fun touchAccount(accountId: Long, updatedAt: Long = System.currentTimeMillis())

  @Query("SELECT * FROM accounts")
  suspend fun getAllAccountsList(): List<AccountEntity>

  @Query(
    """
    UPDATE accounts
    SET openingBalance = :openingBalance,
        openingBalanceType = :openingBalanceType,
        updatedAt = :updatedAt
    WHERE id = :accountId
    """
  )
  suspend fun updateOpeningBalance(
    accountId: Long,
    openingBalance: Double,
    openingBalanceType: com.example.model.TransactionType,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Delete
  suspend fun deleteAccount(account: AccountEntity)

  @Query("DELETE FROM accounts WHERE id = :accountId")
  suspend fun deleteAccountById(accountId: Long): Int
}
