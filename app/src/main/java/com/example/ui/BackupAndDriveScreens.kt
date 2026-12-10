package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AutoBackupPreferences
import com.example.data.AutoBackupScheduler
import com.example.data.BackupFileEntry
import com.example.data.CloudBackupFileItem
import com.example.data.DatabaseBackupManager
import com.example.data.DriveErrorCategory
import com.example.model.AppSettingsEntity
import com.example.model.SyncFrequency
import com.example.ui.theme.CreditGreen
import com.example.ui.theme.DebitRed
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import com.example.viewmodel.MainViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RestoreGreen = Color(0xFF4CAF50)

@Composable
fun LocalBackupScreen(
  viewModel: MainViewModel,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val backups by viewModel.backupFiles.collectAsStateWithLifecycle()
  val restorePoints by viewModel.restorePoints.collectAsStateWithLifecycle()
  val backupPrefsState by remember { AutoBackupPreferences.stateFlow(context) }.collectAsStateWithLifecycle()

  var showRestorePickerDialog by remember { mutableStateOf(false) }
  var showRestorePointsDialog by remember { mutableStateOf(false) }
  var pendingRestoreFile by remember { mutableStateOf<BackupFileEntry?>(null) }

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(DatabaseBackupManager.BACKUP_MIME_TYPE),
  ) { uri: Uri? ->
    if (uri != null) {
      viewModel.exportBackupToUri(context, uri)
    }
  }

  val importLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) {
      viewModel.restoreFromUri(context, uri)
    }
  }

  val localFolderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
  ) { treeUri: Uri? ->
    if (treeUri != null) {
      viewModel.selectCustomLocalBackupFolder(context, treeUri)
    }
  }

  LaunchedEffect(Unit) {
    viewModel.refreshBackupFiles(context)
  }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_local_backup),
    onBack = onBack,
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp)
          .widthIn(max = 600.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // البطاقة 1: عمل نسخة احتياطية
        BackupActionCard(
          title = "عمل نسخة احتياطية من قاعدة البيانات (.db)",
          buttonText = "حفظ قاعدة البيانات بصيغة (.db) على ذاكرة الهاتف",
          buttonColor = ModawenBlue,
          testTag = "create_local_backup_button",
          onClick = { viewModel.createLocalBackup(context) },
          secondaryContent = {
            OutlinedButton(
              onClick = {
                exportLauncher.launch(DatabaseBackupManager.buildSafExportFileName())
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("export_backup_saf_button"),
            ) {
              Icon(imageVector = Icons.Default.Download, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("حفظ نسخة (.db) في مجلد الجهاز (SAF)")
            }
          },
        )

        // بطاقة تخصيص مسار النسخ الاحتياطي المحلي في ذاكرة الهاتف
        LocalStoragePathCard(
          folderLabel = backupPrefsState.localFolderLabel,
          onSelectFolder = { localFolderPickerLauncher.launch(null) },
          onClearFolder = { viewModel.clearCustomLocalBackupFolder(context) },
        )

        // البطاقة 2: استرجاع قاعدة البيانات
        BackupActionCard(
          title = "استرجاع قاعدة البيانات",
          buttonText = "إسترجاع قاعدة البيانات",
          buttonColor = ModawenBlue,
          testTag = "restore_database_button",
          onClick = { showRestorePickerDialog = true },
        )

        // البطاقة 3: نقاط الإسترجاع التلقائية
        BackupActionCard(
          title = "التراجع عن عملية إسترجاع البيانات الأخيرة",
          buttonText = "نقاط الإسترجاع التلقائية (${restorePoints.size})",
          buttonColor = RestoreGreen,
          testTag = "auto_restore_points_button",
          onClick = { showRestorePointsDialog = true },
        )

        if (backups.isNotEmpty()) {
          Text(
            text = "النسخ الاحتياطية المحفوظة (${backups.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
          )
          backups.forEach { entry ->
            BackupFileCard(
              entry = entry,
              onRestore = { pendingRestoreFile = entry },
              onShare = {
                DatabaseBackupManager.shareBackupFile(context, entry.file, preferGoogleDrive = false)
              },
              onDelete = { viewModel.deleteBackupFile(context, entry.file) },
            )
          }
        }

        Button(
          onClick = onBack,
          colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
          modifier = Modifier
            .widthIn(min = 140.dp)
            .height(48.dp)
            .testTag("backup_exit_button"),
        ) {
          Text("خروج", fontWeight = FontWeight.Bold)
        }
      }
    }
  }

  if (showRestorePickerDialog) {
    AlertDialog(
      onDismissRequest = { showRestorePickerDialog = false },
      title = { Text("إسترجاع قاعدة البيانات", fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = {
              showRestorePickerDialog = false
              importLauncher.launch(arrayOf("*/*"))
            },
            colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(imageVector = Icons.Default.Restore, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("اختيار ملف من ذاكرة الهاتف")
          }

          if (backups.isNotEmpty()) {
            HorizontalDivider()
            Text("أو اختر من النسخ المحفوظة داخل التطبيق:", fontWeight = FontWeight.SemiBold)
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(backups, key = { it.name }) { entry ->
                Surface(
                  onClick = {
                    showRestorePickerDialog = false
                    pendingRestoreFile = entry
                  },
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.modawenColors.blueContainer,
                  border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text(entry.name, fontWeight = FontWeight.Bold)
                    Text(
                      text = "${formatBackupDate(entry.modifiedAt)} • ${formatFileSize(entry.sizeBytes)}",
                      style = MaterialTheme.typography.bodySmall,
                    )
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showRestorePickerDialog = false }) { Text("إغلاق") }
      },
    )
  }

  if (showRestorePointsDialog) {
    RestorePointsDialog(
      restorePoints = restorePoints,
      onSelectRestorePoint = { entry ->
        showRestorePointsDialog = false
        pendingRestoreFile = entry
      },
      onDismiss = { showRestorePointsDialog = false },
    )
  }

  pendingRestoreFile?.let { entry ->
    ConfirmRestoreDialog(
      fileName = entry.name,
      onConfirm = {
        pendingRestoreFile = null
        viewModel.restoreFromFile(context, entry.file)
      },
      onDismiss = { pendingRestoreFile = null },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveSyncScreen(
  viewModel: MainViewModel,
  settings: AppSettingsEntity,
  onUpdateSettings: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val restorePoints by viewModel.restorePoints.collectAsStateWithLifecycle()
  val driveCloudBackups by viewModel.driveCloudBackups.collectAsStateWithLifecycle()
  val backupPrefsState by remember { AutoBackupPreferences.stateFlow(context) }.collectAsStateWithLifecycle()
  val driveNetworkAlert by viewModel.driveNetworkAlert.collectAsStateWithLifecycle()

  var showDriveEmailDialog by remember { mutableStateOf(false) }
  var showTimePickerDialog by remember { mutableStateOf(false) }
  var showRestorePointsDialog by remember { mutableStateOf(false) }
  var showDriveCloudRestoreDialog by remember { mutableStateOf(false) }
  var pendingRestoreFile by remember { mutableStateOf<BackupFileEntry?>(null) }
  var pendingCloudRestoreItem by remember { mutableStateOf<CloudBackupFileItem?>(null) }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { /* يتم حفظ التفضيل بغض النظر عن قبول الإذن أو رفضه */ }

  val requestNotificationPermissionIfNeeded: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  val syncFolderLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
  ) { treeUri: Uri? ->
    if (treeUri != null) {
      viewModel.selectDriveSyncFolder(context, treeUri)
    }
  }

  val localFolderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
  ) { treeUri: Uri? ->
    if (treeUri != null) {
      viewModel.selectCustomLocalBackupFolder(context, treeUri)
    }
  }

  val driveCloudPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val uri = result.data?.data
      if (uri != null) {
        viewModel.restoreFromUri(context, uri)
      }
    }
  }

  val localPhoneRestoreLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) {
      viewModel.restoreFromUri(context, uri)
    }
  }

  LaunchedEffect(Unit) {
    viewModel.refreshBackupFiles(context)
  }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_drive_sync),
    onBack = onBack,
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp)
          .widthIn(max = 600.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        val hasSafFolderLinked = !backupPrefsState.driveFolderUri.isNullOrBlank()
        val shouldShowAlertBanner = (backupPrefsState.isDriveRetryPending || backupPrefsState.lastDriveErrorMessage != null) &&
          !(hasSafFolderLinked && backupPrefsState.driveErrorCategory == DriveErrorCategory.AUTH_REQUIRED)
        if (shouldShowAlertBanner) {
          DriveSyncAlertBanner(
            category = backupPrefsState.driveErrorCategory,
            errorMessage = backupPrefsState.lastDriveErrorMessage
              ?: if (backupPrefsState.driveErrorCategory == DriveErrorCategory.AUTH_REQUIRED) {
                AutoBackupPreferences.DEFAULT_AUTH_REQUIRED_DRIVE_ERROR
              } else {
                AutoBackupPreferences.DEFAULT_OFFLINE_DRIVE_ERROR
              },
            errorTimestamp = backupPrefsState.lastDriveErrorAt,
            onAuthorizeNow = {
              requestNotificationPermissionIfNeeded()
              viewModel.authorizeAndPrepareDriveFolder(
                context = context,
                accountEmail = settings.driveAccountEmail,
                forceInteractive = true,
              )
            },
            onSignInWithGoogle = {
              requestNotificationPermissionIfNeeded()
              viewModel.launchGoogleSignInConsent(context)
            },
            onLinkSafFolder = {
              requestNotificationPermissionIfNeeded()
              syncFolderLauncher.launch(DatabaseBackupManager.getSuggestedDriveSafInitialUri())
            },
            onRetryNow = { viewModel.runBackgroundDriveSyncNow(context) },
            onDismiss = { AutoBackupPreferences.clearDriveOfflineError(context) },
          )
        }

        val isDriveAuthActive = backupPrefsState.isDriveAuthorized &&
          backupPrefsState.driveErrorCategory != DriveErrorCategory.AUTH_REQUIRED
        // البريد المتصل بجوجل درايف ومجلد التطبيق السحابي
        DriveConnectedAccountCard(
          email = settings.driveAccountEmail,
          onEditClick = { showDriveEmailDialog = true },
          folderReady = backupPrefsState.driveAppFolderId != null,
          isAuthorized = isDriveAuthActive,
          folderName = backupPrefsState.driveAppFolderName,
          linkedSafFolderLabel = backupPrefsState.driveFolderLabel,
          onAuthorizeClick = {
            requestNotificationPermissionIfNeeded()
            viewModel.authorizeAndPrepareDriveFolder(
              context = context,
              accountEmail = settings.driveAccountEmail,
              forceInteractive = true,
            )
          },
          onGoogleSignInClick = {
            requestNotificationPermissionIfNeeded()
            viewModel.launchGoogleSignInConsent(context)
          },
          onLinkSafFolderClick = {
            requestNotificationPermissionIfNeeded()
            syncFolderLauncher.launch(DatabaseBackupManager.getSuggestedDriveSafInitialUri())
          },
        )

        // النسخ والاسترجاع الفوري على جوجل درايف
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.AddToDrive,
                contentDescription = null,
                tint = MaterialTheme.modawenColors.accentBlue,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "النسخ الاحتياطي والاسترجاع عبر جوجل درايف",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            Button(
              onClick = {
                requestNotificationPermissionIfNeeded()
                viewModel.backupToGoogleDrive(context, shareWithDriveApp = false)
              },
              colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("drive_backup_now_button"),
            ) {
              Icon(imageVector = Icons.Default.Backup, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("حفظ ورفع النسخة مباشرة على جوجل درايف")
            }
            OutlinedButton(
              onClick = { viewModel.backupToGoogleDrive(context, shareWithDriveApp = true) },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("drive_share_manual_button"),
            ) {
              Icon(imageVector = Icons.Default.Share, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("مشاركة ملف النسخة يدوياً")
            }
            OutlinedButton(
              onClick = {
                viewModel.refreshBackupFiles(context)
                showDriveCloudRestoreDialog = true
              },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("drive_restore_button"),
            ) {
              Icon(imageVector = Icons.Default.CloudDownload, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("إسترجاع قاعدة البيانات من جوجل درايف")
            }
            Button(
              onClick = { showRestorePointsDialog = true },
              colors = ButtonDefaults.buttonColors(containerColor = RestoreGreen),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            ) {
              Icon(imageVector = Icons.Default.History, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("نقاط الإسترجاع التلقائية (${restorePoints.size})")
            }
          }
        }

        // بطاقة مزامنة قاعدة البيانات على (جوجل درايف)
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = ModawenBlue,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Icon(imageVector = Icons.Default.CloudSync, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "مزامنة قاعدة البيانات على (جوجل درايف)",
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.titleMedium,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "إضغط على الزر للتفعيل أو الإلغاء",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = settings.isDriveSyncEnabled,
                onCheckedChange = { enabled ->
                  if (enabled && settings.notifyOnDriveSync) {
                    requestNotificationPermissionIfNeeded()
                  }
                  onUpdateSettings { it.copy(isDriveSyncEnabled = enabled) }
                },
                colors = SwitchDefaults.colors(checkedTrackColor = ModawenBlue),
                modifier = Modifier.testTag("switch_drive_sync"),
              )
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onUpdateSettings { it.copy(driveSyncFrequency = SyncFrequency.MONTHLY) }
                },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = settings.driveSyncFrequency == SyncFrequency.MONTHLY,
                onCheckedChange = {
                  onUpdateSettings { it.copy(driveSyncFrequency = SyncFrequency.MONTHLY) }
                },
                colors = CheckboxDefaults.colors(checkedColor = ModawenBlue),
              )
              Text("إنشاء ملف جديد شهرياً", style = MaterialTheme.typography.bodyLarge)
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onUpdateSettings { it.copy(driveSyncFrequency = SyncFrequency.DAILY) }
                },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = settings.driveSyncFrequency == SyncFrequency.DAILY,
                onCheckedChange = {
                  onUpdateSettings { it.copy(driveSyncFrequency = SyncFrequency.DAILY) }
                },
                colors = CheckboxDefaults.colors(checkedColor = ModawenBlue),
              )
              Text("إنشاء ملف جديد يومياً", style = MaterialTheme.typography.bodyLarge)
            }

            val colors = MaterialTheme.modawenColors
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("حالة المزامنة: ", fontWeight = FontWeight.Bold)
              val syncOk = backupPrefsState.lastSyncIsSuccess
              Text(
                text = when {
                  syncOk == false -> "[فشلت آخر محاولة]"
                  settings.lastDriveSyncAt != null -> "[تمت بنجاح]"
                  else -> "[بانتظار المزامنة]"
                },
                color = when {
                  syncOk == false -> colors.debitText
                  settings.lastDriveSyncAt != null -> colors.creditText
                  else -> colors.accentBlue
                },
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = settings.lastDriveSyncAt?.let {
                "آخر عملية مزامنة ناجحة بتاريخ ${formatBackupDate(it)}"
              } ?: "لم يتم تنفيذ مزامنة ناجحة حتى الآن",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            backupPrefsState.lastSyncStatusMessage?.let { statusDetail ->
              val isOk = backupPrefsState.lastSyncIsSuccess == true
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isOk) colors.creditContainer else colors.debitContainer,
                border = BorderStroke(1.dp, if (isOk) colors.creditText.copy(alpha = 0.4f) else colors.debitText.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = statusDetail,
                  style = MaterialTheme.typography.bodySmall,
                  color = if (isOk) colors.creditText else colors.debitText,
                  fontWeight = FontWeight.Medium,
                  modifier = Modifier.padding(10.dp),
                )
              }
            }

            HorizontalDivider()

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "المزامنة التلقائية كل ساعة (Hourly Sync)",
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = backupPrefsState.lastHourlySyncAt?.let {
                    "آخر مزامنة ساعية: ${formatBackupDate(it)}"
                  } ?: "يرفع النسخة تلقائياً كل ساعة إلى مجلد «${backupPrefsState.driveAppFolderName}»",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = backupPrefsState.isHourlySyncEnabled,
                onCheckedChange = { enabled ->
                  if (enabled) requestNotificationPermissionIfNeeded()
                  viewModel.toggleHourlyDriveSync(context, enabled)
                },
                colors = SwitchDefaults.colors(checkedTrackColor = ModawenBlue),
                modifier = Modifier.testTag("switch_hourly_drive_sync"),
              )
            }

            // حالة الجدولة الخلفية وربط مجلد النسخ التلقائي
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = colors.blueContainer,
              border = BorderStroke(1.dp, colors.cardBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                val scheduleActive = settings.isDriveSyncEnabled || settings.isAutoLocalBackupEnabled
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (scheduleActive) colors.creditText else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = when {
                      settings.isDriveSyncEnabled && backupPrefsState.isHourlySyncEnabled ->
                        "مجدول كل ساعة + يومياً الساعة ${settings.autoLocalBackupTime} عبر WorkManager"
                      scheduleActive ->
                        "مجدول يومياً عبر WorkManager + AlarmManager الساعة ${settings.autoLocalBackupTime}"
                      else ->
                        "الجدولة التلقائية متوقفة حالياً — فعّل المزامنة أو الحفظ اليومي لتشغيلها بالخلفية"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }

                val driveFolderLabel = backupPrefsState.driveFolderLabel
                if (driveFolderLabel != null) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      modifier = Modifier.weight(1f),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(18.dp),
                      )
                      Text(
                        text = "مجلد النسخ المرتبط: $driveFolderLabel",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                      )
                    }
                    IconButton(
                      onClick = { viewModel.clearDriveSyncFolder(context) },
                      modifier = Modifier.testTag("unlink_drive_folder_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Default.LinkOff,
                        contentDescription = "إلغاء ربط المجلد",
                        tint = colors.debitText,
                      )
                    }
                  }
                } else {
                  OutlinedButton(
                    onClick = {
                      syncFolderLauncher.launch(DatabaseBackupManager.getSuggestedDriveSafInitialUri())
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(46.dp)
                      .testTag("link_drive_folder_button"),
                  ) {
                    Icon(imageVector = Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ربط مجلد Drive السحابي الدائم (SAF)")
                  }
                }

                Button(
                  onClick = { viewModel.runBackgroundDriveSyncNow(context) },
                  colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("run_background_drive_sync_now"),
                ) {
                  Icon(imageVector = Icons.Default.Sync, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("تنفيذ المزامنة التلقائية الآن", fontWeight = FontWeight.Bold)
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "تفعيل/إلغاء إشعارات المزامنة (جوجل درايف)",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = settings.notifyOnDriveSync,
                onCheckedChange = { enabled ->
                  if (enabled) {
                    requestNotificationPermissionIfNeeded()
                  }
                  onUpdateSettings { it.copy(notifyOnDriveSync = enabled) }
                },
                colors = SwitchDefaults.colors(checkedTrackColor = ModawenBlue),
              )
            }
          }
        }

        // بطاقة الحفظ التلقائي للبيانات يومياً في الوقت المحدد
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = ModawenBlue,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Icon(imageVector = Icons.Default.AccessTime, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "الحفظ التلقائي للبيانات يومياً (في الوقت المحدد)",
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.bodyLarge,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "إضغط على الزر للتفعيل أو الإلغاء",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = settings.isAutoLocalBackupEnabled,
                onCheckedChange = { enabled ->
                  onUpdateSettings { it.copy(isAutoLocalBackupEnabled = enabled) }
                },
                colors = SwitchDefaults.colors(checkedTrackColor = ModawenBlue),
                modifier = Modifier.testTag("switch_auto_daily_backup"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "تغيير وقت حفظ البيانات",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
              )
              Surface(
                onClick = { showTimePickerDialog = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.modawenColors.blueContainer,
                border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
                modifier = Modifier.testTag("auto_backup_time_button"),
              ) {
                Text(
                  text = settings.autoLocalBackupTime,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.modawenColors.accentBlue,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
              }
            }

            Text(
              text = settings.lastAutoLocalBackupAt?.let {
                "آخر عملية حفظ يومي تمت بتاريخ ${formatBackupDate(it)}"
              } ?: "آخر عملية حفظ يومي: لم تبدأ بعد",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            LocalFolderPickerRow(
              folderLabel = backupPrefsState.localFolderLabel,
              onSelectFolder = { localFolderPickerLauncher.launch(null) },
              onClearFolder = { viewModel.clearCustomLocalBackupFolder(context) },
            )

            HorizontalDivider()

            Button(
              onClick = { localPhoneRestoreLauncher.launch(arrayOf("*/*")) },
              colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("restore_from_phone_tab_button"),
            ) {
              Icon(imageVector = Icons.Default.PhoneAndroid, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("استعادة البيانات من الهاتف", fontWeight = FontWeight.Bold)
            }
          }
        }

        Button(
          onClick = onBack,
          colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
          modifier = Modifier
            .widthIn(min = 140.dp)
            .height(48.dp),
        ) {
          Text("خروج", fontWeight = FontWeight.Bold)
        }
      }
    }
  }

  if (showDriveEmailDialog) {
    DriveEmailEditDialog(
      currentEmail = settings.driveAccountEmail,
      onDismiss = { showDriveEmailDialog = false },
      onSave = { newEmail ->
        requestNotificationPermissionIfNeeded()
        viewModel.connectDriveEmailAndPrepareFolder(context, newEmail)
        showDriveEmailDialog = false
      },
    )
  }

  if (showTimePickerDialog) {
    val (initHour, initMinute) = AutoBackupScheduler.parseTime(settings.autoLocalBackupTime)
    val timePickerState = rememberTimePickerState(
      initialHour = initHour,
      initialMinute = initMinute,
      is24Hour = true,
    )
    AlertDialog(
      onDismissRequest = { showTimePickerDialog = false },
      title = { Text("تحديد وقت الحفظ التلقائي اليومي", fontWeight = FontWeight.Bold) },
      text = {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          TimePicker(state = timePickerState)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val formatted = AutoBackupScheduler.formatTime(timePickerState.hour, timePickerState.minute)
            onUpdateSettings { it.copy(autoLocalBackupTime = formatted) }
            showTimePickerDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
        ) { Text("حفظ الوقت") }
      },
      dismissButton = {
        TextButton(onClick = { showTimePickerDialog = false }) { Text("إلغاء") }
      },
    )
  }

  if (showDriveCloudRestoreDialog) {
    GoogleDriveRestoreDialog(
      driveEmail = settings.driveAccountEmail,
      linkedDriveFolderLabel = backupPrefsState.driveFolderLabel,
      cloudBackups = driveCloudBackups,
      onSelectCloudItem = { item ->
        showDriveCloudRestoreDialog = false
        pendingCloudRestoreItem = item
      },
      onBrowseGoogleDrive = {
        showDriveCloudRestoreDialog = false
        val driveIntent = DatabaseBackupManager.createGoogleDriveAppGetContentIntent(context)
        runCatching {
          if (driveIntent != null) {
            driveCloudPickerLauncher.launch(driveIntent)
          } else {
            driveCloudPickerLauncher.launch(DatabaseBackupManager.createGoogleDrivePickerIntent())
          }
        }.onFailure {
          driveCloudPickerLauncher.launch(DatabaseBackupManager.createGoogleDrivePickerIntent())
        }
      },
      onDismiss = { showDriveCloudRestoreDialog = false },
    )
  }

  if (showRestorePointsDialog) {
    RestorePointsDialog(
      restorePoints = restorePoints,
      onSelectRestorePoint = { entry ->
        showRestorePointsDialog = false
        pendingRestoreFile = entry
      },
      onDismiss = { showRestorePointsDialog = false },
    )
  }

  pendingRestoreFile?.let { entry ->
    ConfirmRestoreDialog(
      fileName = entry.name,
      onConfirm = {
        pendingRestoreFile = null
        viewModel.restoreFromFile(context, entry.file)
      },
      onDismiss = { pendingRestoreFile = null },
    )
  }

  pendingCloudRestoreItem?.let { cloudItem ->
    ConfirmRestoreDialog(
      fileName = "${cloudItem.name} (${cloudItem.sourceLabel})",
      onConfirm = {
        pendingCloudRestoreItem = null
        viewModel.restoreFromCloudItem(context, cloudItem)
      },
      onDismiss = { pendingCloudRestoreItem = null },
    )
  }

  driveNetworkAlert?.let { alertMsg ->
    AlertDialog(
      onDismissRequest = viewModel::dismissDriveNetworkAlert,
      icon = {
        Icon(
          imageVector = Icons.Default.WifiOff,
          contentDescription = null,
          tint = MaterialTheme.modawenColors.debitText,
        )
      },
      title = {
        Text("تعذر الرفع إلى جوجل درايف", fontWeight = FontWeight.Bold)
      },
      text = {
        Text(
          text = alertMsg,
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.dismissDriveNetworkAlert()
            viewModel.runBackgroundDriveSyncNow(context)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
        ) {
          Text("إعادة المحاولة الآن")
        }
      },
      dismissButton = {
        TextButton(onClick = viewModel::dismissDriveNetworkAlert) {
          Text("حسناً")
        }
      },
    )
  }
}

@Composable
private fun DriveSyncAlertBanner(
  category: DriveErrorCategory,
  errorMessage: String,
  errorTimestamp: Long?,
  onAuthorizeNow: () -> Unit,
  onSignInWithGoogle: () -> Unit,
  onLinkSafFolder: () -> Unit,
  onRetryNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  val isAuthError = category == DriveErrorCategory.AUTH_REQUIRED
  val isOffline = category == DriveErrorCategory.NETWORK_OFFLINE
  val bannerTitle = when {
    isAuthError -> "يتطلب تفويض صلاحية الوصول إلى Google Drive"
    isOffline -> "في انتظار اتصال الإنترنت لإعادة الرفع تلقائياً"
    else -> "تنبيه المزامنة مع Google Drive"
  }
  val bannerIcon = when {
    isAuthError -> Icons.Default.Lock
    isOffline -> Icons.Default.WifiOff
    else -> Icons.Default.Warning
  }

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = colors.debitContainer),
    border = BorderStroke(1.dp, colors.debitText.copy(alpha = 0.45f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag(if (isAuthError) "drive_auth_required_banner" else "drive_offline_retry_banner"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = bannerIcon,
          contentDescription = bannerTitle,
          tint = colors.debitText,
        )
        Text(
          text = bannerTitle,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = colors.debitText,
        )
      }
      Text(
        text = errorMessage,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      if (errorTimestamp != null) {
        Text(
          text = "وقت آخر محاولة: ${formatBackupDate(errorTimestamp)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (isAuthError) {
        Button(
          onClick = onLinkSafFolder,
          colors = ButtonDefaults.buttonColors(
            containerColor = RestoreGreen,
            contentColor = Color.White,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("banner_link_drive_saf_folder_button"),
        ) {
          Icon(imageVector = Icons.Default.FolderOpen, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("ربط مجلد Drive السحابي الدائم (SAF)", fontWeight = FontWeight.Bold)
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onAuthorizeNow,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("reauthorize_drive_now_button"),
          ) {
            Text("تفويض Google Drive")
          }
          OutlinedButton(
            onClick = onSignInWithGoogle,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("signin_drive_fallback_banner_button"),
          ) {
            Text("حساب Google")
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(onClick = onDismiss) {
            Text("إخفاء")
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onRetryNow,
            colors = ButtonDefaults.buttonColors(
              containerColor = ModawenBlue,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("retry_drive_sync_now_button"),
          ) {
            Icon(imageVector = Icons.Default.Sync, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("إعادة المحاولة الآن")
          }
          OutlinedButton(onClick = onDismiss) {
            Text("إخفاء")
          }
        }
      }
    }
  }
}

@Composable
private fun LocalStoragePathCard(
  folderLabel: String?,
  onSelectFolder: () -> Unit,
  onClearFolder: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 1.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      LocalFolderPickerRow(
        folderLabel = folderLabel,
        onSelectFolder = onSelectFolder,
        onClearFolder = onClearFolder,
      )
    }
  }
}

@Composable
private fun LocalFolderPickerRow(
  folderLabel: String?,
  onSelectFolder: () -> Unit,
  onClearFolder: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Default.CreateNewFolder,
        contentDescription = null,
        tint = colors.accentBlue,
      )
      Text(
        text = "مسار النسخ الاحتياطي في ذاكرة الهاتف",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
    }
    Text(
      text = if (folderLabel != null) {
        "المجلد المحدد: $folderLabel\n(يتم حفظ النسخ اليدوية والتلقائية اليومية فيه تلقائياً)"
      } else {
        "المسار الحالي: المسار الافتراضي للتطبيق — يمكنك تخصيص مجلد محدد على ذاكرة الهاتف لحفظ النسخ التلقائية فيه."
      },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = onSelectFolder,
        modifier = Modifier
          .weight(1f)
          .height(46.dp)
          .testTag("select_local_backup_folder_button"),
      ) {
        Icon(imageVector = Icons.Default.FolderOpen, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (folderLabel != null) "تغيير المجلد" else "تحديد مجلد في ذاكرة الهاتف")
      }
      if (folderLabel != null) {
        OutlinedButton(
          onClick = onClearFolder,
          modifier = Modifier
            .height(46.dp)
            .testTag("reset_local_backup_folder_button"),
        ) {
          Icon(imageVector = Icons.Default.LinkOff, contentDescription = "إعادة للمسار الافتراضي", tint = colors.debitText)
          Spacer(modifier = Modifier.width(4.dp))
          Text("افتراضي", color = colors.debitText)
        }
      }
    }
  }
}

@Composable
private fun BackupActionCard(
  title: String,
  buttonText: String,
  buttonColor: Color,
  testTag: String,
  onClick: () -> Unit,
  secondaryContent: @Composable (() -> Unit)? = null,
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 1.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textDecoration = TextDecoration.Underline,
      )
      Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag(testTag),
      ) {
        Text(text = buttonText, fontWeight = FontWeight.Bold, color = Color.White)
      }
      if (secondaryContent != null) {
        secondaryContent()
      }
    }
  }
}

@Composable
private fun BackupFileCard(
  entry: BackupFileEntry,
  onRestore: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, colors.cardBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.name,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "${formatBackupDate(entry.modifiedAt)} • ${formatFileSize(entry.sizeBytes)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(onClick = onRestore) {
        Icon(imageVector = Icons.Default.Restore, contentDescription = "استرجاع", tint = colors.creditText)
      }
      IconButton(onClick = onShare) {
        Icon(imageVector = Icons.Default.Share, contentDescription = "مشاركة", tint = colors.accentBlue)
      }
      IconButton(onClick = onDelete) {
        Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = "حذف", tint = colors.debitText)
      }
    }
  }
}

@Composable
private fun RestorePointsDialog(
  restorePoints: List<BackupFileEntry>,
  onSelectRestorePoint: (BackupFileEntry) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("نقاط الإسترجاع التلقائية", fontWeight = FontWeight.Bold) },
    text = {
      if (restorePoints.isEmpty()) {
        Text(
          text = "لا توجد نقاط استرجاع تلقائية حتى الآن. يتم إنشاؤها تلقائياً قبل أي استرجاع أو إغلاق سنوي.",
          style = MaterialTheme.typography.bodyMedium,
        )
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(240.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(restorePoints, key = { it.name }) { point ->
            Surface(
              onClick = { onSelectRestorePoint(point) },
              shape = RoundedCornerShape(10.dp),
              color = colors.blueContainer,
              border = BorderStroke(1.dp, colors.cardBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(point.name, fontWeight = FontWeight.Bold)
                  Text(
                    text = "${formatBackupDate(point.modifiedAt)} • ${formatFileSize(point.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(imageVector = Icons.Default.Restore, contentDescription = "استرجاع", tint = colors.creditText)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("إغلاق") }
    },
  )
}

@Composable
private fun GoogleDriveRestoreDialog(
  driveEmail: String,
  linkedDriveFolderLabel: String?,
  cloudBackups: List<CloudBackupFileItem>,
  onSelectCloudItem: (CloudBackupFileItem) -> Unit,
  onBrowseGoogleDrive: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Default.AddToDrive,
        contentDescription = null,
        tint = colors.accentBlue,
      )
    },
    title = {
      Text("استرجاع النسخة من Google Drive", fontWeight = FontWeight.Bold)
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (driveEmail.isNotBlank()) {
          Text(
            text = "حساب جوجل درايف: $driveEmail",
            style = MaterialTheme.typography.bodySmall,
            color = colors.accentBlue,
            fontWeight = FontWeight.SemiBold,
          )
        }
        if (!linkedDriveFolderLabel.isNullOrBlank()) {
          Text(
            text = "المجلد السحابي المرتبط: $linkedDriveFolderLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (cloudBackups.isEmpty()) {
          Text(
            text = "لا توجد نسخ محفوظة مكتشفة حالياً في مجلد «Modawen Al-Kamel» أو المجلد المرتبط. يمكنك فتح Google Drive مباشرة لاختيار ملف النسخة الاحتياطية (.db).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = "النسخ المتوفرة من سحابة جوجل درايف:",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .height(200.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(cloudBackups, key = { "${it.driveFileId ?: it.uri ?: it.name}_${it.modifiedAt}" }) { item ->
              Surface(
                onClick = { onSelectCloudItem(item) },
                shape = RoundedCornerShape(10.dp),
                color = colors.blueContainer,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("drive_cloud_backup_item"),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.Bold)
                    Text(
                      text = item.sourceLabel,
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.accentBlue,
                    )
                    if (item.modifiedAt > 0L) {
                      Text(
                        text = "${formatBackupDate(item.modifiedAt)} • ${formatFileSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = "استرجاع من السحابة",
                    tint = colors.accentBlue,
                  )
                }
              }
            }
          }
        }

        HorizontalDivider()

        Button(
          onClick = onBrowseGoogleDrive,
          colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("browse_google_drive_picker_button"),
        ) {
          Icon(imageVector = Icons.Default.AddToDrive, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("تصفح واختيار ملف من سحابة Google Drive", fontWeight = FontWeight.Bold)
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("إغلاق") }
    },
  )
}

@Composable
private fun ConfirmRestoreDialog(
  fileName: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تأكيد استرجاع البيانات", fontWeight = FontWeight.Bold) },
    text = {
      Text(
        text = "سيتم حفظ نقطة استرجاع تلقائية للبيانات الحالية قبل استبدال قاعدة البيانات بالنسخة:\n$fileName",
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
      ) { Text("استرجاع الآن") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

private fun formatBackupDate(timestamp: Long): String {
  return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestamp))
}

private fun formatFileSize(bytes: Long): String {
  val kb = bytes / 1024.0
  return if (kb < 1024.0) {
    String.format(Locale.US, "%.1f KB", kb)
  } else {
    String.format(Locale.US, "%.2f MB", kb / 1024.0)
  }
}
