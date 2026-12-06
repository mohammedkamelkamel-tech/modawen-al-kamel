package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.ArabicNumberToWords
import com.example.model.AutoMessageChannel
import com.example.model.CategoryWithCount
import com.example.model.CurrencyEntity
import com.example.model.CurrencyWithCount
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountDialog(
  categories: List<CategoryWithCount>,
  currencies: List<CurrencyWithCount>,
  defaultCategoryId: Long?,
  defaultCurrencyId: Long?,
  creditLabel: String,
  debitLabel: String,
  showCeilingFields: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    categoryId: Long,
    currencyId: Long,
    phoneNumber: String,
    creditCeiling: Double,
    debitCeiling: Double,
    openingBalance: Double,
    openingBalanceType: TransactionType,
  ) -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var openingBalanceText by remember { mutableStateOf("") }
  var creditCeilingText by remember { mutableStateOf("") }
  var debitCeilingText by remember { mutableStateOf("") }
  var openingType by remember { mutableStateOf(TransactionType.DEBIT) }

  var selectedCategory by remember(categories) {
    mutableStateOf(
      categories.firstOrNull { it.category.id == defaultCategoryId }?.category
        ?: categories.firstOrNull()?.category
    )
  }
  var selectedCurrency by remember(currencies) {
    mutableStateOf(
      currencies.firstOrNull { it.currency.id == defaultCurrencyId }?.currency
        ?: currencies.firstOrNull { it.currency.isDefault }?.currency
        ?: currencies.firstOrNull()?.currency
    )
  }
  var catExpanded by remember { mutableStateOf(false) }
  var curExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = stringResource(R.string.add_account_action),
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم الحساب") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("account_name_input"),
        )
        PhoneNumberWithContactPickerField(
          phone = phone,
          onPhoneChange = { phone = it },
          onContactNamePicked = { pickedName ->
            if (name.isBlank()) name = pickedName
          },
        )

        ExposedDropdownMenuBox(
          expanded = catExpanded,
          onExpandedChange = { catExpanded = !catExpanded },
        ) {
          OutlinedTextField(
            value = selectedCategory?.name.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text("التصنيف") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
            modifier = Modifier
              .menuAnchor(MenuAnchorType.PrimaryNotEditable)
              .fillMaxWidth(),
          )
          ExposedDropdownMenu(
            expanded = catExpanded,
            onDismissRequest = { catExpanded = false },
          ) {
            categories.forEach { item ->
              DropdownMenuItem(
                text = { Text(item.category.name) },
                onClick = {
                  selectedCategory = item.category
                  catExpanded = false
                },
              )
            }
          }
        }

        ExposedDropdownMenuBox(
          expanded = curExpanded,
          onExpandedChange = { curExpanded = !curExpanded },
        ) {
          OutlinedTextField(
            value = selectedCurrency?.name.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text("العملة") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = curExpanded) },
            modifier = Modifier
              .menuAnchor(MenuAnchorType.PrimaryNotEditable)
              .fillMaxWidth(),
          )
          ExposedDropdownMenu(
            expanded = curExpanded,
            onDismissRequest = { curExpanded = false },
          ) {
            currencies.forEach { item ->
              DropdownMenuItem(
                text = { Text(item.currency.name) },
                onClick = {
                  selectedCurrency = item.currency
                  curExpanded = false
                },
              )
            }
          }
        }

        OutlinedTextField(
          value = openingBalanceText,
          onValueChange = { openingBalanceText = it },
          label = { Text("الرصيد الافتتاحي") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { openingType = TransactionType.DEBIT },
          ) {
            RadioButton(
              selected = openingType == TransactionType.DEBIT,
              onClick = { openingType = TransactionType.DEBIT },
              colors = RadioButtonDefaults.colors(selectedColor = colors.debitText),
            )
            Text(debitLabel, color = colors.debitText, fontWeight = FontWeight.SemiBold)
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { openingType = TransactionType.CREDIT },
          ) {
            RadioButton(
              selected = openingType == TransactionType.CREDIT,
              onClick = { openingType = TransactionType.CREDIT },
              colors = RadioButtonDefaults.colors(selectedColor = colors.creditText),
            )
            Text(creditLabel, color = colors.creditText, fontWeight = FontWeight.SemiBold)
          }
        }

        if (showCeilingFields) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = debitCeilingText,
              onValueChange = { debitCeilingText = it },
              label = { Text("سقف $debitLabel") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = creditCeilingText,
              onValueChange = { creditCeilingText = it },
              label = { Text("سقف $creditLabel") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cat = selectedCategory ?: return@Button
          val cur = selectedCurrency ?: return@Button
          onSave(
            name,
            cat.id,
            cur.id,
            phone,
            creditCeilingText.toDoubleOrNull() ?: 0.0,
            debitCeilingText.toDoubleOrNull() ?: 0.0,
            openingBalanceText.toDoubleOrNull() ?: 0.0,
            openingType,
          )
        },
        enabled = name.isNotBlank() && selectedCategory != null && selectedCurrency != null,
        modifier = Modifier.testTag("save_account_button"),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionFormDialog(
  accountName: String,
  currencies: List<CurrencyEntity>,
  defaultCurrencyId: Long,
  creditLabel: String,
  debitLabel: String,
  defaultType: TransactionType,
  showAmountInWords: Boolean = true,
  autoNotifyChannel: AutoMessageChannel? = null,
  existingTransaction: TransactionEntity? = null,
  onDismiss: () -> Unit,
  onSaveAndExit: (
    currencyId: Long,
    amount: Double,
    type: TransactionType,
    timestamp: Long,
    details: String,
    attachmentUri: String?,
  ) -> Unit,
  onSaveAndAddAnother: (
    currencyId: Long,
    amount: Double,
    type: TransactionType,
    timestamp: Long,
    details: String,
    attachmentUri: String?,
  ) -> Unit = { _, _, _, _, _, _ -> },
  onDelete: ((TransactionEntity) -> Unit)? = null,
  onShareTransaction: ((TransactionEntity) -> Unit)? = null,
) {
  val colors = MaterialTheme.modawenColors
  val isEditing = existingTransaction != null
  var amountText by remember(existingTransaction) {
    mutableStateOf(
      existingTransaction?.amount?.let {
        if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
      }.orEmpty()
    )
  }
  var details by remember(existingTransaction) {
    mutableStateOf(existingTransaction?.details.orEmpty())
  }
  var txType by remember(existingTransaction) {
    mutableStateOf(existingTransaction?.type ?: defaultType)
  }
  var selectedCurrencyId by remember(existingTransaction, defaultCurrencyId) {
    mutableLongStateOf(existingTransaction?.currencyId ?: defaultCurrencyId)
  }
  var selectedTimestamp by remember(existingTransaction) {
    mutableLongStateOf(existingTransaction?.timestamp ?: System.currentTimeMillis())
  }
  var userPickedCustomDate by remember(existingTransaction) {
    mutableStateOf(existingTransaction != null)
  }
  var attachmentUri by remember(existingTransaction) {
    mutableStateOf(existingTransaction?.attachmentUri)
  }

  var showCalculator by remember { mutableStateOf(false) }
  var calcExpression by remember { mutableStateOf("") }
  var showCurrencyMenu by remember { mutableStateOf(false) }
  var showDatePicker by remember { mutableStateOf(false) }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri: Uri? ->
    if (uri != null) {
      attachmentUri = uri.toString()
    }
  }

  val selectedCurrency = currencies.firstOrNull { it.id == selectedCurrencyId }
    ?: currencies.firstOrNull()
  val formattedDate = remember(selectedTimestamp) {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(selectedTimestamp))
  }

  val detailSuggestions = listOf("بيد محمد ثابت", "نقداً", "تحويل", "حق أمس")

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, colors.cardBorder),
      tonalElevation = if (colors.isDark) 0.dp else 8.dp,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("transaction_form_dialog"),
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // ترويسة الحوار الزرقاء
        Text(
          text = if (isEditing) stringResource(R.string.edit_transaction_title)
          else stringResource(R.string.add_transaction_action),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ModawenBlue)
            .padding(vertical = 10.dp),
        )

        Spacer(modifier = Modifier.height(12.dp))

        // اسم الحساب
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, colors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = accountName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // حقل المبلغ مع زر الآلة الحاسبة المساعدة
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("المبلغ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("tx_amount_input"),
          )
          IconButton(
            onClick = {
              if (!showCalculator && amountText.isNotBlank()) {
                calcExpression = amountText
              }
              showCalculator = !showCalculator
            },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(colors.blueContainer)
              .testTag("toggle_calculator_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Calculate,
              contentDescription = "حاسبة سريعة",
              tint = colors.accentBlue,
            )
          }
        }

        val amountInWords = remember(amountText, selectedCurrency?.name, showAmountInWords) {
          val num = amountText.toDoubleOrNull()
          if (showAmountInWords && num != null && num > 0.0) {
            ArabicNumberToWords.convert(num, selectedCurrency?.name ?: "ريال")
          } else {
            ""
          }
        }
        if (amountInWords.isNotEmpty()) {
          Text(
            text = amountInWords,
            style = MaterialTheme.typography.bodySmall,
            color = colors.accentBlue,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Start,
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 4.dp, start = 4.dp, end = 4.dp)
              .testTag("amount_in_words_text"),
          )
        }

        // آلة حاسبة سريعة مدمجة
        AnimatedVisibility(visible = showCalculator) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              OutlinedTextField(
                value = calcExpression,
                onValueChange = { calcExpression = it },
                label = { Text("عملية حسابية (مثال: 500+1500)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf("+", "-", "*", "/").forEach { op ->
                  OutlinedButton(
                    onClick = { calcExpression += op },
                    modifier = Modifier.weight(1f),
                  ) {
                    Text(op, fontWeight = FontWeight.Bold)
                  }
                }
                Button(
                  onClick = {
                    val result = evaluateSimpleExpression(calcExpression)
                    if (result != null && result > 0.0) {
                      amountText = if (result % 1.0 == 0.0) {
                        result.toLong().toString()
                      } else {
                        String.format(Locale.US, "%.2f", result)
                      }
                      showCalculator = false
                    }
                  },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = ModawenBlue,
                    contentColor = Color.White,
                  ),
                ) {
                  Text("=")
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // صف اختيار العملة
        Box(modifier = Modifier.fillMaxWidth()) {
          Surface(
            onClick = { showCurrencyMenu = true },
            shape = RoundedCornerShape(10.dp),
            color = colors.blueContainer,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "العملة",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = selectedCurrency?.name ?: "ريال",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = colors.accentBlue,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "تغيير العملة",
                  tint = colors.accentBlue,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
          DropdownMenu(
            expanded = showCurrencyMenu,
            onDismissRequest = { showCurrencyMenu = false },
          ) {
            currencies.forEach { currency ->
              DropdownMenuItem(
                text = { Text(currency.name) },
                onClick = {
                  selectedCurrencyId = currency.id
                  showCurrencyMenu = false
                },
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // حقل التاريخ القابل للنقر
        Surface(
          onClick = { showDatePicker = true },
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, colors.cardBorder),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("tx_date_button"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                tint = colors.accentBlue,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "التاريخ",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              text = formattedDate,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // حقل التفاصيل + زر إرفاق صورة عبر Photo Picker
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = details,
            onValueChange = { details = it },
            label = { Text("التفاصيل") },
            placeholder = { Text("مثال: بيد محمد ثابت") },
            modifier = Modifier
              .weight(1f)
              .testTag("tx_details_input"),
          )
          IconButton(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(colors.blueContainer),
          ) {
            Icon(
              imageVector = if (attachmentUri != null) Icons.Default.AttachFile else Icons.Default.PhotoCamera,
              contentDescription = "إرفاق إيصال",
              tint = colors.accentBlue,
            )
          }
        }

        // اختصارات سريعة للتفاصيل
        FlowRow(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          detailSuggestions.forEach { preset ->
            AssistChip(
              onClick = {
                details = if (details.isBlank()) preset else "$details $preset"
              },
              label = { Text(preset, style = MaterialTheme.typography.labelMedium) },
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // أزرار اختيار نوع العملية (عليه / له)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TransactionTypeRadioPill(
            label = debitLabel,
            selected = txType == TransactionType.DEBIT,
            accentColor = colors.debitText,
            onClick = { txType = TransactionType.DEBIT },
            modifier = Modifier.testTag("radio_debit"),
          )
          TransactionTypeRadioPill(
            label = creditLabel,
            selected = txType == TransactionType.CREDIT,
            accentColor = colors.creditText,
            onClick = { txType = TransactionType.CREDIT },
            modifier = Modifier.testTag("radio_credit"),
          )
        }

        if (!isEditing && autoNotifyChannel != null && autoNotifyChannel != AutoMessageChannel.NONE) {
          val channelLabel = when (autoNotifyChannel) {
            AutoMessageChannel.WHATSAPP_WITH_DETAILS -> "واتساب (مع التفاصيل)"
            AutoMessageChannel.WHATSAPP_BALANCE -> "واتساب (الرصيد فقط)"
            AutoMessageChannel.SMS_WITH_DETAILS -> "رسالة نصية SMS (مع التفاصيل)"
            AutoMessageChannel.SMS_BALANCE -> "رسالة نصية SMS (الرصيد فقط)"
            AutoMessageChannel.NONE -> ""
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.blueContainer,
            border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp)
              .testTag("auto_notify_badge"),
          ) {
            Text(
              text = "سيتم إرسال إشعار $channelLabel تلقائياً فور الحفظ",
              style = MaterialTheme.typography.labelMedium,
              color = colors.onBlueContainer,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val parsedAmount = amountText.toDoubleOrNull()
        val isValid = parsedAmount != null && parsedAmount > 0.0

        if (isEditing && existingTransaction != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                if (parsedAmount != null && parsedAmount > 0.0) {
                  onSaveAndExit(
                    selectedCurrencyId,
                    parsedAmount,
                    txType,
                    selectedTimestamp,
                    details,
                    attachmentUri,
                  )
                }
              },
              enabled = isValid,
              colors = ButtonDefaults.buttonColors(
                containerColor = ModawenBlue,
                contentColor = Color.White,
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("save_tx_button"),
            ) {
              Text("حفظ التعديل")
            }
            if (onDelete != null) {
              OutlinedButton(
                onClick = { onDelete(existingTransaction) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.debitText),
                modifier = Modifier.testTag("delete_tx_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.Delete,
                  contentDescription = stringResource(R.string.delete_transaction),
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("حذف")
              }
            }
          }
          if (onShareTransaction != null) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = { onShareTransaction(existingTransaction) },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
              border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.55f)),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("share_tx_notification_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("مشاركة إشعار هذه العملية", fontWeight = FontWeight.Bold)
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                if (parsedAmount != null && parsedAmount > 0.0) {
                  val effectiveTimestamp = if (!isEditing && !userPickedCustomDate) {
                    System.currentTimeMillis()
                  } else {
                    selectedTimestamp
                  }
                  onSaveAndExit(
                    selectedCurrencyId,
                    parsedAmount,
                    txType,
                    effectiveTimestamp,
                    details,
                    attachmentUri,
                  )
                }
              },
              enabled = isValid,
              colors = ButtonDefaults.buttonColors(
                containerColor = ModawenBlue,
                contentColor = Color.White,
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("save_tx_button"),
            ) {
              Text(stringResource(R.string.save_and_exit))
            }
            Button(
              onClick = {
                if (parsedAmount != null && parsedAmount > 0.0) {
                  val effectiveTimestamp = if (!isEditing && !userPickedCustomDate) {
                    System.currentTimeMillis()
                  } else {
                    selectedTimestamp
                  }
                  onSaveAndAddAnother(
                    selectedCurrencyId,
                    parsedAmount,
                    txType,
                    effectiveTimestamp,
                    details,
                    attachmentUri,
                  )
                  amountText = ""
                  details = ""
                  attachmentUri = null
                  selectedTimestamp = System.currentTimeMillis()
                  userPickedCustomDate = false
                }
              },
              enabled = isValid,
              colors = ButtonDefaults.buttonColors(
                containerColor = ModawenBlue,
                contentColor = Color.White,
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("save_and_add_tx_button"),
            ) {
              Text(stringResource(R.string.save_and_add_another), maxLines = 1)
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        TextButton(onClick = onDismiss) {
          Text("إلغاء")
        }
      }
    }
  }

  if (showDatePicker) {
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedTimestamp)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { picked ->
              selectedTimestamp = mergePickedDateWithCurrentTime(picked)
              userPickedCustomDate = true
            }
            showDatePicker = false
          }
        ) {
          Text("تأكيد")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDatePicker = false }) {
          Text("إلغاء")
        }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }
}

private fun mergePickedDateWithCurrentTime(pickedUtcMillis: Long): Long {
  val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
    timeInMillis = pickedUtcMillis
  }
  val nowLocal = Calendar.getInstance()
  return Calendar.getInstance().apply {
    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
    set(Calendar.HOUR_OF_DAY, nowLocal.get(Calendar.HOUR_OF_DAY))
    set(Calendar.MINUTE, nowLocal.get(Calendar.MINUTE))
    set(Calendar.SECOND, nowLocal.get(Calendar.SECOND))
    set(Calendar.MILLISECOND, nowLocal.get(Calendar.MILLISECOND))
  }.timeInMillis
}

@Composable
private fun TransactionTypeRadioPill(
  label: String,
  selected: Boolean,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .border(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) accentColor else MaterialTheme.colorScheme.outline,
        shape = RoundedCornerShape(12.dp),
      )
      .background(if (selected) accentColor.copy(alpha = 0.08f) else Color.Transparent)
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 4.dp),
  ) {
    RadioButton(
      selected = selected,
      onClick = onClick,
      colors = RadioButtonDefaults.colors(selectedColor = accentColor, unselectedColor = accentColor),
    )
    Text(
      text = label,
      color = accentColor,
      fontWeight = FontWeight.Bold,
      style = MaterialTheme.typography.titleMedium,
    )
  }
}

private fun evaluateSimpleExpression(expr: String): Double? {
  val clean = expr.replace(" ", "")
  if (clean.isEmpty()) return null
  return runCatching {
    val tokens = Regex("(?=[+\\-*/])|(?<=[+\\-*/])").split(clean).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    var total = tokens[0].toDouble()
    var i = 1
    while (i + 1 < tokens.size) {
      val op = tokens[i]
      val next = tokens[i + 1].toDouble()
      total = when (op) {
        "+" -> total + next
        "-" -> total - next
        "*" -> total * next
        "/" -> if (next != 0.0) total / next else return null
        else -> return null
      }
      i += 2
    }
    total
  }.getOrNull()
}
