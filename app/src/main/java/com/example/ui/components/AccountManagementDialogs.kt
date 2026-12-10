package com.example.ui.components

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.ContactPickerHelper
import com.example.model.AccountSummary
import com.example.model.CategoryWithCount
import com.example.model.CurrencyEntity
import com.example.ui.theme.DebitRed
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * حقل إدخال رقم الهاتف مع زر اختيار مباشر من جهات الاتصال في الهاتف.
 */
@Composable
fun PhoneNumberWithContactPickerField(
  phone: String,
  onPhoneChange: (String) -> Unit,
  onContactNamePicked: (String) -> Unit = {},
  onPickFailed: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val contactPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val uri = result.data?.data
      if (uri != null) {
        val picked = ContactPickerHelper.extractContactFromUri(context, uri)
        if (picked != null) {
          onPhoneChange(picked.phoneNumber)
          val name = picked.displayName
          if (!name.isNullOrBlank()) {
            onContactNamePicked(name)
          }
        } else {
          onPickFailed()
        }
      }
    }
  }

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedTextField(
      value = phone,
      onValueChange = onPhoneChange,
      label = { Text("رقم الهاتف") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
      singleLine = true,
      modifier = Modifier
        .weight(1f)
        .testTag("account_phone_input"),
    )
    val colors = MaterialTheme.modawenColors
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = colors.blueContainer,
      border = BorderStroke(1.dp, colors.cardBorder),
      modifier = Modifier.size(52.dp),
    ) {
      IconButton(
        onClick = {
          runCatching {
            contactPickerLauncher.launch(ContactPickerHelper.createPhonePickIntent())
          }.onFailure {
            onPickFailed()
          }
        },
        modifier = Modifier
          .size(52.dp)
          .testTag("pick_contact_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Contacts,
          contentDescription = "اختيار رقم من جهات الاتصال",
          tint = colors.accentBlue,
        )
      }
    }
  }
}

/**
 * نافذة خيارات الحساب عند الضغط على بطاقة العميل أو المحل في القائمة الرئيسية.
 */
@Composable
fun AccountOptionsDialog(
  account: AccountSummary,
  creditLabel: String,
  debitLabel: String,
  onOpenDetails: () -> Unit,
  onAddTransaction: () -> Unit,
  onEditAccount: () -> Unit,
  onDeleteAccount: () -> Unit,
  onDismiss: () -> Unit,
) {
  val isCredit = account.netBalance > 0.0
  val isDebit = account.netBalance < 0.0
  val balanceText = when {
    isCredit -> "$creditLabel ${formatMoney(account.netBalance)} ${account.currencyName}"
    isDebit -> "$debitLabel ${formatMoney(abs(account.netBalance))} ${account.currencyName}"
    else -> "متزن (0 ${account.currencyName})"
  }

  val dialogColors = MaterialTheme.modawenColors
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, dialogColors.cardBorder),
      tonalElevation = 6.dp,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("account_options_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.horizontalGradient(
                colors = listOf(dialogColors.topBarStart, dialogColors.topBarEnd),
              )
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = Color.White,
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = account.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Default.Phone,
                  contentDescription = null,
                  tint = Color.White.copy(alpha = 0.85f),
                  modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = account.phoneNumber.ifBlank { "بدون رقم هاتف" },
                  style = MaterialTheme.typography.labelMedium,
                  color = Color.White.copy(alpha = 0.9f),
                )
              }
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

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val colors = MaterialTheme.modawenColors
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = when {
              isCredit -> colors.creditContainer
              isDebit -> colors.debitContainer
              else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "الرصيد الحالي (${account.transactionCount} عملية)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = balanceText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = when {
                  isCredit -> colors.creditText
                  isDebit -> colors.debitText
                  else -> MaterialTheme.colorScheme.onSurface
                },
              )
            }
          }

          AccountOptionTile(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = "عرض كشف الحساب والعمليات",
            subtitle = "استعراض القيود، التصدير، والمراسلة",
            tint = colors.accentBlue,
            containerColor = colors.blueContainer,
            testTag = "account_option_open_details",
            onClick = onOpenDetails,
          )

          AccountOptionTile(
            icon = Icons.Default.AddCircleOutline,
            title = "إضافة عملية جديدة",
            subtitle = "تقييد مبلغ ($debitLabel أو $creditLabel) لهذا الحساب",
            tint = colors.creditText,
            containerColor = colors.creditContainer,
            testTag = "account_option_add_tx",
            onClick = onAddTransaction,
          )

          AccountOptionTile(
            icon = Icons.Default.Edit,
            title = "تعديل بيانات العميل",
            subtitle = "تعديل الاسم أو رقم الهاتف من جهات الاتصال",
            tint = colors.accentBlue,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            testTag = "account_option_edit",
            onClick = onEditAccount,
          )

          HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

          AccountOptionTile(
            icon = Icons.Default.DeleteForever,
            title = "حذف الحساب نهائياً",
            subtitle = "إزالة الحساب وجميع عملياته مع تأكيد الحذف",
            tint = colors.debitText,
            containerColor = colors.debitContainer,
            testTag = "account_option_delete",
            onClick = onDeleteAccount,
          )
        }
      }
    }
  }
}

@Composable
private fun AccountOptionTile(
  icon: ImageVector,
  title: String,
  subtitle: String,
  tint: Color,
  containerColor: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = containerColor,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(24.dp),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Bold,
          color = tint,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/**
 * نافذة تعديل بيانات العميل / المحل (الاسم، رقم الهاتف مع منتقي جهات الاتصال، التصنيف، العملة).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAccountDialog(
  initialName: String,
  initialPhone: String,
  initialCategoryId: Long,
  initialCurrencyId: Long,
  categories: List<CategoryWithCount> = emptyList(),
  currencies: List<CurrencyEntity> = emptyList(),
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    phoneNumber: String,
    categoryId: Long,
    currencyId: Long,
  ) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }
  var phone by remember(initialPhone) { mutableStateOf(initialPhone) }
  var selectedCategoryId by remember(initialCategoryId) { mutableLongStateOf(initialCategoryId) }
  var selectedCurrencyId by remember(initialCurrencyId) { mutableLongStateOf(initialCurrencyId) }
  var catExpanded by remember { mutableStateOf(false) }
  var curExpanded by remember { mutableStateOf(false) }

  val selectedCategoryName = categories.firstOrNull { it.category.id == selectedCategoryId }?.category?.name
  val selectedCurrencyName = currencies.firstOrNull { it.id == selectedCurrencyId }?.name

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = "تعديل بيانات العميل",
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .testTag("edit_account_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم العميل / المحل") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("edit_account_name_input"),
        )

        PhoneNumberWithContactPickerField(
          phone = phone,
          onPhoneChange = { phone = it },
          onContactNamePicked = { pickedName ->
            if (name.isBlank()) name = pickedName
          },
        )

        if (categories.isNotEmpty()) {
          ExposedDropdownMenuBox(
            expanded = catExpanded,
            onExpandedChange = { catExpanded = !catExpanded },
          ) {
            OutlinedTextField(
              value = selectedCategoryName.orEmpty(),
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
                    selectedCategoryId = item.category.id
                    catExpanded = false
                  },
                )
              }
            }
          }
        }

        if (currencies.isNotEmpty()) {
          ExposedDropdownMenuBox(
            expanded = curExpanded,
            onExpandedChange = { curExpanded = !curExpanded },
          ) {
            OutlinedTextField(
              value = selectedCurrencyName.orEmpty(),
              onValueChange = {},
              readOnly = true,
              label = { Text("العملة الافتراضية للحساب") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = curExpanded) },
              modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            )
            ExposedDropdownMenu(
              expanded = curExpanded,
              onDismissRequest = { curExpanded = false },
            ) {
              currencies.forEach { cur ->
                DropdownMenuItem(
                  text = { Text(cur.name) },
                  onClick = {
                    selectedCurrencyId = cur.id
                    curExpanded = false
                  },
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(name, phone, selectedCategoryId, selectedCurrencyId)
        },
        enabled = name.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
        modifier = Modifier.testTag("save_edited_account_button"),
      ) {
        Text("حفظ التعديلات")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("إلغاء")
      }
    },
  )
}

/**
 * تنبيه تأكيدي قبل حذف الحساب وجميع عملياته نهائياً.
 */
@Composable
fun ConfirmDeleteAccountDialog(
  accountName: String,
  transactionCount: Int,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Default.WarningAmber,
        contentDescription = null,
        tint = MaterialTheme.modawenColors.debitText,
        modifier = Modifier.size(34.dp),
      )
    },
    title = {
      Text(
        text = "تأكيد حذف الحساب",
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.modawenColors.debitText,
      )
    },
    text = {
      Text(
        text = buildString {
          append("هل أنت متأكد من حذف حساب «$accountName» نهائياً؟\n\n")
          append("سيؤدي هذا الإجراء إلى حذف جميع العمليات المسجلة لهذا الحساب ")
          append("($transactionCount عملية) ولا يمكن التراجع عنه لاحقاً.")
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("confirm_delete_account_dialog"),
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(containerColor = DebitRed),
        modifier = Modifier.testTag("confirm_delete_account_button"),
      ) {
        Text("حذف نهائي", color = Color.White, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("إلغاء")
      }
    },
  )
}

private fun formatMoney(value: Double): String {
  return NumberFormat.getNumberInstance(Locale.US).apply {
    maximumFractionDigits = 2
    minimumFractionDigits = 0
  }.format(value)
}
