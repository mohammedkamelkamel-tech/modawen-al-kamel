package com.example.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * جدول العمليات التلقائية وإعدادات الإشعارات والتذكير (AutoMessageRules):
 * يضبط قواعد الإرسال التلقائي عبر SMS أو واتساب والتنبيهات المجدولة لكل حساب أو بشكل عام.
 */
@Entity(
  tableName = "auto_message_rules",
  foreignKeys = [
    ForeignKey(
      entity = AccountEntity::class,
      parentColumns = ["id"],
      childColumns = ["accountId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["accountId"], unique = true),
  ],
)
data class AutoMessageRuleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val accountId: Long? = null,
  val channel: AutoMessageChannel = AutoMessageChannel.WHATSAPP_WITH_DETAILS,
  val whatsappPreference: WhatsAppPreference = WhatsAppPreference.STANDARD,
  val sendOnButtonTap: Boolean = false,
  val isEnabled: Boolean = true,
  val reminderIntervalDays: Int = 0,
  val nextReminderAt: Long? = null,
  val customTemplate: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
)
