package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.AccountDao
import com.example.data.dao.CategoryDao
import com.example.data.dao.CurrencyDao
import com.example.data.dao.SettingsDao
import com.example.data.dao.TransactionDao
import com.example.model.AccountEntity
import com.example.model.AppSettingsEntity
import com.example.model.AutoMessageChannel
import com.example.model.AutoMessageRuleEntity
import com.example.model.CategoryEntity
import com.example.model.CurrencyEntity
import com.example.model.TransactionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
  entities = [
    CategoryEntity::class,
    CurrencyEntity::class,
    AccountEntity::class,
    TransactionEntity::class,
    AutoMessageRuleEntity::class,
    AppSettingsEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class ModawenDatabase : RoomDatabase() {
  abstract fun categoryDao(): CategoryDao
  abstract fun currencyDao(): CurrencyDao
  abstract fun accountDao(): AccountDao
  abstract fun transactionDao(): TransactionDao
  abstract fun settingsDao(): SettingsDao

  companion object {
    const val DATABASE_NAME = "modawen_accounts.db"

    @Volatile
    private var INSTANCE: ModawenDatabase? = null

    fun getInstance(context: Context): ModawenDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
      }
    }

    fun closeAndReset() {
      synchronized(this) {
        INSTANCE?.close()
        INSTANCE = null
      }
    }

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        val existingColumns = mutableSetOf<String>()
        db.query("PRAGMA table_info(app_settings)").use { cursor ->
          val nameIdx = cursor.getColumnIndex("name")
          while (cursor.moveToNext()) {
            if (nameIdx >= 0) existingColumns += cursor.getString(nameIdx)
          }
        }
        if ("businessEmail" !in existingColumns) {
          db.execSQL("ALTER TABLE app_settings ADD COLUMN businessEmail TEXT NOT NULL DEFAULT ''")
        }
        if ("isLogoHidden" !in existingColumns) {
          db.execSQL("ALTER TABLE app_settings ADD COLUMN isLogoHidden INTEGER NOT NULL DEFAULT 0")
        }
        if ("signatureEnabled" !in existingColumns) {
          db.execSQL("ALTER TABLE app_settings ADD COLUMN signatureEnabled INTEGER NOT NULL DEFAULT 0")
        }
        if ("signatureUri" !in existingColumns) {
          db.execSQL("ALTER TABLE app_settings ADD COLUMN signatureUri TEXT")
        }
        if ("stampEnabled" !in existingColumns) {
          db.execSQL("ALTER TABLE app_settings ADD COLUMN stampEnabled INTEGER NOT NULL DEFAULT 0")
        }
        if ("stampUri" !in existingColumns) {
          db.execSQL("ALTER TABLE app_settings ADD COLUMN stampUri TEXT")
        }
      }
    }

    private fun buildDatabase(appContext: Context): ModawenDatabase {
      return Room.databaseBuilder(
        appContext,
        ModawenDatabase::class.java,
        DATABASE_NAME,
      )
        .addMigrations(MIGRATION_1_2)
        .addCallback(SeedDatabaseCallback())
        .build()
    }
  }

  private class SeedDatabaseCallback : Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
      super.onCreate(db)
      INSTANCE?.let { database ->
        CoroutineScope(Dispatchers.IO).launch {
          seedInitialData(database)
        }
      }
    }

    private suspend fun seedInitialData(database: ModawenDatabase) {
      val now = System.currentTimeMillis()
      val defaultCategories = listOf(
        CategoryEntity(name = "عام", isEnabled = true, sortOrder = 1, isSystemDefault = true, createdAt = now),
        CategoryEntity(name = "العملاء", isEnabled = true, sortOrder = 2, isSystemDefault = true, createdAt = now),
        CategoryEntity(name = "الموردين", isEnabled = true, sortOrder = 3, isSystemDefault = true, createdAt = now),
        CategoryEntity(name = "محطة ابو كامل", isEnabled = true, sortOrder = 4, isSystemDefault = true, createdAt = now),
        CategoryEntity(name = "نقاط البيع", isEnabled = true, sortOrder = 5, isSystemDefault = true, createdAt = now),
        CategoryEntity(name = "الأساسي", isEnabled = true, sortOrder = 6, isSystemDefault = true, createdAt = now),
      )
      database.categoryDao().insertCategories(defaultCategories)

      val defaultCurrencies = listOf(
        CurrencyEntity(name = "ريال", symbol = "ر.ي", exchangeRate = 1.0, isDefault = true, sortOrder = 1, createdAt = now),
        CurrencyEntity(name = "محلي", symbol = "محلي", exchangeRate = 1.0, isDefault = false, sortOrder = 2, createdAt = now),
        CurrencyEntity(name = "أجنبي", symbol = "$", exchangeRate = 1.0, isDefault = false, sortOrder = 3, createdAt = now),
        CurrencyEntity(name = "محطة الكامل", symbol = "ك.و", exchangeRate = 1.0, isDefault = false, sortOrder = 4, createdAt = now),
      )
      database.currencyDao().insertCurrencies(defaultCurrencies)

      database.settingsDao().upsertAppSettings(AppSettingsEntity())
      database.settingsDao().upsertAutoMessageRule(
        AutoMessageRuleEntity(
          accountId = null,
          channel = AutoMessageChannel.WHATSAPP_WITH_DETAILS,
          isEnabled = true,
          updatedAt = now,
        )
      )
    }
  }
}
