package com.example.data.repository

import com.example.data.dao.AccountDao
import com.example.model.AccountEntity
import com.example.model.AccountSummary
import com.example.model.AutoMessageAccountMode
import com.example.model.LedgerTotals
import kotlinx.coroutines.flow.Flow

class AccountRepository(private val accountDao: AccountDao) {

  fun getAccountSummaries(
    categoryId: Long? = null,
    currencyId: Long? = null,
    searchQuery: String = "",
  ): Flow<List<AccountSummary>> {
    return accountDao.getAccountSummaries(
      categoryId = categoryId,
      currencyId = currencyId,
      searchQuery = searchQuery.trim(),
    )
  }

  fun getAccountSummaryById(accountId: Long, currencyId: Long? = null): Flow<AccountSummary?> {
    return accountDao.getAccountSummaryById(accountId = accountId, currencyId = currencyId)
  }

  fun getLedgerTotals(categoryId: Long? = null, currencyId: Long? = null): Flow<LedgerTotals> {
    return accountDao.getLedgerTotals(categoryId = categoryId, currencyId = currencyId)
  }

  fun getAccountById(accountId: Long): Flow<AccountEntity?> {
    return accountDao.getAccountById(accountId)
  }

  suspend fun insertAccount(account: AccountEntity): Long {
    val now = System.currentTimeMillis()
    return accountDao.insertAccount(
      account.copy(
        name = account.name.trim(),
        phoneNumber = account.phoneNumber.trim(),
        createdAt = now,
        updatedAt = now,
      )
    )
  }

  suspend fun updateAccount(account: AccountEntity) {
    accountDao.updateAccount(account.copy(updatedAt = System.currentTimeMillis()))
  }

  suspend fun updateAccountCeilings(
    accountId: Long,
    creditCeiling: Double,
    isCreditCeilingEnabled: Boolean,
    debitCeiling: Double,
    isDebitCeilingEnabled: Boolean,
  ) {
    accountDao.updateAccountCeilings(
      accountId = accountId,
      creditCeiling = creditCeiling,
      isCreditCeilingEnabled = isCreditCeilingEnabled,
      debitCeiling = debitCeiling,
      isDebitCeilingEnabled = isDebitCeilingEnabled,
    )
  }

  suspend fun updateAccountAutoMessageMode(accountId: Long, mode: AutoMessageAccountMode) {
    accountDao.updateAccountAutoMessageMode(accountId = accountId, mode = mode)
  }

  suspend fun getAllAccountsList(): List<AccountEntity> {
    return accountDao.getAllAccountsList()
  }

  suspend fun deleteAccount(account: AccountEntity) {
    accountDao.deleteAccount(account)
  }
}
