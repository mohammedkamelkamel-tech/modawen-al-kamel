package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * مخزن داخلي لصور الهوية البصرية للتقارير (الشعار، التوقيع، الختم).
 * ينسخ الصور المختارة عبر منتقي الصور (Photo Picker) إلى التخزين الداخلي للتطبيق
 * لضمان استمرار صلاحية القراءة بعد إعادة التشغيل وأثناء تصدير ملفات الـ PDF.
 */
object ProfileBrandingStore {

  private const val BRANDING_DIR = "branding"

  fun savePickedImage(
    context: Context,
    sourceUri: Uri,
    prefix: String,
    maxDimensionPx: Int = 512,
    previousPath: String? = null,
  ): String? {
    return runCatching {
      val decoded = decodeSampledFromUri(context, sourceUri, maxDimensionPx) ?: return null
      val scaled = scaleDownIfNeeded(decoded, maxDimensionPx)
      if (scaled !== decoded) {
        decoded.recycle()
      }

      val dir = File(context.filesDir, BRANDING_DIR).apply { mkdirs() }
      val target = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
      FileOutputStream(target).use { out ->
        scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
      }
      scaled.recycle()

      deleteBrandingFile(context, previousPath)
      target.absolutePath
    }.getOrNull()
  }

  fun saveSignatureBitmap(
    context: Context,
    bitmap: Bitmap,
    previousPath: String? = null,
  ): String? {
    return runCatching {
      val dir = File(context.filesDir, BRANDING_DIR).apply { mkdirs() }
      val target = File(dir, "signature_${System.currentTimeMillis()}.png")
      FileOutputStream(target).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
      deleteBrandingFile(context, previousPath)
      target.absolutePath
    }.getOrNull()
  }

  fun deleteBrandingFile(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    runCatching {
      val brandingDir = File(context.filesDir, BRANDING_DIR).canonicalPath
      val file = File(path)
      if (file.exists() && file.canonicalPath.startsWith(brandingDir)) {
        file.delete()
      }
    }
  }

  fun loadBitmap(
    context: Context,
    pathOrUri: String?,
    @DrawableRes fallbackResId: Int? = null,
    maxDimensionPx: Int = 512,
  ): Bitmap? {
    if (!pathOrUri.isNullOrBlank()) {
      val fromFile = runCatching {
        val file = File(pathOrUri)
        if (file.exists() && file.isFile) {
          decodeSampledFromFile(file, maxDimensionPx)
        } else if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
          decodeSampledFromUri(context, Uri.parse(pathOrUri), maxDimensionPx)
        } else {
          null
        }
      }.getOrNull()
      if (fromFile != null) return fromFile
    }

    if (fallbackResId != null) {
      return runCatching {
        BitmapFactory.decodeResource(context.resources, fallbackResId)
      }.getOrNull()
    }
    return null
  }

  private fun decodeSampledFromFile(file: File, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val opts = BitmapFactory.Options().apply {
      inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
    }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
  }

  private fun decodeSampledFromUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val opts = BitmapFactory.Options().apply {
      inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
    }
    return context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, opts)
    }
  }

  private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var sampleSize = 1
    var halfW = width / 2
    var halfH = height / 2
    while (halfW / sampleSize >= maxDim || halfH / sampleSize >= maxDim) {
      sampleSize *= 2
    }
    return sampleSize.coerceAtLeast(1)
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
    val largest = max(bitmap.width, bitmap.height)
    if (largest <= maxDim) return bitmap
    val ratio = maxDim.toFloat() / largest.toFloat()
    val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
    val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
  }
}
