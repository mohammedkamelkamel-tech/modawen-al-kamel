package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CategoryEntity
import com.example.model.CurrencyEntity
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import com.example.viewmodel.MainUiData

@Composable
fun CategoriesManagementScreen(
  data: MainUiData,
  onToggleCategory: (Long, Boolean) -> Unit,
  onAddCategory: (String) -> Unit,
  onRenameCategory: (CategoryEntity, String) -> Unit,
  onDeleteCategory: (CategoryEntity, Int) -> Unit,
  onBack: () -> Unit,
) {
  var showAddDialog by remember { mutableStateOf(false) }
  var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_categories),
    onBack = onBack,
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = ModawenBlue,
        contentColor = Color.White,
        modifier = Modifier.testTag("add_category_fab"),
      ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = "إضافة تصنيف")
      }
    },
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .testTag("categories_management_list"),
      ) {
        items(data.categories, key = { it.category.id }) { item ->
          val colors = MaterialTheme.modawenColors
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, colors.cardBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 1.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("category_manage_card_${item.category.id}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = item.category.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )

              Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.blueContainer,
              ) {
                Text(
                  text = item.accountCount.toString(),
                  style = MaterialTheme.typography.titleMedium,
                  color = colors.accentBlue,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
              }

              Spacer(modifier = Modifier.width(6.dp))

              IconButton(
                onClick = { editingCategory = item.category },
                modifier = Modifier.size(40.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "تعديل التصنيف",
                  tint = colors.accentBlue,
                  modifier = Modifier.size(20.dp),
                )
              }

              if (!item.category.isSystemDefault && item.accountCount == 0) {
                IconButton(
                  onClick = { onDeleteCategory(item.category, item.accountCount) },
                  modifier = Modifier.size(40.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "حذف التصنيف",
                    tint = colors.debitText,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }

              Switch(
                checked = item.category.isEnabled,
                onCheckedChange = { enabled -> onToggleCategory(item.category.id, enabled) },
                colors = SwitchDefaults.colors(checkedTrackColor = ModawenBlue),
                modifier = Modifier.testTag("category_switch_${item.category.id}"),
              )
            }
          }
        }
      }
    }

    if (showAddDialog) {
      CategoryFormDialog(
        title = "إضافة تصنيف جديد",
        initialName = "",
        confirmText = "إضافة",
        onDismiss = { showAddDialog = false },
        onSave = { name ->
          onAddCategory(name)
          showAddDialog = false
        },
      )
    }

    editingCategory?.let { category ->
      CategoryFormDialog(
        title = "تعديل اسم التصنيف",
        initialName = category.name,
        confirmText = "حفظ",
        onDismiss = { editingCategory = null },
        onSave = { newName ->
          onRenameCategory(category, newName)
          editingCategory = null
        },
      )
    }
  }
}

@Composable
fun CurrenciesManagementScreen(
  data: MainUiData,
  onSetDefault: (Long) -> Unit,
  onAddCurrency: (name: String, symbol: String, exchangeRate: Double, isDefault: Boolean) -> Unit,
  onUpdateCurrency: (CurrencyEntity, name: String, symbol: String, exchangeRate: Double) -> Unit,
  onDeleteCurrency: (CurrencyEntity, Int) -> Unit,
  onBack: () -> Unit,
) {
  var showAddDialog by remember { mutableStateOf(false) }
  var editingCurrency by remember { mutableStateOf<CurrencyEntity?>(null) }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_currencies),
    onBack = onBack,
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = ModawenBlue,
        contentColor = Color.White,
        modifier = Modifier.testTag("add_currency_fab"),
      ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = "إضافة عملة")
      }
    },
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .testTag("currencies_management_list"),
      ) {
        items(data.currencies, key = { it.currency.id }) { item ->
          val cur = item.currency
          val colors = MaterialTheme.modawenColors
          Card(
            onClick = { onSetDefault(cur.id) },
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, colors.cardBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 1.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("currency_manage_card_${cur.id}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = cur.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  if (cur.symbol.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = "(${cur.symbol})",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (cur.isDefault) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                      imageVector = Icons.Default.CheckCircle,
                      contentDescription = "العملة الافتراضية",
                      tint = colors.creditText,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                Text(
                  text = if (cur.isDefault) "العملة الافتراضية • سعر الصرف: ${cur.exchangeRate}"
                  else "اضغط لتعيينها كافتراضية • سعر الصرف: ${cur.exchangeRate}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.blueContainer,
              ) {
                Text(
                  text = item.accountCount.toString(),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = colors.accentBlue,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
              }

              Spacer(modifier = Modifier.width(4.dp))

              IconButton(
                onClick = { editingCurrency = cur },
                modifier = Modifier.size(40.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "تعديل العملة",
                  tint = colors.accentBlue,
                  modifier = Modifier.size(20.dp),
                )
              }

              if (!cur.isDefault && item.accountCount == 0) {
                IconButton(
                  onClick = { onDeleteCurrency(cur, item.accountCount) },
                  modifier = Modifier.size(40.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "حذف العملة",
                    tint = colors.debitText,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    if (showAddDialog) {
      CurrencyFormDialog(
        title = "إضافة عملة جديدة",
        initialName = "",
        initialSymbol = "",
        initialRate = "1.0",
        showDefaultToggle = true,
        confirmText = "إضافة",
        onDismiss = { showAddDialog = false },
        onSave = { name, symbol, rate, isDefault ->
          onAddCurrency(name, symbol, rate, isDefault)
          showAddDialog = false
        },
      )
    }

    editingCurrency?.let { cur ->
      CurrencyFormDialog(
        title = "تعديل العملة",
        initialName = cur.name,
        initialSymbol = cur.symbol,
        initialRate = cur.exchangeRate.toString(),
        showDefaultToggle = false,
        confirmText = "حفظ",
        onDismiss = { editingCurrency = null },
        onSave = { name, symbol, rate, _ ->
          onUpdateCurrency(cur, name, symbol, rate)
          editingCurrency = null
        },
      )
    }
  }
}

@Composable
private fun CategoryFormDialog(
  title: String,
  initialName: String,
  confirmText: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("اسم التصنيف") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("category_name_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onSave(name) },
        enabled = name.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
      ) { Text(confirmText) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@Composable
private fun CurrencyFormDialog(
  title: String,
  initialName: String,
  initialSymbol: String,
  initialRate: String,
  showDefaultToggle: Boolean,
  confirmText: String,
  onDismiss: () -> Unit,
  onSave: (name: String, symbol: String, rate: Double, isDefault: Boolean) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }
  var symbol by remember(initialSymbol) { mutableStateOf(initialSymbol) }
  var rateText by remember(initialRate) { mutableStateOf(initialRate) }
  var isDefault by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم العملة") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("currency_name_input"),
        )
        OutlinedTextField(
          value = symbol,
          onValueChange = { symbol = it },
          label = { Text("الرمز (اختياري)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = rateText,
          onValueChange = { rateText = it },
          label = { Text("سعر الصرف") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (showDefaultToggle) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Checkbox(checked = isDefault, onCheckedChange = { isDefault = it })
            Text("تعيين كعملة افتراضية")
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(name, symbol, rateText.toDoubleOrNull() ?: 1.0, isDefault)
        },
        enabled = name.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = ModawenBlue),
      ) { Text(confirmText) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}
