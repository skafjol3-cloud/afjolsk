package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ContactSupport
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.BepTab
import com.example.ui.PolicyLinkType
import com.example.ui.theme.BepBorder
import com.example.ui.theme.BepNavy
import com.example.ui.theme.BepTeal
import com.example.ui.theme.BepTealBright
import com.example.ui.theme.BepTealTint
import com.example.ui.theme.BepTextSecondary
import com.example.ui.theme.BepWhite

@Composable
fun BepTopBar(
  showBackButton: Boolean,
  onBackClick: () -> Unit,
  onLogoClick: () -> Unit,
  onPolicyClick: (PolicyLinkType) -> Unit,
  onPrivacyPreferencesClick: () -> Unit,
  onAccountSettingsClick: () -> Unit,
  onRefreshClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Surface(
    color = BepNavy,
    shadowElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("native_top_bar"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
      Row(
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (showBackButton) {
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("top_bar_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
              tint = BepWhite,
              modifier = Modifier.size(22.dp),
            )
          }
        } else {
          Spacer(modifier = Modifier.width(6.dp))
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier.weight(1f)
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onLogoClick)
              .padding(vertical = 8.dp, horizontal = 4.dp)
              .testTag("top_bar_brand"),
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_bep_logo),
            contentDescription = stringResource(R.string.cd_app_logo),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = stringResource(R.string.app_name),
            color = BepWhite,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("top_bar_more_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = stringResource(R.string.cd_more_menu),
              tint = BepWhite,
              modifier = Modifier.size(22.dp),
            )
          }

          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = BepWhite,
            modifier = Modifier.testTag("more_overflow_menu"),
          ) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_account_settings), color = BepNavy) },
              leadingIcon = {
                Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = BepTeal)
              },
              onClick = {
                menuExpanded = false
                onAccountSettingsClick()
              },
              modifier = Modifier.testTag("menu_account_settings"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_privacy_preferences), color = BepNavy) },
              leadingIcon = {
                Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = BepTeal)
              },
              onClick = {
                menuExpanded = false
                onPrivacyPreferencesClick()
              },
              modifier = Modifier.testTag("menu_privacy_preferences"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_refresh), color = BepNavy) },
              leadingIcon = {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = BepTextSecondary)
              },
              onClick = {
                menuExpanded = false
                onRefreshClick()
              },
              modifier = Modifier.testTag("menu_refresh"),
            )
            HorizontalDivider(color = BepBorder)
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_privacy_policy), color = BepNavy) },
              leadingIcon = {
                Icon(Icons.Rounded.Policy, contentDescription = null, tint = BepTextSecondary)
              },
              onClick = {
                menuExpanded = false
                onPolicyClick(PolicyLinkType.PRIVACY)
              },
              modifier = Modifier.testTag("menu_privacy_policy"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_refund_policy), color = BepNavy) },
              leadingIcon = {
                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = BepTextSecondary)
              },
              onClick = {
                menuExpanded = false
                onPolicyClick(PolicyLinkType.REFUND)
              },
              modifier = Modifier.testTag("menu_refund_policy"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_terms), color = BepNavy) },
              leadingIcon = {
                Icon(Icons.Rounded.Gavel, contentDescription = null, tint = BepTextSecondary)
              },
              onClick = {
                menuExpanded = false
                onPolicyClick(PolicyLinkType.TERMS)
              },
              modifier = Modifier.testTag("menu_terms"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_contact), color = BepNavy) },
              leadingIcon = {
                Icon(Icons.Rounded.ContactSupport, contentDescription = null, tint = BepTextSecondary)
              },
              onClick = {
                menuExpanded = false
                onPolicyClick(PolicyLinkType.CONTACT)
              },
              modifier = Modifier.testTag("menu_contact"),
            )
          }
        }
      }
    }
  }
}

@Composable
fun BepBottomNavBar(
  activeTab: BepTab,
  onSelectTab: (BepTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth().background(BepWhite)) {
    HorizontalDivider(thickness = 1.dp, color = BepBorder)
    NavigationBar(
      containerColor = BepWhite,
      tonalElevation = 0.dp,
      modifier = Modifier.fillMaxWidth().testTag("native_bottom_nav"),
    ) {
      val colors =
        NavigationBarItemDefaults.colors(
          selectedIconColor = BepTeal,
          selectedTextColor = BepTeal,
          indicatorColor = BepTealTint,
          unselectedIconColor = BepTextSecondary,
          unselectedTextColor = BepTextSecondary,
        )

      NavigationBarItem(
        selected = activeTab == BepTab.HOME,
        onClick = { onSelectTab(BepTab.HOME) },
        icon = {
          Icon(
            imageVector = if (activeTab == BepTab.HOME) Icons.Rounded.Home else Icons.Outlined.Home,
            contentDescription = stringResource(R.string.nav_home),
          )
        },
        label = {
          Text(
            text = stringResource(R.string.nav_home),
            maxLines = 1,
            fontWeight = if (activeTab == BepTab.HOME) FontWeight.SemiBold else FontWeight.Medium,
          )
        },
        colors = colors,
        modifier = Modifier.testTag("nav_item_home"),
      )

      NavigationBarItem(
        selected = activeTab == BepTab.RECENT_NEWS,
        onClick = { onSelectTab(BepTab.RECENT_NEWS) },
        icon = {
          Icon(
            imageVector =
              if (activeTab == BepTab.RECENT_NEWS) Icons.Rounded.Newspaper
              else Icons.Outlined.Newspaper,
            contentDescription = stringResource(R.string.nav_recent_news),
          )
        },
        label = {
          Text(
            text = stringResource(R.string.nav_recent_news),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            fontWeight =
              if (activeTab == BepTab.RECENT_NEWS) FontWeight.SemiBold else FontWeight.Medium,
          )
        },
        colors = colors,
        modifier = Modifier.testTag("nav_item_recent_news"),
      )

      NavigationBarItem(
        selected = activeTab == BepTab.ACCOUNT,
        onClick = { onSelectTab(BepTab.ACCOUNT) },
        icon = {
          Icon(
            imageVector =
              if (activeTab == BepTab.ACCOUNT) Icons.Rounded.AccountCircle
              else Icons.Outlined.AccountCircle,
            contentDescription = stringResource(R.string.nav_account),
          )
        },
        label = {
          Text(
            text = stringResource(R.string.nav_account),
            maxLines = 1,
            fontWeight =
              if (activeTab == BepTab.ACCOUNT) FontWeight.SemiBold else FontWeight.Medium,
          )
        },
        colors = colors,
        modifier = Modifier.testTag("nav_item_account"),
      )
    }
  }
}

@Composable
fun PrivacyPreferencesDialog(
  blockOptionalTrackers: Boolean,
  onToggleBlockOptionalTrackers: (Boolean) -> Unit,
  onOpenWebsitePrivacyChoices: () -> Unit,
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
          imageVector = Icons.Rounded.PrivacyTip,
          contentDescription = null,
          tint = BepTeal,
          modifier = Modifier.size(24.dp),
        )
      }
    },
    title = {
      Text(
        text = stringResource(R.string.privacy_dialog_title),
        style = MaterialTheme.typography.titleLarge,
        color = BepNavy,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable { onToggleBlockOptionalTrackers(!blockOptionalTrackers) }
              .padding(vertical = 4.dp),
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
              text = stringResource(R.string.privacy_toggle_title),
              style = MaterialTheme.typography.titleMedium,
              color = BepNavy,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = stringResource(R.string.privacy_toggle_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = BepTextSecondary,
            )
          }
          Switch(
            checked = blockOptionalTrackers,
            onCheckedChange = onToggleBlockOptionalTrackers,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = BepWhite,
                checkedTrackColor = BepTeal,
                uncheckedThumbColor = BepWhite,
                uncheckedTrackColor = BepTextSecondary.copy(alpha = 0.45f),
                checkedBorderColor = BepTealBright,
              ),
            modifier = Modifier.testTag("privacy_tracker_switch"),
          )
        }

        Text(
          text = stringResource(R.string.privacy_site_controls_note),
          style = MaterialTheme.typography.bodyMedium,
          color = BepTextSecondary,
        )

        TextButton(
          onClick = onOpenWebsitePrivacyChoices,
          modifier = Modifier.align(Alignment.Start).height(48.dp).testTag("open_site_consent_btn"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Description,
            contentDescription = null,
            tint = BepTeal,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.privacy_open_site_consent),
            color = BepTeal,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BepTeal),
        modifier = Modifier.height(48.dp).testTag("privacy_done_button"),
      ) {
        Text(text = stringResource(R.string.action_done))
      }
    },
  )
}
