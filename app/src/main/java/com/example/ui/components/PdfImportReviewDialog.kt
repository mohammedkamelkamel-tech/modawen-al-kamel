package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PdfReportSection
import com.example.model.AccountSummary
import com.example.model.AutoMessageChannel
import com.example.model.TransactionType
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import com.example.viewmodel.PdfImportReviewItem
import com.example.viewmodel.PdfImportSession
import java.text.NumberFormat
import java.util.Locale

@Composable
fun PdfImportReviewDialog(
  session: PdfImportSession,
  availableAccounts: List<AccountSummary>,
  creditLabel: String,
  debitLabel: String,
  currencyName: String,
  autoNotifyChannel: AutoMessageChannel? = null,
  sendAutoNotifications: Boolean = true,
  onToggleSendAutoNotifications: (Boolean) -> Unit = {},
  onCollectorPhraseChange: (String) -> Unit,
  onToggleSelected: (itemId: Int, selected: Boolean) -> Unit,
  onToggleSelectAllForSection: (section: PdfReportSection?, selected: Boolean) -> Unit = { _, _ -> },
  onToggleCreateAccount: (itemId: Int, createNew: Boolean) -> Unit,
  onAssignAccount: (itemId: Int, accountId: Long, accountName: String) -> Unit,
  onToggleType: (itemId: Int, type: TransactionType) -> Unit,
  onUpdateDetails: (itemId: Int, details: String) -> Unit,
  onConfirmAutoPost: (sectionFilter: PdfReportSection?) -> Unit,
  onDismiss: () -> Unit,
) {
  val availableSections = remember(session.items) {
    session.items.map { it.section }.distinct()
  }
  var selectedSection by remember(availableSections) {
    mutableStateOf<PdfReportSection?>(
      if (availableSections.size > 1) null else availableSections.firstOrNull()
    )
  }

  val visibleItems = remember(session.items, selectedSection) {
    if (selectedSection == null) session.items
    else session.items.filter { it.section == selectedSection }
  }

  val readyItems = remember(visibleItems) {
    visibleItems.filter {
      it.isSelected && it.amount > 0.0 && (it.matchedAccountId != null || it.createNewAccountIfMissing)
    }
  }
  val readyCreditItems = remember(readyItems) {
    readyItems.filter { it.transactionType == TransactionType.CREDIT }
  }
  val readyDebitItems = remember(readyItems) {
    readyItems.filter { it.transactionType == TransactionType.DEBIT }
  }
  val readyCreditTotal = remember(readyCreditItems) { readyCreditItems.sumOf { it.amount } }
  val readyDebitTotal = remember(readyDebitItems) { readyDebitItems.sumOf { it.amount } }
  val matchedCount = remember(visibleItems) { visibleItems.count { it.matchedAccountId != null } }
  val selectableVisibleItems = remember(visibleItems) {
    visibleItems.filter { it.matchedAccountId != null || it.createNewAccountIfMissing }
  }
  val allVisibleSelected = remember(selectableVisibleItems) {
    selectableVisibleItems.isNotEmpty() && selectableVisibleItems.all { it.isSelected }
  }

  Dialog(
    onDismissRequest = { if (!session.isPosting) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 8.dp,
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .fillMaxHeight(0.9f)
        .testTag("pdf_import_review_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // ترويسة النافذة
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(ModawenBlue)
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Default.FileOpen,
              contentDescription = null,
              tint = Color.White,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = "الاستيراد الذكي لتقرير PDF",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Text(
                text = buildString {
                  append(session.reportTitle)
                  if (!session.reportDateString.isNullOrBlank()) {
                    append(" • ")
                    append(session.reportDateString)
                  }
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            enabled = !session.isPosting,
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "إغلاق",
              tint = Color.White,
            )
          }
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val colors = MaterialTheme.modawenColors
          // شريط الفلترة حسب قسم التقرير (تبويب "الكل" أولاً)
          if (availableSections.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                val isAllSelected = selectedSection == null
                FilterChip(
                  selected = isAllSelected,
                  onClick = { selectedSection = null },
                  label = { Text("الكل (${session.items.size})") },
                  colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = ModawenBlue,
                    selectedLabelColor = Color.White,
                  ),
                  border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isAllSelected,
                    borderColor = colors.cardBorder,
                    selectedBorderColor = ModawenBlue,
                  ),
                  modifier = Modifier.testTag("pdf_section_tab_all"),
                )
              }
              items(availableSections) { sec ->
                val isSelected = selectedSection == sec
                val secCount = session.items.count { it.section == sec }
                FilterChip(
                  selected = isSelected,
                  onClick = { selectedSection = sec },
                  label = { Text("${sec.labelAr} ($secCount)") },
                  colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = ModawenBlue,
                    selectedLabelColor = Color.White,
                  ),
                  border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = colors.cardBorder,
                    selectedBorderColor = ModawenBlue,
                  ),
                  modifier = Modifier.testTag("pdf_section_tab_${sec.name.lowercase()}"),
                )
              }
            }
          }

          // حقل عبارة التفاصيل الثابتة الملحقة (افتراضي: بيد محمد ثابت)
          OutlinedTextField(
            value = session.collectorPhrase,
            onValueChange = onCollectorPhraseChange,
            label = { Text("العبارة المضافة في حقل التفاصيل") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("pdf_collector_phrase_input"),
          )

          // ملخص المطابقة وزر تحديد/إلغاء تحديد الكل
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = "القيود المستخرجة: ${visibleItems.size} • المطابقة: $matchedCount",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (matchedCount > 0) MaterialTheme.colorScheme.onSurface else colors.debitText,
              )
            }
            if (selectableVisibleItems.isNotEmpty()) {
              TextButton(
                onClick = { onToggleSelectAllForSection(selectedSection, !allVisibleSelected) },
                enabled = !session.isPosting,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.testTag("pdf_toggle_select_all_button"),
              ) {
                Text(
                  text = if (allVisibleSelected) "إلغاء التحديد" else "تحديد الكل",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = colors.accentBlue,
                )
              }
            }
          }

          LazyColumn(
            modifier = Modifier
              .weight(1f)
              .testTag("pdf_import_items_list"),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(items = visibleItems, key = { it.id }) { item ->
              PdfImportItemCard(
                item = item,
                availableAccounts = availableAccounts,
                creditLabel = creditLabel,
                debitLabel = debitLabel,
                currencyName = currencyName,
                onToggleSelected = { onToggleSelected(item.id, it) },
                onToggleCreateAccount = { onToggleCreateAccount(item.id, it) },
                onAssignAccount = { id, name -> onAssignAccount(item.id, id, name) },
                onToggleType = { onToggleType(item.id, it) },
                onUpdateDetails = { onUpdateDetails(item.id, it) },
              )
            }
          }
        }

        HorizontalDivider()

        // شريط التأكيد والتقييد التلقائي
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val footerColors = MaterialTheme.modawenColors
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (autoNotifyChannel != null && sendAutoNotifications) {
              footerColors.creditContainer
            } else {
              footerColors.blueContainer
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("pdf_auto_notify_banner"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Default.NotificationsActive,
                  contentDescription = null,
                  tint = if (autoNotifyChannel != null && sendAutoNotifications) {
                    footerColors.creditText
                  } else {
                    footerColors.accentBlue
                  },
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = when {
                    autoNotifyChannel == null ->
                      "الإرسال التلقائي معطّل في إعدادات الرسائل"
                    sendAutoNotifications ->
                      "إرسال تلقائي بعد التقييد: ${autoNotifyChannel.labelAr}"
                    else ->
                      "تم إيقاف الإرسال التلقائي لهذه الدفعة"
                  },
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              if (autoNotifyChannel != null) {
                Switch(
                  checked = sendAutoNotifications,
                  onCheckedChange = onToggleSendAutoNotifications,
                  enabled = !session.isPosting,
                  modifier = Modifier.testTag("pdf_auto_notify_toggle"),
                )
              }
            }
          }

          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "المحدد للتقييد: ${readyItems.size} عمليات",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
              )
              if (readyCreditItems.isEmpty() || readyDebitItems.isEmpty()) {
                val (labelText, amountVal, amountColor) = when {
                  readyCreditItems.isNotEmpty() ->
                    Triple("$creditLabel: ", readyCreditTotal, footerColors.creditText)
                  readyDebitItems.isNotEmpty() ->
                    Triple("$debitLabel: ", readyDebitTotal, footerColors.debitText)
                  else ->
                    Triple("", 0.0, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                  text = "$labelText${formatMoney(amountVal)} $currencyName",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = amountColor,
                )
              }
            }
            if (readyCreditItems.isNotEmpty() && readyDebitItems.isNotEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "$creditLabel (${readyCreditItems.size}): ${formatMoney(readyCreditTotal)} $currencyName",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = footerColors.creditText,
                )
                Text(
                  text = "$debitLabel (${readyDebitItems.size}): ${formatMoney(readyDebitTotal)} $currencyName",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = footerColors.debitText,
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TextButton(
              onClick = onDismiss,
              enabled = !session.isPosting,
            ) {
              Text("إلغاء")
            }
            Button(
              onClick = { onConfirmAutoPost(selectedSection) },
              enabled = readyItems.isNotEmpty() && !session.isPosting,
              colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
              modifier = Modifier
                .weight(1f)
                .testTag("confirm_pdf_auto_post_button"),
            ) {
              if (session.isPosting) {
                CircularProgressIndicator(
                  color = Color.White,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
              }
              Text(
                text = when {
                  readyItems.isEmpty() -> "تقييد العمليات المحددة تلقائياً"
                  selectedSection == null && availableSections.size > 1 ->
                    "تقييد الكل تلقائياً (${readyItems.size})"
                  else ->
                    "تقييد المحدد تلقائياً (${readyItems.size})"
                },
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PdfImportItemCard(
  item: PdfImportReviewItem,
  availableAccounts: List<AccountSummary>,
  creditLabel: String,
  debitLabel: String,
  currencyName: String,
  onToggleSelected: (Boolean) -> Unit,
  onToggleCreateAccount: (Boolean) -> Unit,
  onAssignAccount: (Long, String) -> Unit,
  onToggleType: (TransactionType) -> Unit,
  onUpdateDetails: (String) -> Unit,
) {
  var showAccountPicker by remember { mutableStateOf(false) }
  var isEditingDetails by remember { mutableStateOf(false) }
  val isMatched = item.matchedAccountId != null
  val canSelect = isMatched || item.createNewAccountIfMissing
  val colors = MaterialTheme.modawenColors

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (item.isSelected) {
        colors.blueContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
      }
    ),
    modifier = Modifier
      .fillMaxWidth()
      .border(
        width = 1.dp,
        color = when {
          item.isSelected -> colors.accentBlue.copy(alpha = 0.7f)
          !canSelect -> colors.debitText.copy(alpha = 0.45f)
          else -> colors.cardBorder
        },
        shape = RoundedCornerShape(12.dp),
      )
      .testTag("pdf_item_card_${item.id}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(
          checked = item.isSelected,
          onCheckedChange = { checked ->
            if (canSelect) onToggleSelected(checked)
          },
          enabled = canSelect,
          colors = CheckboxDefaults.colors(checkedColor = ModawenBlue),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.shopName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          val sectionSubtitle = when (item.section) {
            PdfReportSection.COLLECTION -> "${item.section.labelAr} • $creditLabel"
            PdfReportSection.DISTRIBUTION -> "${item.section.labelAr} • $debitLabel"
            else -> item.section.labelAr
          }
          val sectionSubtitleColor = when (item.section) {
            PdfReportSection.COLLECTION -> colors.creditText
            PdfReportSection.DISTRIBUTION -> colors.debitText
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }
          Text(
            text = sectionSubtitle,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = sectionSubtitleColor,
          )
        }

        // المبلغ والنوع (عليه / له)
        Column(horizontalAlignment = Alignment.End) {
          val isDebit = item.transactionType == TransactionType.DEBIT
          Text(
            text = "${formatMoney(item.amount)} $currencyName",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (isDebit) colors.debitText else colors.creditText,
          )
          Surface(
            onClick = {
              val nextType = if (isDebit) TransactionType.CREDIT else TransactionType.DEBIT
              onToggleType(nextType)
            },
            shape = RoundedCornerShape(8.dp),
            color = if (isDebit) colors.debitContainer else colors.creditContainer,
          ) {
            Text(
              text = if (isDebit) debitLabel else creditLabel,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = if (isDebit) colors.debitText else colors.creditText,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
          }
        }
      }

      // حالة المطابقة مع Room DB
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Box {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(
                when {
                  isMatched -> colors.creditContainer
                  item.createNewAccountIfMissing -> colors.blueContainer
                  else -> colors.debitContainer
                }
              )
              .clickable { showAccountPicker = true }
              .padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Icon(
              imageVector = when {
                isMatched -> Icons.Default.CheckCircle
                item.createNewAccountIfMissing -> Icons.Default.PersonAdd
                else -> Icons.Default.WarningAmber
              },
              contentDescription = null,
              tint = when {
                isMatched -> colors.creditText
                item.createNewAccountIfMissing -> colors.accentBlue
                else -> colors.debitText
              },
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = when {
                isMatched -> "الحساب: ${item.matchedAccountName}"
                item.createNewAccountIfMissing -> "سيُنشأ حساب جديد: ${item.shopName}"
                else -> "غير مطابق — اختر حساباً"
              },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = when {
                isMatched -> colors.creditText
                item.createNewAccountIfMissing -> colors.accentBlue
                else -> colors.debitText
              },
            )
            Icon(
              imageVector = Icons.Default.ArrowDropDown,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }

          DropdownMenu(
            expanded = showAccountPicker,
            onDismissRequest = { showAccountPicker = false },
          ) {
            availableAccounts.forEach { acc ->
              DropdownMenuItem(
                text = { Text("${acc.name} (${acc.currencyName})") },
                onClick = {
                  onAssignAccount(acc.id, acc.name)
                  showAccountPicker = false
                },
              )
            }
          }
        }

        if (!isMatched) {
          OutlinedButton(
            onClick = { onToggleCreateAccount(!item.createNewAccountIfMissing) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
          ) {
            Icon(
              imageVector = Icons.Default.PersonAdd,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (item.createNewAccountIfMissing) "إلغاء الإنشاء" else "إنشاء حساب",
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      }

      if (item.isPotentialDuplicate) {
        Text(
          text = "تنبيه: توجد عملية مطابقة مسجلة مسبقاً في نفس اليوم لهذا الحساب",
          style = MaterialTheme.typography.labelSmall,
          color = colors.debitText,
          fontWeight = FontWeight.SemiBold,
        )
      }

      // معاينة وتعديل التفاصيل التلقائية
      if (isEditingDetails) {
        OutlinedTextField(
          value = item.formattedDetails,
          onValueChange = onUpdateDetails,
          label = { Text("التفاصيل") },
          singleLine = true,
          trailingIcon = {
            TextButton(onClick = { isEditingDetails = false }) {
              Text("تم")
            }
          },
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        Surface(
          onClick = { isEditingDetails = true },
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "التفاصيل: ${item.formattedDetails}",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "تعديل",
              style = MaterialTheme.typography.labelSmall,
              color = colors.accentBlue,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

private fun formatMoney(value: Double): String {
  return NumberFormat.getNumberInstance(Locale.US).apply {
    maximumFractionDigits = 2
    minimumFractionDigits = 0
  }.format(value)
}
