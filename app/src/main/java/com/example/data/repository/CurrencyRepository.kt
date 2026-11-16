package com.example.data.repository

import com.example.data.dao.CurrencyDao
import com.example.model.CurrencyEntity
import com.example.model.CurrencyWithCount
import kotlinx.coroutines.flow.Flow

class CurrencyRepository(private val currencyDao: CurrencyDao) {

  val allCurrenciesWithCount: Flow<List<CurrencyWithCount>> =
    currencyDao.getAllCurrenciesWithCount()

  val allCurrencies: Flow<List<CurrencyEntity>> =
    currencyDao.getAllCurrencies()

  val defaultCurrency: Flow<CurrencyEntity?> =
    currencyDao.getDefaultCurrency()

  fun getCurrencyById(currencyId: Long): Flow<CurrencyEntity?> =
    currencyDao.getCurrencyById(currencyId)

  suspend fun insertCurrency(
    name: String,
    symbol: String = "",
    exchangeRate: Double = 1.0,
    isDefault: Boolean = false,
  ): Long {
    val id = currencyDao.insertCurrency(
      CurrencyEntity(
        name = name.trim(),
        symbol = symbol.trim(),
        exchangeRate = exchangeRate,
        isDefault = false,
      )
    )
    if (isDefault) {
      currencyDao.setDefaultCurrency(id)
    }
    return id
  }

  suspend fun updateCurrency(currency: CurrencyEntity) {
    currencyDao.updateCurrency(currency)
  }

  suspend fun setDefaultCurrency(currencyId: Long) {
    currencyDao.setDefaultCurrency(currencyId)
  }

  suspend fun deleteCurrency(currency: CurrencyEntity) {
    currencyDao.deleteCurrency(currency)
  }
}
