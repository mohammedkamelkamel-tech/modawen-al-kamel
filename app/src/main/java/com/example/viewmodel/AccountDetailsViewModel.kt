package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppSecurityManager
import com.example.data.MessageDispatcher
import com.example.data.ReportExportFormat
import com.example.data.ReportExporter
import com.example.data.ReportRequest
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
  val currencies: List<CurrencyEntity>,
  val appSettings: AppSettingsEntity,
  val globalAutoRule: AutoMessageRuleEntity? = null,
  val selectedCurrencyId: Long?,
  val searchQuery: String,
  val showTimeInRows: Boolean,
  val sortDescending: Boolean,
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

  private val filterFlow = combine(
    _selectedCurrencyId,
    _searchQuery,
    _showTimeOverride,
    _sortDescending,
    _dateFilterRange,
  ) { curId, query, showTime, sortDesc, dateRange ->
    DetailsFilters(curId, query, showTime, sortDesc, dateRange)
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
    settingsRepository.appSettings,
    settingsRepository.globalAutoMessageRule,
    filterFlow,
  ) { args ->
    val entity = args[0] as AccountEntity?
    val summary = args[1] as AccountSummary?
    @Suppress("UNCHECKED_CAST")
    val allTransactions = args[2] as List<TransactionWithBalance>
    @Suppress("UNCHECKED_CAST")
    val currencies = args[3] as List<CurrencyEntity>
    val settings = args[4] as AppSettingsEntity
    val globalRule = args[5] as AutoMessageRuleEntity?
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
      currencies = currencies,
      appSettings = settings,
      globalAutoRule = globalRule,
      selectedCurrencyId = filters.currencyId,
      searchQuery = filters.searchQuery,
      showTimeInRows = filters.showTime ?: settings.showTimeInTransactions,
      sortDescending = filters.sortDescending,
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

  fun setDateFilter(startMillis: Long?, endMillis: Long?) {
    _dateFilterRange.value = if (startMillis != null && endMillis != null) {
      startMillis to endMillis
    } else {
      null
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
      val newTx = TransactionEntity(
        accountId = accountId,
        currencyId = currencyId,
        amount = amount,
        type = type,
        timestamp = timestamp,
        details = details.trim(),
        attachmentUri = attachmentUri,
      )
      val insertedId = transactionRepository.insertTransaction(newTx)
      val savedTx = newTx.copy(id = insertedId)

      val settings = snapshot?.appSettings ?: settingsRepository.appSettings.first()
      if (context != null) {
        AppSecurityManager.playNotificationSoundIfEnabled(context, settings.enableNotificationSound)
      }

      if (context != null && sendAutoNotification) {
        val accountEntity = snapshot?.accountEntity
          ?: accountRepository.getAccountById(accountId).first()
        val globalRule = snapshot?.globalAutoRule
          ?: settingsRepository.globalAutoMessageRule.first()
        val channel = accountEntity?.let {
          MessageDispatcher.resolveAutoDispatchChannel(it.autoMessageMode, globalRule)
        }
        if (channel != null) {
          val freshSummary = withContext(Dispatchers.IO) {
            accountRepository.getAccountSummaryById(
              accountId = accountId,
              currencyId = currencyId,
            ).first() ?: accountRepository.getAccountSummaryById(accountId, null).first()
          }
          if (freshSummary != null) {
            MessageDispatcher.dispatchBalanceNotification(
              context = context,
              account = freshSummary,
              settings = settings,
              latestTransaction = savedTx,
              channel = channel,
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

  fun sendBalanceNotification(context: Context) {
    val data = (uiState.value as? UiState.Success)?.data ?: return
    val channel = data.globalAutoRule?.channel?.takeIf { it != AutoMessageChannel.NONE }
      ?: AutoMessageChannel.WHATSAPP_WITH_DETAILS
    val latestTx = data.transactions.firstOrNull()?.transaction
    MessageDispatcher.dispatchBalanceNotification(
      context = context,
      account = data.accountSummary,
      settings = data.appSettings,
      latestTransaction = latestTx,
      channel = channel,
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
                transactions = data.transactions,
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
                transactions = data.transactions,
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
