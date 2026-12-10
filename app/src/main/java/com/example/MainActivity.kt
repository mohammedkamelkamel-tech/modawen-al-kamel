package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.BackupExecutionCoordinator
import com.example.ui.MainScreen
import com.example.ui.theme.ModawenAlKamelTheme
import com.example.viewmodel.MainViewModel

data class PendingDriveDeepLink(
  val id: Long,
  val openDriveSync: Boolean,
  val triggerDriveAuth: Boolean,
)

class MainActivity : ComponentActivity() {
  private var pendingDriveDeepLink by mutableStateOf<PendingDriveDeepLink?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    extractDriveDeepLink(intent)

    val app = application as ModawenApplication
    val viewModelFactory = MainViewModel.Factory(
      categoryRepository = app.categoryRepository,
      currencyRepository = app.currencyRepository,
      accountRepository = app.accountRepository,
      transactionRepository = app.transactionRepository,
      settingsRepository = app.settingsRepository,
    )

    setContent {
      ModawenAlKamelTheme {
        val mainViewModel: MainViewModel = viewModel(factory = viewModelFactory)
        MainScreen(
          viewModel = mainViewModel,
          pendingDriveDeepLink = pendingDriveDeepLink,
          onConsumeDriveDeepLink = { pendingDriveDeepLink = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractDriveDeepLink(intent)
  }

  private fun extractDriveDeepLink(sourceIntent: Intent?) {
    if (sourceIntent == null) return
    val openDrive = sourceIntent.getBooleanExtra(BackupExecutionCoordinator.EXTRA_OPEN_DRIVE_SYNC, false)
    val triggerAuth = sourceIntent.getBooleanExtra(BackupExecutionCoordinator.EXTRA_TRIGGER_DRIVE_AUTH, false)
    if (openDrive || triggerAuth) {
      pendingDriveDeepLink = PendingDriveDeepLink(
        id = System.nanoTime(),
        openDriveSync = openDrive || triggerAuth,
        triggerDriveAuth = triggerAuth,
      )
      sourceIntent.removeExtra(BackupExecutionCoordinator.EXTRA_OPEN_DRIVE_SYNC)
      sourceIntent.removeExtra(BackupExecutionCoordinator.EXTRA_TRIGGER_DRIVE_AUTH)
    }
  }
}
