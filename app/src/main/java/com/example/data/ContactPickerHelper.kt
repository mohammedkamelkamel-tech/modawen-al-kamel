package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract

data class PickedContact(
  val displayName: String?,
  val phoneNumber: String,
)

/**
 * مساعد اختيار رقم الهاتف من جهات الاتصال عبر واجهة النظام القياسية
 * بدون الحاجة إلى طلب صلاحية READ_CONTACTS العريضة.
 */
object ContactPickerHelper {

  fun createPhonePickIntent(): Intent {
    return Intent(Intent.ACTION_PICK).apply {
      type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
    }
  }

  fun extractContactFromUri(context: Context, uri: Uri): PickedContact? {
    val projection = arrayOf(
      ContactsContract.CommonDataKinds.Phone.NUMBER,
      ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
    )
    return runCatching {
      context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val rawNumber = if (numberIdx >= 0) cursor.getString(numberIdx).orEmpty() else ""
        val displayName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null
        val cleaned = cleanPhoneNumber(rawNumber)
        if (cleaned.isBlank()) null
        else PickedContact(displayName = displayName, phoneNumber = cleaned)
      }
    }.getOrNull()
  }

  fun cleanPhoneNumber(raw: String): String {
    val stripped = raw
      .replace("\u200E", "")
      .replace("\u200F", "")
      .replace("\u202A", "")
      .replace("\u202B", "")
      .replace("\u202C", "")
      .replace("\u202D", "")
      .replace("\u202E", "")
      .trim()
    val hasPlus = stripped.startsWith("+")
    val digits = stripped.filter { it.isDigit() }
    return if (hasPlus && digits.isNotEmpty()) "+$digits" else digits
  }
}
