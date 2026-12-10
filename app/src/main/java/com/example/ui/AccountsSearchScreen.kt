package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AccountSummary
import com.example.ui.theme.modawenColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountsSearchScreen(
  query: String,
  accounts: List<AccountSummary>,
  creditLabel: String,
  debitLabel: String,
  snackbarHostState: SnackbarHostState,
  onQueryChange: (String) -> Unit,
  onBack: () -> Unit,
  onAccountClick: (AccountSummary) -> Unit,
  onAccountLongClick: (AccountSummary) -> Unit = {},
  onQuickAddClick: (AccountSummary) -> Unit,
  modifier: Modifier = Modifier,
) {
  val focusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current

  val handleBack: () -> Unit = {
    keyboardController?.hide()
    onBack()
  }

  BackHandler(onBack = handleBack)

  // التركيز التلقائي على حقل البحث وإظهار لوحة المفاتيح فور فتح الشاشة
  LaunchedEffect(Unit) {
    withFrameNanos { }
    runCatching { focusRequester.requestFocus() }
    keyboardController?.show()
    delay(120L)
    keyboardController?.show()
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      val topColors = MaterialTheme.modawenColors
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.horizontalGradient(
              colors = listOf(topColors.topBarStart, topColors.topBarEnd),
            )
          ),
      ) {
        TopAppBar(
          title = {
            Text(
              text = stringResource(R.string.search_screen_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
          },
          navigationIcon = {
            IconButton(
              onClick = handleBack,
              modifier = Modifier.testTag("search_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.navigate_back_desc),
              )
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White,
          ),
        )
      }
    },
  ) { innerPadding ->
    val colors = MaterialTheme.modawenColors
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = if (colors.isDark) 1.dp else 0.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
              value = query,
              onValueChange = onQueryChange,
              placeholder = {
                Text(
                  text = stringResource(R.string.search_accounts_hint),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              },
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedBorderColor = colors.accentBlue,
                unfocusedBorderColor = colors.chipBorder.copy(alpha = 0.8f),
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              ),
              leadingIcon = {
                Icon(
                  imageVector = Icons.Default.Search,
                  contentDescription = null,
                  tint = colors.accentBlue,
                )
              },
              trailingIcon = if (query.isNotEmpty()) {
                {
                  IconButton(
                    onClick = {
                      onQueryChange("")
                      runCatching { focusRequester.requestFocus() }
                      keyboardController?.show()
                    },
                    modifier = Modifier.testTag("clear_search_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Default.Close,
                      contentDescription = stringResource(R.string.clear_search_desc),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              } else {
                null
              },
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(
                onSearch = { keyboardController?.hide() },
              ),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .focusRequester(focusRequester)
                .testTag("search_accounts_input"),
            )

            if (query.isNotBlank()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = colors.blueContainer,
                  border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.3f)),
                ) {
                  Text(
                    text = "نتائج البحث: ${accounts.size}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBlueContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
              }
            }

            HorizontalDivider(
              thickness = 1.dp,
              color = colors.cardBorder.copy(alpha = 0.8f),
            )
          }
        }

        if (accounts.isEmpty()) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(colors.blueContainer),
            ) {
              Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = colors.accentBlue,
                modifier = Modifier.size(34.dp),
              )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = stringResource(R.string.search_no_results_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.search_no_results_tip),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .testTag("search_results_list"),
          ) {
            items(items = accounts, key = { it.id }) { account ->
              AccountSummaryCard(
                account = account,
                creditLabel = creditLabel,
                debitLabel = debitLabel,
                onCardClick = {
                  keyboardController?.hide()
                  onAccountClick(account)
                },
                onCardLongClick = {
                  keyboardController?.hide()
                  onAccountLongClick(account)
                },
                onQuickAddClick = {
                  keyboardController?.hide()
                  onQuickAddClick(account)
                },
              )
            }
          }
        }
      }
    }
  }
}
