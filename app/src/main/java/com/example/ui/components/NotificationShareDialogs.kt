package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AccountNotificationOption
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors

/**
 * نافذة «حدد نوع الإشعار» المطابقة للتطبيق الأصلي:
 * تعرض إشعار الرصيد الإجمالي فقط متبوعاً بإشعارات جميع عمليات الحساب (من الأحدث للأقدم)
 * مع مربعات تحديد لاختيار إشعار واحد أو أكثر وزرّي «مشاركة» و«إلغاء».
 */
@Composable
fun SelectNotificationTypeDialog(
  options: List<AccountNotificationOption>,
  initialSelectedIds: Set<String> = emptySet(),
  onShareSelected: (List<AccountNotificationOption>) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  val selectedIds = remember(options, initialSelectedIds) {
    mutableStateListOf<String>().apply {
      val validIds = options.map { it.id }.toSet()
      addAll(initialSelectedIds.filter { it in validIds })
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      shadowElevation = 10.dp,
      border = if (colors.isDark) BorderStroke(1.dp, colors.cardBorder) else null,
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .widthIn(max = 460.dp)
        .testTag("select_notification_type_dialog"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // الترويسة الزرقاء المطابقة للتطبيق الأصلي: «حدد نوع الإشعار»
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .background(ModawenBlue, RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp, horizontal = 14.dp),
        ) {
          Text(
            text = "حدد نوع الإشعار",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
        }

        // شريط مساعدة سريع عند وجود أكثر من عملية لتحديد الكل أو إلغاء التحديد
        if (options.size > 2) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = if (selectedIds.isEmpty()) {
                "اختر إشعاراً واحداً أو أكثر (${options.size} متاح)"
              } else {
                "المحدد: ${selectedIds.size} من ${options.size}"
              },
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val allSelected = selectedIds.size == options.size
            TextButton(
              onClick = {
                selectedIds.clear()
                if (!allSelected) {
                  selectedIds.addAll(options.map { it.id })
                }
              },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.testTag("toggle_all_notifications_button"),
            ) {
              Text(
                text = if (allSelected) "إلغاء التحديد" else "تحديد الكل",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.accentBlue,
              )
            }
          }
        }

        // قائمة الإشعارات القابلة للتحديد (الرصيد فقط + كل عمليات الحساب)
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 430.dp)
            .testTag("notification_options_list"),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(items = options, key = { it.id }) { option ->
            val isChecked = option.id in selectedIds
            NotificationOptionCard(
              option = option,
              checked = isChecked,
              onToggle = {
                if (isChecked) {
                  selectedIds.remove(option.id)
                } else {
                  selectedIds.add(option.id)
                }
              },
            )
          }
        }

        // أزرار المشاركة والإلغاء السفلية المطابقة للتطبيق الأصلي
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Button(
            onClick = {
              val chosen = options.filter { it.id in selectedIds }
              if (chosen.isNotEmpty()) {
                onShareSelected(chosen)
              }
            },
            enabled = selectedIds.isNotEmpty(),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = ModawenBlue,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("share_selected_notifications_button"),
          ) {
            Text(
              text = if (selectedIds.size > 1) "مشاركة (${selectedIds.size})" else "مشاركة",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }

          Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = ModawenBlue,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("cancel_select_notification_button"),
          ) {
            Text(
              text = "إلغاء",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun NotificationOptionCard(
  option: AccountNotificationOption,
  checked: Boolean,
  onToggle: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (checked) colors.blueContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(
      width = if (checked) 1.5.dp else 1.dp,
      color = if (checked) ModawenBlue else colors.cardBorder,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onToggle)
      .testTag("notification_option_${option.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = option.titleLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = colors.accentBlue,
        )
        Text(
          text = option.messageText,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      Checkbox(
        checked = checked,
        onCheckedChange = { onToggle() },
        colors = CheckboxDefaults.colors(
          checkedColor = ModawenBlue,
          checkmarkColor = Color.White,
        ),
        modifier = Modifier.testTag("notification_checkbox_${option.id}"),
      )
    }
  }
}

/**
 * نافذة «حدد التطبيق المفضل للمشاركة» المطابقة للتطبيق الأصلي:
 * تتيح الاختيار المباشر بين «رسالة نصية» و«واتس اب».
 */
@Composable
fun PreferredShareAppDialog(
  onSelectSms: () -> Unit,
  onSelectWhatsApp: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = MaterialTheme.modawenColors
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      shadowElevation = 10.dp,
      border = if (colors.isDark) BorderStroke(1.dp, colors.cardBorder) else null,
      modifier = Modifier
        .fillMaxWidth(0.86f)
        .widthIn(max = 380.dp)
        .testTag("preferred_share_app_dialog"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "حدد التطبيق المفضل للمشاركة",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Start,
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        )

        ShareAppRadioRow(
          label = "رسالة نصية",
          onClick = onSelectSms,
          testTag = "share_via_sms_option",
        )
        ShareAppRadioRow(
          label = "واتس اب",
          onClick = onSelectWhatsApp,
          testTag = "share_via_whatsapp_option",
        )
      }
    }
  }
}

@Composable
private fun ShareAppRadioRow(
  label: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 52.dp)
      .clickable(onClick = onClick)
      .padding(horizontal = 4.dp, vertical = 6.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.width(12.dp))
    RadioButton(
      selected = false,
      onClick = onClick,
      colors = RadioButtonDefaults.colors(
        selectedColor = ModawenBlue,
        unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
      ),
    )
  }
}
