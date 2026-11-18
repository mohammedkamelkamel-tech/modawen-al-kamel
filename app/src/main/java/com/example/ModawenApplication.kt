package com.example

import android.app.Application
import com.example.data.AutoBackupScheduler
import com.example.data.BackupExecutionCoordinator
import com.example.data.DatabaseBackupManager
import com.example.data.ModawenDatabase
import com.example.data.repository.AccountRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.CurrencyRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ModawenApplication : Application() {

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

  override fun onCreate() {
    super.onCreate()
    appScope.launch {
      runCatching {
        val settings = settingsRepository.appSettings.first()
        val enabled = settings.isAutoLocalBackupEnabled || settings.isDriveSyncEnabled
        AutoBackupScheduler.scheduleOrCancel(
          context = this@ModawenApplication,
          enabled = enabled,
          timeString = settings.autoLocalBackupTime,
          driveSyncEnabled = settings.isDriveSyncEnabled,
        )
        if (enabled && DatabaseBackupManager.shouldRunDailyAutoBackup(settings)) {
          BackupExecutionCoordinator.executeScheduledBackupWithResult(this@ModawenApplication)
        } else if (com.example.data.AutoBackupPreferences.getState(this@ModawenApplication).isDriveRetryPending) {
          AutoBackupScheduler.enqueueDriveRetryWhenConnected(this@ModawenApplication)
        }
      }
    }
  }

  fun reinitializeDatabase() {
    synchronized(this) {
      ModawenDatabase.closeAndReset()
      _database = ModawenDatabase.getInstance(this)
    }
  }
}
