package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.license.LicenseUiState
import com.example.data.license.LicenseVerificationResult
import com.example.data.license.OfflineLicenseConfig
import com.example.data.license.OfflineLicenseStore
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LicenseActivationScreen(
  state: LicenseUiState.Unlicensed,
  onLicenseActivated: (LicenseUiState.Active) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colors = MaterialTheme.modawenColors
  var tokenInput by remember { mutableStateOf("") }
  var feedbackError by remember(state.statusMessageAr) { mutableStateOf(state.statusMessageAr) }
  var feedbackSuccess by remember { mutableStateOf<String?>(null) }

  val importLicenseLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    OfflineLicenseStore.readLicenseFileSafely(context, uri)
      .onSuccess { content ->
        tokenInput = content
        feedbackError = null
        feedbackSuccess = "تم تحميل محتوى ملف الترخيص؛ اضغط «تفعيل الترخيص» للمتابعة."
      }
      .onFailure { err ->
        feedbackSuccess = null
        feedbackError = err.localizedMessage ?: "تعذر قراءة ملف الترخيص."
      }
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    modifier = modifier.fillMaxSize(),
  ) { innerPadding ->
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .imePadding()
        .verticalScroll(rememberScrollState()),
    ) {
      // ترويسة مميزة بالهوية البصرية لمدونة الكامل
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            brush = Brush.verticalGradient(
              colors = listOf(colors.topBarStart, colors.topBarEnd),
            ),
          )
          .statusBarsPadding()
          .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.widthIn(max = 540.dp),
        ) {
          Box(
            contentAlignment = Alignment.BottomEnd,
            modifier = Modifier.size(88.dp),
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_app_logo),
              contentDescription = stringResource(R.string.app_name),
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .size(84.dp)
                .align(Alignment.Center),
            )
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White),
            ) {
              Icon(
                imageVector = Icons.Default.Key,
                contentDescription = null,
                tint = ModawenBlue,
                modifier = Modifier.size(18.dp),
              )
            }
          }

          Text(
            text = stringResource(R.string.license_activation_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
          )
          Text(
            text = stringResource(R.string.license_activation_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.92f),
            textAlign = TextAlign.Center,
          )

          Surface(
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
          ) {
            Text(
              text = if (state.expiredPayload != null) {
                stringResource(R.string.license_status_expired)
              } else {
                stringResource(R.string.license_status_unlicensed)
              },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .padding(horizontal = 16.dp, vertical = 20.dp)
          .navigationBarsPadding(),
      ) {
        FixedDeviceIdCard(
          deviceId = state.deviceId,
          onCopied = {
            feedbackError = null
            feedbackSuccess = context.getString(R.string.license_device_id_copied)
          },
          onShare = { shareDeviceId(context, state.deviceId) },
        )

        LicenseInputCard(
          tokenInput = tokenInput,
          onTokenChange = {
            tokenInput = it
            feedbackError = null
          },
          onPasteFromClipboard = {
            val pasted = readClipboardText(context)
            if (!pasted.isNullOrBlank()) {
              tokenInput = pasted
              feedbackError = null
              feedbackSuccess = "تم لصق كود الترخيص من الحافظة."
            } else {
              feedbackError = "الحافظة فارغة حالياً."
            }
          },
          onImportFile = { importLicenseLauncher.launch(arrayOf("*/*")) },
          onActivate = {
            when (val result = OfflineLicenseStore.activateLicense(context, tokenInput)) {
              is LicenseVerificationResult.Valid -> {
                feedbackError = null
                feedbackSuccess = context.getString(R.string.license_activated_success)
                val updated = OfflineLicenseStore.evaluateCurrentState(context)
                if (updated is LicenseUiState.Active) {
                  onLicenseActivated(updated)
                }
              }
              is LicenseVerificationResult.Expired -> {
                feedbackSuccess = null
                feedbackError = result.reasonAr
              }
              is LicenseVerificationResult.Invalid -> {
                feedbackSuccess = null
                feedbackError = result.reasonAr
              }
            }
          },
          actionLabel = stringResource(R.string.license_activate_button),
          feedbackError = feedbackError,
          feedbackSuccess = feedbackSuccess,
        )
      }
    }
  }
}

@Composable
fun LicenseDetailsScreen(
  state: LicenseUiState.Active,
  onLicenseUpdated: (LicenseUiState.Active) -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val colors = MaterialTheme.modawenColors
  var tokenInput by remember { mutableStateOf("") }
  var feedbackError by remember { mutableStateOf<String?>(null) }
  var feedbackSuccess by remember { mutableStateOf<String?>(null) }

  val importLicenseLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    OfflineLicenseStore.readLicenseFileSafely(context, uri)
      .onSuccess { content ->
        tokenInput = content
        feedbackError = null
        feedbackSuccess = "تم تحميل ملف الترخيص الجديد؛ اضغط «تحديث الترخيص» للتفعيل."
      }
      .onFailure { err ->
        feedbackSuccess = null
        feedbackError = err.localizedMessage ?: "تعذر قراءة ملف الترخيص."
      }
  }

  val activatedDateText = remember(state.activatedAtMillis) {
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(state.activatedAtMillis))
  }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_license_info),
    onBack = onBack,
  ) { innerPadding ->
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .imePadding()
        .verticalScroll(rememberScrollState()),
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .padding(horizontal = 16.dp, vertical = 16.dp)
          .navigationBarsPadding(),
      ) {
        // بطاقة حالة الترخيص المفعّل
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, colors.creditText.copy(alpha = 0.45f)),
          elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 2.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("license_active_status_card"),
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(18.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(colors.creditContainer),
              ) {
                Icon(
                  imageVector = Icons.Default.VerifiedUser,
                  contentDescription = null,
                  tint = colors.creditText,
                  modifier = Modifier.size(24.dp),
                )
              }
              Column {
                Text(
                  text = stringResource(R.string.license_status_active),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = colors.creditText,
                )
                Text(
                  text = "تحقق محلي بتوقيع Ed25519 (لا يتطلب إنترنت)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            HorizontalDivider(color = colors.cardBorder)

            LicenseInfoRow(
              label = "نوع الترخيص",
              value = state.payload.plan.ifBlank { "نسخة كاملة" },
            )
            if (state.payload.holder.isNotBlank()) {
              LicenseInfoRow(label = "المرخّص له", value = state.payload.holder)
            }
            if (state.payload.issuedAt.isNotBlank()) {
              LicenseInfoRow(label = "تاريخ الإصدار", value = state.payload.issuedAt)
            }
            LicenseInfoRow(
              label = "الصلاحية",
              value = state.payload.expiresAt ?: stringResource(R.string.license_lifetime_label),
            )
            LicenseInfoRow(label = "تاريخ التفعيل", value = activatedDateText)
            LicenseInfoRow(
              label = "معرّف التطبيق",
              value = OfflineLicenseConfig.EXPECTED_APP_ID,
              isMonospaceLtr = true,
            )
          }
        }

        FixedDeviceIdCard(
          deviceId = state.deviceId,
          onCopied = {
            feedbackError = null
            feedbackSuccess = context.getString(R.string.license_device_id_copied)
          },
          onShare = { shareDeviceId(context, state.deviceId) },
        )

        LicenseInputCard(
          tokenInput = tokenInput,
          onTokenChange = {
            tokenInput = it
            feedbackError = null
          },
          onPasteFromClipboard = {
            val pasted = readClipboardText(context)
            if (!pasted.isNullOrBlank()) {
              tokenInput = pasted
              feedbackError = null
              feedbackSuccess = "تم لصق كود الترخيص الجديد."
            } else {
              feedbackError = "الحافظة فارغة حالياً."
            }
          },
          onImportFile = { importLicenseLauncher.launch(arrayOf("*/*")) },
          onActivate = {
            when (val result = OfflineLicenseStore.activateLicense(context, tokenInput)) {
              is LicenseVerificationResult.Valid -> {
                tokenInput = ""
                feedbackError = null
                feedbackSuccess = "تم تحديث وتفعيل الترخيص بنجاح."
                val updated = OfflineLicenseStore.evaluateCurrentState(context)
                if (updated is LicenseUiState.Active) {
                  onLicenseUpdated(updated)
                }
              }
              is LicenseVerificationResult.Expired -> {
                feedbackSuccess = null
                feedbackError = result.reasonAr
              }
              is LicenseVerificationResult.Invalid -> {
                feedbackSuccess = null
                feedbackError = result.reasonAr
              }
            }
          },
          actionLabel = stringResource(R.string.license_update_button),
          cardTitle = "تجديد أو استبدال الترخيص",
          feedbackError = feedbackError,
          feedbackSuccess = feedbackSuccess,
        )
      }
    }
  }
}

@Composable
private fun FixedDeviceIdCard(
  deviceId: String,
  onCopied: () -> Unit,
  onShare: () -> Unit,
) {
  val context = LocalContext.current
  val colors = MaterialTheme.modawenColors

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, colors.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("license_device_id_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
    ) {
      Text(
        text = stringResource(R.string.license_device_id_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = colors.accentBlue,
      )
      Text(
        text = stringResource(R.string.license_device_id_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.neutralBadgeBg,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
            text = deviceId,
            style = MaterialTheme.typography.bodyMedium.copy(
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 14.dp)
              .testTag("license_device_id_text"),
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Button(
          onClick = {
            copyToClipboard(context, "Device ID", deviceId)
            onCopied()
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = ModawenBlue,
            contentColor = Color.White,
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("copy_device_id_button"),
        ) {
          Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.license_copy_device_id),
            fontWeight = FontWeight.Bold,
          )
        }

        OutlinedButton(
          onClick = onShare,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.55f)),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("share_device_id_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Share,
            contentDescription = null,
            tint = colors.accentBlue,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.license_share_device_id),
            color = colors.accentBlue,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
private fun LicenseInputCard(
  tokenInput: String,
  onTokenChange: (String) -> Unit,
  onPasteFromClipboard: () -> Unit,
  onImportFile: () -> Unit,
  onActivate: () -> Unit,
  actionLabel: String,
  cardTitle: String = "إدخال كود الترخيص",
  feedbackError: String?,
  feedbackSuccess: String?,
) {
  val colors = MaterialTheme.modawenColors

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, colors.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("license_input_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
    ) {
      Text(
        text = cardTitle,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )

      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
          value = tokenInput,
          onValueChange = onTokenChange,
          label = { Text(stringResource(R.string.license_code_input_label)) },
          placeholder = { Text("MKLIC1.eyJ...") },
          minLines = 3,
          maxLines = 6,
          textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("license_code_input"),
        )
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OutlinedButton(
          onClick = onPasteFromClipboard,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("paste_license_button"),
        ) {
          Icon(
            imageVector = Icons.Default.ContentPaste,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.license_paste_code))
        }

        OutlinedButton(
          onClick = onImportFile,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("import_license_file_button"),
        ) {
          Icon(
            imageVector = Icons.Default.FileOpen,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.license_import_file))
        }
      }

      AnimatedVisibility(visible = !feedbackError.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colors.debitContainer,
          border = BorderStroke(1.dp, colors.debitText.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
          ) {
            Icon(
              imageVector = Icons.Default.ErrorOutline,
              contentDescription = null,
              tint = colors.debitText,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = feedbackError.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = colors.debitText,
            )
          }
        }
      }

      AnimatedVisibility(visible = !feedbackSuccess.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colors.creditContainer,
          border = BorderStroke(1.dp, colors.creditText.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
          ) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = null,
              tint = colors.creditText,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = feedbackSuccess.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = colors.creditText,
            )
          }
        }
      }

      Button(
        onClick = onActivate,
        enabled = tokenInput.isNotBlank(),
        colors = ButtonDefaults.buttonColors(
          containerColor = ModawenBlue,
          contentColor = Color.White,
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("activate_license_button"),
      ) {
        Icon(
          imageVector = Icons.Default.VerifiedUser,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun LicenseInfoRow(
  label: String,
  value: String,
  isMonospaceLtr: Boolean = false,
) {
  Row(
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (isMonospaceLtr) {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
          text = value,
          style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    } else {
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun readClipboardText(context: Context): String? {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
  val clip = clipboard.primaryClip ?: return null
  if (clip.itemCount <= 0) return null
  return clip.getItemAt(0)?.coerceToText(context)?.toString()
}

private fun shareDeviceId(context: Context, deviceId: String) {
  val message = buildString {
    appendLine("طلب تفعيل ترخيص تطبيق مدونة الكامل")
    appendLine("معرّف الجهاز الثابت:")
    append(deviceId)
  }
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, "معرّف جهاز مدونة الكامل")
    putExtra(Intent.EXTRA_TEXT, message)
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  runCatching {
    context.startActivity(Intent.createChooser(intent, "مشاركة معرّف الجهاز"))
  }
}
