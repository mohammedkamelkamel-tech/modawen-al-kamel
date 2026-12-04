package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.TransactionType
import com.example.ui.theme.CreditGreen
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import com.example.viewmodel.BatchDispatchStatus
import com.example.viewmodel.BatchNotificationQueueState
import com.example.viewmodel.PendingBatchNotification
import java.text.NumberFormat
import java.util.Locale

@Composable
fun BatchNotificationQueueDialog(
  queue: BatchNotificationQueueState,
  onDispatchNext: () -> Unit,
  onDispatchItem: (Long) -> Unit,
  onSkipItem: (Long) -> Unit,
  onToggleAutoAdvance: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val totalCount = queue.items.size.coerceAtLeast(1)
  val completedCount = queue.items.count { it.status != BatchDispatchStatus.PENDING }
  val progress = completedCount.toFloat() / totalCount.toFloat()
  val nextPending = queue.nextPendingIndex?.let { queue.items.getOrNull(it) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 8.dp,
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .fillMaxHeight(0.84f)
        .testTag("batch_notification_queue_dialog"),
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
              imageVector = Icons.Default.NotificationsActive,
              contentDescription = null,
              tint = Color.White,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = "الإرسال التلقائي لإشعارات المحلات",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Text(
                text = "تم إرسال ${queue.dispatchedCount} من ${queue.items.size} • متبقي ${queue.pendingCount}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.92f),
              )
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "إغلاق",
              tint = Color.White,
            )
          }
        }

        val colors = MaterialTheme.modawenColors
        LinearProgressIndicator(
          progress = { progress },
          color = colors.creditText,
          trackColor = colors.blueContainer,
          modifier = Modifier.fillMaxWidth(),
        )

        Column(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // خيار التبديل التلقائي للمحل التالي عند الرجوع من واتساب
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.blueContainer,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "فتح إشعار المحل التالي تلقائياً عند العودة",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "بعد إرسال الرسالة في واتساب والرجوع للتطبيق سيُفتح المحل التالي مباشرة",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Switch(
                checked = queue.autoAdvanceOnReturn,
                onCheckedChange = onToggleAutoAdvance,
                modifier = Modifier.testTag("batch_auto_advance_switch"),
              )
            }
          }

          LazyColumn(
            modifier = Modifier
              .weight(1f)
              .testTag("batch_notification_items_list"),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(items = queue.items, key = { it.id }) { item ->
              BatchNotificationItemCard(
                item = item,
                isNext = nextPending?.id == item.id,
                onSendClick = { onDispatchItem(item.id) },
                onSkipClick = { onSkipItem(item.id) },
              )
            }
          }
        }

        HorizontalDivider()

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (nextPending != null) {
            TextButton(onClick = onDismiss) {
              Text("إغلاق")
            }
            Button(
              onClick = onDispatchNext,
              colors = ButtonDefaults.buttonColors(containerColor = CreditGreen),
              modifier = Modifier
                .weight(1f)
                .testTag("dispatch_next_batch_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "إرسال التالي: ${nextPending.account.name}",
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          } else {
            Button(
              onClick = onDismiss,
              colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("batch_notifications_done_button"),
            ) {
              Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "اكتملت جميع الإشعارات — إغلاق",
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
private fun BatchNotificationItemCard(
  item: PendingBatchNotification,
  isNext: Boolean,
  onSendClick: () -> Unit,
  onSkipClick: () -> Unit,
) {
  val isDispatched = item.status == BatchDispatchStatus.DISPATCHED
  val isSkipped = item.status == BatchDispatchStatus.SKIPPED
  val colors = MaterialTheme.modawenColors

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(
      containerColor = when {
        isDispatched -> colors.creditContainer
        isNext -> colors.blueContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
      }
    ),
    modifier = Modifier
      .fillMaxWidth()
      .border(
        width = 1.dp,
        color = when {
          isDispatched -> colors.creditText.copy(alpha = 0.55f)
          isNext -> colors.accentBlue.copy(alpha = 0.7f)
          else -> colors.cardBorder
        },
        shape = RoundedCornerShape(12.dp),
      )
      .testTag("batch_notify_card_${item.id}"),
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
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.account.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = buildString {
              append(item.channel.labelAr)
              append(" • ")
              append(item.account.phoneNumber.ifBlank { "بدون رقم مسجل" })
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Column(horizontalAlignment = Alignment.End) {
          val isCredit = item.latestTransaction.type == TransactionType.CREDIT
          val txTypeLabel = if (isCredit) item.settings.creditLabel else item.settings.debitLabel
          Text(
            text = "${formatMoney(item.latestTransaction.amount)} ${item.account.currencyName} ($txTypeLabel)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (isCredit) colors.creditText else colors.debitText,
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = when {
              isDispatched -> colors.creditContainer
              isSkipped -> MaterialTheme.colorScheme.surfaceVariant
              else -> colors.blueContainer
            },
          ) {
            Text(
              text = when {
                isDispatched -> "تم الإرسال ✓"
                isSkipped -> "تم التخطي"
                isNext -> "التالي الآن"
                else -> "قيد الانتظار"
              },
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = when {
                isDispatched -> colors.creditText
                isSkipped -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> colors.accentBlue
              },
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
      }

      Text(
        text = item.previewMessage,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 6,
        overflow = TextOverflow.Ellipsis,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (!isDispatched && !isSkipped) {
          TextButton(
            onClick = onSkipClick,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
          ) {
            Icon(
              imageVector = Icons.Default.SkipNext,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("تخطي", style = MaterialTheme.typography.labelMedium)
          }
        }
        OutlinedButton(
          onClick = onSendClick,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (isDispatched) "إعادة إرسال" else "إرسال الآن",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
          )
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
