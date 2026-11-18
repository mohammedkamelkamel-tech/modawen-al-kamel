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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MessageDispatcher
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
import com.example.model.AutoMessageChannel
import com.example.model.AutoMessageRuleEntity
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import com.example.model.WhatsAppPreference
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors

private enum class TemplateFieldKey(val title: String) {
  INTRO("المقدمة"),
  BUSINESS_NAME("الإسم التجاري"),
  DEBIT_PHRASE("مدين"),
  CREDIT_PHRASE("دائن"),
  TOTAL_DEBIT_PHRASE("الإجمالي مدين"),
  TOTAL_CREDIT_PHRASE("الإجمالي دائن"),
}

@Composable
fun AutoMessagesScreen(
  settings: AppSettingsEntity,
  globalRule: AutoMessageRuleEntity?,
  onSaveSettings: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
  onSaveRule: (AutoMessageRuleEntity) -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val rule = globalRule ?: AutoMessageRuleEntity()
  var editingField by remember { mutableStateOf<TemplateFieldKey?>(null) }

  val samplePreview = remember(settings, rule.channel) {
    val sampleAccount = AccountSummary(
      id = 0L,
      name = "عميل تجريبي",
      categoryId = 1L,
      categoryName = "عام",
      currencyId = 1L,
      currencyName = "ريال",
      phoneNumber = "",
      creditCeiling = 0.0,
      isCreditCeilingEnabled = false,
      debitCeiling = 0.0,
      isDebitCeilingEnabled = false,
      openingBalance = 0.0,
      openingBalanceType = TransactionType.DEBIT,
      totalCredit = 10000.0,
      totalDebit = 25000.0,
      netBalance = -15000.0,
      transactionCount = 1,
    )
    val sampleTx = TransactionEntity(
      accountId = 0L,
      currencyId = 1L,
      amount = 5000.0,
      type = TransactionType.DEBIT,
      details = "بيد محمد ثابت",
    )
    val includeDetails = rule.channel == AutoMessageChannel.SMS_WITH_DETAILS ||
      rule.channel == AutoMessageChannel.WHATSAPP_WITH_DETAILS
    MessageDispatcher.formatBalanceNotification(
      account = sampleAccount,
      settings = settings,
      latestTransaction = sampleTx,
      includeDetails = includeDetails,
    )
  }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_auto_messages),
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
          .widthIn(max = 620.dp)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // القسم الأول: إعدادات إشعارات الرصيد
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          ),
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            SectionBlueHeader(title = "إعدادات إشعارات الرصيد")
            Spacer(modifier = Modifier.height(6.dp))

            AutoRuleCheckboxRow(
              label = "إرسال عند الضغط على زر الإرسال",
              checked = rule.sendOnButtonTap,
              onCheckedChange = { checked ->
                onSaveRule(rule.copy(sendOnButtonTap = checked))
              },
            )
            AutoRuleCheckboxRow(
              label = "تلقائي رسائل نصية (الرصيد)",
              checked = rule.isEnabled && rule.channel == AutoMessageChannel.SMS_BALANCE,
              onCheckedChange = { checked ->
                onSaveRule(
                  rule.copy(
                    isEnabled = checked,
                    channel = if (checked) AutoMessageChannel.SMS_BALANCE else AutoMessageChannel.NONE,
                  )
                )
              },
            )
            AutoRuleCheckboxRow(
              label = "تلقائي رسائل نصية (مع التفاصيل)",
              checked = rule.isEnabled && rule.channel == AutoMessageChannel.SMS_WITH_DETAILS,
              onCheckedChange = { checked ->
                onSaveRule(
                  rule.copy(
                    isEnabled = checked,
                    channel = if (checked) AutoMessageChannel.SMS_WITH_DETAILS else AutoMessageChannel.NONE,
                  )
                )
              },
            )
            AutoRuleCheckboxRow(
              label = "تلقائي رسائل واتس اب (الرصيد)",
              checked = rule.isEnabled && rule.channel == AutoMessageChannel.WHATSAPP_BALANCE,
              onCheckedChange = { checked ->
                onSaveRule(
                  rule.copy(
                    isEnabled = checked,
                    channel = if (checked) AutoMessageChannel.WHATSAPP_BALANCE else AutoMessageChannel.NONE,
                  )
                )
              },
            )
            AutoRuleCheckboxRow(
              label = "تلقائي رسائل واتس اب (مع التفاصيل)",
              checked = rule.isEnabled && rule.channel == AutoMessageChannel.WHATSAPP_WITH_DETAILS,
              onCheckedChange = { checked ->
                onSaveRule(
                  rule.copy(
                    isEnabled = checked,
                    channel = if (checked) AutoMessageChannel.WHATSAPP_WITH_DETAILS else AutoMessageChannel.NONE,
                  )
                )
              },
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "تحديد إصدار الواتس المفضل للرسائل:",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              val isStandard = settings.whatsappPreference == WhatsAppPreference.STANDARD
              FilterChip(
                selected = isStandard,
                onClick = {
                  onSaveSettings { it.copy(whatsappPreference = WhatsAppPreference.STANDARD) }
                },
                label = { Text("واتساب العادي") },
                colors = FilterChipDefaults.filterChipColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                  labelColor = MaterialTheme.colorScheme.onSurface,
                  selectedContainerColor = ModawenBlue,
                  selectedLabelColor = Color.White,
                ),
                border = FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = isStandard,
                  borderColor = MaterialTheme.modawenColors.cardBorder,
                  selectedBorderColor = ModawenBlue,
                ),
              )
              val isBusiness = settings.whatsappPreference == WhatsAppPreference.BUSINESS
              FilterChip(
                selected = isBusiness,
                onClick = {
                  onSaveSettings { it.copy(whatsappPreference = WhatsAppPreference.BUSINESS) }
                },
                label = { Text("واتساب للأعمال") },
                colors = FilterChipDefaults.filterChipColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                  labelColor = MaterialTheme.colorScheme.onSurface,
                  selectedContainerColor = ModawenBlue,
                  selectedLabelColor = Color.White,
                ),
                border = FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = isBusiness,
                  borderColor = MaterialTheme.modawenColors.cardBorder,
                  selectedBorderColor = ModawenBlue,
                ),
              )
            }
          }
        }

        // القسم الثاني: تغيير نصوص الإشعارات الإفتراضية
        SectionBlueHeader(title = "تغيير نصوص الإشعارات الإفتراضية")

        TemplateFieldRow(
          label = TemplateFieldKey.INTRO.title,
          value = settings.msgIntro,
          onEditClick = { editingField = TemplateFieldKey.INTRO },
          tag = "edit_template_intro",
        )
        TemplateFieldRow(
          label = TemplateFieldKey.BUSINESS_NAME.title,
          value = settings.msgBusinessName,
          onEditClick = { editingField = TemplateFieldKey.BUSINESS_NAME },
          tag = "edit_template_business",
        )
        TemplateFieldRow(
          label = TemplateFieldKey.DEBIT_PHRASE.title,
          value = settings.msgDebitPhrase,
          onEditClick = { editingField = TemplateFieldKey.DEBIT_PHRASE },
          tag = "edit_template_debit",
        )
        TemplateFieldRow(
          label = TemplateFieldKey.CREDIT_PHRASE.title,
          value = settings.msgCreditPhrase,
          onEditClick = { editingField = TemplateFieldKey.CREDIT_PHRASE },
          tag = "edit_template_credit",
        )
        TemplateFieldRow(
          label = TemplateFieldKey.TOTAL_DEBIT_PHRASE.title,
          value = settings.msgTotalDebitPhrase,
          onEditClick = { editingField = TemplateFieldKey.TOTAL_DEBIT_PHRASE },
          tag = "edit_template_total_debit",
        )
        TemplateFieldRow(
          label = TemplateFieldKey.TOTAL_CREDIT_PHRASE.title,
          value = settings.msgTotalCreditPhrase,
          onEditClick = { editingField = TemplateFieldKey.TOTAL_CREDIT_PHRASE },
          tag = "edit_template_total_credit",
        )

        // معاينة الرسالة المباشرة وتجربة الإرسال
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 2.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "معاينة نص الإشعار التلقائي:",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.modawenColors.accentBlue,
            )
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.background,
              border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = samplePreview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(12.dp),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  MessageDispatcher.sendViaWhatsApp(
                    context = context,
                    message = samplePreview,
                    preference = settings.whatsappPreference,
                  )
                },
                colors = ButtonDefaults.buttonColors(
                  containerColor = Color(0xFF25D366),
                  contentColor = Color.White,
                ),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Chat,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("تجربة عبر واتساب")
              }
              OutlinedButton(
                onClick = {
                  MessageDispatcher.sendViaSms(
                    context = context,
                    message = samplePreview,
                  )
                },
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Default.Sms,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("تجربة SMS")
              }
            }
          }
        }
      }
    }
  }

  editingField?.let { field ->
    val initialVal = when (field) {
      TemplateFieldKey.INTRO -> settings.msgIntro
      TemplateFieldKey.BUSINESS_NAME -> settings.msgBusinessName
      TemplateFieldKey.DEBIT_PHRASE -> settings.msgDebitPhrase
      TemplateFieldKey.CREDIT_PHRASE -> settings.msgCreditPhrase
      TemplateFieldKey.TOTAL_DEBIT_PHRASE -> settings.msgTotalDebitPhrase
      TemplateFieldKey.TOTAL_CREDIT_PHRASE -> settings.msgTotalCreditPhrase
    }
    var editedText by remember(field) { mutableStateOf(initialVal) }

    AlertDialog(
      onDismissRequest = { editingField = null },
      title = { Text("تعديل: ${field.title}") },
      text = {
        OutlinedTextField(
          value = editedText,
          onValueChange = { editedText = it },
          label = { Text(field.title) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val clean = editedText.trim()
            if (clean.isNotEmpty()) {
              onSaveSettings { current ->
                when (field) {
                  TemplateFieldKey.INTRO -> current.copy(msgIntro = clean)
                  TemplateFieldKey.BUSINESS_NAME -> current.copy(msgBusinessName = clean)
                  TemplateFieldKey.DEBIT_PHRASE -> current.copy(msgDebitPhrase = clean)
                  TemplateFieldKey.CREDIT_PHRASE -> current.copy(msgCreditPhrase = clean)
                  TemplateFieldKey.TOTAL_DEBIT_PHRASE -> current.copy(msgTotalDebitPhrase = clean)
                  TemplateFieldKey.TOTAL_CREDIT_PHRASE -> current.copy(msgTotalCreditPhrase = clean)
                }
              }
            }
            editingField = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
        ) {
          Text("حفظ")
        }
      },
      dismissButton = {
        TextButton(onClick = { editingField = null }) { Text("إلغاء") }
      },
    )
  }
}

@Composable
private fun SectionBlueHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
    color = Color.White,
    textAlign = TextAlign.Center,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(ModawenBlue)
      .padding(vertical = 10.dp, horizontal = 12.dp),
  )
}

@Composable
private fun AutoRuleCheckboxRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 2.dp),
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = CheckboxDefaults.colors(checkedColor = ModawenBlue),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

@Composable
private fun TemplateFieldRow(
  label: String,
  value: String,
  onEditClick: () -> Unit,
  tag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.width(105.dp),
    )
    Card(
      onClick = onEditClick,
      shape = RoundedCornerShape(10.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.modawenColors.cardBorder),
      elevation = CardDefaults.cardElevation(defaultElevation = if (MaterialTheme.modawenColors.isDark) 0.dp else 1.dp),
      modifier = Modifier
        .weight(1f)
        .testTag(tag),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = value,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onEditClick,
          modifier = Modifier.size(32.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "تعديل $label",
            tint = MaterialTheme.modawenColors.accentBlue,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
