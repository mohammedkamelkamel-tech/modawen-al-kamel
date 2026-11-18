package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ModawenBlue
import com.example.ui.theme.ModawenBlueDark
import com.example.ui.theme.modawenColors
import com.example.viewmodel.DrawerDestination

private data class DrawerMenuEntry(
  val destination: DrawerDestination,
  val labelRes: Int,
  val icon: ImageVector,
  val iconTint: Color,
  val tag: String,
)

@Composable
fun ModawenDrawerSheet(
  currentDestination: DrawerDestination,
  businessName: String,
  onDestinationSelected: (DrawerDestination) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.modawenColors
  val entries = listOf(
    DrawerMenuEntry(
      destination = DrawerDestination.MAIN_DASHBOARD,
      labelRes = R.string.nav_home,
      icon = Icons.Default.AccountBalanceWallet,
      iconTint = colors.accentBlue,
      tag = "drawer_item_home",
    ),
    DrawerMenuEntry(
      destination = DrawerDestination.PERSONAL_PROFILE,
      labelRes = R.string.nav_personal_profile,
      icon = Icons.Default.Person,
      iconTint = colors.accentBlue,
      tag = "drawer_item_profile",
    ),
    DrawerMenuEntry(
      destination = DrawerDestination.GENERAL_SETTINGS,
      labelRes = R.string.nav_general_settings,
      icon = Icons.Default.Settings,
      iconTint = colors.accentBlue,
      tag = "drawer_item_settings",
    ),
    DrawerMenuEntry(
      destination = DrawerDestination.AUTO_MESSAGES,
      labelRes = R.string.nav_auto_messages,
      icon = Icons.AutoMirrored.Filled.Chat,
      iconTint = colors.accentBlue,
      tag = "drawer_item_auto_messages",
    ),
    DrawerMenuEntry(
      destination = DrawerDestination.CATEGORIES,
      labelRes = R.string.nav_categories,
      icon = Icons.Default.Category,
      iconTint = colors.accentBlue,
      tag = "drawer_item_categories",
    ),
    DrawerMenuEntry(
      destination = DrawerDestination.CURRENCIES,
      labelRes = R.string.nav_currencies,
      icon = Icons.Default.AttachMoney,
      iconTint = colors.accentBlue,
      tag = "drawer_item_currencies",
    ),
    DrawerMenuEntry(
      destination = DrawerDestination.LOCAL_BACKUP,
      labelRes = R.string.nav_local_backup,
      icon = Icons.Default.Backup,
      iconTint = colors.creditText,
      tag = "drawer_item_local_backup",
    ),
    DrawerMenuEntry(
      destination = DrawerDestination.DRIVE_SYNC,
      labelRes = R.string.nav_drive_sync,
      icon = Icons.Default.AddToDrive,
      iconTint = colors.accentBlue,
      tag = "drawer_item_drive_sync",
    ),
  )

  ModalDrawerSheet(
    drawerContainerColor = MaterialTheme.colorScheme.surface,
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
      // ترويسة القائمة الجانبية باللون الأزرق المتدرج والشعار
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            brush = Brush.verticalGradient(
              colors = listOf(ModawenBlue, ModawenBlueDark),
            )
          )
          .statusBarsPadding()
          .padding(horizontal = 20.dp, vertical = 24.dp),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalAlignment = Alignment.Start,
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(72.dp)
              .clip(CircleShape)
              .background(Color.White)
              .padding(4.dp),
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_launcher_art_1794847073124),
              contentDescription = stringResource(R.string.app_name),
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(64.dp)
                .clip(CircleShape),
            )
          }

          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
          Text(
            text = businessName.ifBlank { stringResource(R.string.drawer_subtitle) },
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f),
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      entries.forEachIndexed { index, entry ->
        if (index == 6) {
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
          )
        }
        val selected = currentDestination == entry.destination
        NavigationDrawerItem(
          selected = selected,
          onClick = { onDestinationSelected(entry.destination) },
          icon = {
            Icon(
              imageVector = entry.icon,
              contentDescription = null,
              tint = if (selected) MaterialTheme.colorScheme.primary else entry.iconTint,
            )
          },
          label = {
            Text(
              text = stringResource(entry.labelRes),
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
          },
          shape = RoundedCornerShape(12.dp),
          colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ),
          modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .testTag(entry.tag),
        )
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
