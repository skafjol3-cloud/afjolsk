package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.news.NewsArticle
import com.example.news.RecentNewsUiState
import com.example.ui.theme.BepBorder
import com.example.ui.theme.BepCanvasBg
import com.example.ui.theme.BepNavy
import com.example.ui.theme.BepTeal
import com.example.ui.theme.BepTealTint
import com.example.ui.theme.BepTextSecondary
import com.example.ui.theme.BepWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentNewsScreen(
  state: RecentNewsUiState,
  onArticleClick: (NewsArticle) -> Unit,
  onRefresh: () -> Unit,
  onBackToHome: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = true) { onBackToHome() }

  val isRefreshing = (state as? RecentNewsUiState.Success)?.isRefreshing == true

  Box(
    modifier = modifier.fillMaxSize().background(BepCanvasBg).testTag("recent_news_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
      Row(
        modifier =
          Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.width(4.dp)
              .height(20.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(BepTeal)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.recent_news_title),
          color = BepNavy,
          fontSize = 19.5.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onRefresh,
          modifier = Modifier.testTag("recent_news_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = stringResource(R.string.cd_refresh_news),
            tint = BepTeal,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) {
        when (state) {
          is RecentNewsUiState.Loading -> {
            Column(
              modifier = Modifier.fillMaxSize().padding(24.dp).testTag("recent_news_loading"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              CircularProgressIndicator(color = BepTeal, strokeWidth = 3.dp)
              Spacer(modifier = Modifier.height(14.dp))
              Text(
                text = stringResource(R.string.recent_news_loading),
                color = BepTextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
              )
            }
          }

          is RecentNewsUiState.Empty -> {
            NewsStatusView(
              icon = Icons.Outlined.Newspaper,
              title = stringResource(R.string.recent_news_empty_title),
              body = stringResource(R.string.recent_news_empty_body),
              onRetry = onRefresh,
              tag = "recent_news_empty",
            )
          }

          is RecentNewsUiState.Error -> {
            NewsStatusView(
              icon = if (state.isOffline) Icons.Rounded.WifiOff else Icons.Outlined.Newspaper,
              title =
                stringResource(
                  if (state.isOffline) R.string.recent_news_offline_title
                  else R.string.recent_news_error_title
                ),
              body =
                stringResource(
                  if (state.isOffline) R.string.recent_news_offline_body
                  else R.string.recent_news_error_body
                ),
              onRetry = onRefresh,
              tag = "recent_news_error",
            )
          }

          is RecentNewsUiState.Success -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize().testTag("recent_news_list"),
              contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 20.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              itemsIndexed(
                items = state.articles,
                key = { _, item -> item.id },
              ) { index, article ->
                NewsArticleCard(
                  article = article,
                  index = index,
                  onClick = { onArticleClick(article) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NewsArticleCard(
  article: NewsArticle,
  index: Int,
  onClick: () -> Unit,
) {
  val accessibilityText =
    if (article.publishedLabel != null) {
      "${article.title}. ${article.publishedLabel}"
    } else {
      article.title
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = BepWhite,
    border = BorderStroke(1.dp, BepBorder),
    shadowElevation = 1.dp,
    modifier =
      Modifier.fillMaxWidth()
        .semantics(mergeDescendants = true) { contentDescription = accessibilityText }
        .testTag("news_article_card_$index"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = article.title,
          color = BepNavy,
          fontSize = 14.5.sp,
          fontWeight = FontWeight.Bold,
          lineHeight = 20.sp,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
        if (!article.publishedLabel.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(5.dp))
          Text(
            text = article.publishedLabel,
            color = BepTextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
          )
        }
      }
      Spacer(modifier = Modifier.width(8.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = BepTeal,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun NewsStatusView(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  body: String,
  onRetry: () -> Unit,
  tag: String,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp).testTag(tag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier.size(56.dp).clip(CircleShape).background(BepTealTint),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = BepTeal,
        modifier = Modifier.size(28.dp),
      )
    }
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text = title,
      color = BepNavy,
      fontSize = 17.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = body,
      color = BepTextSecondary,
      fontSize = 13.5.sp,
      lineHeight = 19.sp,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(18.dp))
    Button(
      onClick = onRetry,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(containerColor = BepTeal),
      modifier = Modifier.height(48.dp).testTag("recent_news_retry_button"),
    ) {
      Text(
        text = stringResource(R.string.action_retry),
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
