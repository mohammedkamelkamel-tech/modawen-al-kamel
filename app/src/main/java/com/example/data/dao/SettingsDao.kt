package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.model.AppSettingsEntity
import com.example.model.AutoMessageRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
  @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
  fun getAppSettings(): Flow<AppSettingsEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAppSettings(settings: AppSettingsEntity)

  @Query("SELECT * FROM auto_message_rules ORDER BY accountId ASC, id ASC")
  fun getAllAutoMessageRules(): Flow<List<AutoMessageRuleEntity>>

  @Query("SELECT * FROM auto_message_rules WHERE accountId IS NULL LIMIT 1")
  fun getGlobalAutoMessageRule(): Flow<AutoMessageRuleEntity?>

  @Query("SELECT * FROM auto_message_rules WHERE accountId = :accountId LIMIT 1")
  fun getAutoMessageRuleForAccount(accountId: Long): Flow<AutoMessageRuleEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAutoMessageRule(rule: AutoMessageRuleEntity): Long

  @Delete
  suspend fun deleteAutoMessageRule(rule: AutoMessageRuleEntity)
}
