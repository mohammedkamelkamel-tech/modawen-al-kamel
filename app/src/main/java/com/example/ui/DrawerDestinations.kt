package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppSettingsEntity
import com.example.ui.theme.ModawenBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawerDestinationScaffold(
  title: String,
  onBack: () -> Unit,
  floatingActionButton: @Composable () -> Unit = {},
  content: @Composable (PaddingValues) -> Unit,
) {
  BackHandler(onBack = onBack)
  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = { Text(text = title, fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("destination_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.navigate_back_desc),
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = ModawenBlue,
          titleContentColor = Color.White,
          navigationIconContentColor = Color.White,
        ),
      )
    },
    floatingActionButton = floatingActionButton,
    content = content,
  )
}

@Composable
fun PersonalProfileDestination(
  settings: AppSettingsEntity,
  onSave: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
  onBack: () -> Unit,
) {
  var nameAr by remember(settings) { mutableStateOf(settings.businessNameAr) }
  var nameEn by remember(settings) { mutableStateOf(settings.businessNameEn) }
  var addrAr by remember(settings) { mutableStateOf(settings.businessAddressAr) }
  var addrEn by remember(settings) { mutableStateOf(settings.businessAddressEn) }
  var phone by remember(settings) { mutableStateOf(settings.businessPhone) }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_personal_profile),
    onBack = onBack,
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp)
        .widthIn(max = 600.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "البيانات التي تظهر في ترويسة التقارير",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      OutlinedTextField(
        value = nameAr,
        onValueChange = { nameAr = it },
        label = { Text("الإسم (عربي)") },
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = nameEn,
        onValueChange = { nameEn = it },
        label = { Text("الإسم (إنجليزي)") },
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = addrAr,
        onValueChange = { addrAr = it },
        label = { Text("العنوان (عربي)") },
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = addrEn,
        onValueChange = { addrEn = it },
        label = { Text("العنوان (إنجليزي)") },
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = phone,
        onValueChange = { phone = it },
        label = { Text("رقم الهاتف") },
        modifier = Modifier.fillMaxWidth(),
      )
      Button(
        onClick = {
          onSave {
            it.copy(
              businessNameAr = nameAr.trim(),
              businessNameEn = nameEn.trim(),
              businessAddressAr = addrAr.trim(),
              businessAddressEn = addrEn.trim(),
              businessPhone = phone.trim(),
            )
          }
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("save_profile_button"),
      ) {
        Icon(imageVector = Icons.Default.Save, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("حفظ البيانات")
      }
    }
  }
}
