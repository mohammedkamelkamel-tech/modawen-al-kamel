package com.example

import android.app.Application
import com.example.data.ModawenDatabase
import com.example.data.repository.AccountRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.CurrencyRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TransactionRepository

class ModawenApplication : Application() {

  @Volatile
  private var _database: ModawenDatabase? = null

  val database: ModawenDatabase
    get() = _database ?: synchronized(this) {
      _database ?: ModawenDatabase.getInstance(this).also { _database = it }
    }

  val categoryRepository: CategoryRepository
    get() = CategoryRepository(database.categoryDao())

  val currencyRepository: CurrencyRepository
    get() = CurrencyRepository(database.currencyDao())

  val accountRepository: AccountRepository
    get() = AccountRepository(database.accountDao())

  val transactionRepository: TransactionRepository
    get() = TransactionRepository(database.transactionDao(), database.accountDao())

  val settingsRepository: SettingsRepository
    get() = SettingsRepository(database.settingsDao())

  fun reinitializeDatabase() {
    synchronized(this) {
      ModawenDatabase.closeAndReset()
      _database = ModawenDatabase.getInstance(this)
    }
  }
}
