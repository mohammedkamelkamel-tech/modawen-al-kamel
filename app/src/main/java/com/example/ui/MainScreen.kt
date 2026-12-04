package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ModawenApplication
import com.example.R
import com.example.data.AutoBackupScheduler
import com.example.data.MessageDispatcher
import com.example.model.AccountSummary
import com.example.model.AutoMessageAccountMode
import com.example.model.LedgerTotals
import com.example.ui.components.AccountOptionsDialog
import com.example.ui.components.AddAccountDialog
import com.example.ui.components.AppLockOverlay
import com.example.ui.components.BatchNotificationQueueDialog
import com.example.ui.components.ConfirmDeleteAccountDialog
import com.example.ui.components.EditAccountDialog
import com.example.ui.components.ModawenDrawerSheet
import com.example.ui.components.PdfImportReviewDialog
import com.example.ui.components.ReportsDialog
import com.example.ui.components.TransactionFormDialog
import com.example.ui.theme.CreditGreen
import com.example.ui.theme.DebitRed
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import com.example.viewmodel.AccountDetailsViewModel
import com.example.viewmodel.AccountSortOrder
import com.example.viewmodel.DrawerDestination
import com.example.viewmodel.MainUiData
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.UiState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
  viewModel: MainViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val selectedAccountIdForDetails by viewModel.selectedAccountIdForDetails.collectAsStateWithLifecycle()
  val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  var isSessionUnlocked by rememberSaveable { mutableStateOf(false) }
  var launchLockChecked by rememberSaveable { mutableStateOf(false) }

  val pendingDriveConsent by viewModel.pendingDriveConsent.collectAsStateWithLifecycle()
  val pendingDriveSignInIntent by viewModel.pendingDriveSignInIntent.collectAsStateWithLifecycle()

  val driveConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    viewModel.onDriveConsentResult(context, result.resultCode, result.data)
  }

  val driveSignInLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) { result ->
    viewModel.onGoogleSignInConsentResult(context, result.resultCode, result.data)
  }

  LaunchedEffect(pendingDriveConsent) {
    val intent = pendingDriveConsent ?: return@LaunchedEffect
    runCatching {
      driveConsentLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
    }.onFailure {
      viewModel.clearPendingDriveConsent()
    }
  }

  LaunchedEffect(pendingDriveSignInIntent) {
    val signInIntent = pendingDriveSignInIntent ?: return@LaunchedEffect
    runCatching {
      driveSignInLauncher.launch(signInIntent)
    }.onFailure {
      viewModel.clearPendingDriveSignInIntent()
    }
  }

  LaunchedEffect(statusMessage) {
    statusMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  val successData = (uiState as? UiState.Success)?.data
  LaunchedEffect(successData?.appSettings) {
    val settings = successData?.appSettings ?: return@LaunchedEffect
    if (!launchLockChecked) {
      val needsLock = (settings.isPasswordEnabled && settings.passwordHash.isNotBlank()) ||
        settings.isFingerprintEnabled
      if (!needsLock) {
        isSessionUnlocked = true
      }
      launchLockChecked = true
    }
    AutoBackupScheduler.scheduleOrCancel(
      context = context,
      enabled = settings.isAutoLocalBackupEnabled || settings.isDriveSyncEnabled,
      timeString = settings.autoLocalBackupTime,
      driveSyncEnabled = settings.isDriveSyncEnabled,
    )
  }

  val currentDest = successData?.currentDestination ?: DrawerDestination.MAIN_DASHBOARD
  val businessName = successData?.appSettings?.businessNameAr.orEmpty()

  if (successData != null && launchLockChecked && !isSessionUnlocked) {
    AppLockOverlay(
      settings = successData.appSettings,
      onUnlocked = { isSessionUnlocked = true },
    )
    return
  }

  BackHandler(enabled = drawerState.isOpen) {
    scope.launch { drawerState.close() }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    gesturesEnabled = currentDest == DrawerDestination.MAIN_DASHBOARD && selectedAccountIdForDetails == null,
    drawerContent = {
      ModawenDrawerSheet(
        currentDestination = currentDest,
        businessName = businessName,
        onDestinationSelected = { destination ->
          scope.launch { drawerState.close() }
          viewModel.navigateTo(destination)
        },
      )
    },
    modifier = modifier,
  ) {
    when (val state = uiState) {
      is UiState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(modifier = Modifier.testTag("loading_indicator"))
        }
      }
      is UiState.Error -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = state.message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.modawenColors.debitText,
          )
        }
      }
      is UiState.Success -> {
        val data = state.data
        val activeAccountId = selectedAccountIdForDetails
        if (activeAccountId != null) {
          val app = context.applicationContext as ModawenApplication
          val detailsViewModel: AccountDetailsViewModel = viewModel(
            key = "account_details_$activeAccountId",
            factory = AccountDetailsViewModel.Factory(
              accountId = activeAccountId,
              accountRepository = app.accountRepository,
              transactionRepository = app.transactionRepository,
              currencyRepository = app.currencyRepository,
              settingsRepository = app.settingsRepository,
            ),
          )
          AccountDetailsScreen(
            viewModel = detailsViewModel,
            onBack = viewModel::closeAccountDetails,
          )
        } else if (data.currentDestination == DrawerDestination.MAIN_DASHBOARD) {
          AccountsDashboardScaffold(
            data = data,
            snackbarHostState = snackbarHostState,
            onOpenDrawer = { scope.launch { drawerState.open() } },
            viewModel = viewModel,
          )
        } else {
          Box(modifier = Modifier.fillMaxSize()) {
            when (data.currentDestination) {
                DrawerDestination.PERSONAL_PROFILE -> {
                  PersonalProfileDestination(
                    settings = data.appSettings,
                    onSave = { transform -> viewModel.updateAppSettings(context, transform) },
                    onBack = viewModel::navigateBackToMain,
                  )
                }
                DrawerDestination.GENERAL_SETTINGS -> {
                  GeneralSettingsScreen(
                    settings = data.appSettings,
                    currencies = data.currencies,
                    onUpdate = { transform -> viewModel.updateAppSettings(context, transform) },
                    onConnectDriveEmail = { email ->
                      viewModel.connectDriveEmailAndPrepareFolder(context, email)
                    },
                    onPerformAnnualClosing = { cutoff -> viewModel.performAnnualClosing(context, cutoff) },
                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                    onBack = viewModel::navigateBackToMain,
                  )
                }
                DrawerDestination.AUTO_MESSAGES -> {
                  AutoMessagesScreen(
                    settings = data.appSettings,
                    globalRule = data.globalAutoRule,
                    onSaveSettings = { transform -> viewModel.updateAppSettings(context, transform) },
                    onSaveRule = viewModel::saveGlobalAutoRule,
                    onBack = viewModel::navigateBackToMain,
                  )
                }
                DrawerDestination.CATEGORIES -> {
                  CategoriesManagementScreen(
                    data = data,
                    onToggleCategory = viewModel::toggleCategoryEnabled,
                    onAddCategory = viewModel::addCategory,
                    onRenameCategory = viewModel::renameCategory,
                    onDeleteCategory = viewModel::deleteCategory,
                    onBack = viewModel::navigateBackToMain,
                  )
                }
                DrawerDestination.CURRENCIES -> {
                  CurrenciesManagementScreen(
                    data = data,
                    onSetDefault = viewModel::setDefaultCurrency,
                    onAddCurrency = viewModel::addCurrency,
                    onUpdateCurrency = viewModel::updateCurrency,
                    onDeleteCurrency = viewModel::deleteCurrency,
                    onBack = viewModel::navigateBackToMain,
                  )
                }
                DrawerDestination.LOCAL_BACKUP -> {
                  LocalBackupScreen(
                    viewModel = viewModel,
                    onBack = viewModel::navigateBackToMain,
                  )
                }
                DrawerDestination.DRIVE_SYNC -> {
                  DriveSyncScreen(
                    viewModel = viewModel,
                    settings = data.appSettings,
                    onUpdateSettings = { transform -> viewModel.updateAppSettings(context, transform) },
                    onBack = viewModel::navigateBackToMain,
                  )
                }
                DrawerDestination.MAIN_DASHBOARD -> Unit
              }
              androidx.compose.material3.SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .navigationBarsPadding()
                  .padding(horizontal = 16.dp, vertical = 12.dp),
              )
            }
          }
        }
      }
    }
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountsDashboardScaffold(
  data: MainUiData,
  snackbarHostState: SnackbarHostState,
  onOpenDrawer: () -> Unit,
  viewModel: MainViewModel,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val coroutineScope = rememberCoroutineScope()
  val pdfImportSession by viewModel.pdfImportSession.collectAsStateWithLifecycle()
  val isParsingPdf by viewModel.isParsingPdf.collectAsStateWithLifecycle()
  val batchNotificationQueue by viewModel.batchNotificationQueue.collectAsStateWithLifecycle()
  var isSearchVisible by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showReportsDialog by remember { mutableStateOf(false) }
  var showAddAccountDialog by remember { mutableStateOf(false) }
  var selectedAccountForTx by remember { mutableStateOf<AccountSummary?>(null) }
  var selectedAccountForOptions by remember { mutableStateOf<AccountSummary?>(null) }
  var editingAccount by remember { mutableStateOf<AccountSummary?>(null) }
  var deletingAccount by remember { mutableStateOf<AccountSummary?>(null) }
  var sendPdfAutoNotifications by remember(pdfImportSession?.reportTimestamp) {
    mutableStateOf(true)
  }

  val latestQueue by rememberUpdatedState(batchNotificationQueue)
  DisposableEffect(lifecycleOwner) {
    var hasPausedForExternalSend = false
    var autoAdvanceJob: Job? = null
    val observer = LifecycleEventObserver { _, event ->
      val queue = latestQueue
      when (event) {
        Lifecycle.Event.ON_PAUSE -> {
          autoAdvanceJob?.cancel()
          if (queue != null && queue.awaitingResumeForNext) {
            hasPausedForExternalSend = true
          }
        }
        Lifecycle.Event.ON_RESUME -> {
          if (
            hasPausedForExternalSend &&
            queue != null &&
            queue.awaitingResumeForNext &&
            queue.autoAdvanceOnReturn &&
            queue.nextPendingIndex != null
          ) {
            hasPausedForExternalSend = false
            autoAdvanceJob?.cancel()
            autoAdvanceJob = coroutineScope.launch {
              delay(450L)
              val refreshed = latestQueue
              if (
                refreshed != null &&
                refreshed.awaitingResumeForNext &&
                refreshed.autoAdvanceOnReturn &&
                refreshed.nextPendingIndex != null
              ) {
                viewModel.dispatchNextBatchNotification(context)
              }
            }
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      autoAdvanceJob?.cancel()
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val pdfPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) {
      viewModel.importPdfReport(context, uri)
    }
  }

  val selectedCategoryName = data.categories.firstOrNull {
    it.category.id == data.selectedCategoryId
  }?.category?.name ?: stringResource(R.string.app_name)

  val selectedCurrencyName = data.currencies.firstOrNull {
    it.currency.id == data.selectedCurrencyId
  }?.currency?.name ?: data.currencies.firstOrNull { it.currency.isDefault }?.currency?.name
    ?: "ريال"

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier.testTag("open_drawer_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Menu,
              contentDescription = stringResource(R.string.open_drawer_desc),
            )
          }
        },
        title = {
          Text(
            text = selectedCategoryName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = ModawenBlue,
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
            modifier = Modifier.testTag("toggle_search_button"),
          ) {
            Icon(
              imageVector = if (isSearchVisible) Icons.Default.Close else Icons.Default.Search,
              contentDescription = stringResource(R.string.search_accounts_hint),
            )
          }

          IconButton(
            onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
            modifier = Modifier.testTag("import_pdf_button"),
          ) {
            Icon(
              imageVector = Icons.Default.FileOpen,
              contentDescription = stringResource(R.string.import_pdf_desc),
            )
          }

          IconButton(
            onClick = { showReportsDialog = true },
            modifier = Modifier.testTag("quick_export_button"),
          ) {
            Icon(
              imageVector = Icons.Default.PictureAsPdf,
              contentDescription = stringResource(R.string.export_reports_desc),
            )
          }

          Box {
            IconButton(
              onClick = { showOverflowMenu = true },
              modifier = Modifier.testTag("overflow_menu_button"),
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
                text = { Text(stringResource(R.string.import_pdf_menu_label), fontWeight = FontWeight.SemiBold) },
                onClick = {
                  showOverflowMenu = false
                  pdfPickerLauncher.launch(arrayOf("application/pdf"))
                },
              )
              AccountSortOrder.entries.forEach { order ->
                DropdownMenuItem(
                  text = {
                    Text(
                      text = if (data.sortOrder == order) "✓ ${order.labelAr}" else order.labelAr,
                      fontWeight = if (data.sortOrder == order) FontWeight.Bold else FontWeight.Normal,
                    )
                  },
                  onClick = {
                    viewModel.setSortOrder(order)
                    showOverflowMenu = false
                  },
                )
              }
              DropdownMenuItem(
                text = { Text("إدارة التصنيفات") },
                onClick = {
                  showOverflowMenu = false
                  viewModel.navigateTo(DrawerDestination.CATEGORIES)
                },
              )
              DropdownMenuItem(
                text = { Text("إدارة العملات") },
                onClick = {
                  showOverflowMenu = false
                  viewModel.navigateTo(DrawerDestination.CURRENCIES)
                },
              )
            }
          }
        },
      )
    },
    bottomBar = {
      BottomSummaryAndFabBar(
        totals = data.ledgerTotals,
        creditLabel = data.appSettings.creditLabel,
        debitLabel = data.appSettings.debitLabel,
        currencyName = selectedCurrencyName,
        onAddAccountClick = { showAddAccountDialog = true },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp),
      ) {
        // شريط التصنيفات وعدد الحسابات
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "التصنيفات والعملات",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
            tonalElevation = 1.dp,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "(${data.accounts.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.modawenColors.accentBlue,
                fontWeight = FontWeight.Bold,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = Icons.Default.Group,
                contentDescription = null,
                tint = MaterialTheme.modawenColors.accentBlue,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        AnimatedVisibility(visible = isSearchVisible && data.appSettings.pinAccountsOnSearch) {
          OutlinedTextField(
            value = data.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.search_accounts_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp)
              .testTag("search_accounts_input"),
          )
        }

        // شريط اختيار التصنيف
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.testTag("categories_row"),
        ) {
          item {
            val selectedAll = data.selectedCategoryId == null
            FilterChip(
              selected = selectedAll,
              onClick = { viewModel.selectCategory(null) },
              label = { Text(stringResource(R.string.all_categories)) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surface,
                labelColor = MaterialTheme.colorScheme.onSurface,
                selectedContainerColor = ModawenBlue,
                selectedLabelColor = Color.White,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selectedAll,
                borderColor = MaterialTheme.modawenColors.cardBorder,
                selectedBorderColor = ModawenBlue,
              ),
              modifier = Modifier.testTag("category_chip_all"),
            )
          }
          items(
            items = data.categories.filter { it.category.isEnabled },
            key = { it.category.id },
          ) { item ->
            val isSelected = data.selectedCategoryId == item.category.id
            FilterChip(
              selected = isSelected,
              onClick = { viewModel.selectCategory(item.category.id) },
              label = { Text("${item.category.name} (${item.accountCount})") },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surface,
                labelColor = MaterialTheme.colorScheme.onSurface,
                selectedContainerColor = ModawenBlue,
                selectedLabelColor = Color.White,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = isSelected,
                borderColor = MaterialTheme.modawenColors.cardBorder,
                selectedBorderColor = ModawenBlue,
              ),
              modifier = Modifier.testTag("category_chip_${item.category.id}"),
            )
          }
        }

        // شريط الانتقال السريع للعملات
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.testTag("currencies_row"),
        ) {
          item {
            val selectedAllCur = data.selectedCurrencyId == null
            FilterChip(
              selected = selectedAllCur,
              onClick = { viewModel.selectCurrency(null) },
              label = { Text(stringResource(R.string.all_currencies)) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surface,
                labelColor = MaterialTheme.colorScheme.onSurface,
                selectedContainerColor = ModawenBlue,
                selectedLabelColor = Color.White,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selectedAllCur,
                borderColor = MaterialTheme.modawenColors.cardBorder,
                selectedBorderColor = ModawenBlue,
              ),
            )
          }
          items(items = data.currencies, key = { it.currency.id }) { item ->
            val isCurSelected = data.selectedCurrencyId == item.currency.id
            FilterChip(
              selected = isCurSelected,
              onClick = { viewModel.selectCurrency(item.currency.id) },
              label = { Text(item.currency.name) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surface,
                labelColor = MaterialTheme.colorScheme.onSurface,
                selectedContainerColor = ModawenBlue,
                selectedLabelColor = Color.White,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = isCurSelected,
                borderColor = MaterialTheme.modawenColors.cardBorder,
                selectedBorderColor = ModawenBlue,
              ),
              modifier = Modifier.testTag("currency_chip_${item.currency.id}"),
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (data.accounts.isEmpty()) {
          EmptyAccountsPlaceholder(
            onAddAccountClick = { showAddAccountDialog = true },
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
          )
        } else {
          LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .testTag("accounts_list"),
          ) {
            if (isSearchVisible && !data.appSettings.pinAccountsOnSearch) {
              item(key = "scrollable_search_bar") {
                OutlinedTextField(
                  value = data.searchQuery,
                  onValueChange = viewModel::onSearchQueryChange,
                  placeholder = { Text(stringResource(R.string.search_accounts_hint)) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                  ),
                  leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("search_accounts_input"),
                )
              }
            }
            items(items = data.accounts, key = { it.id }) { account ->
              AccountSummaryCard(
                account = account,
                creditLabel = data.appSettings.creditLabel,
                debitLabel = data.appSettings.debitLabel,
                onCardClick = { selectedAccountForOptions = account },
                onQuickAddClick = { selectedAccountForTx = account },
              )
            }
          }
        }
      }
    }
  }

  if (showReportsDialog) {
    ReportsDialog(
      isAccountLevel = false,
      onDismiss = { showReportsDialog = false },
      onExport = { format, request ->
        viewModel.exportReport(
          context = context,
          format = format,
          request = request,
        )
      },
    )
  }

  if (showAddAccountDialog) {
    AddAccountDialog(
      categories = data.categories.filter { it.category.isEnabled },
      currencies = data.currencies,
      defaultCategoryId = data.selectedCategoryId,
      defaultCurrencyId = data.selectedCurrencyId ?: data.appSettings.defaultCurrencyId,
      creditLabel = data.appSettings.creditLabel,
      debitLabel = data.appSettings.debitLabel,
      showCeilingFields = data.appSettings.showAccountCeilingOnAdd,
      onDismiss = { showAddAccountDialog = false },
      onSave = { name, catId, curId, phone, creditCeiling, debitCeiling, opening, openingType ->
        viewModel.addAccount(
          name = name,
          categoryId = catId,
          currencyId = curId,
          phoneNumber = phone,
          creditCeiling = creditCeiling,
          debitCeiling = debitCeiling,
          openingBalance = opening,
          openingBalanceType = openingType,
        )
        showAddAccountDialog = false
      },
    )
  }

  selectedAccountForTx?.let { account ->
    val resolvedAutoChannel = MessageDispatcher.resolveAutoDispatchChannel(
      accountMode = AutoMessageAccountMode.GLOBAL_DEFAULT,
      globalRule = data.globalAutoRule,
    )
    TransactionFormDialog(
      accountName = account.name,
      currencies = data.currencies.map { it.currency },
      defaultCurrencyId = account.currencyId,
      creditLabel = data.appSettings.creditLabel,
      debitLabel = data.appSettings.debitLabel,
      defaultType = data.appSettings.defaultTransactionType,
      showAmountInWords = data.appSettings.showAmountInWords,
      autoNotifyChannel = resolvedAutoChannel,
      onDismiss = { selectedAccountForTx = null },
      onSaveAndExit = { curId, amount, type, timestamp, details, attachmentUri ->
        viewModel.addTransaction(
          accountId = account.id,
          currencyId = curId,
          amount = amount,
          type = type,
          details = details,
          timestamp = timestamp,
          attachmentUri = attachmentUri,
          context = context,
        )
        selectedAccountForTx = null
      },
      onSaveAndAddAnother = { curId, amount, type, timestamp, details, attachmentUri ->
        viewModel.addTransaction(
          accountId = account.id,
          currencyId = curId,
          amount = amount,
          type = type,
          details = details,
          timestamp = timestamp,
          attachmentUri = attachmentUri,
          context = context,
        )
      },
    )
  }

  if (isParsingPdf) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.35f)),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            color = MaterialTheme.modawenColors.accentBlue,
          )
          Text(
            text = "جاري تحليل تقرير الـ PDF ومطابقة الحسابات…",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }

  pdfImportSession?.let { session ->
    val resolvedGlobalChannel = MessageDispatcher.resolveAutoDispatchChannel(
      accountMode = AutoMessageAccountMode.GLOBAL_DEFAULT,
      globalRule = data.globalAutoRule,
    )
    PdfImportReviewDialog(
      session = session,
      availableAccounts = data.accounts,
      creditLabel = data.appSettings.creditLabel,
      debitLabel = data.appSettings.debitLabel,
      currencyName = selectedCurrencyName,
      autoNotifyChannel = resolvedGlobalChannel,
      sendAutoNotifications = sendPdfAutoNotifications,
      onToggleSendAutoNotifications = { sendPdfAutoNotifications = it },
      onCollectorPhraseChange = viewModel::updatePdfImportCollectorPhrase,
      onToggleSelected = viewModel::togglePdfItemSelected,
      onToggleSelectAllForSection = viewModel::setPdfItemsSelectedForSection,
      onToggleCreateAccount = viewModel::togglePdfItemCreateAccount,
      onAssignAccount = viewModel::assignPdfItemAccount,
      onToggleType = viewModel::togglePdfItemType,
      onUpdateDetails = viewModel::updatePdfItemDetails,
      onConfirmAutoPost = { sectionFilter ->
        viewModel.confirmPdfAutoPosting(
          context = context,
          sendAutoNotifications = sendPdfAutoNotifications,
          sectionFilter = sectionFilter,
        )
      },
      onDismiss = viewModel::dismissPdfImportSession,
    )
  }

  batchNotificationQueue?.let { queue ->
    BatchNotificationQueueDialog(
      queue = queue,
      onDispatchNext = { viewModel.dispatchNextBatchNotification(context) },
      onDispatchItem = { itemId -> viewModel.dispatchBatchNotificationItem(context, itemId) },
      onSkipItem = viewModel::skipBatchNotificationItem,
      onToggleAutoAdvance = viewModel::toggleBatchAutoAdvance,
      onDismiss = viewModel::dismissBatchNotificationQueue,
    )
  }

  selectedAccountForOptions?.let { account ->
    AccountOptionsDialog(
      account = account,
      creditLabel = data.appSettings.creditLabel,
      debitLabel = data.appSettings.debitLabel,
      onOpenDetails = {
        selectedAccountForOptions = null
        viewModel.openAccountDetails(account.id)
      },
      onAddTransaction = {
        selectedAccountForOptions = null
        selectedAccountForTx = account
      },
      onEditAccount = {
        selectedAccountForOptions = null
        editingAccount = account
      },
      onDeleteAccount = {
        selectedAccountForOptions = null
        deletingAccount = account
      },
      onDismiss = { selectedAccountForOptions = null },
    )
  }

  editingAccount?.let { account ->
    EditAccountDialog(
      initialName = account.name,
      initialPhone = account.phoneNumber,
      initialCategoryId = account.categoryId,
      initialCurrencyId = account.currencyId,
      categories = data.categories,
      currencies = data.currencies.map { it.currency },
      onDismiss = { editingAccount = null },
      onSave = { newName, newPhone, newCatId, newCurId ->
        viewModel.updateAccountDetails(
          accountId = account.id,
          name = newName,
          phoneNumber = newPhone,
          categoryId = newCatId,
          currencyId = newCurId,
        )
        editingAccount = null
      },
    )
  }

  deletingAccount?.let { account ->
    ConfirmDeleteAccountDialog(
      accountName = account.name,
      transactionCount = account.transactionCount,
      onConfirm = {
        viewModel.deleteAccount(accountId = account.id, accountName = account.name)
        deletingAccount = null
      },
      onDismiss = { deletingAccount = null },
    )
  }
}

@Composable
private fun AccountSummaryCard(
  account: AccountSummary,
  creditLabel: String,
  debitLabel: String,
  onCardClick: () -> Unit,
  onQuickAddClick: () -> Unit,
) {
  val isCredit = account.netBalance > 0.0
  val isDebit = account.netBalance < 0.0
  val colors = MaterialTheme.modawenColors
  val balanceColor = when {
    isCredit -> colors.creditText
    isDebit -> colors.debitText
    else -> MaterialTheme.colorScheme.onSurface
  }
  val badgeBg = when {
    isCredit -> CreditGreen
    isDebit -> DebitRed
    else -> MaterialTheme.colorScheme.outline
  }
  val indicatorBg = when {
    isCredit -> colors.creditContainer
    isDebit -> colors.debitContainer
    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
  }
  val indicatorIcon = when {
    isCredit -> Icons.Default.KeyboardArrowUp
    isDebit -> Icons.Default.KeyboardArrowDown
    else -> Icons.Default.Remove
  }

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, colors.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onCardClick)
      .testTag("account_card_${account.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // زر الإضافة السريعة (+) وعداد العمليات (بداية البطاقة في RTL)
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(
          onClick = onQuickAddClick,
          modifier = Modifier
            .size(48.dp)
            .testTag("quick_add_tx_${account.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.NoteAdd,
            contentDescription = stringResource(R.string.add_transaction_action),
            tint = colors.accentBlue,
            modifier = Modifier.size(26.dp),
          )
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(ModawenBlue)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
          Text(
            text = account.transactionCount.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      // اسم الحساب والرصيد المميز بالأحمر (عليه) أو الأخضر (له)
      Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.Start,
      ) {
        Text(
          text = account.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        val statusSuffix = when {
          isCredit -> "($creditLabel)"
          isDebit -> "($debitLabel)"
          else -> ""
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = formatMoney(abs(account.netBalance)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = balanceColor,
          )
          if (statusSuffix.isNotEmpty()) {
            Text(
              text = statusSuffix,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = balanceColor,
            )
          }
          Text(
            text = "• ${account.currencyName}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.width(10.dp))

      // أيقونة اتجاه الرصيد الدائرية (مطابقة للصور المرفقة)
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(indicatorBg),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(badgeBg),
        ) {
          Icon(
            imageVector = indicatorIcon,
            contentDescription = stringResource(R.string.account_status_desc),
            tint = Color.White,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun BottomSummaryAndFabBar(
  totals: LedgerTotals,
  creditLabel: String,
  debitLabel: String,
  currencyName: String,
  onAddAccountClick: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  Surface(
    color = colors.bottomBarDockBg,
    shadowElevation = 10.dp,
    modifier = Modifier.fillMaxWidth(),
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
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // شريط الملخص السفلي
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colors.footerSurface,
          border = BorderStroke(1.25.dp, colors.footerBorder),
          tonalElevation = if (colors.isDark) 0.dp else 2.dp,
          modifier = Modifier
            .weight(1f)
            .testTag("totals_footer_bar"),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              Text(
                text = "$debitLabel: ${formatMoney(totals.totalDebit)}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = colors.debitText,
              )
              Text(
                text = "$creditLabel: ${formatMoney(totals.totalCredit)}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = colors.creditText,
              )
            }
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 4.dp),
              thickness = 0.75.dp,
              color = colors.footerBorder.copy(alpha = 0.65f),
            )
            val netText = when {
              totals.netBalance > 0.0 -> stringResource(
                R.string.net_balance_credit,
                formatMoney(totals.netBalance),
                currencyName,
              )
              totals.netBalance < 0.0 -> stringResource(
                R.string.net_balance_debit,
                formatMoney(abs(totals.netBalance)),
                currencyName,
              )
              else -> stringResource(R.string.net_balance_zero, currencyName)
            }
            Text(
              text = netText,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = when {
                totals.netBalance > 0.0 -> colors.creditText
                totals.netBalance < 0.0 -> colors.debitText
                else -> MaterialTheme.colorScheme.onSurface
              },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // زر الإضافة الرئيسي بجانب شريط الملخص
        FloatingActionButton(
          onClick = onAddAccountClick,
          containerColor = ModawenBlue,
          contentColor = Color.White,
          modifier = Modifier.testTag("add_account_fab"),
        ) {
          Icon(
            imageVector = Icons.Default.PersonAdd,
            contentDescription = stringResource(R.string.add_account_action),
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyAccountsPlaceholder(
  onAddAccountClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(76.dp)
        .clip(CircleShape)
        .background(MaterialTheme.modawenColors.blueContainer),
    ) {
      Icon(
        imageVector = Icons.Default.AccountBalanceWallet,
        contentDescription = null,
        tint = MaterialTheme.modawenColors.accentBlue,
        modifier = Modifier.size(38.dp),
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = stringResource(R.string.empty_accounts_message),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.empty_accounts_tip),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(18.dp))
    Button(
      onClick = onAddAccountClick,
      colors = ButtonDefaults.buttonColors(
        containerColor = ModawenBlue,
        contentColor = Color.White,
      ),
      modifier = Modifier.testTag("empty_add_account_button"),
    ) {
      Icon(imageVector = Icons.Default.Add, contentDescription = null)
      Spacer(modifier = Modifier.width(6.dp))
      Text(stringResource(R.string.add_account_action))
    }
  }
}

private fun formatMoney(value: Double): String {
  return NumberFormat.getNumberInstance(Locale.US).apply {
    maximumFractionDigits = 2
    minimumFractionDigits = 0
  }.format(value)
}
