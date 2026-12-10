package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppSecurityManager
import com.example.data.AutoBackupPreferences
import com.example.data.DriveErrorCategory
import com.example.model.AppSettingsEntity
import com.example.model.CurrencyWithCount
import com.example.model.TransactionType
import com.example.ui.theme.CreditGreen
import com.example.ui.theme.DebitRed
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneralSettingsScreen(
  settings: AppSettingsEntity,
  currencies: List<CurrencyWithCount>,
  onUpdate: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
  onConnectDriveEmail: (String) -> Unit = {},
  onPerformAnnualClosing: (Long) -> Unit,
  onShowMessage: (String) -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val backupPrefsState by remember { AutoBackupPreferences.stateFlow(context) }.collectAsStateWithLifecycle()

  var showDriveEmailDialog by remember { mutableStateOf(false) }
  var showPasswordDialog by remember { mutableStateOf(false) }
  var showDisablePasswordDialog by remember { mutableStateOf(false) }
  var showAnnualClosingDialog by remember { mutableStateOf(false) }
  var editingPhraseType by remember { mutableStateOf<TransactionType?>(null) }
  var defaultCurrencyExpanded by remember { mutableStateOf(false) }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_general_settings),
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // بطاقة الحساب المتصل بجوجل درايف
        DriveConnectedAccountCard(
          email = settings.driveAccountEmail,
          folderReady = backupPrefsState.driveAppFolderId != null,
          isAuthorized = backupPrefsState.isDriveAuthorized &&
            backupPrefsState.driveErrorCategory != DriveErrorCategory.AUTH_REQUIRED,
          folderName = backupPrefsState.driveAppFolderName,
          linkedSafFolderLabel = backupPrefsState.driveFolderLabel,
          onEditClick = { showDriveEmailDialog = true },
        )

        // مفاتيح التبديل السبعة المطابقة للتصميم
        SettingsToggleCard(
          label = "الحماية بالبصمة",
          checked = settings.isFingerprintEnabled,
          testTag = "switch_fingerprint",
          onCheckedChange = { enabled ->
            if (enabled && !AppSecurityManager.isBiometricAvailable(context)) {
              onShowMessage("مستشعر البصمة غير مفعّل على الجهاز؛ يرجى ضبط البصمة من إعدادات الهاتف")
            }
            onUpdate { it.copy(isFingerprintEnabled = enabled) }
          },
        )

        SettingsToggleCard(
          label = "الحماية بكلمة مرور",
          checked = settings.isPasswordEnabled,
          testTag = "switch_password",
          trailingAction = if (settings.isPasswordEnabled) {
            {
              IconButton(
                onClick = { showPasswordDialog = true },
                modifier = Modifier.testTag("edit_password_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.Lock,
                  contentDescription = "تغيير كلمة المرور",
                  tint = MaterialTheme.modawenColors.accentBlue,
                )
              }
            }
          } else null,
          onCheckedChange = { enabled ->
            if (enabled) {
              showPasswordDialog = true
            } else {
              if (settings.passwordHash.isNotBlank()) {
                showDisablePasswordDialog = true
              } else {
                onUpdate { it.copy(isPasswordEnabled = false) }
              }
            }
          },
        )

        SettingsToggleCard(
          label = "تثبيت قائمة الحسابات عند البحث",
          checked = settings.pinAccountsOnSearch,
          testTag = "switch_pin_search",
          onCheckedChange = { v -> onUpdate { it.copy(pinAccountsOnSearch = v) } },
        )

        SettingsToggleCard(
          label = "إظهار المبلغ كتابة عند الإدخال",
          checked = settings.showAmountInWords,
          testTag = "switch_amount_words",
          onCheckedChange = { v -> onUpdate { it.copy(showAmountInWords = v) } },
        )

        SettingsToggleCard(
          label = "إظهار/إخفاء سقف الحساب عند إضافة حساب",
          checked = settings.showAccountCeilingOnAdd,
          testTag = "switch_ceiling_on_add",
          onCheckedChange = { v -> onUpdate { it.copy(showAccountCeilingOnAdd = v) } },
        )

        SettingsToggleCard(
          label = "تفعيل التنبيه الصوتي (رسائل الإشعارات)",
          checked = settings.enableNotificationSound,
          testTag = "switch_notification_sound",
          onCheckedChange = { v ->
            onUpdate { it.copy(enableNotificationSound = v) }
            if (v) AppSecurityManager.playNotificationSoundIfEnabled(context, true)
          },
        )

        SettingsToggleCard(
          label = "إظهار/إخفاء الوقت في العمليات",
          checked = settings.showTimeInTransactions,
          testTag = "switch_show_time",
          onCheckedChange = { v -> onUpdate { it.copy(showTimeInTransactions = v) } },
        )

        // الإغلاق السنوي للحسابات
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { showAnnualClosingDialog = true }
            .testTag("annual_closing_row"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "الإغلاق السنوي للحسابات",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              val lastClosingText = settings.lastAnnualClosingAt?.let { ts ->
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ts))
                "آخر إغلاق سنوي: $fmt"
              } ?: "ترحيل الأرصدة وأرشفة العمليات السابقة"
              Text(
                text = lastClosingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.modawenColors.blueContainer,
              modifier = Modifier.size(44.dp),
            ) {
              IconButton(onClick = { showAnnualClosingDialog = true }) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "تنفيذ الإغلاق السنوي",
                  tint = MaterialTheme.modawenColors.accentBlue,
                )
              }
            }
          }
        }

        // تغيير عبارات (مدين / دائن)
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            PhraseEditRow(
              title = "تغيير عبارة (مدين)",
              currentValue = settings.debitLabel,
              accentColor = MaterialTheme.modawenColors.debitText,
              tag = "edit_debit_label_row",
              onClick = { editingPhraseType = TransactionType.DEBIT },
            )
            PhraseEditRow(
              title = "تغيير عبارة (دائن)",
              currentValue = settings.creditLabel,
              accentColor = MaterialTheme.modawenColors.creditText,
              tag = "edit_credit_label_row",
              onClick = { editingPhraseType = TransactionType.CREDIT },
            )
          }
        }

        // تحديد الافتراضي عند إضافة عملية جديدة
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          tonalElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 1.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "تحديد الإفتراضي عند إضافة عملية جديدة",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              textDecoration = TextDecoration.Underline,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable {
                  onUpdate { it.copy(defaultTransactionType = TransactionType.DEBIT) }
                },
              ) {
                RadioButton(
                  selected = settings.defaultTransactionType == TransactionType.DEBIT,
                  onClick = {
                    onUpdate { it.copy(defaultTransactionType = TransactionType.DEBIT) }
                  },
                  colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.modawenColors.debitText),
                )
                Text(
                  text = settings.debitLabel,
                  color = MaterialTheme.modawenColors.debitText,
                  fontWeight = FontWeight.Bold,
                )
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable {
                  onUpdate { it.copy(defaultTransactionType = TransactionType.CREDIT) }
                },
              ) {
                RadioButton(
                  selected = settings.defaultTransactionType == TransactionType.CREDIT,
                  onClick = {
                    onUpdate { it.copy(defaultTransactionType = TransactionType.CREDIT) }
                  },
                  colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.modawenColors.creditText),
                )
                Text(
                  text = settings.creditLabel,
                  color = MaterialTheme.modawenColors.creditText,
                  fontWeight = FontWeight.Bold,
                )
              }
            }

            if (currencies.isNotEmpty()) {
              val selectedCur = currencies.firstOrNull { it.currency.id == settings.defaultCurrencyId }?.currency
                ?: currencies.firstOrNull { it.currency.isDefault }?.currency
                ?: currencies.first().currency

              ExposedDropdownMenuBox(
                expanded = defaultCurrencyExpanded,
                onExpandedChange = { defaultCurrencyExpanded = !defaultCurrencyExpanded },
              ) {
                OutlinedTextField(
                  value = selectedCur.name,
                  onValueChange = {},
                  readOnly = true,
                  label = { Text("العملة الافتراضية عند إضافة عملية") },
                  trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = defaultCurrencyExpanded)
                  },
                  modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                  expanded = defaultCurrencyExpanded,
                  onDismissRequest = { defaultCurrencyExpanded = false },
                ) {
                  currencies.forEach { item ->
                    DropdownMenuItem(
                      text = { Text(item.currency.name) },
                      onClick = {
                        onUpdate { it.copy(defaultCurrencyId = item.currency.id) }
                        defaultCurrencyExpanded = false
                      },
                    )
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showDriveEmailDialog) {
    DriveEmailEditDialog(
      currentEmail = settings.driveAccountEmail,
      onDismiss = { showDriveEmailDialog = false },
      onSave = { newEmail ->
        onConnectDriveEmail(newEmail)
        showDriveEmailDialog = false
      },
    )
  }

  if (showPasswordDialog) {
    SetPasswordDialog(
      onDismiss = { showPasswordDialog = false },
      onSave = { rawPassword ->
        val hash = AppSecurityManager.hashPassword(rawPassword)
        onUpdate { it.copy(isPasswordEnabled = true, passwordHash = hash) }
        showPasswordDialog = false
      },
    )
  }

  if (showDisablePasswordDialog) {
    VerifyDisablePasswordDialog(
      storedHash = settings.passwordHash,
      onDismiss = { showDisablePasswordDialog = false },
      onDisabled = {
        onUpdate { it.copy(isPasswordEnabled = false, passwordHash = "") }
        showDisablePasswordDialog = false
      },
    )
  }

  if (showAnnualClosingDialog) {
    AnnualClosingDialog(
      onDismiss = { showAnnualClosingDialog = false },
      onConfirm = { cutoffMillis ->
        onPerformAnnualClosing(cutoffMillis)
        showAnnualClosingDialog = false
      },
    )
  }

  editingPhraseType?.let { type ->
    val isDebit = type == TransactionType.DEBIT
    PhraseEditDialog(
      title = if (isDebit) "تغيير عبارة (مدين)" else "تغيير عبارة (دائن)",
      initialValue = if (isDebit) settings.debitLabel else settings.creditLabel,
      onDismiss = { editingPhraseType = null },
      onSave = { newLabel ->
        val clean = newLabel.trim()
        if (clean.isNotEmpty()) {
          onUpdate {
            if (isDebit) it.copy(debitLabel = clean) else it.copy(creditLabel = clean)
          }
        }
        editingPhraseType = null
      },
    )
  }
}

@Composable
fun DriveConnectedAccountCard(
  email: String,
  onEditClick: () -> Unit,
  modifier: Modifier = Modifier,
  folderReady: Boolean = false,
  isAuthorized: Boolean = false,
  folderName: String = "Modawen Al-Kamel",
  linkedSafFolderLabel: String? = null,
  onAuthorizeClick: (() -> Unit)? = null,
  onGoogleSignInClick: (() -> Unit)? = null,
  onLinkSafFolderClick: (() -> Unit)? = null,
) {
  val colors = MaterialTheme.modawenColors
  val hasSafLink = !linkedSafFolderLabel.isNullOrBlank()
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    border = BorderStroke(1.dp, colors.cardBorder),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = "لتحديد البريد المتصل بجوجل درايف إضغط زر القلم",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        textDecoration = TextDecoration.Underline,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(colors.driveBannerBg)
          .clickable(onClick = onEditClick)
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.AddToDrive,
          contentDescription = null,
          tint = colors.driveBannerTitle,
          modifier = Modifier.size(30.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "الحساب المتصل بجوجل درايف",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = colors.driveBannerTitle,
          )
          Text(
            text = email.ifBlank { "اضغط زر القلم لتحديد البريد الإلكتروني" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.driveBannerSubtitle,
          )
          Text(
            text = when {
              isAuthorized && folderReady && hasSafLink ->
                "تفويض OAuth مفعّل + مجلد SAF مرتبط ($folderName)"
              isAuthorized && folderReady ->
                "التفويض محفوظ ومفعّل • مجلد السحابة: $folderName"
              isAuthorized ->
                "التفويض مفعّل • مجلد السحابة التلقائي: $folderName"
              hasSafLink ->
                "مجلد Drive الدائم (SAF) نشط • المجلد: $folderName"
              email.isNotBlank() ->
                "يتطلب تفويض OAuth أو ربط مجلد Drive السحابي الدائم (SAF)"
              else ->
                "مجلد السحابة التلقائي: $folderName"
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isAuthorized || hasSafLink) colors.creditText else colors.driveBannerSubtitle,
          )
        }
        IconButton(
          onClick = onEditClick,
          modifier = Modifier.testTag("edit_drive_email_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "تعديل البريد الإلكتروني",
            tint = colors.accentBlue,
          )
        }
      }
      if (onLinkSafFolderClick != null) {
        if (hasSafLink) {
          OutlinedButton(
            onClick = onLinkSafFolderClick,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("card_change_drive_saf_folder_button"),
          ) {
            Icon(imageVector = Icons.Default.FolderOpen, contentDescription = null, tint = colors.creditText)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "مجلد SAF مرتبط ($linkedSafFolderLabel) • تغيير",
              color = colors.creditText,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              maxLines = 2,
            )
          }
        } else {
          Button(
            onClick = onLinkSafFolderClick,
            colors = ButtonDefaults.buttonColors(
              containerColor = CreditGreen,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("card_link_drive_saf_folder_button"),
          ) {
            Icon(imageVector = Icons.Default.FolderOpen, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "ربط مجلد Drive السحابي الدائم (SAF)",
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
      if (onAuthorizeClick != null) {
        if (hasSafLink && !isAuthorized) {
          OutlinedButton(
            onClick = onAuthorizeClick,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("authorize_drive_folder_button"),
          ) {
            Text(
              text = "تفويض Google Drive (OAuth) — اختياري",
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
            )
          }
        } else {
          Button(
            onClick = onAuthorizeClick,
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isAuthorized && folderReady) CreditGreen else ModawenBlue,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("authorize_drive_folder_button"),
          ) {
            Text(
              text = when {
                isAuthorized && folderReady -> "التفويض مفعّل • مجلد «$folderName»"
                isAuthorized -> "تهيئة مجلد «$folderName» على Drive"
                else -> "تفويض Google Drive (OAuth)"
              },
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
      if (onGoogleSignInClick != null && !isAuthorized && !hasSafLink) {
        OutlinedButton(
          onClick = onGoogleSignInClick,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("google_signin_fallback_button"),
        ) {
          Icon(imageVector = Icons.Default.AddToDrive, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "تفويض الحساب عبر Google Sign-In",
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsToggleCard(
  label: String,
  checked: Boolean,
  testTag: String,
  trailingAction: (@Composable () -> Unit)? = null,
  onCheckedChange: (Boolean) -> Unit,
) {
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.weight(1f),
      )
      if (trailingAction != null) {
        trailingAction()
      }
      Spacer(modifier = Modifier.width(8.dp))
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(checkedTrackColor = ModawenBlue),
        modifier = Modifier.testTag(testTag),
      )
    }
  }
}

@Composable
private fun PhraseEditRow(
  title: String,
  currentValue: String,
  accentColor: Color,
  tag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = FontWeight.SemiBold,
    )
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 1.dp,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = currentValue,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = accentColor,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
          imageVector = Icons.Default.Edit,
          contentDescription = title,
          tint = MaterialTheme.modawenColors.accentBlue,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun DriveEmailEditDialog(
  currentEmail: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var email by remember { mutableStateOf(currentEmail) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("الحساب المتصل بجوجل درايف", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "أدخل بريد Google الذي ترغب في حفظ ومزامنة النسخ الاحتياطية عليه:",
          style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("البريد الإلكتروني") },
          placeholder = { Text("example@gmail.com") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("drive_email_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(email) },
        enabled = email.isNotBlank() && email.contains("@"),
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
private fun SetPasswordDialog(
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var pass by remember { mutableStateOf("") }
  var confirm by remember { mutableStateOf("") }
  val valid = pass.length >= 4 && pass == confirm

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تعيين كلمة مرور التطبيق", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = pass,
          onValueChange = { pass = it },
          label = { Text("كلمة المرور (4 أحرف/أرقام فأكثر)") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = confirm,
          onValueChange = { confirm = it },
          label = { Text("تأكيد كلمة المرور") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (confirm.isNotEmpty() && pass != confirm) {
          Text(
            text = "كلمتا المرور غير متطابقتين",
            color = MaterialTheme.modawenColors.debitText,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(pass) },
        enabled = valid,
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
      ) {
        Text("تفعيل الحماية")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@Composable
private fun VerifyDisablePasswordDialog(
  storedHash: String,
  onDismiss: () -> Unit,
  onDisabled: () -> Unit,
) {
  var currentPass by remember { mutableStateOf("") }
  var mismatch by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إلغاء الحماية بكلمة مرور") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("أدخل كلمة المرور الحالية لإلغاء القفل:")
        OutlinedTextField(
          value = currentPass,
          onValueChange = {
            currentPass = it
            mismatch = false
          },
          label = { Text("كلمة المرور الحالية") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (mismatch) {
          Text(
            text = "كلمة المرور غير صحيحة",
            color = MaterialTheme.modawenColors.debitText,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (AppSecurityManager.verifyPassword(currentPass, storedHash)) {
            onDisabled()
          } else {
            mismatch = true
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = DebitRed),
      ) {
        Text("تعطيل")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnualClosingDialog(
  onDismiss: () -> Unit,
  onConfirm: (Long) -> Unit,
) {
  var cutoffMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var showDatePicker by remember { mutableStateOf(false) }
  val formattedDate = remember(cutoffMillis) {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(cutoffMillis))
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("الإغلاق السنوي للحسابات", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "سيتم إنشاء نقطة استرجاع تلقائية ثم ترحيل صافي العمليات المسجلة حتى التاريخ المحدد إلى الأرصدة الافتتاحية وأرشفة العمليات القديمة مع الحفاظ الكامل على الأرصدة.",
          style = MaterialTheme.typography.bodyMedium,
        )
        HorizontalDivider()
        Surface(
          onClick = { showDatePicker = true },
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.modawenColors.blueContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.modawenColors.accentBlue,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("الإغلاق حتى تاريخ:", fontWeight = FontWeight.SemiBold)
            }
            Text(
              formattedDate,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.modawenColors.accentBlue,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(cutoffMillis) },
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
      ) {
        Text("تنفيذ الإغلاق")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )

  if (showDatePicker) {
    val state = rememberDatePickerState(initialSelectedDateMillis = cutoffMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            state.selectedDateMillis?.let { cutoffMillis = it }
            showDatePicker = false
          }
        ) { Text("تأكيد") }
      },
      dismissButton = {
        TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
      },
    ) {
      DatePicker(state = state)
    }
  }
}

@Composable
private fun PhraseEditDialog(
  title: String,
  initialValue: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var value by remember { mutableStateOf(initialValue) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text("العبارة الجديدة") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(
        onClick = { onSave(value) },
        enabled = value.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
      ) { Text("حفظ") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}
