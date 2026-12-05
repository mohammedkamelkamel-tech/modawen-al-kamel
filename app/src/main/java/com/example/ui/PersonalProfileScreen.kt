package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ProfileBrandingStore
import com.example.model.AppSettingsEntity
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PersonalProfileScreen(
  settings: AppSettingsEntity,
  onSave: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val colors = MaterialTheme.modawenColors
  val scope = rememberCoroutineScope()

  var nameAr by remember(settings.id) { mutableStateOf(settings.businessNameAr) }
  var nameEn by remember(settings.id) { mutableStateOf(settings.businessNameEn) }
  var addrAr by remember(settings.id) { mutableStateOf(settings.businessAddressAr) }
  var addrEn by remember(settings.id) { mutableStateOf(settings.businessAddressEn) }
  var phone by remember(settings.id) { mutableStateOf(settings.businessPhone) }
  var email by remember(settings.id) { mutableStateOf(settings.businessEmail) }

  var logoUri by remember(settings.businessLogoUri, settings.isLogoHidden) {
    mutableStateOf(settings.businessLogoUri)
  }
  var isLogoHidden by remember(settings.businessLogoUri, settings.isLogoHidden) {
    mutableStateOf(settings.isLogoHidden)
  }
  var signatureEnabled by remember(settings.signatureEnabled) {
    mutableStateOf(settings.signatureEnabled)
  }
  var signatureUri by remember(settings.signatureUri) {
    mutableStateOf(settings.signatureUri)
  }
  var stampEnabled by remember(settings.stampEnabled) {
    mutableStateOf(settings.stampEnabled)
  }
  var stampUri by remember(settings.stampUri) {
    mutableStateOf(settings.stampUri)
  }
  var showSignatureDialog by remember { mutableStateOf(false) }

  fun persistProfile(transform: (AppSettingsEntity) -> AppSettingsEntity = { it }) {
    onSave { current ->
      transform(
        current.copy(
          businessNameAr = nameAr.trim(),
          businessNameEn = nameEn.trim(),
          businessAddressAr = addrAr.trim(),
          businessAddressEn = addrEn.trim(),
          businessPhone = phone.trim(),
          businessEmail = email.trim(),
          businessLogoUri = logoUri,
          isLogoHidden = isLogoHidden,
          signatureEnabled = signatureEnabled,
          signatureUri = signatureUri,
          stampEnabled = stampEnabled,
          stampUri = stampUri,
        )
      )
    }
  }

  val logoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { pickedUri ->
    if (pickedUri != null) {
      scope.launch {
        val savedPath = withContext(Dispatchers.IO) {
          ProfileBrandingStore.savePickedImage(
            context = context,
            sourceUri = pickedUri,
            prefix = "logo",
            maxDimensionPx = 512,
            previousPath = logoUri,
          )
        }
        if (savedPath != null) {
          logoUri = savedPath
          isLogoHidden = false
          persistProfile {
            it.copy(businessLogoUri = savedPath, isLogoHidden = false)
          }
        }
      }
    }
  }

  val stampPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { pickedUri ->
    if (pickedUri != null) {
      scope.launch {
        val savedPath = withContext(Dispatchers.IO) {
          ProfileBrandingStore.savePickedImage(
            context = context,
            sourceUri = pickedUri,
            prefix = "stamp",
            maxDimensionPx = 420,
            previousPath = stampUri,
          )
        }
        if (savedPath != null) {
          stampUri = savedPath
          stampEnabled = true
          persistProfile {
            it.copy(stampUri = savedPath, stampEnabled = true)
          }
        }
      }
    }
  }

  val logoBitmap by produceState<ImageBitmap?>(
    initialValue = null,
    key1 = logoUri,
    key2 = isLogoHidden,
  ) {
    value = withContext(Dispatchers.IO) {
      if (isLogoHidden && logoUri.isNullOrBlank()) {
        null
      } else {
        ProfileBrandingStore.loadBitmap(
          context = context,
          pathOrUri = logoUri,
          fallbackResId = if (isLogoHidden) null else R.drawable.ic_app_logo,
          maxDimensionPx = 512,
        )?.asImageBitmap()
      }
    }
  }

  val signatureBitmap by produceState<ImageBitmap?>(
    initialValue = null,
    key1 = signatureUri,
  ) {
    value = withContext(Dispatchers.IO) {
      if (signatureUri.isNullOrBlank()) {
        null
      } else {
        ProfileBrandingStore.loadBitmap(
          context = context,
          pathOrUri = signatureUri,
          maxDimensionPx = 420,
        )?.asImageBitmap()
      }
    }
  }

  val stampBitmap by produceState<ImageBitmap?>(
    initialValue = null,
    key1 = stampUri,
  ) {
    value = withContext(Dispatchers.IO) {
      if (stampUri.isNullOrBlank()) {
        null
      } else {
        ProfileBrandingStore.loadBitmap(
          context = context,
          pathOrUri = stampUri,
          maxDimensionPx = 420,
        )?.asImageBitmap()
      }
    }
  }

  DrawerDestinationScaffold(
    title = stringResource(R.string.nav_personal_profile),
    onBack = onBack,
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // قسم الشعار في أعلى الشاشة
        Text(
          text = "الشعار",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
        )

        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface,
          shadowElevation = if (colors.isDark) 0.dp else 4.dp,
          border = BorderStroke(2.dp, colors.cardBorder),
          modifier = Modifier
            .size(164.dp)
            .clickable {
              logoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            }
            .testTag("profile_logo_preview"),
        ) {
          val bmp = logoBitmap
          if (bmp != null) {
            Image(
              bitmap = bmp,
              contentDescription = "شعار النشاط التجاري",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .clip(CircleShape),
            )
          } else {
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp),
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "بدون شعار",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // أزرار تغيير وحذف الشعار
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = {
              val oldPath = logoUri
              logoUri = null
              isLogoHidden = true
              scope.launch(Dispatchers.IO) {
                ProfileBrandingStore.deleteBrandingFile(context, oldPath)
              }
              persistProfile {
                it.copy(businessLogoUri = null, isLogoHidden = true)
              }
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = ModawenBlue,
              contentColor = Color.White,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            modifier = Modifier.testTag("delete_logo_button"),
          ) {
            Text(
              text = "حذف الشعار",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
          }

          Button(
            onClick = {
              logoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = ModawenBlue,
              contentColor = Color.White,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            modifier = Modifier.testTag("change_logo_button"),
          ) {
            Text(
              text = "تغيير الشعار",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // عنوان قسم بيانات ترويسة التقارير
        Text(
          text = "البيانات التي تظهر في ترويسة التقارير",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth(),
        )

        // حقول البيانات الشخصية بنفس ترتيب وشكل التطبيق الأصلي
        ProfileInlineField(
          label = "الإسم (عربي)",
          value = nameAr,
          onValueChange = { nameAr = it },
          placeholder = "مثال: شبكة الكامل نت",
          testTag = "profile_name_ar_input",
        )
        ProfileInlineField(
          label = "الإسم (إنجليزي)",
          value = nameEn,
          onValueChange = { nameEn = it },
          placeholder = "Al-Kamel_Net",
          testTag = "profile_name_en_input",
        )
        ProfileInlineField(
          label = "العنوان (عربي)",
          value = addrAr,
          onValueChange = { addrAr = it },
          placeholder = "مثال: سوق فروة",
          testTag = "profile_addr_ar_input",
        )
        ProfileInlineField(
          label = "العنوان (إنجليزي)",
          value = addrEn,
          onValueChange = { addrEn = it },
          placeholder = "Address in English",
          testTag = "profile_addr_en_input",
        )
        ProfileInlineField(
          label = "رقم الهاتف",
          value = phone,
          onValueChange = { phone = it },
          placeholder = "772072056",
          keyboardType = KeyboardType.Phone,
          testTag = "profile_phone_input",
        )
        ProfileInlineField(
          label = "البريد الإلكتروني",
          value = email,
          onValueChange = { email = it },
          placeholder = "example@gmail.com",
          keyboardType = KeyboardType.Email,
          testTag = "profile_email_input",
        )

        Spacer(modifier = Modifier.height(2.dp))

        // بطاقة إضافة التوقيع
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, colors.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 2.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("signature_card"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // معاينة التوقيع (خلفية بيضاء نظيفة لوضوح الحبر الداكن في كلا الوضعين)
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = Color.White,
              border = BorderStroke(1.dp, colors.cardBorder),
              modifier = Modifier
                .size(width = 76.dp, height = 52.dp)
                .clickable { showSignatureDialog = true }
                .testTag("signature_preview_box"),
            ) {
              val sigBmp = signatureBitmap
              if (sigBmp != null) {
                Image(
                  bitmap = sigBmp,
                  contentDescription = "معاينة التوقيع",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                )
              } else {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.Draw,
                    contentDescription = null,
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(24.dp),
                  )
                }
              }
            }

            Column(
              modifier = Modifier.weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "إضافة توقيع",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (signatureUri != null) {
                Text(
                  text = if (signatureEnabled) "مفعّل في التقارير" else "محفوظ (غير مفعّل)",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (signatureEnabled) colors.creditText else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            IconButton(
              onClick = { showSignatureDialog = true },
              modifier = Modifier.testTag("edit_signature_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "رسم أو تعديل التوقيع",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Switch(
              checked = signatureEnabled,
              onCheckedChange = { checked ->
                if (checked && signatureUri.isNullOrBlank()) {
                  showSignatureDialog = true
                } else {
                  signatureEnabled = checked
                  persistProfile { it.copy(signatureEnabled = checked) }
                }
              },
              colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ModawenBlue,
              ),
              modifier = Modifier.testTag("toggle_signature_switch"),
            )
          }
        }

        // بطاقة اختيار الختم
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, colors.cardBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 2.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("stamp_card"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = Color.White,
              border = BorderStroke(1.dp, colors.cardBorder),
              modifier = Modifier
                .size(58.dp)
                .clickable {
                  stampPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                }
                .testTag("stamp_preview_box"),
            ) {
              val stBmp = stampBitmap
              if (stBmp != null) {
                Image(
                  bitmap = stBmp,
                  contentDescription = "معاينة الختم",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .clip(CircleShape),
                )
              } else {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = null,
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(26.dp),
                  )
                }
              }
            }

            Column(
              modifier = Modifier.weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "اختيار الختم",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (stampUri != null) {
                Text(
                  text = if (stampEnabled) "مفعّل في التقارير" else "محفوظ (غير مفعّل)",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (stampEnabled) colors.creditText else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            IconButton(
              onClick = {
                stampPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier.testTag("pick_stamp_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Image,
                contentDescription = "اختيار صورة الختم",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Switch(
              checked = stampEnabled,
              onCheckedChange = { checked ->
                if (checked && stampUri.isNullOrBlank()) {
                  stampPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                } else {
                  stampEnabled = checked
                  persistProfile { it.copy(stampEnabled = checked) }
                }
              },
              colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ModawenBlue,
              ),
              modifier = Modifier.testTag("toggle_stamp_switch"),
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // زر حفظ جميع البيانات
        Button(
          onClick = { persistProfile() },
          shape = RoundedCornerShape(14.dp),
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
          Text(
            text = "حفظ البيانات",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showSignatureDialog) {
    SignaturePadDialog(
      hasExistingSignature = !signatureUri.isNullOrBlank(),
      onDismiss = { showSignatureDialog = false },
      onDeleteExisting = {
        val old = signatureUri
        signatureUri = null
        signatureEnabled = false
        showSignatureDialog = false
        scope.launch(Dispatchers.IO) {
          ProfileBrandingStore.deleteBrandingFile(context, old)
        }
        persistProfile {
          it.copy(signatureUri = null, signatureEnabled = false)
        }
      },
      onSaveSignature = { bitmap ->
        showSignatureDialog = false
        scope.launch {
          val savedPath = withContext(Dispatchers.IO) {
            val result = ProfileBrandingStore.saveSignatureBitmap(
              context = context,
              bitmap = bitmap,
              previousPath = signatureUri,
            )
            bitmap.recycle()
            result
          }
          if (savedPath != null) {
            signatureUri = savedPath
            signatureEnabled = true
            persistProfile {
              it.copy(signatureUri = savedPath, signatureEnabled = true)
            }
          }
        }
      },
    )
  }
}

@Composable
private fun ProfileInlineField(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  testTag: String,
  keyboardType: KeyboardType = KeyboardType.Text,
) {
  val colors = MaterialTheme.modawenColors
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.width(118.dp),
    )

    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, colors.cardBorder),
      modifier = Modifier
        .weight(1f)
        .height(48.dp),
    ) {
      Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 12.dp),
      ) {
        if (value.isEmpty()) {
          Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            maxLines = 1,
          )
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
          textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
          ),
          cursorBrush = SolidColor(ModawenBlue),
          modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        )
      }
    }
  }
}

@Composable
private fun SignaturePadDialog(
  hasExistingSignature: Boolean,
  onDismiss: () -> Unit,
  onDeleteExisting: () -> Unit,
  onSaveSignature: (Bitmap) -> Unit,
) {
  val strokes = remember { mutableStateListOf<List<Offset>>() }
  var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
  var padSize by remember { mutableStateOf(IntSize.Zero) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 8.dp,
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .widthIn(max = 460.dp)
        .testTag("signature_pad_dialog"),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "ارسم التوقيع المعتمد",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "ارسم توقيعك بالإصبع داخل اللوحة ليظهر أسفل تقارير الـ PDF",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .border(1.5.dp, ModawenBlue.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .onSizeChanged { padSize = it }
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { start ->
                  currentStroke = listOf(start)
                },
                onDrag = { change, _ ->
                  change.consume()
                  currentStroke = currentStroke + change.position
                },
                onDragEnd = {
                  if (currentStroke.isNotEmpty()) {
                    strokes += currentStroke
                    currentStroke = emptyList()
                  }
                },
                onDragCancel = {
                  currentStroke = emptyList()
                },
              )
            }
            .testTag("signature_drawing_canvas"),
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes
            allStrokes.forEach { points ->
              if (points.size == 1) {
                drawCircle(
                  color = Color(0xFF0F172A),
                  radius = 3.5f,
                  center = points.first(),
                )
              } else if (points.size > 1) {
                val path = Path().apply {
                  moveTo(points.first().x, points.first().y)
                  for (i in 1 until points.size) {
                    lineTo(points[i].x, points[i].y)
                  }
                }
                drawPath(
                  path = path,
                  color = Color(0xFF0F172A),
                  style = Stroke(
                    width = 6f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                  ),
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
              onClick = {
                strokes.clear()
                currentStroke = emptyList()
              },
              modifier = Modifier.testTag("clear_signature_button"),
            ) {
              Icon(
                imageVector = Icons.Default.CleaningServices,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("مسح")
            }

            if (hasExistingSignature) {
              TextButton(
                onClick = onDeleteExisting,
                modifier = Modifier.testTag("delete_signature_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.DeleteOutline,
                  contentDescription = null,
                  tint = MaterialTheme.modawenColors.debitText,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("حذف", color = MaterialTheme.modawenColors.debitText)
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDismiss) {
              Text("إلغاء")
            }
            Button(
              enabled = strokes.isNotEmpty() && padSize.width > 0 && padSize.height > 0,
              onClick = {
                val bmp = renderSignatureToBitmap(
                  strokes = strokes.toList(),
                  widthPx = padSize.width,
                  heightPx = padSize.height,
                )
                onSaveSignature(bmp)
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = ModawenBlue,
                contentColor = Color.White,
              ),
              modifier = Modifier.testTag("save_signature_button"),
            ) {
              Text("حفظ التوقيع", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

private fun renderSignatureToBitmap(
  strokes: List<List<Offset>>,
  widthPx: Int,
  heightPx: Int,
): Bitmap {
  val targetW = 600
  val targetH = ((heightPx.toFloat() / widthPx.toFloat()) * targetW).toInt().coerceIn(180, 360)
  val scaleX = targetW.toFloat() / widthPx.toFloat()
  val scaleY = targetH.toFloat() / heightPx.toFloat()

  val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bitmap)
  canvas.drawColor(AndroidColor.TRANSPARENT)

  val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
    color = AndroidColor.rgb(15, 23, 42)
    style = AndroidPaint.Style.STROKE
    strokeWidth = 7f
    strokeCap = AndroidPaint.Cap.ROUND
    strokeJoin = AndroidPaint.Join.ROUND
  }

  for (points in strokes) {
    if (points.size == 1) {
      val dotPaint = AndroidPaint(paint).apply { style = AndroidPaint.Style.FILL }
      canvas.drawCircle(points[0].x * scaleX, points[0].y * scaleY, 4f, dotPaint)
    } else if (points.size > 1) {
      val path = AndroidPath()
      path.moveTo(points[0].x * scaleX, points[0].y * scaleY)
      for (i in 1 until points.size) {
        path.lineTo(points[i].x * scaleX, points[i].y * scaleY)
      }
      canvas.drawPath(path, paint)
    }
  }
  return bitmap
}
