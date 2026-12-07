package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.model.TransactionWithBalance
import com.example.ui.theme.DebitRed
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class StatementPeriodPreset {
  ALL_PERIODS,
  TODAY,
  LAST_7_DAYS,
  THIS_MONTH,
  CUSTOM,
}

/**
 * نافذة تحديد نطاق التاريخ («من تاريخ» و«إلى تاريخ» أو جميع الفترات)
 * قبل توليد وتصدير ملف PDF لكشف حساب العميل.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatementPdfDateRangeDialog(
  accountName: String,
  allTransactions: List<TransactionWithBalance>,
  initialRange: Pair<Long, Long>?,
  onDismiss: () -> Unit,
  onExportPdf: (startTimestamp: Long?, endTimestamp: Long?) -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  val nowMillis = remember { System.currentTimeMillis() }
  val earliestTxMillis = remember(allTransactions) {
    allTransactions.minOfOrNull { it.transaction.timestamp }
  }
  val defaultStartMillis = remember(initialRange, earliestTxMillis, nowMillis) {
    initialRange?.first
      ?: earliestTxMillis?.let { localStartOfDay(it) }
      ?: localStartOfMonth(nowMillis)
  }
  val defaultEndMillis = remember(initialRange, nowMillis) {
    initialRange?.second ?: localEndOfDay(nowMillis)
  }

  var selectedPreset by remember(initialRange) {
    mutableStateOf(
      if (initialRange != null) StatementPeriodPreset.CUSTOM else StatementPeriodPreset.ALL_PERIODS
    )
  }
  var startMillis by remember(defaultStartMillis) { mutableLongStateOf(defaultStartMillis) }
  var endMillis by remember(defaultEndMillis) { mutableLongStateOf(defaultEndMillis) }
  var pickingStartDate by remember { mutableStateOf(false) }
  var pickingEndDate by remember { mutableStateOf(false) }

  val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

  val isAllPeriods = selectedPreset == StatementPeriodPreset.ALL_PERIODS
  val normalizedStart = minOf(localStartOfDay(startMillis), localStartOfDay(endMillis))
  val normalizedEnd = maxOf(localEndOfDay(startMillis), localEndOfDay(endMillis))

  val matchingCount = remember(allTransactions, isAllPeriods, normalizedStart, normalizedEnd) {
    if (isAllPeriods) {
      allTransactions.size
    } else {
      allTransactions.count { row ->
        val ts = row.transaction.timestamp
        ts in normalizedStart..normalizedEnd
      }
    }
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, colors.cardBorder),
      tonalElevation = if (colors.isDark) 0.dp else 6.dp,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("pdf_date_range_dialog"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // شريط العنوان
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ModawenBlue)
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Default.PictureAsPdf,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "تصدير كشف الحساب PDF",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
            Text(
              text = accountName,
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.9f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Text(
          text = "حدد نطاق التاريخ المطلوب للتقرير:",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )

        // خيارات سريعة: جميع الفترات / اليوم / آخر 7 أيام / هذا الشهر / فترة مخصصة
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          PeriodPresetChip(
            label = "جميع الفترات",
            selected = selectedPreset == StatementPeriodPreset.ALL_PERIODS,
            testTag = "pdf_all_periods_chip",
            onClick = { selectedPreset = StatementPeriodPreset.ALL_PERIODS },
          )
          PeriodPresetChip(
            label = "اليوم",
            selected = selectedPreset == StatementPeriodPreset.TODAY,
            testTag = "pdf_today_chip",
            onClick = {
              selectedPreset = StatementPeriodPreset.TODAY
              startMillis = localStartOfDay(nowMillis)
              endMillis = localEndOfDay(nowMillis)
            },
          )
          PeriodPresetChip(
            label = "7 أيام",
            selected = selectedPreset == StatementPeriodPreset.LAST_7_DAYS,
            testTag = "pdf_week_chip",
            onClick = {
              selectedPreset = StatementPeriodPreset.LAST_7_DAYS
              startMillis = localStartOfDay(nowMillis - 6L * 86_400_000L)
              endMillis = localEndOfDay(nowMillis)
            },
          )
          PeriodPresetChip(
            label = "هذا الشهر",
            selected = selectedPreset == StatementPeriodPreset.THIS_MONTH,
            testTag = "pdf_month_chip",
            onClick = {
              selectedPreset = StatementPeriodPreset.THIS_MONTH
              startMillis = localStartOfMonth(nowMillis)
              endMillis = localEndOfDay(nowMillis)
            },
          )
          PeriodPresetChip(
            label = "فترة مخصصة",
            selected = selectedPreset == StatementPeriodPreset.CUSTOM,
            testTag = "pdf_custom_chip",
            onClick = { selectedPreset = StatementPeriodPreset.CUSTOM },
          )
        }

        // بطاقتا «من تاريخ» و«إلى تاريخ»
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          DateSelectorBox(
            title = "من تاريخ",
            dateText = if (isAllPeriods) "بداية الحساب" else dateFmt.format(Date(normalizedStart)),
            isActive = !isAllPeriods,
            testTag = "pdf_from_date_button",
            onClick = {
              if (isAllPeriods) {
                selectedPreset = StatementPeriodPreset.CUSTOM
              }
              pickingStartDate = true
            },
            modifier = Modifier.weight(1f),
          )
          DateSelectorBox(
            title = "إلى تاريخ",
            dateText = if (isAllPeriods) "حتى الآن" else dateFmt.format(Date(normalizedEnd)),
            isActive = !isAllPeriods,
            testTag = "pdf_to_date_button",
            onClick = {
              if (isAllPeriods) {
                selectedPreset = StatementPeriodPreset.CUSTOM
              }
              pickingEndDate = true
            },
            modifier = Modifier.weight(1f),
          )
        }

        // ملخص عدد العمليات المشمولة
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = colors.blueContainer,
          border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = if (isAllPeriods) {
              "سيتم تصدير جميع العمليات ($matchingCount عملية)"
            } else {
              "عدد العمليات ضمن الفترة المختارة: $matchingCount عملية"
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBlueContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }

        // أزرار التنفيذ والإلغاء
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              if (isAllPeriods) {
                onExportPdf(null, null)
              } else {
                onExportPdf(normalizedStart, normalizedEnd)
              }
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = DebitRed,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("confirm_export_pdf_button"),
          ) {
            Icon(
              imageVector = Icons.Default.PictureAsPdf,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("تصدير PDF", fontWeight = FontWeight.Bold)
          }

          OutlinedButton(
            onClick = onDismiss,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
              .weight(0.75f)
              .height(48.dp)
              .testTag("cancel_export_pdf_button"),
          ) {
            Text("إلغاء", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }
  }

  if (pickingStartDate) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = startMillis)
    DatePickerDialog(
      onDismissRequest = { pickingStartDate = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { utcMillis ->
              startMillis = utcPickedDateToLocalStartOfDay(utcMillis)
              selectedPreset = StatementPeriodPreset.CUSTOM
            }
            pickingStartDate = false
          },
        ) { Text("تأكيد") }
      },
      dismissButton = {
        TextButton(onClick = { pickingStartDate = false }) { Text("إلغاء") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }

  if (pickingEndDate) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = endMillis)
    DatePickerDialog(
      onDismissRequest = { pickingEndDate = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { utcMillis ->
              endMillis = utcPickedDateToLocalEndOfDay(utcMillis)
              selectedPreset = StatementPeriodPreset.CUSTOM
            }
            pickingEndDate = false
          },
        ) { Text("تأكيد") }
      },
      dismissButton = {
        TextButton(onClick = { pickingEndDate = false }) { Text("إلغاء") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

@Composable
private fun PeriodPresetChip(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      )
    },
    colors = FilterChipDefaults.filterChipColors(
      selectedContainerColor = ModawenBlue,
      selectedLabelColor = Color.White,
      containerColor = MaterialTheme.colorScheme.surfaceVariant,
      labelColor = MaterialTheme.colorScheme.onSurface,
    ),
    border = FilterChipDefaults.filterChipBorder(
      enabled = true,
      selected = selected,
      borderColor = colors.cardBorder,
      selectedBorderColor = ModawenBlue,
    ),
    modifier = Modifier.testTag(testTag),
  )
}

@Composable
private fun DateSelectorBox(
  title: String,
  dateText: String,
  isActive: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.modawenColors
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = if (isActive) {
      MaterialTheme.colorScheme.surface
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    },
    border = BorderStroke(
      width = if (isActive) 1.5.dp else 1.dp,
      color = if (isActive) colors.accentBlue else colors.cardBorder,
    ),
    modifier = modifier.testTag(testTag),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Default.CalendarMonth,
          contentDescription = null,
          tint = colors.accentBlue,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = colors.accentBlue,
        )
      }
      Text(
        text = dateText,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

private fun utcPickedDateToLocalStartOfDay(pickedUtcMillis: Long): Long {
  val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
    timeInMillis = pickedUtcMillis
  }
  return Calendar.getInstance().apply {
    set(Calendar.YEAR, utc.get(Calendar.YEAR))
    set(Calendar.MONTH, utc.get(Calendar.MONTH))
    set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}

private fun utcPickedDateToLocalEndOfDay(pickedUtcMillis: Long): Long {
  val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
    timeInMillis = pickedUtcMillis
  }
  return Calendar.getInstance().apply {
    set(Calendar.YEAR, utc.get(Calendar.YEAR))
    set(Calendar.MONTH, utc.get(Calendar.MONTH))
    set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
  }.timeInMillis
}

private fun localStartOfDay(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}

private fun localEndOfDay(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
  }.timeInMillis
}

private fun localStartOfMonth(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}
