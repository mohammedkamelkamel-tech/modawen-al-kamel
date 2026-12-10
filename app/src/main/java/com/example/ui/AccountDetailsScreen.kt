package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmAdd
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MessageDispatcher
import com.example.data.ReportExportFormat
import com.example.data.ReportRequest
import com.example.data.ReportType
import com.example.model.AccountEntity
import com.example.model.AccountSummary
import com.example.model.AutoMessageChannel
import com.example.model.CurrencyEntity
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import com.example.model.TransactionWithBalance
import com.example.ui.components.AccountAutoMessagesDialog
import com.example.ui.components.AccountReminderDialog
import com.example.ui.components.ConfirmDeleteAccountDialog
import com.example.ui.components.DateRangeFilterDialog
import com.example.ui.components.DisplayOptionsDialog
import com.example.ui.components.EditAccountDialog
import com.example.ui.components.PreferredShareAppDialog
import com.example.ui.components.ReportsDialog
import com.example.ui.components.SelectNotificationTypeDialog
import com.example.ui.components.SendChannelChooserDialog
import com.example.ui.components.StatementPdfDateRangeDialog
import com.example.ui.components.TransactionFormDialog
import com.example.ui.components.TransferAmountDialog
import com.example.ui.components.WhatsAppPreferenceDialog
import com.example.ui.theme.CreditGreen
import com.example.ui.theme.DebitRed
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.ModawenBlueDark
import com.example.ui.theme.modawenColors
import com.example.viewmodel.AccountDetailsUiData
import com.example.viewmodel.AccountDetailsViewModel
import com.example.viewmodel.UiState
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailsScreen(
  viewModel: AccountDetailsViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
  val lastAddedTransactionId by viewModel.lastAddedTransactionId.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  var isSearchVisible by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showAddTransactionDialog by remember { mutableStateOf(false) }
  var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
  var showEditCeilingDialog by remember { mutableStateOf(false) }
  var showEditAccountDialog by remember { mutableStateOf(false) }
  var showDeleteAccountDialog by remember { mutableStateOf(false) }
  var showStatementReportDialog by remember { mutableStateOf(false) }
  var showPdfDateRangeDialog by remember { mutableStateOf(false) }
  var showCurrencyPicker by remember { mutableStateOf(false) }
  var showAccountAutoMsgDialog by remember { mutableStateOf(false) }
  var showWhatsAppVersionDialog by remember { mutableStateOf(false) }
  var showReminderDialog by remember { mutableStateOf(false) }
  var showDateFilterDialog by remember { mutableStateOf(false) }
  var showDisplayOptionsDialog by remember { mutableStateOf(false) }
  var showTransferDialog by remember { mutableStateOf(false) }
  var channelChooserIncludeDetails by remember { mutableStateOf<Boolean?>(null) }
  var showNotificationPickerDialog by remember { mutableStateOf(false) }
  var preselectedNotificationIds by remember { mutableStateOf<Set<String>>(emptySet()) }
  var pendingShareMessage by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(statusMessage) {
    statusMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  val successData = (uiState as? UiState.Success)?.data

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      val topColors = MaterialTheme.modawenColors
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.horizontalGradient(
              colors = listOf(topColors.topBarStart, topColors.topBarEnd),
            )
          ),
      ) {
      TopAppBar(
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("details_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.navigate_back_desc),
            )
          }
        },
        title = {
          Text(
            text = successData?.accountSummary?.name ?: "كشف الحساب",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = Color.Transparent,
          titleContentColor = Color.White,
          navigationIconContentColor = Color.White,
          actionIconContentColor = Color.White,
        ),
        actions = {
          IconButton(
            onClick = {
              isSearchVisible = !isSearchVisible
              if (!isSearchVisible) viewModel.onSearchQueryChange("")
            },
            modifier = Modifier.testTag("details_search_button"),
          ) {
            Icon(
              imageVector = if (isSearchVisible) Icons.Default.Close else Icons.Default.Search,
              contentDescription = "بحث في العمليات",
            )
          }

          IconButton(
            onClick = { showPdfDateRangeDialog = true },
            modifier = Modifier.testTag("details_quick_pdf_button"),
          ) {
            Icon(
              imageVector = Icons.Default.PictureAsPdf,
              contentDescription = "تصدير كشف الحساب PDF",
            )
          }

          IconButton(
            onClick = { viewModel.exportQuickStatement(context, ReportExportFormat.EXCEL_CSV) },
            modifier = Modifier.testTag("details_quick_excel_button"),
          ) {
            Icon(
              imageVector = Icons.Default.TableChart,
              contentDescription = "تصدير سريع Excel",
            )
          }

          Box {
            IconButton(
              onClick = { showOverflowMenu = true },
              modifier = Modifier.testTag("details_overflow_button"),
            ) {
              Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.more_options_desc),
              )
            }
            DropdownMenu(
              expanded = showOverflowMenu,
              onDismissRequest = { showOverflowMenu = false },
            ) {
              DropdownMenuItem(
                text = { Text("إعدادات الرسائل التلقائية على مستوى الحساب") },
                onClick = {
                  showOverflowMenu = false
                  showAccountAutoMsgDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("تحديد إصدار الواتس المفضل للرسائل") },
                onClick = {
                  showOverflowMenu = false
                  showWhatsAppVersionDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("تحديث سقف الحساب") },
                onClick = {
                  showOverflowMenu = false
                  showEditCeilingDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("إضافة تذكير") },
                onClick = {
                  showOverflowMenu = false
                  showReminderDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("الإنتقال السريع للعملات") },
                onClick = {
                  showOverflowMenu = false
                  showCurrencyPicker = true
                },
              )
              DropdownMenuItem(
                text = { Text("البحث بالتاريخ") },
                onClick = {
                  showOverflowMenu = false
                  showDateFilterDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("إصدار تقرير") },
                onClick = {
                  showOverflowMenu = false
                  showStatementReportDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("طريقة عرض العمليات") },
                onClick = {
                  showOverflowMenu = false
                  showDisplayOptionsDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("تحويل مبلغ") },
                onClick = {
                  showOverflowMenu = false
                  showTransferDialog = true
                },
              )
              HorizontalDivider()
              DropdownMenuItem(
                text = { Text("تعديل بيانات العميل") },
                onClick = {
                  showOverflowMenu = false
                  showEditAccountDialog = true
                },
              )
              DropdownMenuItem(
                text = {
                  Text(
                    "حذف الحساب نهائياً",
                    color = MaterialTheme.modawenColors.debitText,
                    fontWeight = FontWeight.Bold,
                  )
                },
                onClick = {
                  showOverflowMenu = false
                  showDeleteAccountDialog = true
                },
              )
            }
          }
        },
      )
      }
    },
    bottomBar = {
      if (successData != null) {
        AccountDetailsBottomBar(
          summary = successData.accountSummary,
          creditLabel = successData.appSettings.creditLabel,
          debitLabel = successData.appSettings.debitLabel,
          onAddTransactionClick = { showAddTransactionDialog = true },
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      when (val state = uiState) {
        is UiState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is UiState.Error -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(text = state.message, color = MaterialTheme.modawenColors.debitText)
          }
        }
        is UiState.Success -> {
          val data = state.data
          AccountDetailsBody(
            data = data,
            lastAddedTransactionId = lastAddedTransactionId,
            onLastAddedTransactionHandled = viewModel::clearLastAddedTransactionId,
            isSearchVisible = isSearchVisible,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onCallClick = { phone ->
              val intent = Intent(Intent.ACTION_DIAL, "tel:$phone".toUri())
              context.startActivity(intent)
            },
            onSendBalanceMessage = {
              preselectedNotificationIds = emptySet()
              showNotificationPickerDialog = true
            },
            onCurrencySwitchClick = { showCurrencyPicker = true },
            onReminderClick = { showReminderDialog = true },
            onTransferClick = { showTransferDialog = true },
            onClearDateFilter = { viewModel.setDateFilter(null, null) },
            onToggleCreditCeiling = viewModel::toggleCreditCeiling,
            onToggleDebitCeiling = viewModel::toggleDebitCeiling,
            onEditCeilingsClick = { showEditCeilingDialog = true },
            onTransactionClick = { tx -> editingTransaction = tx },
            onAddTransactionClick = { showAddTransactionDialog = true },
            modifier = Modifier
              .fillMaxSize()
              .widthIn(max = 650.dp),
          )

          if (showAddTransactionDialog) {
            val resolvedAutoChannel = MessageDispatcher.resolveAutoDispatchChannel(
              accountMode = data.accountEntity.autoMessageMode,
              accountRule = data.accountAutoRule,
              globalRule = data.globalAutoRule,
            )
            TransactionFormDialog(
              accountName = data.accountSummary.name,
              currencies = data.currencies,
              defaultCurrencyId = data.selectedCurrencyId ?: data.accountSummary.currencyId,
              creditLabel = data.appSettings.creditLabel,
              debitLabel = data.appSettings.debitLabel,
              defaultType = data.appSettings.defaultTransactionType,
              showAmountInWords = data.appSettings.showAmountInWords,
              autoNotifyChannel = resolvedAutoChannel,
              onDismiss = { showAddTransactionDialog = false },
              onSaveAndExit = { curId, amount, type, timestamp, details, attachmentUri ->
                viewModel.addTransaction(
                  currencyId = curId,
                  amount = amount,
                  type = type,
                  timestamp = timestamp,
                  details = details,
                  attachmentUri = attachmentUri,
                  context = context,
                )
                showAddTransactionDialog = false
              },
              onSaveAndAddAnother = { curId, amount, type, timestamp, details, attachmentUri ->
                viewModel.addTransaction(
                  currencyId = curId,
                  amount = amount,
                  type = type,
                  timestamp = timestamp,
                  details = details,
                  attachmentUri = attachmentUri,
                  context = context,
                )
              },
            )
          }

          editingTransaction?.let { tx ->
            TransactionFormDialog(
              accountName = data.accountSummary.name,
              currencies = data.currencies,
              defaultCurrencyId = tx.currencyId,
              creditLabel = data.appSettings.creditLabel,
              debitLabel = data.appSettings.debitLabel,
              defaultType = tx.type,
              showAmountInWords = data.appSettings.showAmountInWords,
              existingTransaction = tx,
              onDismiss = { editingTransaction = null },
              onSaveAndExit = { curId, amount, type, timestamp, details, attachmentUri ->
                viewModel.updateTransaction(
                  existing = tx,
                  currencyId = curId,
                  amount = amount,
                  type = type,
                  timestamp = timestamp,
                  details = details,
                  attachmentUri = attachmentUri,
                )
                editingTransaction = null
              },
              onDelete = { toDelete ->
                viewModel.deleteTransaction(toDelete)
                editingTransaction = null
              },
              onShareTransaction = { txToShare ->
                editingTransaction = null
                preselectedNotificationIds = setOf("tx_${txToShare.id}")
                showNotificationPickerDialog = true
              },
            )
          }

          if (showEditCeilingDialog) {
            EditCeilingsDialog(
              account = data.accountEntity,
              creditLabel = data.appSettings.creditLabel,
              debitLabel = data.appSettings.debitLabel,
              onDismiss = { showEditCeilingDialog = false },
              onSave = { creditCeiling, debitCeiling ->
                viewModel.updateCeilings(creditCeiling, debitCeiling)
                showEditCeilingDialog = false
              },
            )
          }

          if (showStatementReportDialog) {
            ReportsDialog(
              isAccountLevel = true,
              onDismiss = { showStatementReportDialog = false },
              onExport = { format, request ->
                viewModel.exportAccountStatement(context, format, request)
              },
            )
          }

          if (showPdfDateRangeDialog) {
            StatementPdfDateRangeDialog(
              accountName = data.accountSummary.name,
              allTransactions = data.allTransactions,
              initialRange = data.dateFilterRange,
              onDismiss = { showPdfDateRangeDialog = false },
              onExportPdf = { startTimestamp, endTimestamp ->
                showPdfDateRangeDialog = false
                viewModel.exportAccountStatement(
                  context = context,
                  format = ReportExportFormat.PDF,
                  request = ReportRequest(
                    reportType = ReportType.ACCOUNT_STATEMENT,
                    startTimestamp = startTimestamp,
                    endTimestamp = endTimestamp,
                  ),
                )
              },
            )
          }

          if (showCurrencyPicker) {
            CurrencyQuickSwitchDialog(
              currencies = data.currencies,
              selectedCurrencyId = data.selectedCurrencyId,
              onDismiss = { showCurrencyPicker = false },
              onSelect = { curId ->
                viewModel.selectCurrencyFilter(curId)
                showCurrencyPicker = false
              },
            )
          }

          if (showAccountAutoMsgDialog) {
            val initialConfig = MessageDispatcher.decodeAccountAutoMessageConfig(
              accountMode = data.accountEntity.autoMessageMode,
              accountRule = data.accountAutoRule,
            )
            AccountAutoMessagesDialog(
              initialConfig = initialConfig,
              onDismiss = { showAccountAutoMsgDialog = false },
              onSave = { config ->
                viewModel.saveAccountAutoMessageConfig(config)
                showAccountAutoMsgDialog = false
              },
            )
          }

          if (showWhatsAppVersionDialog) {
            WhatsAppPreferenceDialog(
              currentPreference = data.appSettings.whatsappPreference,
              onDismiss = { showWhatsAppVersionDialog = false },
              onSave = { pref ->
                viewModel.saveWhatsAppPreference(pref)
                showWhatsAppVersionDialog = false
              },
            )
          }

          if (showReminderDialog) {
            AccountReminderDialog(
              currentReminderMillis = data.accountEntity.reminderTimestamp,
              onDismiss = { showReminderDialog = false },
              onSave = { reminderMillis ->
                viewModel.saveAccountReminder(reminderMillis)
                showReminderDialog = false
              },
            )
          }

          if (showDateFilterDialog) {
            DateRangeFilterDialog(
              initialRange = data.dateFilterRange,
              onDismiss = { showDateFilterDialog = false },
              onClearFilter = {
                viewModel.setDateFilter(null, null)
                showDateFilterDialog = false
              },
              onApply = { start, end ->
                viewModel.setDateFilter(start, end)
                showDateFilterDialog = false
              },
            )
          }

          if (showDisplayOptionsDialog) {
            DisplayOptionsDialog(
              currentShowTime = data.showTimeInRows,
              currentSortDescending = data.sortDescending,
              onDismiss = { showDisplayOptionsDialog = false },
              onApply = { showTime, sortDesc ->
                viewModel.setDisplayOptions(showTime, sortDesc)
                showDisplayOptionsDialog = false
              },
            )
          }

          if (showTransferDialog) {
            val otherAccounts = data.allAccounts.filter { it.id != data.accountEntity.id }
            TransferAmountDialog(
              sourceAccountName = data.accountSummary.name,
              targetAccounts = otherAccounts,
              currencies = data.currencies,
              defaultCurrencyId = data.selectedCurrencyId ?: data.accountSummary.currencyId,
              onDismiss = { showTransferDialog = false },
              onConfirmTransfer = { target, curId, amount, details ->
                viewModel.transferAmount(
                  targetAccountId = target.id,
                  targetAccountName = target.name,
                  currencyId = curId,
                  amount = amount,
                  details = details,
                )
                showTransferDialog = false
              },
            )
          }

          if (showNotificationPickerDialog) {
            val notificationOptions = remember(
              data.accountSummary,
              data.allTransactions,
              data.appSettings,
            ) {
              MessageDispatcher.buildAccountNotificationOptions(
                account = data.accountSummary,
                transactions = data.allTransactions,
                settings = data.appSettings,
              )
            }
            SelectNotificationTypeDialog(
              options = notificationOptions,
              initialSelectedIds = preselectedNotificationIds,
              onShareSelected = { chosen ->
                val combined = MessageDispatcher.combineSelectedNotifications(chosen)
                showNotificationPickerDialog = false
                if (combined.isNotBlank()) {
                  pendingShareMessage = combined
                }
              },
              onDismiss = { showNotificationPickerDialog = false },
            )
          }

          pendingShareMessage?.let { messageToShare ->
            PreferredShareAppDialog(
              onSelectSms = {
                pendingShareMessage = null
                viewModel.shareCustomNotification(
                  context = context,
                  message = messageToShare,
                  viaWhatsApp = false,
                )
              },
              onSelectWhatsApp = {
                pendingShareMessage = null
                viewModel.shareCustomNotification(
                  context = context,
                  message = messageToShare,
                  viaWhatsApp = true,
                )
              },
              onDismiss = { pendingShareMessage = null },
            )
          }

          channelChooserIncludeDetails?.let { includeDetails ->
            SendChannelChooserDialog(
              accountName = data.accountSummary.name,
              includeDetails = includeDetails,
              onSendWhatsApp = {
                channelChooserIncludeDetails = null
                viewModel.sendBalanceNotification(
                  context = context,
                  overrideChannel = if (includeDetails) {
                    AutoMessageChannel.WHATSAPP_WITH_DETAILS
                  } else {
                    AutoMessageChannel.WHATSAPP_BALANCE
                  },
                )
              },
              onSendSms = {
                channelChooserIncludeDetails = null
                viewModel.sendBalanceNotification(
                  context = context,
                  overrideChannel = if (includeDetails) {
                    AutoMessageChannel.SMS_WITH_DETAILS
                  } else {
                    AutoMessageChannel.SMS_BALANCE
                  },
                )
              },
              onDismiss = { channelChooserIncludeDetails = null },
            )
          }

          if (showEditAccountDialog) {
            EditAccountDialog(
              initialName = data.accountEntity.name,
              initialPhone = data.accountEntity.phoneNumber,
              initialCategoryId = data.accountEntity.categoryId,
              initialCurrencyId = data.accountEntity.currencyId,
              currencies = data.currencies,
              onDismiss = { showEditAccountDialog = false },
              onSave = { newName, newPhone, newCatId, newCurId ->
                viewModel.updateAccountInfo(
                  name = newName,
                  phoneNumber = newPhone,
                  categoryId = newCatId,
                  currencyId = newCurId,
                )
                showEditAccountDialog = false
              },
            )
          }

          if (showDeleteAccountDialog) {
            ConfirmDeleteAccountDialog(
              accountName = data.accountSummary.name,
              transactionCount = data.accountSummary.transactionCount,
              onConfirm = {
                showDeleteAccountDialog = false
                viewModel.deleteCurrentAccount(onDeleted = onBack)
              },
              onDismiss = { showDeleteAccountDialog = false },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AccountDetailsBody(
  data: AccountDetailsUiData,
  lastAddedTransactionId: Long?,
  onLastAddedTransactionHandled: () -> Unit,
  isSearchVisible: Boolean,
  onSearchQueryChange: (String) -> Unit,
  onCallClick: (String) -> Unit,
  onSendBalanceMessage: () -> Unit,
  onCurrencySwitchClick: () -> Unit,
  onReminderClick: () -> Unit,
  onTransferClick: () -> Unit,
  onClearDateFilter: () -> Unit,
  onToggleCreditCeiling: (Boolean) -> Unit,
  onToggleDebitCeiling: (Boolean) -> Unit,
  onEditCeilingsClick: () -> Unit,
  onTransactionClick: (TransactionEntity) -> Unit,
  onAddTransactionClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val summary = data.accountSummary
  val entity = data.accountEntity
  val listState = rememberLazyListState()
  var highlightedTransactionId by remember { mutableStateOf<Long?>(null) }

  // التمرير التلقائي المباشر وإبراز القيد الجديد فور إضافته حتى يظهر بوضوح في المقدمة
  LaunchedEffect(lastAddedTransactionId, data.transactions) {
    val targetId = lastAddedTransactionId ?: return@LaunchedEffect
    val targetIndex = data.transactions.indexOfFirst { it.transaction.id == targetId }
    if (targetIndex >= 0) {
      highlightedTransactionId = targetId
      listState.animateScrollToItem(index = targetIndex)
      onLastAddedTransactionHandled()
    }
  }

  LaunchedEffect(highlightedTransactionId) {
    if (highlightedTransactionId != null) {
      delay(2600)
      highlightedTransactionId = null
    }
  }

  LaunchedEffect(data.sortDescending) {
    if (data.transactions.isNotEmpty()) {
      val newestIndex = if (data.sortDescending) 0 else data.transactions.lastIndex
      listState.animateScrollToItem(index = newestIndex)
    }
  }

  Column(modifier = modifier) {
    // ترويسة الهاتف والإجراءات السريعة
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      val colors = MaterialTheme.modawenColors
      // الهاتف وزر الاتصال المباشر
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (summary.phoneNumber.isNotBlank()) {
          IconButton(
            onClick = { onCallClick(summary.phoneNumber) },
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .background(colors.callButtonBg)
              .border(1.dp, colors.cardBorder, CircleShape)
              .testTag("call_account_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Call,
              contentDescription = stringResource(R.string.call_account_desc),
              tint = colors.accentBlue,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = summary.phoneNumber,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
        } else {
          Text(
            text = "${summary.categoryName} • ${summary.currencyName}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // شريط الأيقونات السريعة (العملات، الإرسال، التذكير، التحويل)
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.cardBorder),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onCurrencySwitchClick,
            modifier = Modifier
              .size(40.dp)
              .testTag("quick_currency_button"),
          ) {
            Icon(
              imageVector = Icons.Default.AttachMoney,
              contentDescription = "الإنتقال السريع للعملات",
              tint = colors.accentBlue,
            )
          }
          IconButton(
            onClick = onSendBalanceMessage,
            modifier = Modifier
              .size(40.dp)
              .testTag("quick_send_message_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Chat,
              contentDescription = "إرسال إشعار الرصيد",
              tint = colors.accentBlue,
            )
          }
          IconButton(
            onClick = onReminderClick,
            modifier = Modifier
              .size(40.dp)
              .testTag("quick_reminder_button"),
          ) {
            Icon(
              imageVector = Icons.Default.AlarmAdd,
              contentDescription = "إضافة تذكير",
              tint = if (entity.reminderTimestamp != null) colors.creditText else colors.accentBlue,
            )
          }
          IconButton(
            onClick = onTransferClick,
            modifier = Modifier
              .size(40.dp)
              .testTag("quick_transfer_button"),
          ) {
            Icon(
              imageVector = Icons.Default.SwapHoriz,
              contentDescription = "تحويل مبلغ",
              tint = colors.accentBlue,
            )
          }
        }
      }
    }

    if (entity.reminderTimestamp != null || data.dateFilterRange != null) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        entity.reminderTimestamp?.let { reminderTs ->
          val remFmt = remember(reminderTs) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(reminderTs))
          }
          AssistChip(
            onClick = onReminderClick,
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.AlarmAdd,
                contentDescription = null,
                tint = MaterialTheme.modawenColors.creditText,
                modifier = Modifier.size(16.dp),
              )
            },
            label = { Text("تذكير: $remFmt", style = MaterialTheme.typography.labelMedium) },
          )
        }
        data.dateFilterRange?.let { range ->
          val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
          AssistChip(
            onClick = onClearDateFilter,
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = MaterialTheme.modawenColors.accentBlue,
                modifier = Modifier.size(16.dp),
              )
            },
            trailingIcon = {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "مسح الفلتر",
                modifier = Modifier.size(14.dp),
              )
            },
            label = {
              Text(
                "${fmt.format(Date(range.first))} → ${fmt.format(Date(range.second))}",
                style = MaterialTheme.typography.labelMedium,
              )
            },
          )
        }
      }
    }

    AnimatedVisibility(visible = isSearchVisible) {
      val searchColors = MaterialTheme.modawenColors
      OutlinedTextField(
        value = data.searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = { Text("ابحث في التفاصيل أو المبلغ…") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          focusedBorderColor = searchColors.accentBlue,
          unfocusedBorderColor = searchColors.cardBorder,
        ),
        leadingIcon = {
          Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = searchColors.accentBlue,
          )
        },
        trailingIcon = if (data.searchQuery.isNotEmpty()) {
          {
            IconButton(onClick = { onSearchQueryChange("") }) {
              Icon(imageVector = Icons.Default.Close, contentDescription = "مسح البحث")
            }
          }
        } else {
          null
        },
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp)
          .testTag("details_search_input"),
      )
    }

    // بطاقة سقف الحساب (له / عليه) مع النسب المئوية ومفاتيح التفعيل
    AccountCeilingCard(
      summary = summary,
      entity = entity,
      creditLabel = data.appSettings.creditLabel,
      debitLabel = data.appSettings.debitLabel,
      onToggleCreditCeiling = onToggleCreditCeiling,
      onToggleDebitCeiling = onToggleDebitCeiling,
      onEditClick = onEditCeilingsClick,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )

    Spacer(modifier = Modifier.height(6.dp))

    // ترويسة جدول العمليات: التاريخ | المبلغ | التفاصيل | الرصيد
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      LedgerHeaderCell(text = stringResource(R.string.col_date), modifier = Modifier.weight(1.05f))
      LedgerHeaderCell(text = stringResource(R.string.col_amount), modifier = Modifier.weight(0.9f))
      LedgerHeaderCell(text = stringResource(R.string.col_details), modifier = Modifier.weight(1.25f))
      LedgerHeaderCell(text = stringResource(R.string.col_balance), modifier = Modifier.weight(0.95f))
    }

    Spacer(modifier = Modifier.height(4.dp))

    if (data.transactions.isEmpty()) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = stringResource(R.string.empty_transactions_message),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = onAddTransactionClick,
            colors = ButtonDefaults.buttonColors(
              containerColor = ModawenBlue,
              contentColor = Color.White,
            ),
          ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.add_transaction_action))
          }
        }
      }
    } else {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .testTag("transactions_ledger_list"),
      ) {
        items(items = data.transactions, key = { it.transaction.id }) { row ->
          LedgerTransactionRow(
            row = row,
            showTime = data.showTimeInRows,
            isHighlighted = row.transaction.id == highlightedTransactionId,
            onClick = { onTransactionClick(row.transaction) },
          )
        }
      }
    }
  }
}

@Composable
private fun AccountCeilingCard(
  summary: AccountSummary,
  entity: AccountEntity,
  creditLabel: String,
  debitLabel: String,
  onToggleCreditCeiling: (Boolean) -> Unit,
  onToggleDebitCeiling: (Boolean) -> Unit,
  onEditClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val creditPercent = if (
    entity.isCreditCeilingEnabled && entity.creditCeiling > 0.0 && summary.netBalance > 0.0
  ) {
    min(100, ((summary.netBalance / entity.creditCeiling) * 100).toInt())
  } else 0

  val debitPercent = if (
    entity.isDebitCeilingEnabled && entity.debitCeiling > 0.0 && summary.netBalance < 0.0
  ) {
    min(100, ((abs(summary.netBalance) / entity.debitCeiling) * 100).toInt())
  } else 0

  val colors = MaterialTheme.modawenColors
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    border = BorderStroke(1.dp, colors.cardBorder),
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onEditClick)
      .testTag("account_ceiling_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // سقف الحساب: له
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "${stringResource(R.string.account_ceiling_label)} ",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = creditLabel,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = colors.creditText,
          )
        }
        Text(
          text = "( ${formatMoney(entity.creditCeiling)} )  $creditPercent%",
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
          checked = entity.isCreditCeilingEnabled,
          onCheckedChange = onToggleCreditCeiling,
          colors = SwitchDefaults.colors(checkedTrackColor = CreditGreen),
          modifier = Modifier.testTag("credit_ceiling_switch"),
        )
      }

      // سقف الحساب: عليه
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "${stringResource(R.string.account_ceiling_label)} ",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = debitLabel,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = colors.debitText,
          )
        }
        Text(
          text = "( ${formatMoney(entity.debitCeiling)} )  $debitPercent%",
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
          checked = entity.isDebitCeilingEnabled,
          onCheckedChange = onToggleDebitCeiling,
          colors = SwitchDefaults.colors(checkedTrackColor = DebitRed),
          modifier = Modifier.testTag("debit_ceiling_switch"),
        )
      }
    }
  }
}

@Composable
private fun LedgerHeaderCell(text: String, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.modawenColors
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .clip(RoundedCornerShape(6.dp))
      .background(ModawenBlueDark)
      .then(
        if (colors.isDark) {
          Modifier.border(1.dp, colors.accentBlue.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
        } else {
          Modifier
        }
      )
      .padding(vertical = 8.dp, horizontal = 4.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      color = Color.White,
      maxLines = 1,
    )
  }
}

@Composable
private fun LedgerTransactionRow(
  row: TransactionWithBalance,
  showTime: Boolean,
  isHighlighted: Boolean = false,
  onClick: () -> Unit,
) {
  val tx = row.transaction
  val pattern = if (showTime) "yyyy-MM-dd\nHH:mm" else "yyyy-MM-dd"
  val dateStr = remember(tx.timestamp, showTime) {
    SimpleDateFormat(pattern, Locale.US).format(Date(tx.timestamp))
  }

  val colors = MaterialTheme.modawenColors
  val isCreditTx = tx.type == TransactionType.CREDIT
  val amountBg = if (isCreditTx) colors.creditLedgerBg else colors.debitLedgerBg
  val amountBorder = if (isCreditTx) {
    colors.creditText.copy(alpha = if (colors.isDark) 0.5f else 0.25f)
  } else {
    colors.debitText.copy(alpha = if (colors.isDark) 0.5f else 0.25f)
  }
  val balanceBg = when {
    row.runningBalance > 0.0 -> colors.creditLedgerBg
    row.runningBalance < 0.0 -> colors.debitLedgerBg
    else -> MaterialTheme.colorScheme.surfaceVariant
  }
  val balanceBorder = when {
    row.runningBalance > 0.0 -> colors.creditText.copy(alpha = if (colors.isDark) 0.5f else 0.25f)
    row.runningBalance < 0.0 -> colors.debitText.copy(alpha = if (colors.isDark) 0.5f else 0.25f)
    else -> colors.cardBorder
  }
  val balanceTextColor = if (row.runningBalance == 0.0) {
    MaterialTheme.colorScheme.onSurface
  } else {
    colors.ledgerCellText
  }
  val neutralCellBorder = colors.cardBorder.copy(alpha = if (colors.isDark) 0.9f else 0.65f)
  val cellShape = RoundedCornerShape(6.dp)

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(IntrinsicSize.Min)
      .clip(RoundedCornerShape(8.dp))
      .then(
        if (isHighlighted) {
          Modifier
            .background(colors.accentBlue.copy(alpha = if (colors.isDark) 0.22f else 0.14f))
            .border(2.dp, colors.accentBlue, RoundedCornerShape(8.dp))
            .padding(2.dp)
        } else {
          Modifier
        }
      )
      .clickable(onClick = onClick)
      .testTag("ledger_row_${tx.id}"),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // التاريخ
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .weight(1.05f)
        .fillMaxHeight()
        .clip(cellShape)
        .background(colors.ledgerNeutralCellBg)
        .border(1.dp, neutralCellBorder, cellShape)
        .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
      Text(
        text = dateStr,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (colors.isDark) FontWeight.Medium else FontWeight.Normal,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    // المبلغ (أخضر للقبض/له، أحمر للصرف/عليه)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .weight(0.9f)
        .fillMaxHeight()
        .clip(cellShape)
        .background(amountBg)
        .border(1.dp, amountBorder, cellShape)
        .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
      Text(
        text = formatMoney(tx.amount),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = colors.ledgerCellText,
        textAlign = TextAlign.Center,
      )
    }

    // التفاصيل
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .weight(1.25f)
        .fillMaxHeight()
        .clip(cellShape)
        .background(colors.ledgerNeutralCellBg)
        .border(1.dp, neutralCellBorder, cellShape)
        .padding(horizontal = 6.dp, vertical = 10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        if (tx.attachmentUri != null) {
          Icon(
            imageVector = Icons.Default.AttachFile,
            contentDescription = "مرفق",
            tint = colors.accentBlue,
            modifier = Modifier.size(14.dp),
          )
          Spacer(modifier = Modifier.width(2.dp))
        }
        Text(
          text = tx.details.ifBlank { "-" },
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = if (colors.isDark) FontWeight.Medium else FontWeight.Normal,
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }

    // الرصيد التراكمي
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .weight(0.95f)
        .fillMaxHeight()
        .clip(cellShape)
        .background(balanceBg)
        .border(1.dp, balanceBorder, cellShape)
        .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
      Text(
        text = formatMoney(abs(row.runningBalance)),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = balanceTextColor,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun AccountDetailsBottomBar(
  summary: AccountSummary,
  creditLabel: String,
  debitLabel: String,
  onAddTransactionClick: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  val netContainerBg = when {
    summary.netBalance > 0.0 -> colors.creditContainer
    summary.netBalance < 0.0 -> colors.debitContainer
    else -> colors.neutralBadgeBg
  }
  val netTextColor = when {
    summary.netBalance > 0.0 -> colors.creditText
    summary.netBalance < 0.0 -> colors.debitText
    else -> MaterialTheme.colorScheme.onSurface
  }
  Surface(
    color = colors.bottomBarDockBg,
    shadowElevation = 10.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("details_bottom_bar_dock"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider(
        thickness = 1.dp,
        color = colors.footerBorder,
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = colors.footerSurface,
          border = BorderStroke(1.25.dp, colors.footerBorder),
          tonalElevation = if (colors.isDark) 0.dp else 1.5.dp,
          modifier = Modifier
            .weight(1f)
            .testTag("details_bottom_summary"),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "$debitLabel: ",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = colors.debitText.copy(alpha = 0.9f),
                )
                Text(
                  text = formatMoney(summary.totalDebit),
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.ExtraBold,
                  color = colors.debitText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              VerticalDivider(
                modifier = Modifier.height(18.dp),
                thickness = 1.dp,
                color = colors.footerBorder.copy(alpha = 0.7f),
              )
              Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "$creditLabel: ",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = colors.creditText.copy(alpha = 0.9f),
                )
                Text(
                  text = formatMoney(summary.totalCredit),
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.ExtraBold,
                  color = colors.creditText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            val netText = when {
              summary.netBalance > 0.0 -> stringResource(
                R.string.net_balance_credit,
                formatMoney(summary.netBalance),
                summary.currencyName,
              )
              summary.netBalance < 0.0 -> stringResource(
                R.string.net_balance_debit,
                formatMoney(abs(summary.netBalance)),
                summary.currencyName,
              )
              else -> stringResource(R.string.net_balance_zero, summary.currencyName)
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(netContainerBg)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = netText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = netTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        FloatingActionButton(
          onClick = onAddTransactionClick,
          shape = RoundedCornerShape(16.dp),
          containerColor = ModawenBlue,
          contentColor = Color.White,
          modifier = Modifier.testTag("details_add_tx_fab"),
        ) {
          Icon(
            imageVector = Icons.Default.NoteAdd,
            contentDescription = stringResource(R.string.add_transaction_action),
          )
        }
      }
    }
  }
}

@Composable
private fun EditCeilingsDialog(
  account: AccountEntity,
  creditLabel: String,
  debitLabel: String,
  onDismiss: () -> Unit,
  onSave: (creditCeiling: Double, debitCeiling: Double) -> Unit,
) {
  var creditText by remember { mutableStateOf(account.creditCeiling.toString()) }
  var debitText by remember { mutableStateOf(account.debitCeiling.toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تحديث سقف الحساب") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = creditText,
          onValueChange = { creditText = it },
          label = { Text("سقف الحساب ($creditLabel)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = debitText,
          onValueChange = { debitText = it },
          label = { Text("سقف الحساب ($debitLabel)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            creditText.toDoubleOrNull() ?: 0.0,
            debitText.toDoubleOrNull() ?: 0.0,
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
      ) {
        Text("حفظ")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@Composable
private fun CurrencyQuickSwitchDialog(
  currencies: List<CurrencyEntity>,
  selectedCurrencyId: Long?,
  onDismiss: () -> Unit,
  onSelect: (Long?) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("الإنتقال السريع للعملات") },
    text = {
      Column {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect(null) }
            .padding(vertical = 6.dp),
        ) {
          RadioButton(selected = selectedCurrencyId == null, onClick = { onSelect(null) })
          Text("عملة الحساب الأساسية")
        }
        currencies.forEach { cur ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelect(cur.id) }
              .padding(vertical = 6.dp),
          ) {
            RadioButton(selected = selectedCurrencyId == cur.id, onClick = { onSelect(cur.id) })
            Text(cur.name)
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("إغلاق") }
    },
  )
}

private fun formatMoney(value: Double): String {
  return NumberFormat.getNumberInstance(Locale.US).apply {
    maximumFractionDigits = 2
    minimumFractionDigits = 0
  }.format(value)
}
