package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppSecurityManager
import com.example.model.AppSettingsEntity
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.modawenColors

@Composable
fun AppLockOverlay(
  settings: AppSettingsEntity,
  onUnlocked: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colors = MaterialTheme.modawenColors
  var passwordInput by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  val biometricAvailable = remember(context) { AppSecurityManager.isBiometricAvailable(context) }

  LaunchedEffect(settings.isFingerprintEnabled) {
    if (settings.isFingerprintEnabled && biometricAvailable) {
      AppSecurityManager.authenticateWithBiometric(
        context = context,
        onSuccess = onUnlocked,
        onError = { msg -> errorText = msg },
      )
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, colors.cardBorder),
      elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 4.dp),
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 420.dp)
        .testTag("app_lock_card"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          contentAlignment = Alignment.BottomEnd,
          modifier = Modifier.size(92.dp),
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_app_logo),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .size(88.dp)
              .align(Alignment.Center),
          )
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(30.dp)
              .clip(CircleShape)
              .background(colors.blueContainer),
          ) {
            Icon(
              imageVector = if (settings.isFingerprintEnabled) Icons.Default.Fingerprint else Icons.Default.Lock,
              contentDescription = null,
              tint = colors.accentBlue,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = colors.accentBlue,
        )
        Text(
          text = "التطبيق محمي، يرجى التحقق للمتابعة",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        if (settings.isPasswordEnabled && settings.passwordHash.isNotBlank()) {
          OutlinedTextField(
            value = passwordInput,
            onValueChange = {
              passwordInput = it
              errorText = null
            },
            label = { Text("كلمة المرور") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("lock_password_input"),
          )
          Button(
            onClick = {
              if (AppSecurityManager.verifyPassword(passwordInput, settings.passwordHash)) {
                onUnlocked()
              } else {
                errorText = "كلمة المرور غير صحيحة"
              }
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = ModawenBlue,
              contentColor = Color.White,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("unlock_password_button"),
          ) {
            Text("دخول", fontWeight = FontWeight.Bold)
          }
        }

        if (settings.isFingerprintEnabled) {
          OutlinedButton(
            onClick = {
              if (biometricAvailable) {
                AppSecurityManager.authenticateWithBiometric(
                  context = context,
                  onSuccess = onUnlocked,
                  onError = { msg -> errorText = msg },
                )
              } else if (!settings.isPasswordEnabled || settings.passwordHash.isBlank()) {
                onUnlocked()
              } else {
                errorText = "مستشعر البصمة غير مهيأ؛ استخدم كلمة المرور"
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("unlock_biometric_button"),
          ) {
            Icon(imageVector = Icons.Default.Fingerprint, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("فتح بالبصمة")
          }
        }

        errorText?.let { err ->
          Text(
            text = err,
            color = colors.debitText,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}
