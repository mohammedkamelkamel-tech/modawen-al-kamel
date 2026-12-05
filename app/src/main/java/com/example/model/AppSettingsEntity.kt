package com.example.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * جدول الإعدادات العامة للتطبيق والبيانات الشخصية وقوالب الإشعارات (AppSettings):
 * يخزن سطراً واحداً (id = 1) لجميع تفضيلات النظام، الأمان، التسميات، النسخ الاحتياطي، وترويسة التقارير.
 */
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
  @PrimaryKey val id: Int = 1,
  // إعدادات الأمان والواجهة
  val isFingerprintEnabled: Boolean = false,
  val isPasswordEnabled: Boolean = false,
  val passwordHash: String = "",
  val pinAccountsOnSearch: Boolean = true,
  val showAmountInWords: Boolean = true,
  val showAccountCeilingOnAdd: Boolean = true,
  val enableNotificationSound: Boolean = true,
  val showTimeInTransactions: Boolean = true,
  // تسميات الدائن والمدين والقيم الافتراضية
  val debitLabel: String = "عليه",
  val creditLabel: String = "له",
  val defaultTransactionType: TransactionType = TransactionType.DEBIT,
  val defaultCurrencyId: Long = 1L,
  // قوالب الرسائل التلقائية
  val msgIntro: String = "إشعار من",
  val msgBusinessName: String = "شبكة الكامل",
  val msgDebitPhrase: String = "عليك مبلغ وقدره",
  val msgCreditPhrase: String = "لك مبلغ وقدره",
  val msgTotalDebitPhrase: String = "الإجمالي عليك",
  val msgTotalCreditPhrase: String = "الإجمالي لك",
  val whatsappPreference: WhatsAppPreference = WhatsAppPreference.STANDARD,
  // النسخ الاحتياطي التلقائي ومزامنة جوجل درايف
  val driveAccountEmail: String = "",
  val isDriveSyncEnabled: Boolean = false,
  val driveSyncFrequency: SyncFrequency = SyncFrequency.DAILY,
  val notifyOnDriveSync: Boolean = true,
  val lastDriveSyncAt: Long? = null,
  val isAutoLocalBackupEnabled: Boolean = false,
  val autoLocalBackupTime: String = "02:30:00",
  val lastAutoLocalBackupAt: Long? = null,
  // البيانات الشخصية وترويسة التقارير
  val businessNameAr: String = "شبكة الكامل نت",
  val businessNameEn: String = "Al-Kamel_Net",
  val businessAddressAr: String = "",
  val businessAddressEn: String = "",
  val businessPhone: String = "",
  val businessEmail: String = "",
  val businessLogoUri: String? = null,
  val isLogoHidden: Boolean = false,
  val signatureEnabled: Boolean = false,
  val signatureUri: String? = null,
  val stampEnabled: Boolean = false,
  val stampUri: String? = null,
  // الإغلاق السنوي
  val lastAnnualClosingAt: Long? = null,
)
