package com.example.data.repository

import com.example.data.dao.SettingsDao
import com.example.model.AppSettingsEntity
import com.example.model.AutoMessageRuleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsRepository(private val settingsDao: SettingsDao) {

  val appSettings: Flow<AppSettingsEntity> =
    settingsDao.getAppSettings().map { it ?: AppSettingsEntity() }

  val allAutoMessageRules: Flow<List<AutoMessageRuleEntity>> =
    settingsDao.getAllAutoMessageRules()

  val globalAutoMessageRule: Flow<AutoMessageRuleEntity?> =
    settingsDao.getGlobalAutoMessageRule()

  fun getAutoMessageRuleForAccount(accountId: Long): Flow<AutoMessageRuleEntity?> =
    settingsDao.getAutoMessageRuleForAccount(accountId)

  suspend fun saveAppSettings(settings: AppSettingsEntity) {
    settingsDao.upsertAppSettings(settings)
  }

  suspend fun saveAutoMessageRule(rule: AutoMessageRuleEntity): Long {
    return settingsDao.upsertAutoMessageRule(
      rule.copy(updatedAt = System.currentTimeMillis())
    )
  }

  suspend fun deleteAutoMessageRule(rule: AutoMessageRuleEntity) {
    settingsDao.deleteAutoMessageRule(rule)
  }
}
