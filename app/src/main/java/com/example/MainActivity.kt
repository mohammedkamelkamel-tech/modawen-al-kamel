package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainScreen
import com.example.ui.theme.ModawenAlKamelTheme
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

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
        MainScreen(viewModel = mainViewModel)
      }
    }
  }
}
