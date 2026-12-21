package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.platform.ExternalLinkLauncher
import com.example.ui.PendingPaymentRequest
import com.example.ui.WebErrorState
import com.example.ui.theme.BepBorder
import com.example.ui.theme.BepErrorRed
import com.example.ui.theme.BepErrorTint
import com.example.ui.theme.BepNavy
import com.example.ui.theme.BepNavyIconBg
import com.example.ui.theme.BepTeal
import com.example.ui.theme.BepTealBright
import com.example.ui.theme.BepTealTint
import com.example.ui.theme.BepTextSecondary
import com.example.ui.theme.BepWhite

@Composable
fun BepSplashOverlay(visible: Boolean, modifier: Modifier = Modifier) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            brush =
              Brush.radialGradient(
                colors = listOf(Color(0xFF152B3E), Color(0xFF0E1A2B)),
                radius = 960f,
              )
          )
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .testTag("splash_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 32.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = BepNavyIconBg,
          shadowElevation = 10.dp,
          modifier = Modifier.size(96.dp),
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_bep_logo),
            contentDescription = stringResource(R.string.cd_app_logo),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        }
        Spacer(modifier = Modifier.height(22.dp))
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          color = BepWhite,
          maxLines = 1,
          softWrap = false,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.splash_tagline),
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFFCBD5E1),
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(28.dp))
        LinearProgressIndicator(
          modifier = Modifier.width(156.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
          color = BepTealBright,
          trackColor = Color(0xFF334155),
          strokeCap = StrokeCap.Round,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.loading_message),
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFF94A3B8),
        )
      }
    }
  }
}

@Composable
fun BepErrorView(
  errorState: WebErrorState,
  onRetry: () -> Unit,
  onGoHome: () -> Unit,
  onOpenBrowserCheckout: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isSsl = errorState is WebErrorState.SslBlocked
  val isOffline = errorState is WebErrorState.Offline

  val icon =
    when {
      isSsl -> Icons.Rounded.GppBad
      isOffline -> Icons.Rounded.WifiOff
      else -> Icons.Rounded.CloudOff
    }
  val iconTint = if (isSsl) BepErrorRed else BepTeal
  val iconBg = if (isSsl) BepErrorTint else BepTealTint
  val titleRes =
    when {
      isSsl -> R.string.error_ssl_title
      isOffline -> R.string.error_offline_title
      else -> R.string.error_connection_title
    }
  val bodyRes =
    when {
      isSsl -> R.string.error_ssl_body
      isOffline -> R.string.error_offline_body
      else -> R.string.error_connection_body
    }
  val cdRes = if (isSsl) R.string.cd_security_icon else R.string.cd_offline_icon

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(24.dp)
        .testTag("error_view"),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = BepWhite),
      border = BorderStroke(1.dp, BepBorder),
      elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
      modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier = Modifier.size(64.dp).clip(CircleShape).background(iconBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = stringResource(cdRes),
            tint = iconTint,
            modifier = Modifier.size(32.dp),
          )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = stringResource(titleRes),
          style = MaterialTheme.typography.titleLarge,
          color = BepNavy,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = stringResource(bodyRes),
          style = MaterialTheme.typography.bodyMedium,
          color = BepTextSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(22.dp))

        Button(
          onClick = onRetry,
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(containerColor = BepTeal),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("retry_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.action_retry),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
          onClick = onGoHome,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, BepBorder),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("go_home_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Home,
            contentDescription = null,
            tint = BepNavy,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.action_go_home),
            color = BepNavy,
            style = MaterialTheme.typography.labelLarge,
          )
        }

        if (errorState.isCheckoutRelated && !isSsl) {
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = stringResource(R.string.error_checkout_helper),
            style = MaterialTheme.typography.bodyMedium,
            color = BepTextSecondary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(8.dp))
          TextButton(
            onClick = { onOpenBrowserCheckout(errorState.failingUrl) },
            modifier = Modifier.height(48.dp).testTag("open_checkout_error_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
              contentDescription = null,
              tint = BepTeal,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.action_open_browser),
              color = BepTeal,
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    }
  }
}

@Composable
fun UpiConfirmDialog(
  request: PendingPaymentRequest,
  onConfirm: () -> Unit,
  onOpenBrowserInstead: () -> Unit,
  onDismiss: () -> Unit,
) {
  val appName = stringResource(ExternalLinkLauncher.paymentAppLabelRes(request.scheme))
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BepWhite,
    icon = {
      Box(
        modifier = Modifier.size(48.dp).clip(CircleShape).background(BepTealTint),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Payments,
          contentDescription = null,
          tint = BepTeal,
          modifier = Modifier.size(24.dp),
        )
      }
    },
    title = {
      Text(
        text = stringResource(R.string.upi_confirm_title),
        style = MaterialTheme.typography.titleLarge,
        color = BepNavy,
        textAlign = TextAlign.Center,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.upi_confirm_body, appName),
          style = MaterialTheme.typography.bodyMedium,
          color = BepTextSecondary,
        )
        TextButton(
          onClick = onOpenBrowserInstead,
          modifier = Modifier.align(Alignment.Start).testTag("upi_browser_fallback_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = BepTeal,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_open_browser),
            color = BepTeal,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BepTeal),
        modifier = Modifier.height(48.dp).testTag("upi_confirm_button"),
      ) {
        Text(text = stringResource(R.string.action_open_app))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.height(48.dp).testTag("upi_cancel_button"),
      ) {
        Text(
          text = stringResource(R.string.action_cancel),
          color = BepNavy,
        )
      }
    },
  )
}

@Composable
fun BrowserCheckoutDialog(
  onOpenBrowser: () -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BepWhite,
    icon = {
      Box(
        modifier = Modifier.size(48.dp).clip(CircleShape).background(BepTealTint),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = BepTeal,
          modifier = Modifier.size(24.dp),
        )
      }
    },
    title = {
      Text(
        text = stringResource(R.string.checkout_browser_title),
        style = MaterialTheme.typography.titleLarge,
        color = BepNavy,
        textAlign = TextAlign.Center,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.checkout_browser_body),
          style = MaterialTheme.typography.bodyMedium,
          color = BepTextSecondary,
        )
        TextButton(
          onClick = onRefresh,
          modifier = Modifier.align(Alignment.Start).height(48.dp).testTag("browser_checkout_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            tint = BepTeal,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_refresh),
            color = BepTeal,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onOpenBrowser,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BepTeal),
        modifier = Modifier.height(48.dp).testTag("browser_checkout_confirm_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.action_open_browser))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.height(48.dp).testTag("browser_checkout_cancel_button"),
      ) {
        Text(
          text = stringResource(R.string.action_cancel),
          color = BepNavy,
        )
      }
    },
  )
}

@Composable
fun PaymentReturnBanner(
  visible: Boolean,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = visible,
    enter = slideInVertically { it } + fadeIn(),
    exit = slideOutVertically { it } + fadeOut(),
    modifier = modifier,
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = BepNavy,
      shadowElevation = 6.dp,
      modifier =
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .testTag("payment_return_banner"),
    ) {
      Row(
        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.payment_return_message),
          style = MaterialTheme.typography.bodyMedium,
          color = BepWhite,
          fontWeight = FontWeight.Medium,
          modifier = Modifier.weight(1f),
        )
        TextButton(
          onClick = onRefresh,
          modifier = Modifier.height(48.dp).testTag("payment_return_refresh_button"),
        ) {
          Text(
            text = stringResource(R.string.action_refresh),
            color = BepTealBright,
            style = MaterialTheme.typography.labelLarge,
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("payment_return_dismiss_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_dismiss),
            tint = Color(0xFFCBD5E1),
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
fun CheckoutTransitionOverlay(visible: Boolean, modifier: Modifier = Modifier) {
  if (!visible) return
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(BepWhite)
        .testTag("checkout_transition_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = BepWhite,
      shadowElevation = 2.dp,
      modifier = Modifier.padding(horizontal = 24.dp),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        CircularProgressIndicator(
          color = BepTeal,
          strokeWidth = 3.dp,
          modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = stringResource(R.string.checkout_opening_title),
          style = MaterialTheme.typography.titleMedium,
          color = BepNavy,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = stringResource(R.string.checkout_opening_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF64748B),
        )
      }
    }
  }
}
