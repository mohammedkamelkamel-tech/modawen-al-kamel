package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ModawenApplication
import com.example.data.AppSecurityManager
import com.example.data.AutoBackupScheduler
import com.example.data.BackupFileEntry
import com.example.data.DatabaseBackupManager
import com.example.data.MessageDispatcher
import com.example.data.ModawenDatabase
import com.example.data.ReportExportFormat
import com.example.data.ReportExporter
import com.example.data.ReportRequest
import com.example.data.repository.AccountRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.CurrencyRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TransactionRepository
import com.example.model.AccountEntity
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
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
}

enum class AccountSortOrder(val labelAr: String) {
  RECENT("الأحدث تعديلاً"),
  HIGHEST_DEBIT("الأعلى مديونية (عليه)"),
  HIGHEST_CREDIT("الأعلى رصيداً (له)"),
  ALPHABETICAL("الترتيب الأبجدي"),
}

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

  fun addTransaction(
    accountId: Long,
    currencyId: Long,
    amount: Double,
    type: TransactionType,
    details: String,
    timestamp: Long = System.currentTimeMillis(),
    attachmentUri: String? = null,
  ) {
    if (amount <= 0.0) return
    viewModelScope.launch {
      transactionRepository.insertTransaction(
        TransactionEntity(
          accountId = accountId,
          currencyId = currencyId,
          amount = amount,
          type = type,
          timestamp = timestamp,
          details = details.trim(),
          attachmentUri = attachmentUri,
        )
      )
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
              val file = ReportExporter.generateDashboardPdfReport(
                context = context,
                request = request,
                accounts = data.accounts,
                transactions = transactionsInRange,
                totals = data.ledgerTotals,
                settings = data.appSettings,
                currencyName = currencyName,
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

  fun refreshBackupFiles(context: Context) {
    viewModelScope.launch(Dispatchers.IO) {
      _backupFiles.value = DatabaseBackupManager.listLocalBackups(context)
      _restorePoints.value = DatabaseBackupManager.listRestorePoints(context)
    }
  }

  fun createLocalBackup(context: Context) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val app = context.applicationContext as ModawenApplication
          val entry = DatabaseBackupManager.createLocalBackup(context, app.database)
          val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
          settingsRepository.saveAppSettings(
            current.copy(lastAutoLocalBackupAt = entry.modifiedAt)
          )
          entry
        }
      }.onSuccess { entry ->
        refreshBackupFiles(context)
        val soundOn = (uiState.value as? UiState.Success)?.data?.appSettings?.enableNotificationSound == true
        AppSecurityManager.playNotificationSoundIfEnabled(context, soundOn)
        _statusMessage.value = "تم حفظ النسخة الاحتياطية: ${entry.name}"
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

  fun backupToGoogleDrive(context: Context, shareWithDriveApp: Boolean = true) {
    val current = (uiState.value as? UiState.Success)?.data?.appSettings ?: AppSettingsEntity()
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val app = context.applicationContext as ModawenApplication
          val snapshot = DatabaseBackupManager.createDriveSyncSnapshot(
            context = context,
            database = app.database,
            frequency = current.driveSyncFrequency,
          )
          settingsRepository.saveAppSettings(
            current.copy(lastDriveSyncAt = snapshot.modifiedAt)
          )
          snapshot
        }
      }.onSuccess { snapshot ->
        if (shareWithDriveApp) {
          DatabaseBackupManager.shareBackupFile(
            context = context,
            file = snapshot.file,
            preferGoogleDrive = true,
          )
        }
        AppSecurityManager.playNotificationSoundIfEnabled(context, current.enableNotificationSound)
        _statusMessage.value = "تم تجهيز وحفظ نسخة جوجل درايف (${snapshot.name})"
      }.onFailure { err ->
        _statusMessage.value = "تعذر الحفظ على جوجل درايف: ${err.localizedMessage ?: "خطأ"}"
      }
    }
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
