package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AccountAutoMessageConfig
import com.example.data.AccountDetailLevel
import com.example.data.AppSecurityManager
import com.example.data.ManualSendResolution
import com.example.data.MessageDispatcher
import com.example.data.ReportExportFormat
import com.example.data.ReportExporter
import com.example.data.ReportRequest
import com.example.data.ReportType
import com.example.data.repository.AccountRepository
import com.example.data.repository.CurrencyRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TransactionRepository
import com.example.model.AccountEntity
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
import com.example.model.AutoMessageAccountMode
import com.example.model.AutoMessageChannel
import com.example.model.AutoMessageRuleEntity
import com.example.model.CurrencyEntity
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import com.example.model.TransactionWithBalance
import com.example.model.WhatsAppPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AccountDetailsUiData(
  val accountEntity: AccountEntity,
  val accountSummary: AccountSummary,
  val transactions: List<TransactionWithBalance>,
  val allTransactions: List<TransactionWithBalance> = transactions,
  val currencies: List<CurrencyEntity>,
  val appSettings: AppSettingsEntity,
  val globalAutoRule: AutoMessageRuleEntity? = null,
  val accountAutoRule: AutoMessageRuleEntity? = null,
  val allAccounts: List<AccountSummary> = emptyList(),
  val selectedCurrencyId: Long?,
  val searchQuery: String,
  val showTimeInRows: Boolean,
  val sortDescending: Boolean,
  val dateFilterRange: Pair<Long, Long>? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailsViewModel(
  private val accountId: Long,
  private val accountRepository: AccountRepository,
  private val transactionRepository: TransactionRepository,
  private val currencyRepository: CurrencyRepository,
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  private val _selectedCurrencyId = MutableStateFlow<Long?>(null)
  private val _searchQuery = MutableStateFlow("")
  private val _showTimeOverride = MutableStateFlow<Boolean?>(null)
  private val _sortDescending = MutableStateFlow(true)
  private val _dateFilterRange = MutableStateFlow<Pair<Long, Long>?>(null)

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private val _lastAddedTransactionId = MutableStateFlow<Long?>(null)
  val lastAddedTransactionId: StateFlow<Long?> = _lastAddedTransactionId.asStateFlow()

  private val filterFlow = combine(
    _selectedCurrencyId,
    _searchQuery,
    _showTimeOverride,
    _sortDescending,
    _dateFilterRange,
  ) { curId, query, showTime, sortDesc, dateRange ->
    DetailsFilters(curId, query, showTime, sortDesc, dateRange)
  }

  private val settingsBundleFlow = combine(
    settingsRepository.appSettings,
    settingsRepository.globalAutoMessageRule,
    settingsRepository.getAutoMessageRuleForAccount(accountId),
  ) { settings, globalRule, accountRule ->
    SettingsBundle(settings, globalRule, accountRule)
  }

  private val summaryFlow: Flow<AccountSummary?> = _selectedCurrencyId.flatMapLatest { curId ->
    accountRepository.getAccountSummaryById(accountId = accountId, currencyId = curId)
  }

  private val transactionsFlow: Flow<List<TransactionWithBalance>> =
    _selectedCurrencyId.flatMapLatest { curId ->
      transactionRepository.getTransactionsWithRunningBalance(
        accountId = accountId,
        currencyId = curId,
      )
    }

  val uiState: StateFlow<UiState<AccountDetailsUiData>> = combine(
    accountRepository.getAccountById(accountId),
    summaryFlow,
    transactionsFlow,
    currencyRepository.allCurrencies,
    settingsBundleFlow,
    accountRepository.getAccountSummaries(null, null, ""),
    filterFlow,
  ) { args ->
    val entity = args[0] as AccountEntity?
    val summary = args[1] as AccountSummary?
    @Suppress("UNCHECKED_CAST")
    val allTransactions = args[2] as List<TransactionWithBalance>
    @Suppress("UNCHECKED_CAST")
    val currencies = args[3] as List<CurrencyEntity>
    val settingsBundle = args[4] as SettingsBundle
    @Suppress("UNCHECKED_CAST")
    val allAccounts = args[5] as List<AccountSummary>
    val filters = args[6] as DetailsFilters

    if (entity == null || summary == null) {
      return@combine null
    }

    val filteredTx = allTransactions
      .filter { row ->
        val matchesQuery = filters.searchQuery.isBlank() ||
          row.transaction.details.contains(filters.searchQuery, ignoreCase = true) ||
          row.transaction.amount.toString().contains(filters.searchQuery)
        val matchesDate = filters.dateRange == null ||
          row.transaction.timestamp in filters.dateRange.first..filters.dateRange.second
        matchesQuery && matchesDate
      }
      .let { list ->
        if (filters.sortDescending) list else list.reversed()
      }

    AccountDetailsUiData(
      accountEntity = entity,
      accountSummary = summary,
      transactions = filteredTx,
      allTransactions = allTransactions,
      currencies = currencies,
      appSettings = settingsBundle.appSettings,
      globalAutoRule = settingsBundle.globalRule,
      accountAutoRule = settingsBundle.accountRule,
      allAccounts = allAccounts,
      selectedCurrencyId = filters.currencyId,
      searchQuery = filters.searchQuery,
      showTimeInRows = filters.showTime ?: settingsBundle.appSettings.showTimeInTransactions,
      sortDescending = filters.sortDescending,
      dateFilterRange = filters.dateRange,
    )
  }
    .map { data ->
      if (data == null) UiState.Error("تعذر العثور على الحساب المطلوب")
      else UiState.Success(data)
    }
    .catch { emit(UiState.Error(it.localizedMessage ?: "حدث خطأ أثناء تحميل كشف الحساب", it)) }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = UiState.Loading,
    )

  fun onSearchQueryChange(query: String) {
    _searchQuery.value = query
  }

  fun selectCurrencyFilter(currencyId: Long?) {
    _selectedCurrencyId.value = currencyId
  }

  fun toggleShowTime() {
    val current = (uiState.value as? UiState.Success)?.data?.showTimeInRows ?: true
    _showTimeOverride.value = !current
  }

  fun toggleSortOrder() {
    _sortDescending.value = !_sortDescending.value
  }

  fun setDisplayOptions(showTime: Boolean, sortDescending: Boolean) {
    _showTimeOverride.value = showTime
    _sortDescending.value = sortDescending
    _statusMessage.value = "تم تحديث طريقة عرض العمليات"
  }

  fun setDateFilter(startMillis: Long?, endMillis: Long?) {
    _dateFilterRange.value = if (startMillis != null && endMillis != null) {
      startMillis to endMillis
    } else {
      null
    }
    _statusMessage.value = if (_dateFilterRange.value != null) {
      "تم تطبيق فلتر البحث بالتاريخ"
    } else {
      "تم عرض جميع التواريخ"
    }
  }

  fun addTransaction(
    currencyId: Long,
    amount: Double,
    type: TransactionType,
    timestamp: Long,
    details: String,
    attachmentUri: String?,
    context: Context? = null,
    sendAutoNotification: Boolean = true,
  ) {
    if (amount <= 0.0) return
    val snapshot = (uiState.value as? UiState.Success)?.data
    viewModelScope.launch {
      val cleanDetails = details.trim()
      val newTx = TransactionEntity(
        accountId = accountId,
        currencyId = currencyId,
        amount = amount,
        type = type,
        timestamp = timestamp,
        details = cleanDetails,
        attachmentUri = attachmentUri,
      )
      val insertedId = transactionRepository.insertTransaction(newTx)
      val savedTx = newTx.copy(id = insertedId)

      // التأكد من عدم إخفاء القيد الجديد بسبب فلاتر نشطة (بحث / تاريخ / عملة مختلفة)
      if (_selectedCurrencyId.value != null && _selectedCurrencyId.value != currencyId) {
        _selectedCurrencyId.value = currencyId
      }
      val activeQuery = _searchQuery.value
      if (activeQuery.isNotBlank() &&
        !cleanDetails.contains(activeQuery, ignoreCase = true) &&
        !amount.toString().contains(activeQuery)
      ) {
        _searchQuery.value = ""
      }
      val activeRange = _dateFilterRange.value
      if (activeRange != null && timestamp !in activeRange.first..activeRange.second) {
        _dateFilterRange.value = null
      }
      _lastAddedTransactionId.value = insertedId

      val settings = snapshot?.appSettings ?: settingsRepository.appSettings.first()
      if (context != null) {
        AppSecurityManager.playNotificationSoundIfEnabled(context, settings.enableNotificationSound)
      }

      if (context != null && sendAutoNotification) {
        val accountEntity = snapshot?.accountEntity
          ?: accountRepository.getAccountById(accountId).first()
        val accountRule = snapshot?.accountAutoRule
          ?: settingsRepository.getAutoMessageRuleForAccount(accountId).first()
        val globalRule = snapshot?.globalAutoRule
          ?: settingsRepository.globalAutoMessageRule.first()
        val channel = accountEntity?.let {
          MessageDispatcher.resolveAutoDispatchChannel(
            accountMode = it.autoMessageMode,
            accountRule = accountRule,
            globalRule = globalRule,
          )
        }
        if (channel != null) {
          val freshSummary = withContext(Dispatchers.IO) {
            accountRepository.getAccountSummaryById(
              accountId = accountId,
              currencyId = currencyId,
            ).first() ?: accountRepository.getAccountSummaryById(accountId, null).first()
          }
          if (freshSummary != null) {
            val txRunningBalance = withContext(Dispatchers.IO) {
              transactionRepository.getRunningBalancesMap(
                accountId = accountId,
                currencyId = freshSummary.currencyId,
              )[savedTx.id]
            }
            MessageDispatcher.dispatchBalanceNotification(
              context = context,
              account = freshSummary,
              settings = settings,
              latestTransaction = savedTx,
              channel = channel,
              runningBalanceOverride = txRunningBalance,
            )
          }
        }
      }

      _statusMessage.value = "تم إضافة العملية بنجاح"
    }
  }

  fun updateTransaction(
    existing: TransactionEntity,
    currencyId: Long,
    amount: Double,
    type: TransactionType,
    timestamp: Long,
    details: String,
    attachmentUri: String?,
  ) {
    if (amount <= 0.0) return
    viewModelScope.launch {
      transactionRepository.updateTransaction(
        existing.copy(
          currencyId = currencyId,
          amount = amount,
          type = type,
          timestamp = timestamp,
          details = details.trim(),
          attachmentUri = attachmentUri,
        )
      )
      _statusMessage.value = "تم تعديل العملية بنجاح"
    }
  }

  fun deleteTransaction(transaction: TransactionEntity) {
    viewModelScope.launch {
      transactionRepository.deleteTransaction(transaction)
      _statusMessage.value = "تم حذف العملية"
    }
  }

  fun toggleCreditCeiling(enabled: Boolean) {
    val entity = (uiState.value as? UiState.Success)?.data?.accountEntity ?: return
    viewModelScope.launch {
      accountRepository.updateAccountCeilings(
        accountId = entity.id,
        creditCeiling = entity.creditCeiling,
        isCreditCeilingEnabled = enabled,
        debitCeiling = entity.debitCeiling,
        isDebitCeilingEnabled = entity.isDebitCeilingEnabled,
      )
    }
  }

  fun toggleDebitCeiling(enabled: Boolean) {
    val entity = (uiState.value as? UiState.Success)?.data?.accountEntity ?: return
    viewModelScope.launch {
      accountRepository.updateAccountCeilings(
        accountId = entity.id,
        creditCeiling = entity.creditCeiling,
        isCreditCeilingEnabled = entity.isCreditCeilingEnabled,
        debitCeiling = entity.debitCeiling,
        isDebitCeilingEnabled = enabled,
      )
    }
  }

  fun updateCeilings(creditCeiling: Double, debitCeiling: Double) {
    val entity = (uiState.value as? UiState.Success)?.data?.accountEntity ?: return
    viewModelScope.launch {
      accountRepository.updateAccountCeilings(
        accountId = entity.id,
        creditCeiling = creditCeiling,
        isCreditCeilingEnabled = creditCeiling > 0.0 || entity.isCreditCeilingEnabled,
        debitCeiling = debitCeiling,
        isDebitCeilingEnabled = debitCeiling > 0.0 || entity.isDebitCeilingEnabled,
      )
      _statusMessage.value = "تم تحديث سقف الحساب"
    }
  }

  fun updateAccountAutoMessageMode(mode: AutoMessageAccountMode) {
    viewModelScope.launch {
      accountRepository.updateAccountAutoMessageMode(accountId = accountId, mode = mode)
      _statusMessage.value = "تم تحديث إعداد الرسائل التلقائية للحساب"
    }
  }

  fun saveAccountAutoMessageConfig(config: AccountAutoMessageConfig) {
    val data = (uiState.value as? UiState.Success)?.data
    viewModelScope.launch {
      val settings = data?.appSettings ?: settingsRepository.appSettings.first()
      val globalRule = data?.globalAutoRule ?: settingsRepository.globalAutoMessageRule.first()
      val existingRule = data?.accountAutoRule ?: settingsRepository.getAutoMessageRuleForAccount(accountId).first()
      val mode = MessageDispatcher.toAccountMode(config.detailLevel)

      withContext(Dispatchers.IO) {
        accountRepository.updateAccountAutoMessageMode(accountId = accountId, mode = mode)
        settingsRepository.saveAutoMessageRule(
          AutoMessageRuleEntity(
            id = existingRule?.id ?: 0L,
            accountId = accountId,
            channel = MessageDispatcher.toRuleChannel(config, globalRule),
            whatsappPreference = existingRule?.whatsappPreference ?: settings.whatsappPreference,
            sendOnButtonTap = config.applyOnSendButtonTap,
            isEnabled = config.detailLevel != AccountDetailLevel.DISABLED,
            reminderIntervalDays = existingRule?.reminderIntervalDays ?: 0,
            nextReminderAt = existingRule?.nextReminderAt,
            customTemplate = MessageDispatcher.encodeConfigToTemplate(config),
          )
        )
      }
      _statusMessage.value = "تم حفظ إعدادات الرسائل التلقائية على مستوى الحساب"
    }
  }

  fun saveWhatsAppPreference(preference: WhatsAppPreference) {
    val data = (uiState.value as? UiState.Success)?.data
    viewModelScope.launch {
      val settings = data?.appSettings ?: settingsRepository.appSettings.first()
      val existingAccountRule = data?.accountAutoRule ?: settingsRepository.getAutoMessageRuleForAccount(accountId).first()
      withContext(Dispatchers.IO) {
        settingsRepository.saveAppSettings(settings.copy(whatsappPreference = preference))
        if (existingAccountRule != null) {
          settingsRepository.saveAutoMessageRule(
            existingAccountRule.copy(whatsappPreference = preference)
          )
        }
      }
      _statusMessage.value = if (preference == WhatsAppPreference.BUSINESS) {
        "تم تعيين واتساب للأعمال كنسخة افتراضية للإرسال"
      } else {
        "تم تعيين واتساب العادي كنسخة افتراضية للإرسال"
      }
    }
  }

  fun saveAccountReminder(timestampMillis: Long?) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        accountRepository.updateAccountReminder(accountId = accountId, reminderTimestamp = timestampMillis)
      }
      _statusMessage.value = if (timestampMillis != null) {
        "تم حفظ تذكير الحساب بنجاح"
      } else {
        "تم مسح تذكير الحساب"
      }
    }
  }

  fun transferAmount(
    targetAccountId: Long,
    targetAccountName: String,
    currencyId: Long,
    amount: Double,
    details: String,
  ) {
    val data = (uiState.value as? UiState.Success)?.data ?: return
    if (amount <= 0.0 || targetAccountId == accountId) return
    viewModelScope.launch {
      val success = withContext(Dispatchers.IO) {
        transactionRepository.transferBetweenAccounts(
          fromAccountId = accountId,
          fromAccountName = data.accountSummary.name,
          toAccountId = targetAccountId,
          toAccountName = targetAccountName,
          currencyId = currencyId,
          amount = amount,
          details = details,
        )
      }
      if (success) {
        if (_selectedCurrencyId.value != null && _selectedCurrencyId.value != currencyId) {
          _selectedCurrencyId.value = currencyId
        }
        val latestId = withContext(Dispatchers.IO) {
          transactionRepository.getTransactionsForAccount(accountId, _selectedCurrencyId.value)
            .first()
            .firstOrNull()?.id
        }
        if (latestId != null) {
          _lastAddedTransactionId.value = latestId
        }
        _statusMessage.value = "تم تحويل المبلغ إلى «$targetAccountName» بنجاح"
      } else {
        _statusMessage.value = "تعذر إتمام عملية التحويل"
      }
    }
  }

  fun updateAccountInfo(
    name: String,
    phoneNumber: String,
    categoryId: Long,
    currencyId: Long,
  ) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    viewModelScope.launch {
      val updated = withContext(Dispatchers.IO) {
        accountRepository.updateAccountInfo(
          accountId = accountId,
          name = cleanName,
          phoneNumber = phoneNumber,
          categoryId = categoryId,
          currencyId = currencyId,
        )
      }
      if (updated) {
        _statusMessage.value = "تم تحديث بيانات الحساب بنجاح"
      }
    }
  }

  fun deleteCurrentAccount(onDeleted: () -> Unit) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        accountRepository.deleteAccountById(accountId)
      }
      onDeleted()
    }
  }

  fun sendBalanceNotification(
    context: Context,
    overrideChannel: AutoMessageChannel? = null,
    onNeedChannelChoice: ((includeDetails: Boolean) -> Unit)? = null,
  ) {
    val data = (uiState.value as? UiState.Success)?.data ?: return
    val latestTx = data.transactions.firstOrNull()?.transaction

    if (overrideChannel != null) {
      MessageDispatcher.dispatchBalanceNotification(
        context = context,
        account = data.accountSummary,
        settings = data.appSettings,
        latestTransaction = latestTx,
        channel = overrideChannel,
      )
      return
    }

    when (
      val resolution = MessageDispatcher.resolveManualSendAction(
        accountMode = data.accountEntity.autoMessageMode,
        accountRule = data.accountAutoRule,
        globalRule = data.globalAutoRule,
      )
    ) {
      is ManualSendResolution.SendDirect -> {
        MessageDispatcher.dispatchBalanceNotification(
          context = context,
          account = data.accountSummary,
          settings = data.appSettings,
          latestTransaction = latestTx,
          channel = resolution.channel,
        )
      }
      is ManualSendResolution.PromptUser -> {
        if (onNeedChannelChoice != null) {
          onNeedChannelChoice(resolution.includeDetails)
        } else {
          val fallback = if (resolution.includeDetails) {
            AutoMessageChannel.WHATSAPP_WITH_DETAILS
          } else {
            AutoMessageChannel.WHATSAPP_BALANCE
          }
          MessageDispatcher.dispatchBalanceNotification(
            context = context,
            account = data.accountSummary,
            settings = data.appSettings,
            latestTransaction = latestTx,
            channel = fallback,
          )
        }
      }
      ManualSendResolution.Disabled -> {
        _statusMessage.value = "الإشعارات التلقائية متوقفة لهذا الحساب"
      }
    }
  }

  fun shareCustomNotification(
    context: Context,
    message: String,
    viaWhatsApp: Boolean,
  ) {
    val data = (uiState.value as? UiState.Success)?.data ?: return
    if (message.isBlank()) return
    if (viaWhatsApp) {
      MessageDispatcher.sendViaWhatsApp(
        context = context,
        message = message,
        phoneNumber = data.accountSummary.phoneNumber,
        preference = data.appSettings.whatsappPreference,
      )
    } else {
      MessageDispatcher.sendViaSms(
        context = context,
        message = message,
        phoneNumber = data.accountSummary.phoneNumber,
      )
    }
  }

  fun exportQuickStatement(context: Context, format: ReportExportFormat) {
    exportAccountStatement(
      context = context,
      format = format,
      request = ReportRequest(reportType = ReportType.ACCOUNT_STATEMENT),
    )
  }

  fun exportAccountStatement(
    context: Context,
    format: ReportExportFormat,
    request: ReportRequest,
  ) {
    val data = (uiState.value as? UiState.Success)?.data ?: return
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          when (format) {
            ReportExportFormat.PDF -> {
              val file = ReportExporter.generateAccountStatementPdf(
                context = context,
                request = request,
                account = data.accountSummary,
                transactions = data.allTransactions,
                settings = data.appSettings,
              )
              ReportExporter.shareFile(context, file, "application/pdf", "مشاركة كشف الحساب PDF")
              "تم إنشاء كشف الحساب PDF بنجاح"
            }
            ReportExportFormat.EXCEL_CSV -> {
              val file = ReportExporter.generateAccountStatementCsv(
                context = context,
                request = request,
                account = data.accountSummary,
                transactions = data.allTransactions,
                settings = data.appSettings,
              )
              ReportExporter.shareFile(context, file, "text/csv", "مشاركة كشف الحساب Excel")
              "تم تصدير كشف الحساب Excel بنجاح"
            }
            ReportExportFormat.WHATSAPP -> {
              val text = ReportExporter.buildAccountWhatsAppStatement(
                account = data.accountSummary,
                settings = data.appSettings,
              )
              MessageDispatcher.sendViaWhatsApp(
                context = context,
                message = text,
                phoneNumber = data.accountSummary.phoneNumber,
                preference = data.appSettings.whatsappPreference,
              )
              "تم تجهيز كشف الحساب للإرسال عبر واتساب"
            }
          }
        }
      }.onSuccess { msg ->
        _statusMessage.value = msg
      }.onFailure { err ->
        _statusMessage.value = "تعذر تصدير الكشف: ${err.localizedMessage ?: "خطأ"}"
      }
    }
  }

  fun clearStatusMessage() {
    _statusMessage.value = null
  }

  fun clearLastAddedTransactionId() {
    _lastAddedTransactionId.value = null
  }

  private data class SettingsBundle(
    val appSettings: AppSettingsEntity,
    val globalRule: AutoMessageRuleEntity?,
    val accountRule: AutoMessageRuleEntity?,
  )

  private data class DetailsFilters(
    val currencyId: Long?,
    val searchQuery: String,
    val showTime: Boolean?,
    val sortDescending: Boolean,
    val dateRange: Pair<Long, Long>?,
  )

  class Factory(
    private val accountId: Long,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val currencyRepository: CurrencyRepository,
    private val settingsRepository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(AccountDetailsViewModel::class.java)) {
        return AccountDetailsViewModel(
          accountId = accountId,
          accountRepository = accountRepository,
          transactionRepository = transactionRepository,
          currencyRepository = currencyRepository,
          settingsRepository = settingsRepository,
        ) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
