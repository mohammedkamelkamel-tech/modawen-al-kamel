package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.ReportExportFormat
import com.example.data.ReportRequest
import com.example.data.ReportSortOption
import com.example.data.ReportType
import com.example.ui.theme.CreditGreen
import com.example.ui.theme.DebitRed
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportsDialog(
  isAccountLevel: Boolean = false,
  onDismiss: () -> Unit,
  onExport: (format: ReportExportFormat, request: ReportRequest) -> Unit,
) {
  val reportTypes = remember(isAccountLevel) {
    if (isAccountLevel) {
      listOf(ReportType.ACCOUNT_STATEMENT, ReportType.ACCOUNT_STATEMENT_MONTHLY)
    } else {
      listOf(
        ReportType.TOTAL_AMOUNTS,
        ReportType.ALL_DETAILS,
        ReportType.MONTHLY_TOTALS,
        ReportType.CATEGORIES_AND_CURRENCIES,
        ReportType.CATEGORY_MONTHLY,
      )
    }
  }

  var selectedReport by remember(isAccountLevel) { mutableStateOf(reportTypes.first()) }
  var showSortOptions by remember { mutableStateOf(false) }
  var selectedSort by remember { mutableStateOf(ReportSortOption.RECENT) }
  var filterByDateRange by remember { mutableStateOf(false) }

  val nowMillis = remember { System.currentTimeMillis() }
  val defaultStartMillis = remember {
    Calendar.getInstance().apply {
      set(Calendar.DAY_OF_MONTH, 1)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
    }.timeInMillis
  }
  var startDateMillis by remember { mutableStateOf(defaultStartMillis) }
  var endDateMillis by remember { mutableStateOf(nowMillis) }
  var pickingStartDate by remember { mutableStateOf(false) }
  var pickingEndDate by remember { mutableStateOf(false) }

  val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

  fun buildRequest(): ReportRequest {
    val start = if (filterByDateRange) startOfDay(startDateMillis) else null
    val end = if (filterByDateRange) endOfDay(endDateMillis) else null
    return ReportRequest(
      reportType = selectedReport,
      sortOption = if (showSortOptions) selectedSort else ReportSortOption.RECENT,
      startTimestamp = start,
      endTimestamp = end,
    )
  }

  val colors = MaterialTheme.modawenColors

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, colors.cardBorder),
      tonalElevation = if (colors.isDark) 0.dp else 6.dp,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("reports_dialog"),
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(18.dp),
      ) {
        // شريط عنوان نافذة التقارير
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.reports_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .background(ModawenBlue)
              .padding(vertical = 10.dp, horizontal = 16.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Icon(
            imageVector = Icons.Default.Share,
            contentDescription = null,
            tint = colors.accentBlue,
            modifier = Modifier.size(26.dp),
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // خيارات التقرير
        reportTypes.forEach { reportType ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable { selectedReport = reportType }
              .padding(vertical = 4.dp, horizontal = 4.dp),
          ) {
            RadioButton(
              selected = selectedReport == reportType,
              onClick = { selectedReport = reportType },
              colors = RadioButtonDefaults.colors(selectedColor = colors.accentBlue),
            )
            Text(
              text = reportType.titleAr,
              style = MaterialTheme.typography.bodyLarge,
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // خيار ترتيب التقرير
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { showSortOptions = !showSortOptions }
            .padding(vertical = 2.dp),
        ) {
          Checkbox(
            checked = showSortOptions,
            onCheckedChange = { showSortOptions = it },
            colors = CheckboxDefaults.colors(checkedColor = colors.accentBlue),
          )
          Text(
            text = stringResource(R.string.report_show_sort_options),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }

        AnimatedVisibility(visible = showSortOptions) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            ReportSortOption.entries.forEach { option ->
              FilterChip(
                selected = selectedSort == option,
                onClick = { selectedSort = option },
                label = { Text(option.labelAr, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = ModawenBlue,
                  selectedLabelColor = Color.White,
                  containerColor = MaterialTheme.colorScheme.surfaceVariant,
                  labelColor = MaterialTheme.colorScheme.onSurface,
                ),
                border = FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = selectedSort == option,
                  borderColor = colors.cardBorder,
                  selectedBorderColor = ModawenBlue,
                ),
              )
            }
          }
        }

        // خيار تحديد تاريخ الفترة
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { filterByDateRange = !filterByDateRange }
            .padding(vertical = 2.dp),
        ) {
          Checkbox(
            checked = filterByDateRange,
            onCheckedChange = { filterByDateRange = it },
            colors = CheckboxDefaults.colors(checkedColor = colors.accentBlue),
          )
          Text(
            text = stringResource(R.string.report_select_date_range),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }

        AnimatedVisibility(visible = filterByDateRange) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              onClick = { pickingStartDate = true },
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, colors.cardBorder),
              modifier = Modifier
                .weight(1f)
                .testTag("report_start_date_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.CalendarMonth,
                  contentDescription = null,
                  tint = colors.accentBlue,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "من: ${dateFmt.format(Date(startDateMillis))}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }

            Surface(
              onClick = { pickingEndDate = true },
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, colors.cardBorder),
              modifier = Modifier
                .weight(1f)
                .testTag("report_end_date_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.CalendarMonth,
                  contentDescription = null,
                  tint = colors.accentBlue,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "إلى: ${dateFmt.format(Date(endDateMillis))}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // أيقونات التصدير المباشر: PDF / Excel / WhatsApp
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              onExport(ReportExportFormat.PDF, buildRequest())
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = DebitRed,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("export_pdf_button"),
          ) {
            Icon(
              imageVector = Icons.Default.PictureAsPdf,
              contentDescription = "PDF",
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("PDF")
          }

          Button(
            onClick = {
              onExport(ReportExportFormat.EXCEL_CSV, buildRequest())
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = CreditGreen,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("export_excel_button"),
          ) {
            Icon(
              imageVector = Icons.Default.TableChart,
              contentDescription = "Excel",
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Excel")
          }

          Button(
            onClick = {
              onExport(ReportExportFormat.WHATSAPP, buildRequest())
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = Color(0xFF25D366),
              contentColor = Color.White,
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("export_whatsapp_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Chat,
              contentDescription = "واتساب",
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("واتساب", maxLines = 1)
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.align(Alignment.End),
        ) {
          Text("إغلاق")
        }
      }
    }
  }

  if (pickingStartDate) {
    val state = rememberDatePickerState(initialSelectedDateMillis = startDateMillis)
    DatePickerDialog(
      onDismissRequest = { pickingStartDate = false },
      confirmButton = {
        TextButton(onClick = {
          state.selectedDateMillis?.let { startDateMillis = it }
          pickingStartDate = false
        }) { Text("تأكيد") }
      },
      dismissButton = {
        TextButton(onClick = { pickingStartDate = false }) { Text("إلغاء") }
      },
    ) {
      DatePicker(state = state)
    }
  }

  if (pickingEndDate) {
    val state = rememberDatePickerState(initialSelectedDateMillis = endDateMillis)
    DatePickerDialog(
      onDismissRequest = { pickingEndDate = false },
      confirmButton = {
        TextButton(onClick = {
          state.selectedDateMillis?.let { endDateMillis = it }
          pickingEndDate = false
        }) { Text("تأكيد") }
      },
      dismissButton = {
        TextButton(onClick = { pickingEndDate = false }) { Text("إلغاء") }
      },
    ) {
      DatePicker(state = state)
    }
  }
}

private fun startOfDay(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis
}

private fun endOfDay(millis: Long): Long {
  return Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
  }.timeInMillis
}
