package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.net.toUri
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
import com.example.model.AutoMessageAccountMode
import com.example.model.AutoMessageChannel
import com.example.model.AutoMessageRuleEntity
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import com.example.model.WhatsAppPreference
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * منسق ومُرسل رسائل الإشعارات عبر الواتساب والرسائل النصية SMS
 * باستخدام نصوص الإشعارات الافتراضية المخصصة في AppSettingsEntity.
 */
object MessageDispatcher {

  fun resolveAutoDispatchChannel(
    accountMode: AutoMessageAccountMode,
    globalRule: AutoMessageRuleEntity?,
  ): AutoMessageChannel? {
    if (accountMode == AutoMessageAccountMode.ALWAYS_DISABLED) return null
    val rule = globalRule ?: AutoMessageRuleEntity()
    if (!rule.isEnabled && accountMode != AutoMessageAccountMode.ALWAYS_ENABLED) return null
    return when (rule.channel) {
      AutoMessageChannel.NONE -> {
        if (accountMode == AutoMessageAccountMode.ALWAYS_ENABLED) {
          AutoMessageChannel.WHATSAPP_WITH_DETAILS
        } else {
          null
        }
      }
      else -> rule.channel
    }
  }

  fun dispatchBalanceNotification(
    context: Context,
    account: AccountSummary,
    settings: AppSettingsEntity,
    latestTransaction: TransactionEntity?,
    channel: AutoMessageChannel,
  ): Boolean {
    if (channel == AutoMessageChannel.NONE) return false
    val includeDetails = channel == AutoMessageChannel.SMS_WITH_DETAILS ||
      channel == AutoMessageChannel.WHATSAPP_WITH_DETAILS
    val message = formatBalanceNotification(
      account = account,
      settings = settings,
      latestTransaction = latestTransaction,
      includeDetails = includeDetails,
    )
    when (channel) {
      AutoMessageChannel.SMS_BALANCE,
      AutoMessageChannel.SMS_WITH_DETAILS -> {
        sendViaSms(
          context = context,
          message = message,
          phoneNumber = account.phoneNumber,
        )
      }
      AutoMessageChannel.WHATSAPP_BALANCE,
      AutoMessageChannel.WHATSAPP_WITH_DETAILS -> {
        sendViaWhatsApp(
          context = context,
          message = message,
          phoneNumber = account.phoneNumber,
          preference = settings.whatsappPreference,
        )
      }
      AutoMessageChannel.NONE -> return false
    }
    return true
  }

  fun formatBalanceNotification(
    account: AccountSummary,
    settings: AppSettingsEntity,
    latestTransaction: TransactionEntity? = null,
    includeDetails: Boolean = true,
  ): String {
    val sb = StringBuilder()
    sb.appendLine("${settings.msgIntro} ${settings.msgBusinessName}")
    sb.appendLine("الأخ/ ${account.name}")

    if (includeDetails && latestTransaction != null) {
      val txPhrase = if (latestTransaction.type == TransactionType.DEBIT) {
        settings.msgDebitPhrase
      } else {
        settings.msgCreditPhrase
      }
      val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .format(Date(latestTransaction.timestamp))
      sb.appendLine("$txPhrase: ${formatMoney(latestTransaction.amount)} ${account.currencyName}")
      if (latestTransaction.details.isNotBlank()) {
        sb.appendLine("التفاصيل: ${latestTransaction.details}")
      }
      sb.appendLine("التاريخ: $dateStr")
    }

    val totalLine = when {
      account.netBalance > 0.0 ->
        "${settings.msgTotalCreditPhrase}: ${formatMoney(account.netBalance)} ${account.currencyName}"
      account.netBalance < 0.0 ->
        "${settings.msgTotalDebitPhrase}: ${formatMoney(abs(account.netBalance))} ${account.currencyName}"
      else -> "الرصيد متزن: 0 ${account.currencyName}"
    }
    sb.append(totalLine)
    return sb.toString()
  }

  fun sendViaWhatsApp(
    context: Context,
    message: String,
    phoneNumber: String = "",
    preference: WhatsAppPreference = WhatsAppPreference.STANDARD,
  ) {
    val normalizedPhone = normalizeWhatsAppPhone(phoneNumber)
    val preferredPackage = when (preference) {
      WhatsAppPreference.STANDARD -> "com.whatsapp"
      WhatsAppPreference.BUSINESS -> "com.whatsapp.w4b"
    }
    val alternatePackage = when (preference) {
      WhatsAppPreference.STANDARD -> "com.whatsapp.w4b"
      WhatsAppPreference.BUSINESS -> "com.whatsapp"
    }
    val targetPackage = when {
      isAppInstalled(context, preferredPackage) -> preferredPackage
      isAppInstalled(context, alternatePackage) -> alternatePackage
      else -> null
    }

    if (targetPackage != null && normalizedPhone.isNotEmpty()) {
      val encodedMsg = URLEncoder.encode(message, "UTF-8")
      val waUri = "https://api.whatsapp.com/send?phone=$normalizedPhone&text=$encodedMsg".toUri()
      val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
        setPackage(targetPackage)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      runCatching {
        context.startActivity(intent)
        return
      }
    }

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, message)
      if (targetPackage != null) {
        setPackage(targetPackage)
      }
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    runCatching {
      context.startActivity(sendIntent)
    }.onFailure {
      val fallback = Intent.createChooser(
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, message)
        },
        "إرسال عبر واتساب",
      ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(fallback)
    }
  }

  internal fun normalizeWhatsAppPhone(phoneNumber: String): String {
    var digits = phoneNumber.filter { it.isDigit() }
    if (digits.startsWith("00")) {
      digits = digits.drop(2)
    }
    if (digits.length == 9 && digits.startsWith("7")) {
      digits = "967$digits"
    }
    return digits
  }

  fun sendViaSms(
    context: Context,
    message: String,
    phoneNumber: String = "",
  ) {
    val uri = "smsto:${phoneNumber.trim()}".toUri()
    val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
      putExtra("sms_body", message)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
      context.startActivity(intent)
    }.onFailure {
      val fallback = Intent.createChooser(
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, message)
        },
        "إرسال رسالة نصية",
      ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(fallback)
    }
  }

  private fun isAppInstalled(context: Context, packageName: String): Boolean {
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(packageName, 0)
      }
      true
    }.getOrDefault(false)
  }

  private fun formatMoney(value: Double): String {
    return NumberFormat.getNumberInstance(Locale.US).apply {
      maximumFractionDigits = 2
      minimumFractionDigits = 0
    }.format(value)
  }
}
