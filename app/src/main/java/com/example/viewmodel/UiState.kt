package com.example.viewmodel

/**
 * حالة واجهة المستخدم الموحدة وفق نمط MVVM.
 */
sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String, val throwable: Throwable? = null) : UiState<Nothing>
}
