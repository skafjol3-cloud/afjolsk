package com.example

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.platform.ExternalLinkLauncher
import com.example.security.UrlPolicy
import com.example.ui.BepHostViewModel
import com.example.ui.BepTab
import com.example.ui.BepWebViewController
import com.example.ui.shouldShowBottomNav
import com.example.ui.components.BepBottomNavBar
import com.example.ui.components.BepErrorView
import com.example.ui.components.BepSplashOverlay
import com.example.ui.components.BepTopBar
import com.example.ui.components.BrowserCheckoutDialog
import com.example.ui.components.CheckoutTransitionOverlay
import com.example.ui.components.PaymentReturnBanner
import com.example.ui.components.PrivacyPreferencesDialog
import com.example.ui.components.RecentNewsScreen
import com.example.ui.components.UpiConfirmDialog
import com.example.ui.theme.BanglaExamPreparationTheme
import com.example.ui.theme.BepCanvasBg
import com.example.ui.theme.BepNavy
import com.example.ui.theme.BepTeal
import com.example.ui.theme.BepWhite
import kotlinx.coroutines.delay

private const val PREFS_NAME = "bep_app_prefs"
private const val KEY_BLOCK_OPTIONAL_TRACKERS = "block_optional_trackers"

class MainActivity : ComponentActivity() {
  private val viewModel: BepHostViewModel by viewModels()
  private var webViewController: BepWebViewController? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    viewModel.setInitialTrackerBlockingPreference(
      prefs.getBoolean(KEY_BLOCK_OPTIONAL_TRACKERS, true)
    )

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
    )

    setContent {
      BanglaExamPreparationTheme {
        BepHostScreen(
          viewModel = viewModel,
          onPersistTrackerPref = { enabled ->
            prefs.edit().putBoolean(KEY_BLOCK_OPTIONAL_TRACKERS, enabled).apply()
          },
          onControllerCreated = { controller -> webViewController = controller },
          onControllerDestroyed = { webViewController = null },
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    webViewController?.onResume()
    viewModel.onActivityResumed()
  }

  override fun onPause() {
    webViewController?.onPause()
    super.onPause()
  }

  override fun onStop() {
    webViewController?.flushCookies()
    super.onStop()
  }
}

@Composable
private fun BepHostScreen(
  viewModel: BepHostViewModel,
  onPersistTrackerPref: (Boolean) -> Unit,
  onControllerCreated: (BepWebViewController) -> Unit,
  onControllerDestroyed: () -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  var customVideoView by remember { mutableStateOf<View?>(null) }
  var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

  val isImeVisible = WindowInsets.ime.getBottom(density) > 0
  val showTopBar = !uiState.isFullscreenAuthActive
  val showBottomNav = uiState.shouldShowBottomNav(isImeVisible = isImeVisible)

  val controller = remember(context) {
    BepWebViewController(
      context = context,
      viewModel = viewModel,
      showFullscreenView = { view, callback ->
        customVideoView = view
        customViewCallback = callback
      },
      hideFullscreenView = {
        customVideoView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
      },
    )
  }

  DisposableEffect(controller) {
    onControllerCreated(controller)
    onDispose {
      controller.destroy()
      onControllerDestroyed()
    }
  }

  LaunchedEffect(Unit) {
    delay(5500L)
    viewModel.onSplashTimeoutReached()
  }

  LaunchedEffect(uiState.isRefreshing) {
    controller.setRefreshing(uiState.isRefreshing)
  }

  LaunchedEffect(uiState.pullToRefreshEnabled, uiState.isRazorpayActive, uiState.isFullscreenAuthActive) {
    controller.setPullToRefreshEnabled(
      uiState.pullToRefreshEnabled && !uiState.isRazorpayActive && !uiState.isFullscreenAuthActive
    )
  }

  val showRecentNews =
    uiState.isRecentNewsOpen && !uiState.isFullscreenAuthActive && !uiState.isRazorpayActive
  val showBackButton =
    (uiState.canGoBack && !uiState.isHomePage) || showRecentNews || uiState.openedFromRecentNews

  val handleBack: () -> Unit = {
    if (customVideoView != null) {
      customVideoView = null
      customViewCallback?.onCustomViewHidden()
      customViewCallback = null
    } else if (uiState.isRecentNewsOpen) {
      viewModel.closeRecentNewsToHome()
    } else if (uiState.isCheckoutTransitionActive) {
      controller.cancelCheckoutTransitionAndGoBack()
    } else if (uiState.openedFromRecentNews && controller.isOnRecentNewsEntryArticle()) {
      viewModel.returnFromArticleToRecentNews()
    } else if (uiState.openedFromRecentNews && controller.canGoBack()) {
      controller.goBack()
    } else if (uiState.openedFromRecentNews) {
      viewModel.returnFromArticleToRecentNews()
    } else if (controller.canGoBack()) {
      controller.goBack()
    }
  }

  // Safe back handling: exit fullscreen video, Recent News, article-to-news, or WebView history
  BackHandler(
    enabled =
      customVideoView != null ||
        uiState.isRecentNewsOpen ||
        uiState.openedFromRecentNews ||
        controller.canGoBack() ||
        uiState.canGoBack,
    onBack = handleBack,
  )

  Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(BepWhite)) {
      if (showTopBar) {
        // Compact native top bar (owns status bar inset cleanly in navy #102a3a)
        BepTopBar(
          showBackButton = showBackButton,
          onBackClick = handleBack,
          onLogoClick = { controller.openHomeAndScrollTop() },
          onPolicyClick = { type ->
            viewModel.closeRecentNewsToHome()
            controller.openPolicyPage(type)
          },
          onPrivacyPreferencesClick = { viewModel.showPrivacyPreferences() },
          onAccountSettingsClick = { controller.openAccountOrLoginModal() },
          onRefreshClick = {
            if (uiState.isRecentNewsOpen) {
              viewModel.refreshRecentNews()
            } else {
              controller.reloadCurrentOrHome()
            }
          },
        )
      } else {
        // Keep navy status bar inset seamlessly matching the full-screen branded auth hero
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .background(BepNavy)
              .windowInsetsPadding(WindowInsets.statusBars)
        )
      }

      // WebView content area (auto-adjusts for cutouts, keyboard, and nav bar when bottom nav is hidden)
      val contentInsetModifier =
        if (showBottomNav) {
          Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        } else {
          Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        }

      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .background(if (uiState.isHomePage || showRecentNews) BepCanvasBg else BepWhite)
            .then(contentInsetModifier)
      ) {
        AndroidView(
          factory = { controller.createWrappedWebView(UrlPolicy.HOME_URL) },
          modifier = Modifier.fillMaxSize().testTag("main_webview_container"),
        )

        if (!showRecentNews && uiState.progress in 1..99 && uiState.errorState == null) {
          LinearProgressIndicator(
            progress = { uiState.progress / 100f },
            color = BepTeal,
            trackColor = BepWhite,
            modifier =
              Modifier.fillMaxWidth()
                .height(3.dp)
                .align(Alignment.TopCenter)
                .testTag("web_progress_bar"),
          )
        }

        if (!showRecentNews) {
          uiState.errorState?.let { errorState ->
            BepErrorView(
              errorState = errorState,
              onRetry = { controller.reloadCurrentOrHome() },
              onGoHome = { controller.loadHome() },
              onOpenBrowserCheckout = { failingUrl ->
                viewModel.showBrowserCheckoutFallback(failingUrl)
              },
            )
          }

          PaymentReturnBanner(
            visible = uiState.showPaymentReturnBanner && uiState.errorState == null,
            onRefresh = {
              viewModel.dismissPaymentReturnBanner()
              controller.reloadCurrentOrHome()
            },
            onDismiss = { viewModel.dismissPaymentReturnBanner() },
            modifier = Modifier.align(Alignment.BottomCenter),
          )
        }

        if (showRecentNews) {
          RecentNewsScreen(
            state = uiState.recentNewsState,
            onArticleClick = { article -> controller.openArticleFromRecentNews(article.url) },
            onRefresh = { viewModel.refreshRecentNews() },
            onBackToHome = { controller.openHomeAndScrollTop() },
          )
        }

        CheckoutTransitionOverlay(
          visible =
            !showRecentNews &&
              uiState.isCheckoutTransitionActive &&
              !uiState.isRazorpayActive &&
              !uiState.isFullscreenAuthActive &&
              uiState.errorState == null,
        )
      }

      // Native Home / Recent News / Account bottom bar (root screens only; zero reserved height when hidden)
      if (showBottomNav) {
        BepBottomNavBar(
          activeTab = uiState.activeTab,
          onSelectTab = { tab ->
            when (tab) {
              BepTab.HOME -> controller.openHomeAndScrollTop()
              BepTab.RECENT_NEWS -> {
                if (uiState.isRecentNewsOpen) {
                  viewModel.refreshRecentNews()
                } else {
                  viewModel.openRecentNews()
                }
              }
              BepTab.ACCOUNT -> {
                viewModel.closeRecentNewsToAccount()
                controller.openAccountOrLoginModal()
              }
            }
          },
        )
      }
    }

    // Fullscreen video overlay when triggered from WebChromeClient
    customVideoView?.let { videoView ->
      AndroidView(
        factory = {
          FrameLayout(it).apply {
            setBackgroundColor(Color.BLACK)
            (videoView.parent as? ViewGroup)?.removeView(videoView)
            addView(
              videoView,
              FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              ),
            )
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    }

    // Branded splash screen shown until initial live page paints (or timeout)
    BepSplashOverlay(visible = !uiState.isInitialLoadComplete)
  }

  // Native Privacy Preferences dialog (never silently grants website consent)
  if (uiState.showPrivacyPreferencesDialog) {
    PrivacyPreferencesDialog(
      blockOptionalTrackers = uiState.blockOptionalTrackers,
      onToggleBlockOptionalTrackers = { enabled ->
        viewModel.onToggleBlockOptionalTrackers(enabled)
        onPersistTrackerPref(enabled)
        controller.injectPresentationCustomization()
        if (!enabled) {
          controller.reloadCurrentOrHome()
        }
      },
      onOpenWebsitePrivacyChoices = {
        viewModel.dismissPrivacyPreferences()
        controller.openWebsitePrivacyChoices()
      },
      onDismiss = { viewModel.dismissPrivacyPreferences() },
    )
  }

  // User confirmation dialog for external UPI / payment apps
  uiState.pendingPaymentConfirm?.let { paymentRequest ->
    UpiConfirmDialog(
      request = paymentRequest,
      onConfirm = {
        viewModel.dismissPaymentConfirmation()
        viewModel.markReturnedFromExternalPaymentPending()
        val launched = ExternalLinkLauncher.openExternalPaymentIntent(context, paymentRequest.url)
        if (!launched) {
          Toast.makeText(context, R.string.toast_checkout_unavailable, Toast.LENGTH_LONG).show()
          viewModel.showBrowserCheckoutFallback(uiState.currentUrl)
        }
      },
      onOpenBrowserInstead = {
        viewModel.showBrowserCheckoutFallback(uiState.currentUrl)
      },
      onDismiss = {
        viewModel.dismissPaymentConfirmation()
      },
    )
  }

  // Secure checkout browser fallback dialog
  if (uiState.showBrowserCheckoutDialog) {
    BrowserCheckoutDialog(
      onOpenBrowser = {
        val checkoutUrl = uiState.checkoutFallbackUrl
        viewModel.dismissBrowserCheckoutDialog()
        viewModel.markReturnedFromExternalPaymentPending()
        ExternalLinkLauncher.openInCustomTab(context, checkoutUrl)
      },
      onRefresh = {
        viewModel.dismissBrowserCheckoutDialog()
        controller.reloadCurrentOrHome()
      },
      onDismiss = {
        viewModel.dismissBrowserCheckoutDialog()
      },
    )
  }
}
