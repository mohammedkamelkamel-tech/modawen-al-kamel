package com.example.viewmodel

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ModawenApplication
import com.example.data.AppSecurityManager
import com.example.data.AutoBackupPreferences
import com.example.data.AutoBackupScheduler
import com.example.data.BackupExecutionCoordinator
import com.example.data.BackupFileEntry
import com.example.data.CloudBackupFileItem
import com.example.data.DatabaseBackupManager
import com.example.data.DriveAuthResult
import com.example.data.DriveAuthTokenManager
import com.example.data.DriveOperationResult
import com.example.data.GoogleDriveRestClient
import com.example.data.GoogleSignInTokenResult
import com.example.data.MessageDispatcher
import com.example.data.ModawenDatabase
import com.example.data.NetworkConnectivityHelper
import com.example.data.PdfReportSection
import com.example.data.ReportExportFormat
import com.example.data.ReportExporter
import com.example.data.ReportRequest
import com.example.data.SmartPdfReportParser
import com.example.data.repository.AccountRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.CurrencyRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TransactionRepository
import com.example.model.AccountEntity
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
import com.example.model.AutoMessageChannel
import com.example.model.AutoMessageRuleEntity
import com.example.model.CategoryEntity
import com.example.model.CategoryWithCount
import com.example.model.CurrencyEntity
import com.example.model.CurrencyWithCount
import com.example.model.LedgerTotals
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import java.io.File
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

enum class DrawerDestination(val titleAr: String) {
  MAIN_DASHBOARD("مدونة الكامل"),
  PERSONAL_PROFILE("البيانات الشخصية"),
  GENERAL_SETTINGS("الإعدادات العامة"),
  AUTO_MESSAGES("إشعارات الرصيد التلقائية"),
  CATEGORIES("إدارة التصنيفات"),
  CURRENCIES("إدارة العملات"),
  LOCAL_BACKUP("النسخ الاحتياطي والاسترجاع"),
  DRIVE_SYNC("حفظ البيانات على جوجل درايف"),
  LICENSE_INFO("ترخيص التطبيق"),
}

enum class AccountSortOrder(val labelAr: String) {
  RECENT("الأحدث تعديلاً"),
  HIGHEST_DEBIT("الأعلى مديونية (عليه)"),
  HIGHEST_CREDIT("الأعلى رصيداً (له)"),
  ALPHABETICAL("الترتيب الأبجدي"),
}

data class PdfImportReviewItem(
  val id: Int,
  val shopName: String,
  val amount: Double,
  val cardDetails: String,
  val formattedDetails: String,
  val transactionType: TransactionType,
  val section: PdfReportSection,
  val matchedAccountId: Long? = null,
  val matchedAccountName: String? = null,
  val isExactMatch: Boolean = false,
  val createNewAccountIfMissing: Boolean = false,
  val isSelected: Boolean = false,
  val isPotentialDuplicate: Boolean = false,
)

data class PdfImportSession(
  val reportTitle: String,
  val reportDateString: String?,
  val reportTimestamp: Long,
  val collectorPhrase: String = SmartPdfReportParser.DEFAULT_COLLECTOR_PHRASE,
  val items: List<PdfImportReviewItem> = emptyList(),
  val isPosting: Boolean = false,
)

enum class BatchDispatchStatus {
  PENDING,
  DISPATCHED,
  SKIPPED,
}

data class PendingBatchNotification(
  val id: Long,
  val account: AccountSummary,
  val latestTransaction: TransactionEntity,
  val settings: AppSettingsEntity,
  val channel: AutoMessageChannel,
  val previewMessage: String,
  val runningBalanceAfterTransaction: Double = account.netBalance,
  val status: BatchDispatchStatus = BatchDispatchStatus.PENDING,
)

data class BatchNotificationQueueState(
  val items: List<PendingBatchNotification> = emptyList(),
  val autoAdvanceOnReturn: Boolean = true,
  val awaitingResumeForNext: Boolean = false,
) {
  val nextPendingIndex: Int?
    get() = items.indexOfFirst { it.status == BatchDispatchStatus.PENDING }.takeIf { it >= 0 }

  val dispatchedCount: Int
    get() = items.count { it.status == BatchDispatchStatus.DISPATCHED }

  val pendingCount: Int
    get() = items.count { it.status == BatchDispatchStatus.PENDING }

  val isCompleted: Boolean
    get() = pendingCount == 0
}

private data class PdfPostingOutcome(
  val insertedCount: Int,
  val creditCount: Int,
  val debitCount: Int,
  val notifications: List<PendingBatchNotification>,
  val notificationSoundEnabled: Boolean,
)

data class MainUiData(
  val categories: List<CategoryWithCount> = emptyList(),
  val currencies: List<CurrencyWithCount> = emptyList(),
  val accounts: List<AccountSummary> = emptyList(),
  val ledgerTotals: LedgerTotals = LedgerTotals(),
  val appSettings: AppSettingsEntity = AppSettingsEntity(),
  val globalAutoRule: AutoMessageRuleEntity? = null,
  val selectedCategoryId: Long? = null,
  val selectedCurrencyId: Long? = null,
  val searchQuery: String = "",
  val sortOrder: AccountSortOrder = AccountSortOrder.RECENT,
  val currentDestination: DrawerDestination = DrawerDestination.MAIN_DASHBOARD,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
  private val categoryRepository: CategoryRepository,
  private val currencyRepository: CurrencyRepository,
  private val accountRepository: AccountRepository,
  private val transactionRepository: TransactionRepository,
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  private val _selectedCategoryId = MutableStateFlow<Long?>(null)
  private val _selectedCurrencyId = MutableStateFlow<Long?>(null)
  private val _searchQuery = MutableStateFlow("")
  private val _sortOrder = MutableStateFlow(AccountSortOrder.RECENT)
  private val _currentDestination = MutableStateFlow(DrawerDestination.MAIN_DASHBOARD)

  private val _selectedAccountIdForDetails = MutableStateFlow<Long?>(null)
  val selectedAccountIdForDetails: StateFlow<Long?> = _selectedAccountIdForDetails.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private val _backupFiles = MutableStateFlow<List<BackupFileEntry>>(emptyList())
  val backupFiles: StateFlow<List<BackupFileEntry>> = _backupFiles.asStateFlow()

  private val _restorePoints = MutableStateFlow<List<BackupFileEntry>>(emptyList())
  val restorePoints: StateFlow<List<BackupFileEntry>> = _restorePoints.asStateFlow()

  private val _driveCloudBackups = MutableStateFlow<List<CloudBackupFileItem>>(emptyList())
  val driveCloudBackups: StateFlow<List<CloudBackupFileItem>> = _driveCloudBackups.asStateFlow()

  private val _pdfImportSession = MutableStateFlow<PdfImportSession?>(null)
  val pdfImportSession: StateFlow<PdfImportSession?> = _pdfImportSession.asStateFlow()

  private val _isParsingPdf = MutableStateFlow(false)
  val isParsingPdf: StateFlow<Boolean> = _isParsingPdf.asStateFlow()

  private val _batchNotificationQueue = MutableStateFlow<BatchNotificationQueueState?>(null)
  val batchNotificationQueue: StateFlow<BatchNotificationQueueState?> =
    _batchNotificationQueue.asStateFlow()

  private val _driveNetworkAlert = MutableStateFlow<String?>(null)
  val driveNetworkAlert: StateFlow<String?> = _driveNetworkAlert.asStateFlow()

  private val _pendingDriveConsent = MutableStateFlow<PendingIntent?>(null)
  val pendingDriveConsent: StateFlow<PendingIntent?> = _pendingDriveConsent.asStateFlow()

  private val _pendingDriveSignInIntent = MutableStateFlow<Intent?>(null)
  val pendingDriveSignInIntent: StateFlow<Intent?> = _pendingDriveSignInIntent.asStateFlow()

  private enum class PendingPostAuthAction {
    NONE,
    UPLOAD_NOW,
    SYNC_NOW,
  }

  private enum class PendingSignInIntentKind {
    GOOGLE_SIGN_IN,
    RECOVERABLE_CONSENT,
  }

  private var pendingPostAuthAction = PendingPostAuthAction.NONE
  private var pendingSignInIntentKind = PendingSignInIntentKind.GOOGLE_SIGN_IN
  private var pendingConsentEmail: String? = null
  private var pendingFallbackSignInAfterConsent: Intent? = null
  private var pendingFallbackIsRecoverable = false

  private data class FilterParams(
    val categoryId: Long?,
    val currencyId: Long?,
    val searchQuery: String,
    val sortOrder: AccountSortOrder,
    val destination: DrawerDestination,
  )

  private val filterFlow: Flow<FilterParams> = combine(
    _selectedCategoryId,
    _selectedCurrencyId,
    _searchQuery,
    _sortOrder,
    _currentDestination,
  ) { categoryId, currencyId, query, sortOrder, destination ->
    FilterParams(
      categoryId = categoryId,
      currencyId = currencyId,
      searchQuery = query,
      sortOrder = sortOrder,
      destination = destination,
    )
  }

  private val accountsFlow: Flow<List<AccountSummary>> = filterFlow.flatMapLatest { params ->
    accountRepository.getAccountSummaries(
      categoryId = params.categoryId,
      currencyId = params.currencyId,
      searchQuery = params.searchQuery,
    ).map { list ->
      when (params.sortOrder) {
        AccountSortOrder.RECENT -> list
        AccountSortOrder.HIGHEST_DEBIT -> list.sortedBy { it.netBalance }
        AccountSortOrder.HIGHEST_CREDIT -> list.sortedByDescending { it.netBalance }
        AccountSortOrder.ALPHABETICAL -> list.sortedBy { it.name }
      }
    }
  }

  private val totalsFlow: Flow<LedgerTotals> = filterFlow.flatMapLatest { params ->
    accountRepository.getLedgerTotals(
      categoryId = params.categoryId,
      currencyId = params.currencyId,
    )
  }

  val uiState: StateFlow<UiState<MainUiData>> = combine(
    categoryRepository.allCategoriesWithCount,
    currencyRepository.allCurrenciesWithCount,
    accountsFlow,
    totalsFlow,
    settingsRepository.appSettings,
    settingsRepository.globalAutoMessageRule,
    filterFlow,
  ) { args ->
    @Suppress("UNCHECKED_CAST")
    val categories = args[0] as List<CategoryWithCount>
    @Suppress("UNCHECKED_CAST")
    val currencies = args[1] as List<CurrencyWithCount>
    @Suppress("UNCHECKED_CAST")
    val accounts = args[2] as List<AccountSummary>
    val totals = args[3] as LedgerTotals
    val settings = args[4] as AppSettingsEntity
    val autoRule = args[5] as AutoMessageRuleEntity?
    val params = args[6] as FilterParams

    MainUiData(
      categories = categories,
      currencies = currencies,
      accounts = accounts,
      ledgerTotals = totals,
      appSettings = settings,
      globalAutoRule = autoRule,
      selectedCategoryId = params.categoryId,
      selectedCurrencyId = params.currencyId,
      searchQuery = params.searchQuery,
      sortOrder = params.sortOrder,
      currentDestination = params.destination,
    )
  }
    .map<MainUiData, UiState<MainUiData>> { UiState.Success(it) }
    .catch { emit(UiState.Error(it.localizedMessage ?: "حدث خطأ أثناء تحميل البيانات", it)) }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = UiState.Loading,
    )

  fun navigateTo(destination: DrawerDestination) {
    _selectedAccountIdForDetails.value = null
    _currentDestination.value = destination
  }

  fun navigateBackToMain() {
    _currentDestination.value = DrawerDestination.MAIN_DASHBOARD
  }

  fun openAccountDetails(accountId: Long) {
    _selectedAccountIdForDetails.value = accountId
  }

  fun closeAccountDetails() {
    _selectedAccountIdForDetails.value = null
  }

  fun selectCategory(categoryId: Long?) {
    _selectedCategoryId.value = categoryId
  }

  fun selectCurrency(currencyId: Long?) {
    _selectedCurrencyId.value = currencyId
  }

  fun onSearchQueryChange(query: String) {
    _searchQuery.value = query
  }

  fun setSortOrder(order: AccountSortOrder) {
    _sortOrder.value = order
  }

  fun addAccount(
    name: String,
    categoryId: Long,
    currencyId: Long,
    phoneNumber: String,
    creditCeiling: Double,
    debitCeiling: Double,
    openingBalance: Double,
    openingBalanceType: TransactionType,
  ) {
    if (name.isBlank()) return
    viewModelScope.launch {
      accountRepository.insertAccount(
        AccountEntity(
          name = name,
          categoryId = categoryId,
          currencyId = currencyId,
          phoneNumber = phoneNumber,
          creditCeiling = creditCeiling,
          isCreditCeilingEnabled = creditCeiling > 0.0,
          debitCeiling = debitCeiling,
          isDebitCeilingEnabled = debitCeiling > 0.0,
          openingBalance = openingBalance,
          openingBalanceType = openingBalanceType,
        )
      )
      _statusMessage.value = "تم إضافة الحساب «${name.trim()}» بنجاح"
    }
  }

  fun updateAccountDetails(
    accountId: Long,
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
      _statusMessage.value = if (updated) {
        "تم تحديث بيانات حساب «$cleanName» بنجاح"
      } else {
        "تعذر العثور على الحساب المطلوب"
      }
    }
  }

  fun deleteAccount(accountId: Long, accountName: String) {
    viewModelScope.launch {
      val deleted = withContext(Dispatchers.IO) {
        accountRepository.deleteAccountById(accountId)
      }
      if (_selectedAccountIdForDetails.value == accountId) {
        _selectedAccountIdForDetails.value = null
      }
      _statusMessage.value = if (deleted > 0) {
        "تم حذف حساب «$accountName» وجميع عملياته نهائياً"
      } else {
        "تعذر حذف الحساب"
      }
    }
  }

  fun addTransaction(
    accountId: Long,
    currencyId: Long,
    amount: Double,
    type: TransactionType,
    details: String,
    timestamp: Long = System.currentTimeMillis(),
    attachmentUri: String? = null,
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
        val accountEntity = withContext(Dispatchers.IO) {
          accountRepository.getAccountById(accountId).first()
        }
        val accountRule = withContext(Dispatchers.IO) {
          settingsRepository.getAutoMessageRuleForAccount(accountId).first()
        }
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

      _statusMessage.value = "تم حفظ العملية بنجاح"
    }
  }

  fun toggleCategoryEnabled(categoryId: Long, enabled: Boolean) {
    viewModelScope.launch {
      categoryRepository.setCategoryEnabled(categoryId, enabled)
    }
  }

  fun addCategory(name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      runCatching {
        categoryRepository.insertCategory(clean)
      }.onSuccess {
        _statusMessage.value = "تم إضافة التصنيف «$clean»"
      }.onFailure {
        _statusMessage.value = "هذا التصنيف موجود مسبقاً"
      }
    }
  }

  fun renameCategory(category: CategoryEntity, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      runCatching {
        categoryRepository.updateCategory(category.copy(name = clean))
      }.onSuccess {
        _statusMessage.value = "تم تحديث اسم التصنيف إلى «$clean»"
      }.onFailure {
        _statusMessage.value = "يوجد تصنيف آخر بهذا الاسم"
      }
    }
  }

  fun deleteCategory(category: CategoryEntity, accountCount: Int) {
    if (category.isSystemDefault || accountCount > 0) {
      _statusMessage.value = "لا يمكن حذف تصنيف أساسي أو مرتبط بحسابات"
      return
    }
    viewModelScope.launch {
      categoryRepository.deleteCategory(category)
      _statusMessage.value = "تم حذف التصنيف «${category.name}»"
    }
  }

  fun addCurrency(name: String, symbol: String, exchangeRate: Double = 1.0, isDefault: Boolean = false) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      runCatching {
        currencyRepository.insertCurrency(
          name = clean,
          symbol = symbol,
          exchangeRate = exchangeRate,
          isDefault = isDefault,
        )
      }.onSuccess {
        _statusMessage.value = "تم إضافة العملة «$clean»"
      }.onFailure {
        _statusMessage.value = "هذه العملة موجودة مسبقاً"
      }
    }
  }

  fun updateCurrency(currency: CurrencyEntity, newName: String, newSymbol: String, newRate: Double) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      runCatching {
        currencyRepository.updateCurrency(
          currency.copy(
            name = clean,
            symbol = newSymbol.trim(),
            exchangeRate = newRate.takeIf { it > 0.0 } ?: 1.0,
          )
        )
      }.onSuccess {
        _statusMessage.value = "تم تحديث العملة «$clean»"
      }.onFailure {
        _statusMessage.value = "يوجد عملة أخرى بهذا الاسم"
      }
    }
  }

  fun deleteCurrency(currency: CurrencyEntity, accountCount: Int) {
    if (currency.isDefault || accountCount > 0) {
      _statusMessage.value = "لا يمكن حذف العملة الافتراضية أو عملة مرتبطة بحسابات"
      return
    }
    viewModelScope.launch {
      currencyRepository.deleteCurrency(currency)
      _statusMessage.value = "تم حذف العملة «${currency.name}»"
    }
  }

  fun setDefaultCurrency(currencyId: Long) {
    viewModelScope.launch {
      currencyRepository.setDefaultCurrency(currencyId)
      _statusMessage.value = "تم تحديث العملة الافتراضية"
    }
  }

  fun updateAppSettings(
    context: Context? = null,
    transform: (AppSettingsEntity) -> AppSettingsEntity,
  ) {
    val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    val updated = transform(current)
    viewModelScope.launch {
      settingsRepository.saveAppSettings(updated)
      if (context != null) {
        AutoBackupScheduler.scheduleOrCancel(
          context = context,
          enabled = updated.isAutoLocalBackupEnabled || updated.isDriveSyncEnabled,
          timeString = updated.autoLocalBackupTime,
          driveSyncEnabled = updated.isDriveSyncEnabled,
        )
      }
      _statusMessage.value = "تم حفظ الإعدادات"
    }
  }

  fun performAnnualClosing(context: Context, cutoffTimestamp: Long) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val app = context.applicationContext as ModawenApplication
          DatabaseBackupManager.createRestorePoint(
            context = context,
            database = app.database,
            reason = "pre_closing",
          )
          val archivedCount = transactionRepository.performAnnualClosing(cutoffTimestamp)
          val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
          settingsRepository.saveAppSettings(
            current.copy(lastAnnualClosingAt = System.currentTimeMillis())
          )
          archivedCount
        }
      }.onSuccess { archivedCount ->
        refreshBackupFiles(context)
        val settings = (uiState.value as? UiState.Success)?.data?.appSettings
        AppSecurityManager.playNotificationSoundIfEnabled(context, settings?.enableNotificationSound == true)
        _statusMessage.value = if (archivedCount > 0) {
          "تم الإغلاق السنوي وترحيل $archivedCount عملية إلى الأرصدة الافتتاحية"
        } else {
          "تم تحديث الإغلاق السنوي (لا توجد عمليات أقدم من التاريخ المحدد)"
        }
      }.onFailure { err ->
        _statusMessage.value = "تعذر تنفيذ الإغلاق السنوي: ${err.localizedMessage ?: "خطأ"}"
      }
    }
  }

  fun saveGlobalAutoRule(rule: AutoMessageRuleEntity) {
    viewModelScope.launch {
      settingsRepository.saveAutoMessageRule(rule)
      _statusMessage.value = "تم حفظ إعدادات الرسائل التلقائية"
    }
  }

  fun exportReport(
    context: Context,
    format: ReportExportFormat,
    request: ReportRequest,
  ) {
    val data = (uiState.value as? UiState.Success)?.data ?: return
    val currencyName = data.currencies.firstOrNull {
      it.currency.id == data.selectedCurrencyId
    }?.currency?.name ?: data.currencies.firstOrNull { it.currency.isDefault }?.currency?.name
      ?: "ريال"

    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val transactionsInRange = transactionRepository.getTransactionsForReport(
            startTimestamp = request.startTimestamp,
            endTimestamp = request.endTimestamp,
          )
          when (format) {
            ReportExportFormat.PDF -> {
              val selectedCategoryName = data.categories.firstOrNull {
                it.category.id == data.selectedCategoryId
              }?.category?.name
              val file = ReportExporter.generateDashboardPdfReport(
                context = context,
                request = request,
                accounts = data.accounts,
                transactions = transactionsInRange,
                totals = data.ledgerTotals,
                settings = data.appSettings,
                currencyName = currencyName,
                categoryName = selectedCategoryName,
              )
              ReportExporter.shareFile(context, file, "application/pdf", "مشاركة تقرير PDF")
              "تم إنشاء تقرير PDF بنجاح"
            }
            ReportExportFormat.EXCEL_CSV -> {
              val file = ReportExporter.generateDashboardCsvReport(
                context = context,
                request = request,
                accounts = data.accounts,
                transactions = transactionsInRange,
                totals = data.ledgerTotals,
                settings = data.appSettings,
              )
              ReportExporter.shareFile(context, file, "text/csv", "مشاركة تقرير Excel")
              "تم تصدير ملف Excel (CSV) بنجاح"
            }
            ReportExportFormat.WHATSAPP -> {
              val summary = ReportExporter.buildDashboardWhatsAppSummary(
                request = request,
                accounts = data.accounts,
                totals = data.ledgerTotals,
                settings = data.appSettings,
                currencyName = currencyName,
              )
              MessageDispatcher.sendViaWhatsApp(
                context = context,
                message = summary,
                preference = data.appSettings.whatsappPreference,
              )
              "تم تجهيز التقرير للإرسال عبر واتساب"
            }
          }
        }
      }.onSuccess { msg ->
        _statusMessage.value = msg
      }.onFailure { err ->
        _statusMessage.value = "تعذر تصدير التقرير: ${err.localizedMessage ?: "خطأ غير متوقع"}"
      }
    }
  }

  fun dismissDriveNetworkAlert() {
    _driveNetworkAlert.value = null
  }

  fun selectCustomLocalBackupFolder(context: Context, treeUri: Uri) {
    AutoBackupPreferences.saveLocalBackupFolderUri(context, treeUri)
    val label = AutoBackupPreferences.getLocalBackupFolderLabel(context)
    _statusMessage.value = "تم تعيين مجلد النسخ الاحتياطي المحلي: ${label ?: "مجلد مخصص"}"
  }

  fun clearCustomLocalBackupFolder(context: Context) {
    AutoBackupPreferences.clearLocalBackupFolderUri(context)
    _statusMessage.value = "تمت استعادة مسار النسخ الاحتياطي المحلي الافتراضي"
  }

  fun selectDriveSyncFolder(context: Context, treeUri: Uri) {
    AutoBackupPreferences.saveLinkedFolderUri(context, treeUri)
    val label = AutoBackupPreferences.getLinkedFolderLabel(context)
    val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        DatabaseBackupManager.ensureSafAppSubfolder(
          context = context,
          treeUri = treeUri,
          folderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
        )
      }
      AutoBackupPreferences.clearDriveOfflineError(context)
      AutoBackupScheduler.cancelPendingDriveRetry(context)
      BackupExecutionCoordinator.clearErrorNotification(context)
      _driveNetworkAlert.value = null
      val updated = if (!current.isDriveSyncEnabled) {
        current.copy(isDriveSyncEnabled = true).also {
          settingsRepository.saveAppSettings(it)
        }
      } else {
        current
      }
      AutoBackupScheduler.scheduleOrCancel(
        context = context,
        enabled = updated.isAutoLocalBackupEnabled || updated.isDriveSyncEnabled,
        timeString = updated.autoLocalBackupTime,
        driveSyncEnabled = updated.isDriveSyncEnabled,
      )
      val folderSummary =
        "تم ربط مجلد Drive السحابي الدائم (SAF): ${label ?: "Google Drive"} وتجهيز مجلد «${GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME}» لحفظ النسخ بصيغة (.db)."
      AutoBackupPreferences.recordSyncOutcome(
        context = context,
        isSuccess = true,
        message = folderSummary,
        isHourly = false,
      )
      _statusMessage.value = folderSummary
      refreshBackupFiles(context)
    }
  }

  fun clearDriveSyncFolder(context: Context) {
    AutoBackupPreferences.clearLinkedFolderUri(context)
    _statusMessage.value = "تم إلغاء ربط مجلد المزامنة السحابية"
  }

  fun refreshBackupFiles(context: Context) {
    val currentSettings = (uiState.value as? UiState.Success)?.data?.appSettings
    viewModelScope.launch(Dispatchers.IO) {
      AutoBackupPreferences.refreshState(context)
      _backupFiles.value = DatabaseBackupManager.listLocalBackups(context)
      _restorePoints.value = DatabaseBackupManager.listRestorePoints(context)
      _driveCloudBackups.value = DatabaseBackupManager.fetchGoogleDriveRestoreCandidates(
        context = context,
        accountEmail = currentSettings?.driveAccountEmail?.takeIf { it.isNotBlank() },
      )
    }
  }

  fun clearPendingDriveConsent() {
    _pendingDriveConsent.value = null
  }

  fun onDriveConsentLaunchFailed(context: Context) {
    _pendingDriveConsent.value = null
    val fallbackIntent = pendingFallbackSignInAfterConsent
      ?: GoogleDriveRestClient.buildGoogleSignInIntent(context, null)
    val isRecoverable = pendingFallbackIsRecoverable
    pendingFallbackSignInAfterConsent = null
    pendingFallbackIsRecoverable = false
    if (fallbackIntent != null) {
      pendingSignInIntentKind = if (isRecoverable) {
        PendingSignInIntentKind.RECOVERABLE_CONSENT
      } else {
        PendingSignInIntentKind.GOOGLE_SIGN_IN
      }
      _pendingDriveSignInIntent.value = fallbackIntent
    } else {
      pendingPostAuthAction = PendingPostAuthAction.NONE
      _statusMessage.value = "تعذر فتح شاشة تفويض حساب Google على هذا الجهاز."
    }
  }

  fun clearPendingDriveSignInIntent() {
    _pendingDriveSignInIntent.value = null
  }

  fun handleNotificationDeepLink(
    context: Context,
    openDriveSync: Boolean,
    triggerDriveAuth: Boolean,
  ) {
    if (openDriveSync) {
      _selectedAccountIdForDetails.value = null
      _currentDestination.value = DrawerDestination.DRIVE_SYNC
      refreshBackupFiles(context)
    }
    if (triggerDriveAuth && !AutoBackupPreferences.hasLinkedFolderUri(context)) {
      authorizeAndPrepareDriveFolder(
        context = context,
        forceInteractive = true,
      )
    }
  }

  fun toggleHourlyDriveSync(context: Context, enabled: Boolean) {
    AutoBackupPreferences.setHourlySyncEnabled(context, enabled)
    val settings = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    AutoBackupScheduler.scheduleHourlySync(
      context = context,
      enabled = enabled && settings.isDriveSyncEnabled,
    )
    _statusMessage.value = if (enabled) {
      "تم تفعيل المزامنة التلقائية مع Google Drive كل ساعة (WorkManager)"
    } else {
      "تم إيقاف المزامنة التلقائية كل ساعة"
    }
  }

  fun connectDriveEmailAndPrepareFolder(context: Context, rawEmail: String) {
    val cleanEmail = rawEmail.trim()
    val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    val emailChanged = !current.driveAccountEmail.equals(cleanEmail, ignoreCase = true)
    val updated = current.copy(
      driveAccountEmail = cleanEmail,
      isDriveSyncEnabled = true,
    )

    viewModelScope.launch {
      if (emailChanged) {
        DriveAuthTokenManager.clearAll(context)
        AutoBackupPreferences.clearDriveAppFolder(context)
      }
      AutoBackupPreferences.clearDriveOfflineError(context)
      BackupExecutionCoordinator.clearErrorNotification(context)
      settingsRepository.saveAppSettings(updated)
      AutoBackupScheduler.scheduleOrCancel(
        context = context,
        enabled = true,
        timeString = updated.autoLocalBackupTime,
        driveSyncEnabled = true,
      )
      if (AutoBackupPreferences.hasLinkedFolderUri(context)) {
        _statusMessage.value =
          "تم حفظ البريد الإلكتروني ومجلد Google Drive الدائم (SAF) نشط لحفظ نسخ (.db) تلقائياً."
      } else {
        authorizeAndPrepareDriveFolder(
          context = context,
          accountEmail = cleanEmail,
          forceInteractive = true,
        )
      }
    }
  }

  fun launchGoogleSignInConsent(context: Context) {
    if (!NetworkConnectivityHelper.isInternetConnected(context)) {
      val msg = "لا يوجد اتصال بالإنترنت حالياً لإتمام تسجيل الدخول وتفويض Google Drive."
      if (!AutoBackupPreferences.hasLinkedFolderUri(context)) {
        AutoBackupPreferences.markDriveOfflineRetryPending(context, msg, retryWhenConnected = false)
      }
      _statusMessage.value = msg
      return
    }
    val currentEmail = (uiState.value as? UiState.Success)?.data?.appSettings?.driveAccountEmail
      ?.trim()
      ?.takeIf { it.isNotBlank() }
    val signInIntent = GoogleDriveRestClient.buildGoogleSignInIntent(context, null)
    if (signInIntent != null) {
      AutoBackupPreferences.clearDriveOfflineError(context)
      pendingSignInIntentKind = PendingSignInIntentKind.GOOGLE_SIGN_IN
      pendingConsentEmail = currentEmail
      _pendingDriveSignInIntent.value = signInIntent
    } else {
      _statusMessage.value = "تعذر فتح شاشة تفويض حساب Google على هذا الجهاز."
    }
  }

  fun authorizeAndPrepareDriveFolder(
    context: Context,
    accountEmail: String? = null,
    forceInteractive: Boolean = false,
  ) {
    val targetEmail = accountEmail?.trim()?.takeIf { it.isNotBlank() }
      ?: (uiState.value as? UiState.Success)?.data?.appSettings?.driveAccountEmail?.trim()?.takeIf { it.isNotBlank() }
      ?: DriveAuthTokenManager.getAuthorizedEmail(context)

    viewModelScope.launch {
      val hasSafLink = AutoBackupPreferences.hasLinkedFolderUri(context)
      if (!NetworkConnectivityHelper.isInternetConnected(context)) {
        _statusMessage.value = if (hasSafLink) {
          "تم حفظ حساب جوجل، ومجلد SAF الدائم نشط للنسخ التلقائي بدون إنترنت."
        } else {
          "لا يوجد اتصال بالإنترنت حالياً. سيتم إتمام تفويض وتجهيز مجلد «${GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME}» فور توفر الإنترنت."
        }
        return@launch
      }

      when (val auth = GoogleDriveRestClient.authorize(context, targetEmail, forceRefresh = forceInteractive)) {
        is DriveAuthResult.NeedsUserConsent -> {
          dispatchConsentPrompt(auth)
        }
        is DriveAuthResult.Authorized -> {
          ensureFolderAndNotify(context, auth.accessToken)
        }
        is DriveAuthResult.Failed -> {
          if (hasSafLink) {
            AutoBackupPreferences.clearDriveOfflineError(context)
            BackupExecutionCoordinator.clearErrorNotification(context)
          } else if (auth.isRecoverableOffline) {
            AutoBackupPreferences.markDriveOfflineRetryPending(
              context = context,
              errorMessage = auth.reasonAr,
              retryWhenConnected = true,
            )
          } else {
            AutoBackupPreferences.markDriveAuthRequired(
              context = context,
              errorMessage = auth.reasonAr,
            )
          }
          _statusMessage.value = auth.reasonAr
        }
      }
    }
  }

  private fun dispatchConsentPrompt(auth: DriveAuthResult.NeedsUserConsent) {
    if (!auth.resolvedEmail.isNullOrBlank()) {
      pendingConsentEmail = auth.resolvedEmail
    }
    when {
      auth.pendingIntent != null -> {
        pendingFallbackSignInAfterConsent = auth.fallbackSignInIntent
        pendingFallbackIsRecoverable = auth.isFallbackRecoverableConsent
        _pendingDriveConsent.value = auth.pendingIntent
      }
      auth.fallbackSignInIntent != null -> {
        pendingFallbackSignInAfterConsent = null
        pendingFallbackIsRecoverable = false
        pendingSignInIntentKind = if (auth.isFallbackRecoverableConsent) {
          PendingSignInIntentKind.RECOVERABLE_CONSENT
        } else {
          PendingSignInIntentKind.GOOGLE_SIGN_IN
        }
        _pendingDriveSignInIntent.value = auth.fallbackSignInIntent
      }
      else -> {
        pendingFallbackSignInAfterConsent = null
        pendingFallbackIsRecoverable = false
        pendingPostAuthAction = PendingPostAuthAction.NONE
        _statusMessage.value = AutoBackupPreferences.DEFAULT_AUTH_REQUIRED_DRIVE_ERROR
      }
    }
  }

  fun onDriveConsentResult(context: Context, resultCode: Int, data: Intent?) {
    _pendingDriveConsent.value = null
    val fallbackIntent = pendingFallbackSignInAfterConsent
    val fallbackRecoverable = pendingFallbackIsRecoverable
    pendingFallbackSignInAfterConsent = null
    pendingFallbackIsRecoverable = false

    val targetEmail = (uiState.value as? UiState.Success)?.data?.appSettings?.driveAccountEmail
      ?.trim()
      ?.takeIf { it.isNotBlank() }
      ?: pendingConsentEmail
      ?: DriveAuthTokenManager.getAuthorizedEmail(context)

    if (resultCode != Activity.RESULT_OK) {
      viewModelScope.launch {
        val silentToken = GoogleDriveRestClient.trySilentAuthorizationOnly(context, targetEmail)
        if (!silentToken.isNullOrBlank()) {
          ensureFolderAndNotify(context, silentToken)
          return@launch
        }
        val intentFailure = GoogleDriveRestClient.extractFailureFromIntent(context, data)
        if (intentFailure != null && !intentFailure.isRecoverableOffline && fallbackIntent != null) {
          pendingSignInIntentKind = if (fallbackRecoverable) {
            PendingSignInIntentKind.RECOVERABLE_CONSENT
          } else {
            PendingSignInIntentKind.GOOGLE_SIGN_IN
          }
          _pendingDriveSignInIntent.value = fallbackIntent
          return@launch
        }
        pendingPostAuthAction = PendingPostAuthAction.NONE
        val cancelMsg = intentFailure?.reasonAr
          ?: "لم يكتمل تفويض الوصول إلى Google Drive. يمكنك إعادة المحاولة أو استخدام «ربط مجلد Drive السحابي الدائم (SAF)» مباشرة دون الحاجة لتفويض OAuth."
        if (intentFailure?.isRecoverableOffline == true) {
          AutoBackupPreferences.markDriveOfflineRetryPending(
            context = context,
            errorMessage = cancelMsg,
            retryWhenConnected = true,
          )
        } else if (!AutoBackupPreferences.hasLinkedFolderUri(context)) {
          AutoBackupPreferences.markDriveAuthRequired(
            context = context,
            errorMessage = cancelMsg,
          )
        } else {
          AutoBackupPreferences.clearDriveOfflineError(context)
        }
        _statusMessage.value = cancelMsg
      }
      return
    }

    val tokenRes = GoogleDriveRestClient.extractAccessTokenFromIntent(context, data, targetEmail)
    tokenRes.onSuccess { accessToken ->
      viewModelScope.launch {
        val resolvedEmail = targetEmail
          ?: GoogleDriveRestClient.fetchAuthorizedAccountEmail(accessToken)
        if (!resolvedEmail.isNullOrBlank()) {
          DriveAuthTokenManager.saveToken(
            context = context,
            accessToken = accessToken,
            accountEmail = resolvedEmail,
            grantMethod = "AUTHORIZATION_CLIENT",
          )
        }
        BackupExecutionCoordinator.clearErrorNotification(context)
        ensureFolderAndNotify(context, accessToken, resolvedEmail)
      }
    }.onFailure { err ->
      if (fallbackIntent != null) {
        pendingSignInIntentKind = if (fallbackRecoverable) {
          PendingSignInIntentKind.RECOVERABLE_CONSENT
        } else {
          PendingSignInIntentKind.GOOGLE_SIGN_IN
        }
        _pendingDriveSignInIntent.value = fallbackIntent
        return
      }
      pendingPostAuthAction = PendingPostAuthAction.NONE
      val msg = "تعذر إتمام تفويض Google Drive: ${err.localizedMessage ?: "خطأ"}"
      if (!AutoBackupPreferences.hasLinkedFolderUri(context)) {
        AutoBackupPreferences.markDriveAuthRequired(
          context = context,
          errorMessage = msg,
        )
      }
      _statusMessage.value = msg
    }
  }

  fun onGoogleSignInConsentResult(context: Context, resultCode: Int, data: Intent?) {
    _pendingDriveSignInIntent.value = null
    val intentKind = pendingSignInIntentKind
    pendingSignInIntentKind = PendingSignInIntentKind.GOOGLE_SIGN_IN

    val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    val fallbackEmail = pendingConsentEmail?.takeIf { it.isNotBlank() }
      ?: current.driveAccountEmail.trim().takeIf { it.isNotBlank() }
      ?: DriveAuthTokenManager.getAuthorizedEmail(context)

    viewModelScope.launch {
      if (intentKind == PendingSignInIntentKind.RECOVERABLE_CONSENT) {
        if (resultCode != Activity.RESULT_OK) {
          val silentToken = GoogleDriveRestClient.trySilentAuthorizationOnly(context, fallbackEmail)
          if (!silentToken.isNullOrBlank()) {
            ensureFolderAndNotify(context, silentToken, fallbackEmail)
            return@launch
          }
          pendingPostAuthAction = PendingPostAuthAction.NONE
          val cancelMsg =
            "تم إلغاء منح صلاحية الوصول إلى Google Drive. اضغط «تفويض Google Drive الآن» عند رغبتك في التفعيل."
          if (!AutoBackupPreferences.hasLinkedFolderUri(context)) {
            AutoBackupPreferences.markDriveAuthRequired(context, cancelMsg)
          } else {
            AutoBackupPreferences.clearDriveOfflineError(context)
          }
          _statusMessage.value = cancelMsg
          return@launch
        }

        when (val completed = GoogleDriveRestClient.completeRecoverableConsentToken(context, fallbackEmail)) {
          is GoogleSignInTokenResult.Success -> {
            pendingConsentEmail = null
            BackupExecutionCoordinator.clearErrorNotification(context)
            ensureFolderAndNotify(context, completed.accessToken, completed.email ?: fallbackEmail)
          }
          is GoogleSignInTokenResult.RecoverableConsentNeeded -> {
            pendingSignInIntentKind = PendingSignInIntentKind.RECOVERABLE_CONSENT
            pendingConsentEmail = completed.email ?: fallbackEmail
            _pendingDriveSignInIntent.value = completed.intent
          }
          is GoogleSignInTokenResult.Failure -> {
            pendingPostAuthAction = PendingPostAuthAction.NONE
            if (completed.isTransientNetworkError) {
              AutoBackupPreferences.markDriveOfflineRetryPending(
                context = context,
                errorMessage = completed.reasonAr,
                retryWhenConnected = true,
              )
            } else if (!AutoBackupPreferences.hasLinkedFolderUri(context)) {
              AutoBackupPreferences.markDriveAuthRequired(context, completed.reasonAr)
            } else {
              AutoBackupPreferences.clearDriveOfflineError(context)
            }
            _statusMessage.value = completed.reasonAr
          }
        }
        return@launch
      }

      if (resultCode == Activity.RESULT_CANCELED && data == null) {
        val silentToken = GoogleDriveRestClient.trySilentAuthorizationOnly(context, fallbackEmail)
        if (!silentToken.isNullOrBlank()) {
          ensureFolderAndNotify(context, silentToken, fallbackEmail)
          return@launch
        }
        pendingPostAuthAction = PendingPostAuthAction.NONE
        val cancelMsg =
          "تم إلغاء اختيار حساب Google أو منح صلاحية Google Drive. يمكنك استخدام «ربط مجلد Drive السحابي الدائم (SAF)» كبديل مباشر."
        if (!AutoBackupPreferences.hasLinkedFolderUri(context)) {
          AutoBackupPreferences.markDriveAuthRequired(context, cancelMsg)
        } else {
          AutoBackupPreferences.clearDriveOfflineError(context)
        }
        _statusMessage.value = cancelMsg
        return@launch
      }

      when (val extracted = GoogleDriveRestClient.extractAccessTokenFromGoogleSignInResult(context, data, fallbackEmail)) {
        is GoogleSignInTokenResult.Success -> {
          pendingConsentEmail = null
          BackupExecutionCoordinator.clearErrorNotification(context)
          ensureFolderAndNotify(context, extracted.accessToken, extracted.email ?: fallbackEmail)
        }
        is GoogleSignInTokenResult.RecoverableConsentNeeded -> {
          val resolvedEmail = extracted.email?.trim()?.takeIf { it.contains("@") } ?: fallbackEmail
          pendingSignInIntentKind = PendingSignInIntentKind.RECOVERABLE_CONSENT
          pendingConsentEmail = resolvedEmail
          if (!resolvedEmail.isNullOrBlank() && !resolvedEmail.equals(current.driveAccountEmail, ignoreCase = true)) {
            settingsRepository.saveAppSettings(
              current.copy(driveAccountEmail = resolvedEmail, isDriveSyncEnabled = true)
            )
          }
          _pendingDriveSignInIntent.value = extracted.intent
        }
        is GoogleSignInTokenResult.Failure -> {
          pendingPostAuthAction = PendingPostAuthAction.NONE
          if (extracted.isTransientNetworkError) {
            AutoBackupPreferences.markDriveOfflineRetryPending(
              context = context,
              errorMessage = extracted.reasonAr,
              retryWhenConnected = true,
            )
          } else if (!AutoBackupPreferences.hasLinkedFolderUri(context)) {
            AutoBackupPreferences.markDriveAuthRequired(context, extracted.reasonAr)
          } else {
            AutoBackupPreferences.clearDriveOfflineError(context)
          }
          _statusMessage.value = extracted.reasonAr
        }
      }
    }
  }

  private suspend fun ensureFolderAndNotify(
    context: Context,
    accessToken: String,
    knownEmail: String? = null,
  ) {
    val folderRes = withContext(Dispatchers.IO) {
      GoogleDriveRestClient.ensureAppFolderExists(
        accessToken = accessToken,
        folderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
        cachedFolderId = AutoBackupPreferences.getDriveAppFolderId(context),
      )
    }
    when (folderRes) {
      is DriveOperationResult.Success -> {
        val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
        val finalEmail = knownEmail?.trim()?.takeIf { it.contains("@") }
          ?: current.driveAccountEmail.trim().takeIf { it.contains("@") }
          ?: DriveAuthTokenManager.getAuthorizedEmail(context)
          ?: GoogleDriveRestClient.fetchAuthorizedAccountEmail(accessToken)
        if (!finalEmail.isNullOrBlank() && DriveAuthTokenManager.getAuthorizedEmail(context).isNullOrBlank()) {
          DriveAuthTokenManager.saveToken(
            context = context,
            accessToken = accessToken,
            accountEmail = finalEmail,
          )
        }
        val emailNeedsUpdate = !finalEmail.isNullOrBlank() &&
          !finalEmail.equals(current.driveAccountEmail, ignoreCase = true)
        val updatedSettings = if (emailNeedsUpdate || !current.isDriveSyncEnabled) {
          current.copy(
            driveAccountEmail = finalEmail ?: current.driveAccountEmail,
            isDriveSyncEnabled = true,
          ).also { settingsRepository.saveAppSettings(it) }
        } else {
          current
        }

        AutoBackupPreferences.saveDriveAppFolder(
          context = context,
          folderId = folderRes.data.id,
          folderName = folderRes.data.name,
        )
        AutoBackupPreferences.clearDriveOfflineError(context)
        AutoBackupScheduler.cancelPendingDriveRetry(context)
        BackupExecutionCoordinator.clearErrorNotification(context)
        AutoBackupScheduler.scheduleOrCancel(
          context = context,
          enabled = updatedSettings.isAutoLocalBackupEnabled || updatedSettings.isDriveSyncEnabled,
          timeString = updatedSettings.autoLocalBackupTime,
          driveSyncEnabled = updatedSettings.isDriveSyncEnabled,
        )
        _driveNetworkAlert.value = null

        val statusText = if (folderRes.data.newlyCreated) {
          "تم ربط وتفويض الحساب وإنشاء مجلد «${folderRes.data.name}» على Google Drive بشكل دائم"
        } else {
          "تم ربط وتفويض الحساب وتجهيز مجلد «${folderRes.data.name}» على Google Drive بشكل دائم"
        }
        AutoBackupPreferences.recordSyncOutcome(
          context = context,
          isSuccess = true,
          message = statusText,
          isHourly = false,
        )
        _statusMessage.value = statusText
        refreshBackupFiles(context)

        val queuedAction = pendingPostAuthAction
        pendingPostAuthAction = PendingPostAuthAction.NONE
        when (queuedAction) {
          PendingPostAuthAction.UPLOAD_NOW -> backupToGoogleDrive(context, shareWithDriveApp = false)
          PendingPostAuthAction.SYNC_NOW -> runBackgroundDriveSyncNow(context)
          PendingPostAuthAction.NONE -> Unit
        }
      }
      is DriveOperationResult.Failure -> {
        pendingPostAuthAction = PendingPostAuthAction.NONE
        if (folderRes.isAuthError) {
          GoogleDriveRestClient.invalidateAccessToken(context, accessToken)
          AutoBackupPreferences.markDriveAuthRequired(context, folderRes.reasonAr)
        } else {
          AutoBackupPreferences.markDriveOfflineRetryPending(
            context = context,
            errorMessage = folderRes.reasonAr,
            retryWhenConnected = folderRes.isNetworkError,
          )
        }
        _statusMessage.value = folderRes.reasonAr
      }
    }
  }

  fun restoreFromCloudItem(context: Context, item: CloudBackupFileItem) {
    when {
      item.driveFileId != null -> restoreFromGoogleDriveFileId(context, item.driveFileId, item.name)
      item.uri != null -> restoreFromUri(context, item.uri)
      item.file != null -> restoreFromFile(context, item.file)
      else -> _statusMessage.value = "تعذر تحديد ملف النسخة السحابية"
    }
  }

  private fun restoreFromGoogleDriveFileId(
    context: Context,
    fileId: String,
    fileName: String,
  ) {
    val accountEmail = (uiState.value as? UiState.Success)?.data?.appSettings?.driveAccountEmail
      ?.takeIf { it.isNotBlank() }
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          if (!NetworkConnectivityHelper.isInternetConnected(context)) {
            throw IllegalStateException("لا يوجد اتصال بالإنترنت لتنزيل النسخة من Google Drive.")
          }
          val tempFile = File(context.cacheDir, "drive_restore_${System.currentTimeMillis()}.db")
          try {
            val (authOutcome, dlOutcome) = GoogleDriveRestClient.executeWithAutoRefresh(
              context = context,
              accountEmail = accountEmail,
            ) { token ->
              GoogleDriveRestClient.downloadFile(token, fileId, tempFile)
            }
            when (authOutcome) {
              is DriveAuthResult.NeedsUserConsent -> {
                dispatchConsentPrompt(authOutcome)
                throw IllegalStateException("يرجى تفويض صلاحية Google Drive أولاً ثم إعادة المحاولة.")
              }
              is DriveAuthResult.Failed -> throw IllegalStateException(authOutcome.reasonAr)
              is DriveAuthResult.Authorized -> Unit
            }
            when (dlOutcome) {
              is DriveOperationResult.Success -> {
                val app = context.applicationContext as ModawenApplication
                DatabaseBackupManager.restoreFromFile(
                  context = context,
                  database = app.database,
                  sourceFile = tempFile,
                  createUndoSnapshot = true,
                )
              }
              is DriveOperationResult.Failure -> throw IllegalStateException(dlOutcome.reasonAr)
              null -> throw IllegalStateException("تعذر تنزيل النسخة من Google Drive.")
            }
          } finally {
            tempFile.delete()
          }
        }
      }.onSuccess {
        refreshBackupFiles(context)
        _statusMessage.value = "تم تنزيل واسترجاع «$fileName» من Google Drive بنجاح، جاري إعادة التحميل…"
        DatabaseBackupManager.restartAppAfterRestore(context)
      }.onFailure { err ->
        _statusMessage.value = err.localizedMessage ?: "تعذر استرجاع النسخة من Google Drive"
      }
    }
  }

  fun createLocalBackup(context: Context) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val app = context.applicationContext as ModawenApplication
          val entry = DatabaseBackupManager.createLocalBackup(context, app.database)
          val customLocalUri = AutoBackupPreferences.getLocalBackupFolderUri(context)
          val mirrored = if (!customLocalUri.isNullOrBlank()) {
            DatabaseBackupManager.mirrorBackupToSafTree(context, entry.file, customLocalUri)
          } else {
            false
          }
          val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
          settingsRepository.saveAppSettings(
            current.copy(lastAutoLocalBackupAt = entry.modifiedAt)
          )
          entry to mirrored
        }
      }.onSuccess { (entry, mirrored) ->
        refreshBackupFiles(context)
        val soundOn = (uiState.value as? UiState.Success)?.data?.appSettings?.enableNotificationSound == true
        AppSecurityManager.playNotificationSoundIfEnabled(context, soundOn)
        _statusMessage.value = if (mirrored) {
          "تم حفظ النسخة الاحتياطية في الذاكرة المحلية والمجلد المخصص (${entry.name})"
        } else {
          "تم حفظ النسخة الاحتياطية: ${entry.name}"
        }
      }.onFailure { err ->
        _statusMessage.value = "تعذر إنشاء النسخة الاحتياطية: ${err.localizedMessage ?: "خطأ"}"
      }
    }
  }

  fun exportBackupToUri(context: Context, targetUri: Uri) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val app = context.applicationContext as ModawenApplication
          DatabaseBackupManager.exportBackupToUri(context, app.database, targetUri)
        }
      }.onSuccess {
        _statusMessage.value = "تم تصدير نسخة قاعدة البيانات إلى ذاكرة الهاتف بنجاح"
      }.onFailure { err ->
        _statusMessage.value = "تعذر تصدير النسخة: ${err.localizedMessage ?: "خطأ"}"
      }
    }
  }

  fun restoreFromFile(context: Context, file: File) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val app = context.applicationContext as ModawenApplication
          DatabaseBackupManager.restoreFromFile(context, app.database, file, createUndoSnapshot = true)
        }
      }.onSuccess {
        refreshBackupFiles(context)
        _statusMessage.value = "تم استرجاع قاعدة البيانات بنجاح، جاري إعادة التحميل…"
        DatabaseBackupManager.restartAppAfterRestore(context)
      }.onFailure { err ->
        _statusMessage.value = err.localizedMessage ?: "تعذر استرجاع قاعدة البيانات"
      }
    }
  }

  fun restoreFromUri(context: Context, sourceUri: Uri) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val app = context.applicationContext as ModawenApplication
          DatabaseBackupManager.restoreFromContentUri(context, app.database, sourceUri)
        }
      }.onSuccess {
        refreshBackupFiles(context)
        _statusMessage.value = "تم استرجاع قاعدة البيانات بنجاح، جاري إعادة التحميل…"
        DatabaseBackupManager.restartAppAfterRestore(context)
      }.onFailure { err ->
        _statusMessage.value = err.localizedMessage ?: "تعذر استرجاع الملف المحدد"
      }
    }
  }

  fun deleteBackupFile(context: Context, file: File) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        DatabaseBackupManager.deleteBackupFile(file)
      }
      refreshBackupFiles(context)
      _statusMessage.value = "تم حذف ملف النسخة الاحتياطية"
    }
  }

  fun backupToGoogleDrive(context: Context, shareWithDriveApp: Boolean = false) {
    val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    if (shareWithDriveApp) {
      viewModelScope.launch {
        runCatching {
          withContext(Dispatchers.IO) {
            val app = context.applicationContext as ModawenApplication
            DatabaseBackupManager.createDriveSyncSnapshot(
              context = context,
              database = app.database,
              frequency = current.driveSyncFrequency,
            )
          }
        }.onSuccess { snapshot ->
          DatabaseBackupManager.shareBackupFile(
            context = context,
            file = snapshot.file,
            preferGoogleDrive = true,
          )
          _statusMessage.value = "تم تجهيز ملف النسخة (${snapshot.name}) للمشاركة اليدوية"
        }.onFailure { err ->
          _statusMessage.value = "تعذر تجهيز ملف المشاركة: ${err.localizedMessage ?: "خطأ"}"
        }
      }
      return
    }

    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          BackupExecutionCoordinator.executeScheduledBackupWithResult(
            context = context.applicationContext,
            forceDriveSync = true,
          )
        }
      }.onSuccess { result ->
        refreshBackupFiles(context)
        if (result.success && result.driveUploaded) {
          _driveNetworkAlert.value = null
          _statusMessage.value = result.message
        } else if (result.driveAuthMissing) {
          val authCheck = withContext(Dispatchers.IO) {
            GoogleDriveRestClient.authorize(
              context = context,
              accountEmail = current.driveAccountEmail.takeIf { it.isNotBlank() },
            )
          }
          if (authCheck is DriveAuthResult.NeedsUserConsent) {
            pendingPostAuthAction = PendingPostAuthAction.UPLOAD_NOW
            dispatchConsentPrompt(authCheck)
          }
          _statusMessage.value = result.message
        } else if (result.driveOfflineFailed) {
          _driveNetworkAlert.value = result.message
          _statusMessage.value = result.message
        } else {
          _statusMessage.value = result.message.ifBlank { "تعذر رفع النسخة إلى Google Drive" }
        }
      }.onFailure { err ->
        _statusMessage.value = "تعذر الحفظ على جوجل درايف: ${err.localizedMessage ?: "خطأ"}"
      }
    }
  }

  fun runBackgroundDriveSyncNow(context: Context) {
    val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          BackupExecutionCoordinator.executeScheduledBackupWithResult(
            context = context.applicationContext,
            forceDriveSync = true,
          )
        }
      }.onSuccess { result ->
        refreshBackupFiles(context)
        if (result.driveOfflineFailed) {
          _driveNetworkAlert.value = result.message
          _statusMessage.value = result.message
        } else if (result.driveAuthMissing) {
          val authCheck = withContext(Dispatchers.IO) {
            GoogleDriveRestClient.authorize(
              context = context,
              accountEmail = current.driveAccountEmail.takeIf { it.isNotBlank() },
            )
          }
          if (authCheck is DriveAuthResult.NeedsUserConsent) {
            pendingPostAuthAction = PendingPostAuthAction.SYNC_NOW
            dispatchConsentPrompt(authCheck)
          }
          _statusMessage.value = result.message
        } else if (result.success) {
          _driveNetworkAlert.value = null
          _statusMessage.value = result.message
        } else {
          _statusMessage.value = result.message.ifBlank { "تعذر تشغيل المزامنة السحابية" }
        }
      }.onFailure { err ->
        _statusMessage.value = "تعذر تنفيذ المزامنة: ${err.localizedMessage ?: "خطأ"}"
      }
    }
  }

  fun importPdfReport(context: Context, uri: Uri) {
    if (_isParsingPdf.value) return
    _isParsingPdf.value = true
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val parsed = SmartPdfReportParser.parseFromUri(
            context = context,
            uri = uri,
            collectorPhrase = SmartPdfReportParser.DEFAULT_COLLECTOR_PHRASE,
          )
          val accounts = accountRepository.getAllAccountsList()
          val dayStart = startOfDay(parsed.reportDateMillis)
          val dayEnd = endOfDay(parsed.reportDateMillis)
          val existingSameDay = transactionRepository.getTransactionsBetween(dayStart, dayEnd)

          val reviewItems = parsed.entries.mapIndexed { index, entry ->
            val match = SmartPdfReportParser.matchAccount(entry.shopName, accounts)
            val resolvedType = when (entry.section) {
              PdfReportSection.COLLECTION -> TransactionType.CREDIT
              PdfReportSection.DISTRIBUTION -> TransactionType.DEBIT
              else -> entry.transactionType
            }
            val isDuplicate = match != null && existingSameDay.any { tx ->
              tx.accountId == match.account.id &&
                tx.type == resolvedType &&
                kotlin.math.abs(tx.amount - entry.amount) < 0.01 &&
                tx.details == entry.formattedDetails
            }
            PdfImportReviewItem(
              id = index,
              shopName = entry.shopName,
              amount = entry.amount,
              cardDetails = if (entry.section == PdfReportSection.COLLECTION) "" else entry.cardDetails,
              formattedDetails = entry.formattedDetails,
              transactionType = resolvedType,
              section = entry.section,
              matchedAccountId = match?.account?.id,
              matchedAccountName = match?.account?.name,
              isExactMatch = match?.isExactMatch == true,
              createNewAccountIfMissing = false,
              isSelected = match != null && !isDuplicate,
              isPotentialDuplicate = isDuplicate,
            )
          }

          PdfImportSession(
            reportTitle = parsed.reportTitle,
            reportDateString = parsed.reportDateString,
            reportTimestamp = parsed.reportDateMillis,
            collectorPhrase = SmartPdfReportParser.DEFAULT_COLLECTOR_PHRASE,
            items = reviewItems,
          )
        }
      }.onSuccess { session ->
        _isParsingPdf.value = false
        if (session.items.isEmpty()) {
          _statusMessage.value = "لم يتم العثور على قيود صالحة داخل ملف الـ PDF"
        } else {
          _pdfImportSession.value = session
        }
      }.onFailure { err ->
        _isParsingPdf.value = false
        _statusMessage.value = "تعذر تحليل ملف الـ PDF: ${err.localizedMessage ?: "خطأ غير متوقع"}"
      }
    }
  }

  fun updatePdfImportCollectorPhrase(phrase: String) {
    val current = _pdfImportSession.value ?: return
    val updatedItems = current.items.map { item ->
      val cards = if (item.section == PdfReportSection.COLLECTION) "" else item.cardDetails
      item.copy(
        formattedDetails = SmartPdfReportParser.formatAutoDetails(
          cardDetails = cards,
          collectorPhrase = phrase,
        )
      )
    }
    _pdfImportSession.value = current.copy(collectorPhrase = phrase, items = updatedItems)
  }

  fun togglePdfItemSelected(itemId: Int, selected: Boolean) {
    val current = _pdfImportSession.value ?: return
    _pdfImportSession.value = current.copy(
      items = current.items.map { item ->
        if (item.id == itemId) item.copy(isSelected = selected) else item
      }
    )
  }

  fun setPdfItemsSelectedForSection(section: PdfReportSection?, selected: Boolean) {
    val current = _pdfImportSession.value ?: return
    _pdfImportSession.value = current.copy(
      items = current.items.map { item ->
        val inScope = section == null || item.section == section
        val canSelect = item.matchedAccountId != null || item.createNewAccountIfMissing
        if (inScope && canSelect) {
          item.copy(isSelected = selected)
        } else {
          item
        }
      }
    )
  }

  fun togglePdfItemCreateAccount(itemId: Int, createNew: Boolean) {
    val current = _pdfImportSession.value ?: return
    _pdfImportSession.value = current.copy(
      items = current.items.map { item ->
        if (item.id == itemId) {
          item.copy(
            createNewAccountIfMissing = createNew,
            isSelected = if (createNew) true else item.isSelected,
          )
        } else {
          item
        }
      }
    )
  }

  fun assignPdfItemAccount(itemId: Int, accountId: Long, accountName: String) {
    val current = _pdfImportSession.value ?: return
    _pdfImportSession.value = current.copy(
      items = current.items.map { item ->
        if (item.id == itemId) {
          item.copy(
            matchedAccountId = accountId,
            matchedAccountName = accountName,
            isExactMatch = true,
            createNewAccountIfMissing = false,
            isSelected = true,
          )
        } else {
          item
        }
      }
    )
  }

  fun togglePdfItemType(itemId: Int, type: TransactionType) {
    val current = _pdfImportSession.value ?: return
    _pdfImportSession.value = current.copy(
      items = current.items.map { item ->
        if (item.id == itemId) item.copy(transactionType = type) else item
      }
    )
  }

  fun updatePdfItemDetails(itemId: Int, details: String) {
    val current = _pdfImportSession.value ?: return
    _pdfImportSession.value = current.copy(
      items = current.items.map { item ->
        if (item.id == itemId) item.copy(formattedDetails = details) else item
      }
    )
  }

  fun updatePdfItemAmount(itemId: Int, amount: Double) {
    val current = _pdfImportSession.value ?: return
    _pdfImportSession.value = current.copy(
      items = current.items.map { item ->
        if (item.id == itemId) item.copy(amount = amount) else item
      }
    )
  }

  fun dismissPdfImportSession() {
    _pdfImportSession.value = null
  }

  fun confirmPdfAutoPosting(
    context: Context,
    sendAutoNotifications: Boolean = true,
    sectionFilter: PdfReportSection? = null,
  ) {
    val session = _pdfImportSession.value ?: return
    if (session.isPosting) return
    val uiData = (uiState.value as? UiState.Success)?.data
    val defaultCurrencyId = uiData?.selectedCurrencyId
      ?: uiData?.appSettings?.defaultCurrencyId
      ?: uiData?.currencies?.firstOrNull { it.currency.isDefault }?.currency?.id
      ?: uiData?.currencies?.firstOrNull()?.currency?.id
      ?: 1L
    val defaultCategoryId = uiData?.selectedCategoryId
      ?: uiData?.categories?.firstOrNull { it.category.isEnabled }?.category?.id
      ?: 1L

    val selectedItems = session.items.filter { item ->
      (sectionFilter == null || item.section == sectionFilter) &&
        item.isSelected &&
        item.amount > 0.0 &&
        (item.matchedAccountId != null || item.createNewAccountIfMissing)
    }
    if (selectedItems.isEmpty()) {
      _statusMessage.value = "يرجى تحديد عملية واحدة مرتبطة بحساب على الأقل"
      return
    }

    _pdfImportSession.value = session.copy(isPosting = true)
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val allAccounts = accountRepository.getAllAccountsList().associateBy { it.id }.toMutableMap()
          val createdByShopKey = mutableMapOf<String, Long>()
          val toInsert = mutableListOf<TransactionEntity>()
          val postingTimeMillis = System.currentTimeMillis()
          val postingTimestamps = SmartPdfReportParser.buildBatchPostingTimestamps(
            reportDateMillis = session.reportTimestamp,
            itemCount = selectedItems.size,
            postingTimeMillis = postingTimeMillis,
          )

          for (item in selectedItems) {
            val targetAccountId = when {
              item.matchedAccountId != null -> item.matchedAccountId
              item.createNewAccountIfMissing -> {
                val shopKey = SmartPdfReportParser.normalizeArabicName(item.shopName)
                createdByShopKey[shopKey] ?: run {
                  val newId = accountRepository.insertAccount(
                    AccountEntity(
                      name = item.shopName.trim(),
                      categoryId = defaultCategoryId,
                      currencyId = defaultCurrencyId,
                    )
                  )
                  allAccounts[newId] = AccountEntity(
                    id = newId,
                    name = item.shopName.trim(),
                    categoryId = defaultCategoryId,
                    currencyId = defaultCurrencyId,
                  )
                  createdByShopKey[shopKey] = newId
                  newId
                }
              }
              else -> null
            } ?: continue

            val accountCurrencyId = allAccounts[targetAccountId]?.currencyId ?: defaultCurrencyId
            val cardsForItem = if (item.section == PdfReportSection.COLLECTION) "" else item.cardDetails
            val finalDetails = item.formattedDetails.trim().ifBlank {
              SmartPdfReportParser.formatAutoDetails(
                cardDetails = cardsForItem,
                collectorPhrase = session.collectorPhrase,
              )
            }
            val itemTimestamp = postingTimestamps.getOrElse(toInsert.size) {
              SmartPdfReportParser.combineReportDateWithTime(
                reportDateMillis = session.reportTimestamp,
                referenceTimeMillis = postingTimeMillis,
              )
            }
            toInsert += TransactionEntity(
              accountId = targetAccountId,
              currencyId = accountCurrencyId,
              amount = item.amount,
              type = item.transactionType,
              timestamp = itemTimestamp,
              details = finalDetails,
            )
          }

          val savedTransactions = transactionRepository.insertTransactionsBatchReturningSaved(toInsert)
          val creditCount = savedTransactions.count { it.type == TransactionType.CREDIT }
          val debitCount = savedTransactions.count { it.type == TransactionType.DEBIT }
          val settings = uiData?.appSettings ?: settingsRepository.appSettings.first()
          val globalRule = uiData?.globalAutoRule ?: settingsRepository.globalAutoMessageRule.first()

          val queuedNotifications = if (sendAutoNotifications) {
            val freshAccounts = accountRepository.getAllAccountsList().associateBy { it.id }
            val accountRulesByAccountId = settingsRepository.allAutoMessageRules.first()
              .filter { it.accountId != null }
              .associateBy { it.accountId!! }
            val summariesCache = mutableMapOf<Pair<Long, Long>, AccountSummary?>()
            val runningBalancesCache = mutableMapOf<Pair<Long, Long>, Map<Long, Double>>()

            savedTransactions.mapIndexedNotNull { idx, savedTx ->
              val accountEntity = freshAccounts[savedTx.accountId] ?: return@mapIndexedNotNull null
              val channel = MessageDispatcher.resolveAutoDispatchChannel(
                accountMode = accountEntity.autoMessageMode,
                accountRule = accountRulesByAccountId[savedTx.accountId],
                globalRule = globalRule,
              ) ?: return@mapIndexedNotNull null

              val summary = summariesCache.getOrPut(savedTx.accountId to savedTx.currencyId) {
                accountRepository.getAccountSummaryById(
                  accountId = savedTx.accountId,
                  currencyId = savedTx.currencyId,
                ).first() ?: accountRepository.getAccountSummaryById(savedTx.accountId, null).first()
              } ?: return@mapIndexedNotNull null

              val runningBalancesByTxId = runningBalancesCache.getOrPut(
                savedTx.accountId to summary.currencyId
              ) {
                transactionRepository.getRunningBalancesMap(
                  accountId = savedTx.accountId,
                  currencyId = summary.currencyId,
                )
              }
              val txRunningBalance = runningBalancesByTxId[savedTx.id] ?: summary.netBalance
              val accountSnapshotForTx = summary.copy(netBalance = txRunningBalance)

              val includeDetails = channel == AutoMessageChannel.SMS_WITH_DETAILS ||
                channel == AutoMessageChannel.WHATSAPP_WITH_DETAILS
              val preview = MessageDispatcher.formatBalanceNotification(
                account = accountSnapshotForTx,
                settings = settings,
                latestTransaction = savedTx,
                includeDetails = includeDetails,
                runningBalanceOverride = txRunningBalance,
              )
              PendingBatchNotification(
                id = if (savedTx.id > 0L) savedTx.id else (idx + 1).toLong(),
                account = accountSnapshotForTx,
                latestTransaction = savedTx,
                settings = settings,
                channel = channel,
                previewMessage = preview,
                runningBalanceAfterTransaction = txRunningBalance,
              )
            }
          } else {
            emptyList()
          }

          PdfPostingOutcome(
            insertedCount = savedTransactions.size,
            creditCount = creditCount,
            debitCount = debitCount,
            notifications = queuedNotifications,
            notificationSoundEnabled = settings.enableNotificationSound,
          )
        }
      }.onSuccess { outcome ->
        _pdfImportSession.value = null
        AppSecurityManager.playNotificationSoundIfEnabled(context, outcome.notificationSoundEnabled)
        val breakdown = if (outcome.creditCount > 0 && outcome.debitCount > 0) {
          " (${outcome.creditCount} له تحصيل • ${outcome.debitCount} عليه توزيع)"
        } else {
          ""
        }
        when {
          outcome.notifications.isEmpty() -> {
            _statusMessage.value = "تم التقييد التلقائي لـ ${outcome.insertedCount} عملية$breakdown بنجاح"
          }
          outcome.notifications.size == 1 -> {
            val single = outcome.notifications.first()
            MessageDispatcher.dispatchBalanceNotification(
              context = context,
              account = single.account,
              settings = single.settings,
              latestTransaction = single.latestTransaction,
              channel = single.channel,
              runningBalanceOverride = single.runningBalanceAfterTransaction,
            )
            _statusMessage.value =
              "تم التقييد التلقائي لـ ${outcome.insertedCount} عملية$breakdown وإرسال الإشعار تلقائياً لـ «${single.account.name}»"
          }
          else -> {
            _batchNotificationQueue.value = BatchNotificationQueueState(
              items = outcome.notifications,
              autoAdvanceOnReturn = true,
              awaitingResumeForNext = false,
            )
            dispatchNextBatchNotification(context)
            _statusMessage.value =
              "تم التقييد التلقائي لـ ${outcome.insertedCount} عملية$breakdown وبدء إرسال إشعارات (${outcome.notifications.size}) محلات"
          }
        }
      }.onFailure { err ->
        _pdfImportSession.value = session.copy(isPosting = false)
        _statusMessage.value = "تعذر حفظ القيود المستوردة: ${err.localizedMessage ?: "خطأ"}"
      }
    }
  }

  fun dispatchNextBatchNotification(context: Context) {
    val queue = _batchNotificationQueue.value ?: return
    val nextIdx = queue.nextPendingIndex ?: return
    val target = queue.items[nextIdx]

    val launched = runCatching {
      MessageDispatcher.dispatchBalanceNotification(
        context = context,
        account = target.account,
        settings = target.settings,
        latestTransaction = target.latestTransaction,
        channel = target.channel,
        runningBalanceOverride = target.runningBalanceAfterTransaction,
      )
    }.getOrDefault(false)

    val updatedItems = queue.items.mapIndexed { idx, item ->
      if (idx == nextIdx && launched) {
        item.copy(status = BatchDispatchStatus.DISPATCHED)
      } else {
        item
      }
    }
    val hasMorePending = updatedItems.any { it.status == BatchDispatchStatus.PENDING }
    _batchNotificationQueue.value = queue.copy(
      items = updatedItems,
      awaitingResumeForNext = launched && hasMorePending,
    )
  }

  fun dispatchBatchNotificationItem(context: Context, itemId: Long) {
    val queue = _batchNotificationQueue.value ?: return
    val target = queue.items.firstOrNull { it.id == itemId } ?: return
    val launched = runCatching {
      MessageDispatcher.dispatchBalanceNotification(
        context = context,
        account = target.account,
        settings = target.settings,
        latestTransaction = target.latestTransaction,
        channel = target.channel,
        runningBalanceOverride = target.runningBalanceAfterTransaction,
      )
    }.getOrDefault(false)

    val updatedItems = queue.items.map { item ->
      if (item.id == itemId && launched) {
        item.copy(status = BatchDispatchStatus.DISPATCHED)
      } else {
        item
      }
    }
    val hasMorePending = updatedItems.any { it.status == BatchDispatchStatus.PENDING }
    _batchNotificationQueue.value = queue.copy(
      items = updatedItems,
      awaitingResumeForNext = launched && hasMorePending,
    )
  }

  fun skipBatchNotificationItem(itemId: Long) {
    val queue = _batchNotificationQueue.value ?: return
    val updatedItems = queue.items.map { item ->
      if (item.id == itemId) item.copy(status = BatchDispatchStatus.SKIPPED) else item
    }
    val hasMorePending = updatedItems.any { it.status == BatchDispatchStatus.PENDING }
    _batchNotificationQueue.value = queue.copy(
      items = updatedItems,
      awaitingResumeForNext = if (hasMorePending) queue.awaitingResumeForNext else false,
    )
  }

  fun toggleBatchAutoAdvance(enabled: Boolean) {
    val queue = _batchNotificationQueue.value ?: return
    _batchNotificationQueue.value = queue.copy(autoAdvanceOnReturn = enabled)
  }

  fun dismissBatchNotificationQueue() {
    _batchNotificationQueue.value = null
  }

  private fun startOfDay(millis: Long): Long {
    return java.util.Calendar.getInstance().apply {
      timeInMillis = millis
      set(java.util.Calendar.HOUR_OF_DAY, 0)
      set(java.util.Calendar.MINUTE, 0)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  private fun endOfDay(millis: Long): Long {
    return java.util.Calendar.getInstance().apply {
      timeInMillis = millis
      set(java.util.Calendar.HOUR_OF_DAY, 23)
      set(java.util.Calendar.MINUTE, 59)
      set(java.util.Calendar.SECOND, 59)
      set(java.util.Calendar.MILLISECOND, 999)
    }.timeInMillis
  }

  fun clearStatusMessage() {
    _statusMessage.value = null
  }

  class Factory(
    private val categoryRepository: CategoryRepository,
    private val currencyRepository: CurrencyRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
        return MainViewModel(
          categoryRepository = categoryRepository,
          currencyRepository = currencyRepository,
          accountRepository = accountRepository,
          transactionRepository = transactionRepository,
          settingsRepository = settingsRepository,
        ) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
