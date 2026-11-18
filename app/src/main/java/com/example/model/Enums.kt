package com.example.model

/**
 * نوع العملية المالية أو الرصيد الافتتاحي:
 * CREDIT -> له (دائن)
 * DEBIT  -> عليه (مدين)
 */
enum class TransactionType {
  CREDIT,
  DEBIT,
}

/**
 * قناة الإشعارات والرسائل التلقائية للعملاء والموردين.
 */
enum class AutoMessageChannel {
  NONE,
  SMS_BALANCE,
  SMS_WITH_DETAILS,
  WHATSAPP_BALANCE,
  WHATSAPP_WITH_DETAILS;

  val labelAr: String
    get() = when (this) {
      NONE -> "بدون إشعار تلقائي"
      SMS_BALANCE -> "رسالة نصية SMS (الرصيد فقط)"
      SMS_WITH_DETAILS -> "رسالة نصية SMS (مع التفاصيل)"
      WHATSAPP_BALANCE -> "واتساب (الرصيد فقط)"
      WHATSAPP_WITH_DETAILS -> "واتساب (مع التفاصيل)"
    }
}

/**
 * إصدار تطبيق واتساب المفضل لإرسال الإشعارات والتقارير.
 */
enum class WhatsAppPreference {
  STANDARD,
  BUSINESS,
}

/**
 * وضع الرسائل التلقائية على مستوى الحساب.
 */
enum class AutoMessageAccountMode {
  GLOBAL_DEFAULT,
  ALWAYS_ENABLED,
  ALWAYS_DISABLED,
}

/**
 * وتيرة مزامنة النسخة الاحتياطية مع جوجل درايف.
 */
enum class SyncFrequency {
  DAILY,
  MONTHLY,
}
