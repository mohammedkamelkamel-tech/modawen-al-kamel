package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * أداة التحقق من توفر الاتصال الفعلي بالإنترنت قبل محاولة رفع النسخ الاحتياطية السحابية.
 */
object NetworkConnectivityHelper {

  fun isInternetConnected(context: Context): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return@runCatching false
      val activeNetwork = cm.activeNetwork ?: return@runCatching false
      val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching false
      val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      val hasTransport = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
      hasInternet && hasTransport
    }.getOrDefault(false)
  }
}
