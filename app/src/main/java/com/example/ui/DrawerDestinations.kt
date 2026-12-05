package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
  PersonalProfileScreen(
    settings = settings,
    onSave = onSave,
    onBack = onBack,
  )
}
