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
import com.example.model.TransactionWithBalance
import com.example.model.WhatsAppPreference
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class AccountDetailLevel {
  BALANCE_ONLY,
  DETAILED,
  GLOBAL_DEFAULT,
  DISABLED,
}

enum class PreferredSendApp {
  SMS,
  WHATSAPP,
  CHOOSE_ON_SEND,
}

data class AccountAutoMessageConfig(
  val detailLevel: AccountDetailLevel = AccountDetailLevel.GLOBAL_DEFAULT,
  val preferredApp: PreferredSendApp = PreferredSendApp.CHOOSE_ON_SEND,
  val applyOnSendButtonTap: Boolean = false,
)

sealed interface ManualSendResolution {
  data class SendDirect(val channel: AutoMessageChannel) : ManualSendResolution
  data class PromptUser(val includeDetails: Boolean) : ManualSendResolution
  data object Disabled : ManualSendResolution
}

/**
 * خيار إشعار قابل للتحديد والمشاركة من نافذة «حدد نوع الإشعار»
 * (سواء إشعار الرصيد الإجمالي فقط أو إشعار تفصيلي لأي عملية في الحساب برصيدها التراكمي اللحظي).
 */
data class AccountNotificationOption(
  val id: String,
  val titleLabel: String,
  val isBalanceOnly: Boolean,
  val transaction: TransactionEntity? = null,
  val runningBalance: Double,
  val messageText: String,
)

/**
 * منسق ومُرسل رسائل الإشعارات عبر الواتساب والرسائل النصية SMS
 * باستخدام نصوص الإشعارات الافتراضية المخصصة في AppSettingsEntity.
 */
object MessageDispatcher {

  fun encodeConfigToTemplate(config: AccountAutoMessageConfig): String {
    return "DETAIL:${config.detailLevel.name}|APP:${config.preferredApp.name}"
  }

  fun toAccountMode(detailLevel: AccountDetailLevel): AutoMessageAccountMode {
    return when (detailLevel) {
      AccountDetailLevel.DISABLED -> AutoMessageAccountMode.ALWAYS_DISABLED
      AccountDetailLevel.GLOBAL_DEFAULT -> AutoMessageAccountMode.GLOBAL_DEFAULT
      AccountDetailLevel.BALANCE_ONLY,
      AccountDetailLevel.DETAILED -> AutoMessageAccountMode.ALWAYS_ENABLED
    }
  }

  fun toRuleChannel(
    config: AccountAutoMessageConfig,
    globalRule: AutoMessageRuleEntity?,
  ): AutoMessageChannel {
    val includeDetails = when (config.detailLevel) {
      AccountDetailLevel.BALANCE_ONLY -> false
      AccountDetailLevel.DETAILED -> true
      AccountDetailLevel.DISABLED -> return AutoMessageChannel.NONE
      AccountDetailLevel.GLOBAL_DEFAULT -> {
        globalRule?.channel != AutoMessageChannel.SMS_BALANCE &&
          globalRule?.channel != AutoMessageChannel.WHATSAPP_BALANCE
      }
    }
    return when (config.preferredApp) {
      PreferredSendApp.SMS -> {
        if (includeDetails) AutoMessageChannel.SMS_WITH_DETAILS else AutoMessageChannel.SMS_BALANCE
      }
      PreferredSendApp.WHATSAPP -> {
        if (includeDetails) AutoMessageChannel.WHATSAPP_WITH_DETAILS else AutoMessageChannel.WHATSAPP_BALANCE
      }
      PreferredSendApp.CHOOSE_ON_SEND -> {
        val globalIsSms = globalRule?.channel == AutoMessageChannel.SMS_BALANCE ||
          globalRule?.channel == AutoMessageChannel.SMS_WITH_DETAILS
        if (globalIsSms) {
          if (includeDetails) AutoMessageChannel.SMS_WITH_DETAILS else AutoMessageChannel.SMS_BALANCE
        } else {
          if (includeDetails) AutoMessageChannel.WHATSAPP_WITH_DETAILS else AutoMessageChannel.WHATSAPP_BALANCE
        }
      }
    }
  }

  fun decodeAccountAutoMessageConfig(
    accountMode: AutoMessageAccountMode,
    accountRule: AutoMessageRuleEntity?,
  ): AccountAutoMessageConfig {
    val raw = accountRule?.customTemplate.orEmpty()
    val detailFromTemplate = Regex("DETAIL:([A-Z_]+)").find(raw)?.groupValues?.getOrNull(1)
      ?.let { name -> runCatching { AccountDetailLevel.valueOf(name) }.getOrNull() }
    val appFromTemplate = Regex("APP:([A-Z_]+)").find(raw)?.groupValues?.getOrNull(1)
      ?.let { name -> runCatching { PreferredSendApp.valueOf(name) }.getOrNull() }

    val detailLevel = detailFromTemplate ?: when (accountMode) {
      AutoMessageAccountMode.ALWAYS_DISABLED -> AccountDetailLevel.DISABLED
      AutoMessageAccountMode.GLOBAL_DEFAULT -> AccountDetailLevel.GLOBAL_DEFAULT
      AutoMessageAccountMode.ALWAYS_ENABLED -> when (accountRule?.channel) {
        AutoMessageChannel.SMS_BALANCE,
        AutoMessageChannel.WHATSAPP_BALANCE -> AccountDetailLevel.BALANCE_ONLY
        else -> AccountDetailLevel.DETAILED
      }
    }

    val preferredApp = appFromTemplate ?: when (accountRule?.channel) {
      AutoMessageChannel.SMS_BALANCE,
      AutoMessageChannel.SMS_WITH_DETAILS -> PreferredSendApp.SMS
      AutoMessageChannel.WHATSAPP_BALANCE,
      AutoMessageChannel.WHATSAPP_WITH_DETAILS -> PreferredSendApp.WHATSAPP
      else -> PreferredSendApp.CHOOSE_ON_SEND
    }

    return AccountAutoMessageConfig(
      detailLevel = detailLevel,
      preferredApp = preferredApp,
      applyOnSendButtonTap = accountRule?.sendOnButtonTap ?: false,
    )
  }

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

  fun resolveAutoDispatchChannel(
    accountMode: AutoMessageAccountMode,
    accountRule: AutoMessageRuleEntity?,
    globalRule: AutoMessageRuleEntity?,
  ): AutoMessageChannel? {
    if (accountRule == null) {
      return resolveAutoDispatchChannel(accountMode, globalRule)
    }
    val config = decodeAccountAutoMessageConfig(accountMode, accountRule)
    if (config.detailLevel == AccountDetailLevel.DISABLED) return null

    if (config.detailLevel == AccountDetailLevel.GLOBAL_DEFAULT) {
      val rule = globalRule ?: AutoMessageRuleEntity()
      if (!rule.isEnabled || rule.channel == AutoMessageChannel.NONE) return null
      val includeDetails = rule.channel == AutoMessageChannel.SMS_WITH_DETAILS ||
        rule.channel == AutoMessageChannel.WHATSAPP_WITH_DETAILS
      return when (config.preferredApp) {
        PreferredSendApp.SMS -> {
          if (includeDetails) AutoMessageChannel.SMS_WITH_DETAILS else AutoMessageChannel.SMS_BALANCE
        }
        PreferredSendApp.WHATSAPP -> {
          if (includeDetails) AutoMessageChannel.WHATSAPP_WITH_DETAILS else AutoMessageChannel.WHATSAPP_BALANCE
        }
        PreferredSendApp.CHOOSE_ON_SEND -> rule.channel
      }
    }

    return toRuleChannel(config, globalRule)
  }

  fun resolveManualSendAction(
    accountMode: AutoMessageAccountMode,
    accountRule: AutoMessageRuleEntity?,
    globalRule: AutoMessageRuleEntity?,
  ): ManualSendResolution {
    val config = decodeAccountAutoMessageConfig(accountMode, accountRule)
    if (!config.applyOnSendButtonTap) {
      val fallbackChannel = globalRule?.channel?.takeIf { it != AutoMessageChannel.NONE }
        ?: AutoMessageChannel.WHATSAPP_WITH_DETAILS
      return ManualSendResolution.SendDirect(fallbackChannel)
    }

    if (config.detailLevel == AccountDetailLevel.DISABLED) {
      return ManualSendResolution.Disabled
    }

    val includeDetails = when (config.detailLevel) {
      AccountDetailLevel.BALANCE_ONLY -> false
      AccountDetailLevel.DETAILED -> true
      AccountDetailLevel.GLOBAL_DEFAULT -> {
        globalRule?.channel != AutoMessageChannel.SMS_BALANCE &&
          globalRule?.channel != AutoMessageChannel.WHATSAPP_BALANCE
      }
      AccountDetailLevel.DISABLED -> false
    }

    return when (config.preferredApp) {
      PreferredSendApp.SMS -> ManualSendResolution.SendDirect(
        if (includeDetails) AutoMessageChannel.SMS_WITH_DETAILS else AutoMessageChannel.SMS_BALANCE
      )
      PreferredSendApp.WHATSAPP -> ManualSendResolution.SendDirect(
        if (includeDetails) AutoMessageChannel.WHATSAPP_WITH_DETAILS else AutoMessageChannel.WHATSAPP_BALANCE
      )
      PreferredSendApp.CHOOSE_ON_SEND -> ManualSendResolution.PromptUser(includeDetails = includeDetails)
    }
  }

  fun dispatchBalanceNotification(
    context: Context,
    account: AccountSummary,
    settings: AppSettingsEntity,
    latestTransaction: TransactionEntity?,
    channel: AutoMessageChannel,
    runningBalanceOverride: Double? = null,
  ): Boolean {
    if (channel == AutoMessageChannel.NONE) return false
    val includeDetails = channel == AutoMessageChannel.SMS_WITH_DETAILS ||
      channel == AutoMessageChannel.WHATSAPP_WITH_DETAILS
    val message = formatBalanceNotification(
      account = account,
      settings = settings,
      latestTransaction = latestTransaction,
      includeDetails = includeDetails,
      runningBalanceOverride = runningBalanceOverride,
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
    runningBalanceOverride: Double? = null,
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

    val effectiveBalance = runningBalanceOverride ?: account.netBalance
    val totalLine = when {
      effectiveBalance > BALANCE_EPSILON ->
        "${settings.msgTotalCreditPhrase}: ${formatMoney(effectiveBalance)} ${account.currencyName}"
      effectiveBalance < -BALANCE_EPSILON ->
        "${settings.msgTotalDebitPhrase}: ${formatMoney(abs(effectiveBalance))} ${account.currencyName}"
      else -> "الرصيد متزن: 0 ${account.currencyName}"
    }
    sb.append(totalLine)
    return sb.toString()
  }

  private const val BALANCE_EPSILON = 0.0001
  private const val MULTI_NOTIFICATION_SEPARATOR = "\n\n━━━━━━━━━━\n\n"

  /**
   * بناء قائمة الإشعارات المتاحة للمشاركة لحساب معين:
   * - الخيار الأول: إشعار بالرصيد الإجمالي فقط.
   * - الخيارات التالية: إشعار لكل عملية في الحساب (من الأحدث إلى الأقدم) مع رصيدها التراكمي اللحظي الدقيق.
   */
  fun buildAccountNotificationOptions(
    account: AccountSummary,
    transactions: List<TransactionWithBalance>,
    settings: AppSettingsEntity,
  ): List<AccountNotificationOption> {
    val result = mutableListOf<AccountNotificationOption>()

    val balanceOnlyText = formatBalanceNotification(
      account = account,
      settings = settings,
      latestTransaction = null,
      includeDetails = false,
      runningBalanceOverride = account.netBalance,
    )
    result += AccountNotificationOption(
      id = "balance_only",
      titleLabel = "إشعار بالرصيد الإجمالي فقط",
      isBalanceOnly = true,
      transaction = null,
      runningBalance = account.netBalance,
      messageText = balanceOnlyText,
    )

    val newestFirst = transactions.sortedWith(
      compareByDescending<TransactionWithBalance> { it.transaction.timestamp }
        .thenByDescending { it.transaction.id }
    )

    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    newestFirst.forEachIndexed { index, row ->
      val tx = row.transaction
      val typeLabel = if (tx.type == TransactionType.CREDIT) settings.creditLabel else settings.debitLabel
      val dateLabel = dateFmt.format(Date(tx.timestamp))
      val labelPrefix = if (index == 0) "آخر عملية" else "عملية سابقة"
      val txMessage = formatBalanceNotification(
        account = account,
        settings = settings,
        latestTransaction = tx,
        includeDetails = true,
        runningBalanceOverride = row.runningBalance,
      )
      result += AccountNotificationOption(
        id = "tx_${tx.id}",
        titleLabel = "$labelPrefix • ${formatMoney(tx.amount)} ${account.currencyName} ($typeLabel) • $dateLabel",
        isBalanceOnly = false,
        transaction = tx,
        runningBalance = row.runningBalance,
        messageText = txMessage,
      )
    }

    return result
  }

  /**
   * دمج الإشعارات المحددة في نص واحد منسّق للمشاركة:
   * - عند اختيار إشعار واحد يُعاد نصه كما هو دون فواصل.
   * - عند اختيار عدة إشعارات تُرتب العمليات زمنياً (من الأقدم إلى الأحدث) ويوضع إشعار الرصيد الإجمالي في النهاية إن كان محدداً.
   */
  fun combineSelectedNotifications(
    selectedOptions: List<AccountNotificationOption>,
  ): String {
    if (selectedOptions.isEmpty()) return ""
    if (selectedOptions.size == 1) return selectedOptions.first().messageText

    val txItems = selectedOptions
      .filter { !it.isBalanceOnly && it.transaction != null }
      .sortedWith(
        compareBy<AccountNotificationOption> { it.transaction?.timestamp ?: 0L }
          .thenBy { it.transaction?.id ?: 0L }
      )
    val balanceItems = selectedOptions.filter { it.isBalanceOnly }
    val ordered = txItems + balanceItems
    return ordered.joinToString(MULTI_NOTIFICATION_SEPARATOR) { it.messageText }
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
