package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.AccountAutoMessageConfig
import com.example.data.AccountDetailLevel
import com.example.data.PreferredSendApp
import com.example.model.AccountSummary
import com.example.model.CurrencyEntity
import com.example.model.WhatsAppPreference
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AccountAutoMessagesDialog(
  initialConfig: AccountAutoMessageConfig,
  onDismiss: () -> Unit,
  onSave: (AccountAutoMessageConfig) -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  var detailLevel by remember { mutableStateOf(initialConfig.detailLevel) }
  var preferredApp by remember { mutableStateOf(initialConfig.preferredApp) }
  var applyOnSendTap by remember { mutableStateOf(initialConfig.applyOnSendButtonTap) }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("account_auto_msg_dialog"),
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "نوع الإشعارات التلقائية على مستوى الحساب",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          textDecoration = TextDecoration.Underline,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        )

        AccountRadioOptionRow(
          label = "الرصيد فقط",
          selected = detailLevel == AccountDetailLevel.BALANCE_ONLY,
          onClick = { detailLevel = AccountDetailLevel.BALANCE_ONLY },
        )
        AccountRadioOptionRow(
          label = "تفصيلي",
          selected = detailLevel == AccountDetailLevel.DETAILED,
          onClick = { detailLevel = AccountDetailLevel.DETAILED },
        )
        AccountRadioOptionRow(
          label = "الإفتراضي في الإعدادات",
          selected = detailLevel == AccountDetailLevel.GLOBAL_DEFAULT,
          onClick = { detailLevel = AccountDetailLevel.GLOBAL_DEFAULT },
        )
        AccountRadioOptionRow(
          label = "إيقاف الإشعارات التلقائية",
          selected = detailLevel == AccountDetailLevel.DISABLED,
          onClick = { detailLevel = AccountDetailLevel.DISABLED },
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = "التطبيق المفضل للإرسال",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          textDecoration = TextDecoration.Underline,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        )

        AccountRadioOptionRow(
          label = "رسالة نصية",
          selected = preferredApp == PreferredSendApp.SMS,
          onClick = { preferredApp = PreferredSendApp.SMS },
        )
        AccountRadioOptionRow(
          label = "تطبيق واتس اب",
          selected = preferredApp == PreferredSendApp.WHATSAPP,
          onClick = { preferredApp = PreferredSendApp.WHATSAPP },
        )
        AccountRadioOptionRow(
          label = "التحديد عند الإرسال",
          selected = preferredApp == PreferredSendApp.CHOOSE_ON_SEND,
          onClick = { preferredApp = PreferredSendApp.CHOOSE_ON_SEND },
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { applyOnSendTap = !applyOnSendTap }
            .padding(vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = applyOnSendTap,
            onCheckedChange = { applyOnSendTap = it },
            colors = CheckboxDefaults.colors(checkedColor = colors.accentBlue),
          )
          Text(
            text = "إعتماد الإعدادات التلقائية عند الضغط على زر الإرسال",
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier.weight(1f),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            AccountAutoMessageConfig(
              detailLevel = detailLevel,
              preferredApp = preferredApp,
              applyOnSendButtonTap = applyOnSendTap,
            )
          )
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
        modifier = Modifier.testTag("save_account_auto_msg_button"),
      ) {
        Text("حفظ")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("إلغاء")
      }
    },
  )
}

@Composable
fun WhatsAppPreferenceDialog(
  currentPreference: WhatsAppPreference,
  onDismiss: () -> Unit,
  onSave: (WhatsAppPreference) -> Unit,
) {
  var selected by remember { mutableStateOf(currentPreference) }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("whatsapp_version_dialog"),
    title = {
      Text(
        text = "تحديد نسخة واتساب الإفتراضية لإرسال الإشعارات",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        AccountRadioOptionRow(
          label = "واتساب",
          selected = selected == WhatsAppPreference.STANDARD,
          onClick = { selected = WhatsAppPreference.STANDARD },
        )
        AccountRadioOptionRow(
          label = "واتساب للأعمال",
          selected = selected == WhatsAppPreference.BUSINESS,
          onClick = { selected = WhatsAppPreference.BUSINESS },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(selected) },
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
        modifier = Modifier.testTag("save_whatsapp_version_button"),
      ) {
        Text("حفظ")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("إلغاء")
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountReminderDialog(
  currentReminderMillis: Long?,
  onDismiss: () -> Unit,
  onSave: (Long?) -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  var selectedMillis by remember {
    mutableStateOf(
      currentReminderMillis ?: (System.currentTimeMillis() + 24 * 60 * 60 * 1000L)
    )
  }
  var showDatePicker by remember { mutableStateOf(false) }

  val dateText = remember(selectedMillis) {
    SimpleDateFormat("yyyy-MM-dd (HH:mm)", Locale.US).format(Date(selectedMillis))
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(imageVector = Icons.Default.Alarm, contentDescription = null, tint = colors.accentBlue)
    },
    title = {
      Text("إضافة تذكير للحساب", fontWeight = FontWeight.Bold)
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = colors.blueContainer,
          border = BorderStroke(1.dp, colors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = "موعد التذكير المحدد:",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = dateText,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = colors.accentBlue,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = { selectedMillis = nextDayMorningMillis(1) },
            modifier = Modifier.weight(1f),
          ) {
            Text("غداً", maxLines = 1)
          }
          OutlinedButton(
            onClick = { selectedMillis = nextDayMorningMillis(3) },
            modifier = Modifier.weight(1f),
          ) {
            Text("3 أيام", maxLines = 1)
          }
          OutlinedButton(
            onClick = { selectedMillis = nextDayMorningMillis(7) },
            modifier = Modifier.weight(1f),
          ) {
            Text("أسبوع", maxLines = 1)
          }
        }

        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(imageVector = Icons.Default.CalendarToday, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("تحديد تاريخ من التقويم")
        }

        if (currentReminderMillis != null) {
          TextButton(
            onClick = { onSave(null) },
            modifier = Modifier.align(Alignment.Start),
          ) {
            Text("إزالة التذكير الحالي", color = colors.debitText)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(selectedMillis) },
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
        modifier = Modifier.testTag("save_reminder_button"),
      ) {
        Text("حفظ التذكير")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )

  if (showDatePicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { picked ->
              selectedMillis = morningNineMillis(picked)
            }
            showDatePicker = false
          },
        ) { Text("موافق") }
      },
      dismissButton = {
        TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeFilterDialog(
  initialRange: Pair<Long, Long>?,
  onDismiss: () -> Unit,
  onClearFilter: () -> Unit,
  onApply: (startMillis: Long, endMillis: Long) -> Unit,
) {
  val today = System.currentTimeMillis()
  var startMillis by remember { mutableStateOf(initialRange?.first ?: startOfDayMillis(today - 30L * 86_400_000L)) }
  var endMillis by remember { mutableStateOf(initialRange?.second ?: endOfDayMillis(today)) }
  var pickingStart by remember { mutableStateOf<Boolean?>(null) }

  val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("البحث بالتاريخ", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { pickingStart = true },
            modifier = Modifier.weight(1f),
          ) {
            Text("من: ${fmt.format(Date(startMillis))}", maxLines = 1)
          }
          OutlinedButton(
            onClick = { pickingStart = false },
            modifier = Modifier.weight(1f),
          ) {
            Text("إلى: ${fmt.format(Date(endMillis))}", maxLines = 1)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = {
              startMillis = startOfDayMillis(today)
              endMillis = endOfDayMillis(today)
            },
            modifier = Modifier.weight(1f),
          ) { Text("اليوم", maxLines = 1) }
          OutlinedButton(
            onClick = {
              startMillis = startOfDayMillis(today - 7L * 86_400_000L)
              endMillis = endOfDayMillis(today)
            },
            modifier = Modifier.weight(1f),
          ) { Text("7 أيام", maxLines = 1) }
          OutlinedButton(
            onClick = {
              startMillis = startOfMonthMillis(today)
              endMillis = endOfDayMillis(today)
            },
            modifier = Modifier.weight(1f),
          ) { Text("الشهر", maxLines = 1) }
        }

        if (initialRange != null) {
          TextButton(onClick = onClearFilter) {
            Text(
              "إلغاء الفلترة وعرض جميع العمليات",
              color = MaterialTheme.modawenColors.debitText,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val safeStart = minOf(startOfDayMillis(startMillis), startOfDayMillis(endMillis))
          val safeEnd = maxOf(endOfDayMillis(startMillis), endOfDayMillis(endMillis))
          onApply(safeStart, safeEnd)
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
        modifier = Modifier.testTag("apply_date_filter_button"),
      ) {
        Text("بحث")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )

  pickingStart?.let { isStart ->
    val pickerState = rememberDatePickerState(
      initialSelectedDateMillis = if (isStart) startMillis else endMillis
    )
    DatePickerDialog(
      onDismissRequest = { pickingStart = null },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { picked ->
              if (isStart) startMillis = startOfDayMillis(picked)
              else endMillis = endOfDayMillis(picked)
            }
            pickingStart = null
          },
        ) { Text("تأكيد") }
      },
      dismissButton = {
        TextButton(onClick = { pickingStart = null }) { Text("إلغاء") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

@Composable
fun DisplayOptionsDialog(
  currentShowTime: Boolean,
  currentSortDescending: Boolean,
  onDismiss: () -> Unit,
  onApply: (showTime: Boolean, sortDescending: Boolean) -> Unit,
) {
  var showTime by remember { mutableStateOf(currentShowTime) }
  var sortDescending by remember { mutableStateOf(currentSortDescending) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("طريقة عرض العمليات", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("إظهار الوقت في جدول العمليات", modifier = Modifier.weight(1f))
          Switch(
            checked = showTime,
            onCheckedChange = { showTime = it },
            colors = SwitchDefaults.colors(checkedTrackColor = ModawenBlue),
          )
        }
        HorizontalDivider()
        Text("ترتيب عرض العمليات:", fontWeight = FontWeight.SemiBold)
        AccountRadioOptionRow(
          label = "من الأحدث إلى الأقدم",
          selected = sortDescending,
          onClick = { sortDescending = true },
        )
        AccountRadioOptionRow(
          label = "من الأقدم إلى الأحدث",
          selected = !sortDescending,
          onClick = { sortDescending = false },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onApply(showTime, sortDescending) },
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
      ) { Text("تطبيق") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferAmountDialog(
  sourceAccountName: String,
  targetAccounts: List<AccountSummary>,
  currencies: List<CurrencyEntity>,
  defaultCurrencyId: Long,
  onDismiss: () -> Unit,
  onConfirmTransfer: (targetAccount: AccountSummary, currencyId: Long, amount: Double, details: String) -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  var selectedTarget by remember { mutableStateOf(targetAccounts.firstOrNull()) }
  var targetMenuExpanded by remember { mutableStateOf(false) }
  var selectedCurrencyId by remember { mutableStateOf(defaultCurrencyId) }
  var currencyMenuExpanded by remember { mutableStateOf(false) }
  var amountText by remember { mutableStateOf("") }
  var detailsText by remember { mutableStateOf("") }

  val selectedCurrencyName = currencies.firstOrNull { it.id == selectedCurrencyId }?.name ?: "ريال"
  val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
  val canConfirm = selectedTarget != null && parsedAmount > 0.0

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(imageVector = Icons.Default.SwapHoriz, contentDescription = null, tint = colors.accentBlue)
    },
    title = { Text("تحويل مبلغ إلى حساب آخر", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "من حساب: $sourceAccountName",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.accentBlue,
          fontWeight = FontWeight.SemiBold,
        )

        if (targetAccounts.isEmpty()) {
          Text(
            text = "لا توجد حسابات أخرى مسجلة لإتمام التحويل إليها.",
            color = colors.debitText,
          )
        } else {
          ExposedDropdownMenuBox(
            expanded = targetMenuExpanded,
            onExpandedChange = { targetMenuExpanded = it },
          ) {
            OutlinedTextField(
              value = selectedTarget?.name ?: "اختر الحساب المستلم",
              onValueChange = {},
              readOnly = true,
              label = { Text("إلى حساب") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetMenuExpanded) },
              modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
              expanded = targetMenuExpanded,
              onDismissRequest = { targetMenuExpanded = false },
            ) {
              targetAccounts.forEach { acc ->
                DropdownMenuItem(
                  text = { Text("${acc.name} (${acc.currencyName})") },
                  onClick = {
                    selectedTarget = acc
                    targetMenuExpanded = false
                  },
                )
              }
            }
          }

          if (currencies.size > 1) {
            ExposedDropdownMenuBox(
              expanded = currencyMenuExpanded,
              onExpandedChange = { currencyMenuExpanded = it },
            ) {
              OutlinedTextField(
                value = selectedCurrencyName,
                onValueChange = {},
                readOnly = true,
                label = { Text("العملة") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyMenuExpanded) },
                modifier = Modifier
                  .fillMaxWidth()
                  .menuAnchor(MenuAnchorType.PrimaryNotEditable),
              )
              ExposedDropdownMenu(
                expanded = currencyMenuExpanded,
                onDismissRequest = { currencyMenuExpanded = false },
              ) {
                currencies.forEach { cur ->
                  DropdownMenuItem(
                    text = { Text(cur.name) },
                    onClick = {
                      selectedCurrencyId = cur.id
                      currencyMenuExpanded = false
                    },
                  )
                }
              }
            }
          }

          OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("المبلغ المحوّل ($selectedCurrencyName)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("transfer_amount_input"),
          )

          OutlinedTextField(
            value = detailsText,
            onValueChange = { detailsText = it },
            label = { Text("ملاحظة / سبب التحويل (اختياري)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val target = selectedTarget ?: return@Button
          if (parsedAmount > 0.0) {
            onConfirmTransfer(target, selectedCurrencyId, parsedAmount, detailsText)
          }
        },
        enabled = canConfirm,
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
        modifier = Modifier.testTag("confirm_transfer_button"),
      ) {
        Text("تنفيذ التحويل")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@Composable
fun SendChannelChooserDialog(
  accountName: String,
  includeDetails: Boolean,
  onSendWhatsApp: () -> Unit,
  onSendSms: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("اختيار طريقة الإرسال", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "إرسال إشعار الحساب ($accountName) — ${if (includeDetails) "تفصيلي" else "الرصيد فقط"}:",
          style = MaterialTheme.typography.bodyMedium,
        )
        Button(
          onClick = onSendWhatsApp,
          colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF25D366),
            contentColor = Color.White,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        ) {
          Icon(imageVector = Icons.AutoMirrored.Filled.Chat, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("إرسال عبر واتساب", fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = onSendSms,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Sms,
            contentDescription = null,
            tint = MaterialTheme.modawenColors.accentBlue,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("إرسال عبر رسالة نصية SMS", fontWeight = FontWeight.Bold)
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("إغلاق") }
    },
  )
}

@Composable
private fun AccountRadioOptionRow(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(
      selected = selected,
      onClick = onClick,
      colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.modawenColors.accentBlue),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

private fun nextDayMorningMillis(daysAhead: Int): Long {
  return Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, daysAhead)
    set(Calendar.HOUR_OF_DAY, 9)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}

private fun morningNineMillis(baseMillis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = baseMillis
    set(Calendar.HOUR_OF_DAY, 9)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}

private fun startOfDayMillis(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}

private fun endOfDayMillis(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
  }.timeInMillis
}

private fun startOfMonthMillis(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}
