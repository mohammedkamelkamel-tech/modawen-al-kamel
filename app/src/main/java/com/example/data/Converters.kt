package com.example.data

import androidx.room.TypeConverter
import com.example.model.AutoMessageAccountMode
import com.example.model.AutoMessageChannel
import com.example.model.SyncFrequency
import com.example.model.TransactionType
import com.example.model.WhatsAppPreference

class Converters {
  @TypeConverter
  fun fromTransactionType(value: TransactionType): String = value.name

  @TypeConverter
  fun toTransactionType(value: String): TransactionType =
    runCatching { TransactionType.valueOf(value) }.getOrDefault(TransactionType.DEBIT)

  @TypeConverter
  fun fromAutoMessageChannel(value: AutoMessageChannel): String = value.name

  @TypeConverter
  fun toAutoMessageChannel(value: String): AutoMessageChannel =
    runCatching { AutoMessageChannel.valueOf(value) }.getOrDefault(AutoMessageChannel.NONE)

  @TypeConverter
  fun fromWhatsAppPreference(value: WhatsAppPreference): String = value.name

  @TypeConverter
  fun toWhatsAppPreference(value: String): WhatsAppPreference =
    runCatching { WhatsAppPreference.valueOf(value) }.getOrDefault(WhatsAppPreference.STANDARD)

  @TypeConverter
  fun fromAutoMessageAccountMode(value: AutoMessageAccountMode): String = value.name

  @TypeConverter
  fun toAutoMessageAccountMode(value: String): AutoMessageAccountMode =
    runCatching { AutoMessageAccountMode.valueOf(value) }
      .getOrDefault(AutoMessageAccountMode.GLOBAL_DEFAULT)

  @TypeConverter
  fun fromSyncFrequency(value: SyncFrequency): String = value.name

  @TypeConverter
  fun toSyncFrequency(value: String): SyncFrequency =
    runCatching { SyncFrequency.valueOf(value) }.getOrDefault(SyncFrequency.DAILY)
}
