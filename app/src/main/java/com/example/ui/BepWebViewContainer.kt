package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.BuildConfig
import com.example.R
import com.example.platform.ExternalLinkLauncher
import com.example.security.AdTrackerBlocklist
import com.example.security.AppPresentationScript
import com.example.security.AutoLoginScript
import com.example.security.UrlPolicy
import java.io.ByteArrayInputStream
import org.json.JSONObject

/**
 * Factory and lifecycle controller for the hardened first-party WebView wrapped inside
 * SwipeRefreshLayout. Zero JavaScript bridges are attached.
 */
class BepWebViewController(
  private val context: Context,
  private val viewModel: BepHostViewModel,
  private val showFullscreenView: (View, WebChromeClient.CustomViewCallback) -> Unit,
  private val hideFullscreenView: () -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())
  private var activeWebView: WebView? = null
  private var activeSwipeLayout: SwipeRefreshLayout? = null
  private var pendingAutoLoginRunnable: Runnable? = null
  private val pendingStyleRunnables = mutableListOf<Runnable>()
  private var authSyncRunnable: Runnable? = null
  private var isPollingAuthState = false
  private var razorpayPollRunnable: Runnable? = null
  private var isPollingRazorpay = false
  private var checkoutTimeoutRunnable: Runnable? = null
  private var checkoutPollRunnable: Runnable? = null
  private var isPollingCheckout = false
  private var recentNewsArticleUrl: String? = null

  private val offlineErrorCodes =
    setOf(
      WebViewClient.ERROR_HOST_LOOKUP,
      WebViewClient.ERROR_CONNECT,
      WebViewClient.ERROR_TIMEOUT,
      WebViewClient.ERROR_IO,
      WebViewClient.ERROR_PROXY_AUTHENTICATION,
    )

  fun createWrappedWebView(initialUrl: String): SwipeRefreshLayout {
    WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

    val swipeLayout =
      SwipeRefreshLayout(context).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        setColorSchemeColors(
          ContextCompat.getColor(context, R.color.bep_teal),
          ContextCompat.getColor(context, R.color.bep_navy),
        )
        setProgressBackgroundColorSchemeColor(Color.WHITE)
        setDistanceToTriggerSync(220)
      }

    val webView = buildHardenedWebView()
    activeWebView = webView
    activeSwipeLayout = swipeLayout

    swipeLayout.addView(
      webView,
      ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      ),
    )

    swipeLayout.setOnChildScrollUpCallback { _, _ ->
      val currentCanScrollUp = webView.scrollY > 0 || webView.canScrollVertically(-1)
      currentCanScrollUp || !viewModel.uiState.value.pullToRefreshEnabled
    }

    swipeLayout.setOnRefreshListener {
      viewModel.onRefreshRequested()
      reloadCurrentOrHome()
    }

    val safeInitialUrl =
      if (UrlPolicy.isFirstPartyHttps(initialUrl)) initialUrl else UrlPolicy.HOME_URL
    webView.loadUrl(safeInitialUrl)

    return swipeLayout
  }

  @SuppressLint("SetJavaScriptEnabled")
  private fun buildHardenedWebView(): WebView {
    return WebView(context).apply {
      setBackgroundColor(Color.parseColor("#EDF3F8"))
      overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS

      val cookieManager = CookieManager.getInstance()
      cookieManager.setAcceptCookie(true)
      // Required for Razorpay's embedded cross-origin checkout iframe (api.razorpay.com / checkout.razorpay.com);
      // optional ad/analytics trackers remain blocked by AdTrackerBlocklist.
      cookieManager.setAcceptThirdPartyCookies(this, true)

      settings.apply {
        // JavaScript enabled strictly for the trusted first-party HTTPS website
        javaScriptEnabled = true
        domStorageEnabled = true

        // Hardened access controls
        allowFileAccess = false
        allowContentAccess = false
        @Suppress("DEPRECATION") allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION") allowUniversalAccessFromFileURLs = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

        // Prevent unprompted popups; user-initiated window.open handled safely in onCreateWindow
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          safeBrowsingEnabled = true
        }

        // Preserve responsive mobile layout matching the live website
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(false)
        builtInZoomControls = false
        displayZoomControls = false
        textZoom = 100
        cacheMode = WebSettings.LOAD_DEFAULT
        mediaPlaybackRequiresUserGesture = true
      }

      setDownloadListener { url, _, _, _, _ ->
        val action = UrlPolicy.classify(url)
        when (action) {
          is UrlPolicy.UrlAction.AllowInWebView,
          is UrlPolicy.UrlAction.OpenInCustomTab -> {
            ExternalLinkLauncher.openSecureDownload(context, url)
          }
          else -> {
            Toast.makeText(context, R.string.toast_blocked_unsafe_link, Toast.LENGTH_SHORT).show()
          }
        }
      }

      webViewClient = createWebViewClient()
      webChromeClient = createWebChromeClient()
    }
  }

  private fun createWebViewClient(): WebViewClient =
    object : WebViewClient() {

      override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?,
      ): WebResourceResponse? {
        val urlStr = request?.url?.toString()
        val blockEnabled = viewModel.uiState.value.blockOptionalTrackers
        if (AdTrackerBlocklist.shouldBlockRequest(urlStr, blockEnabled)) {
          return WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "No Content",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0)),
          )
        }
        return super.shouldInterceptRequest(view, request)
      }

      override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val rawUrl = request.url?.toString()
        if (!request.isForMainFrame) {
          val normalizedLower = rawUrl?.trim()?.lowercase().orEmpty()
          // Allow safe internal blank/srcdoc iframe navigations used by Razorpay checkout.
          if (normalizedLower == "about:blank" || normalizedLower == "about:srcdoc") {
            return false
          }
          val action = UrlPolicy.classify(rawUrl)
          return when (action) {
            is UrlPolicy.UrlAction.ConfirmExternalPayment -> {
              viewModel.requestPaymentConfirmation(action.url, action.scheme)
              true
            }
            is UrlPolicy.UrlAction.HandleAndroidIntent -> {
              routeIntentUrl(action.rawUrl)
              true
            }
            is UrlPolicy.UrlAction.Block -> true
            else -> false
          }
        }
        return routeTopLevelUrl(rawUrl)
      }

      override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        cancelPendingAutoLogin()
        cancelPendingStylePasses()
        stopRazorpayPolling()
        val prevUrl = viewModel.uiState.value.currentUrl
        val armed = viewModel.onPotentialBepPayNavigation(url, prevUrl)
        viewModel.onPageStarted(url)
        if (armed) {
          scheduleCheckoutTransitionTimeout(view)
          startCheckoutTransitionPolling(view)
        } else if (!viewModel.uiState.value.isCheckoutTransitionActive) {
          stopCheckoutTransitionWatchers()
        }
      }

      override fun onPageCommitVisible(view: WebView, url: String?) {
        super.onPageCommitVisible(view, url)
        injectCheckoutVerifiedFlagIfNeeded(view, url)
        injectPresentationCustomization(view, url)
        viewModel.onPageCommitted(url)
      }

      override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        CookieManager.getInstance().flush()
        injectPresentationCustomization(view, url)
        schedulePresentationReapplyPasses(view, url)
        viewModel.onPageFinished(url, view.canGoBack())

        if (UrlPolicy.isHomePage(url)) {
          stopRazorpayPolling()
          if (viewModel.consumePendingOpenAccount()) {
            mainHandler.postDelayed({ openAccountOrLoginModal() }, 450L)
            viewModel.markAutoLoginCompleted()
            return
          }
          if (viewModel.consumePendingScrollToCourses()) {
            mainHandler.postDelayed({ scrollToCourses() }, 350L)
          }
        } else if (UrlPolicy.isFirstPartyHttps(url) && !UrlPolicy.isActiveExamPage(url)) {
          startRazorpayPolling(view)
        } else {
          stopRazorpayPolling()
        }

        scheduleOncePerLaunchAutoLogin(view, url)
      }

      override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        viewModel.onBackAvailabilityChanged(view.canGoBack())
        if (!url.isNullOrBlank()) {
          viewModel.onPageStarted(url)
          injectCheckoutVerifiedFlagIfNeeded(view, url)
          injectPresentationCustomization(view, url)
        }
      }

      override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
      ) {
        super.onReceivedError(view, request, error)
        if (!request.isForMainFrame) return

        val failingUrl = request.url?.toString().orEmpty()
        if (error.errorCode == ERROR_UNKNOWN && failingUrl.isBlank()) return

        val isOffline = error.errorCode in offlineErrorCodes
        viewModel.onMainFrameError(
          failingUrl = failingUrl.ifBlank { UrlPolicy.HOME_URL },
          isOffline = isOffline,
        )
        if (UrlPolicy.isPaymentRelatedUrl(failingUrl)) {
          viewModel.showBrowserCheckoutFallback(failingUrl)
        }
      }

      override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse,
      ) {
        super.onReceivedHttpError(view, request, errorResponse)
        if (!request.isForMainFrame) return
        val status = errorResponse.statusCode
        if (status in listOf(500, 502, 503, 504)) {
          val failingUrl = request.url?.toString().orEmpty().ifBlank { UrlPolicy.HOME_URL }
          viewModel.onMainFrameError(failingUrl = failingUrl, isOffline = false)
        }
      }

      override fun onReceivedSslError(
        view: WebView,
        handler: SslErrorHandler,
        error: SslError,
      ) {
        // STRICT SECURITY: Never bypass TLS verification.
        handler.cancel()
        val failingUrl = error.url?.takeIf { it.isNotBlank() } ?: UrlPolicy.HOME_URL
        viewModel.onSslError(failingUrl)
      }

      override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
      ): Boolean {
        val lastUrl = view.url ?: UrlPolicy.HOME_URL
        destroyActiveWebViewOnly()
        val swipe = activeSwipeLayout
        if (swipe != null) {
          val rebuilt = buildHardenedWebView()
          activeWebView = rebuilt
          swipe.removeAllViews()
          swipe.addView(
            rebuilt,
            ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            ),
          )
          rebuilt.loadUrl(if (UrlPolicy.isFirstPartyHttps(lastUrl)) lastUrl else UrlPolicy.HOME_URL)
        }
        return true
      }
    }

  private fun createWebChromeClient(): WebChromeClient =
    object : WebChromeClient() {
      override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        viewModel.onProgressChanged(newProgress)
      }

      override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?,
      ): Boolean {
        if (!isUserGesture || resultMsg == null) {
          return false
        }

        val hitUrl = view.hitTestResult.extra
        if (!hitUrl.isNullOrBlank() && UrlPolicy.classify(hitUrl) !is UrlPolicy.UrlAction.Block) {
          routeTopLevelUrl(hitUrl)
          return false
        }

        // Safe throwaway URL-only interceptor for JS window.open (e.g., Razorpay checkout popup).
        val interceptor =
          WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient =
              object : WebViewClient() {
                private var handled = false

                override fun shouldOverrideUrlLoading(
                  popupView: WebView,
                  request: WebResourceRequest,
                ): Boolean {
                  if (!handled) {
                    handled = true
                    routeTopLevelUrl(request.url?.toString())
                    mainHandler.post { runCatching { popupView.destroy() } }
                  }
                  return true
                }

                override fun onPageStarted(
                  popupView: WebView,
                  url: String?,
                  favicon: Bitmap?,
                ) {
                  if (!handled && !url.isNullOrBlank() && url != "about:blank") {
                    handled = true
                    routeTopLevelUrl(url)
                    popupView.stopLoading()
                    mainHandler.post { runCatching { popupView.destroy() } }
                  }
                }
              }
          }

        val transport =
          resultMsg.obj as? WebView.WebViewTransport
            ?: run {
              interceptor.destroy()
              return false
            }
        transport.webView = interceptor
        resultMsg.sendToTarget()

        mainHandler.postDelayed({ runCatching { interceptor.destroy() } }, 5000L)
        return true
      }

      override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
        if (view != null && callback != null) {
          showFullscreenView(view, callback)
        }
      }

      override fun onHideCustomView() {
        hideFullscreenView()
      }
    }

  private fun injectCheckoutVerifiedFlagIfNeeded(webView: WebView, targetUrl: String?) {
    val verifiedPath = viewModel.verifiedCheckoutPathFor(targetUrl) ?: return
    val escapedPath = JSONObject.quote(verifiedPath)
    webView.evaluateJavascript(
      "(function(){try{window.__bepVerifiedBepPayPath=$escapedPath;}catch(e){}})();",
      null,
    )
  }

  /**
   * Injects strictly scoped, idempotent app-local CSS/DOM presentation polish
   * ONLY on exact first-party HTTPS pages (never on external or checkout pages).
   */
  fun injectPresentationCustomization(webView: WebView? = activeWebView, url: String? = webView?.url) {
    val targetView = webView ?: return
    val targetUrl = url ?: targetView.url
    if (!UrlPolicy.isFirstPartyHttps(targetUrl)) return
    if (UrlPolicy.isActiveExamPage(targetUrl)) {
      targetView.evaluateJavascript(AppPresentationScript.REMOVE_APP_STYLES_FOR_PROTECTED_JS, null)
      return
    }

    injectCheckoutVerifiedFlagIfNeeded(targetView, targetUrl)
    val script = AppPresentationScript.buildInjectScript(viewModel.uiState.value.blockOptionalTrackers)
    targetView.evaluateJavascript(script) { rawResult ->
      parsePresentationResult(targetView, rawResult)
    }
  }

  private fun parsePresentationResult(webView: WebView, rawResult: String?) {
    if (rawResult.isNullOrBlank() || rawResult == "null") return
    runCatching {
      val unwrapped =
        if (rawResult.startsWith("\"") && rawResult.endsWith("\"")) {
          org.json.JSONTokener(rawResult).nextValue() as? String ?: return
        } else {
          rawResult
        }
      val json = JSONObject(unwrapped)
      if (!json.optBoolean("applied", false)) {
        if (json.optBoolean("isProtected", false)) {
          viewModel.onAuthModalClosed()
          viewModel.onReadyToDismissSplash()
        }
        return
      }

      val gridFound = json.optBoolean("gridFound", false)
      val eligible = json.optInt("eligibleCourses", 0)
      val styled = json.optInt("styledCourses", 0)
      val skippedHidden = json.optInt("skippedHidden", 0)
      val excludedSocial = json.optInt("excludedSocial", 0)
      val authModalOpen = json.optBoolean("authModalOpen", false)
      val authMode = json.optString("authMode", "none")
      val razorpayActive = json.optBoolean("razorpayActive", false)
      val session = json.optString("session", "unknown")
      val entitlementMode = json.optString("entitlementMode", "all_courses")
      val ownedCount = json.optInt("ownedCount", 0)
      val browseAllActive = json.optBoolean("browseAllActive", false)
      val firstTestServerLocked = json.optBoolean("firstTestServerLocked", false)

      val authStateRaw = json.optString("authState", session)
      val authJustCompleted = json.optBoolean("authJustCompleted", false)
      val sessionVerified = json.optBoolean("sessionVerified", false)
      val checkoutTransitionActive = json.optBoolean("checkoutTransitionActive", false)
      val checkoutTransitionReason = json.optString("checkoutTransitionReason", "none")

      // Debug-only non-PII diagnostic counts (no credentials, emails, tokens, or URLs)
      if (BuildConfig.DEBUG) {
        Log.d(
          "BepPresentation",
          "gridFound=$gridFound eligible=$eligible styled=$styled hidden=$skippedHidden " +
            "excluded=$excludedSocial authState=$authStateRaw verified=$sessionVerified " +
            "justCompleted=$authJustCompleted session=$session authOpen=$authModalOpen mode=$authMode " +
            "entitlement=$entitlementMode owned=$ownedCount browseAll=$browseAllActive " +
            "firstTestLocked=$firstTestServerLocked rzp=$razorpayActive " +
            "coTrans=$checkoutTransitionActive coReason=$checkoutTransitionReason",
        )
      }

      val linksJson = json.optJSONObject("links")
      val links =
        PolicyLinks(
          privacy = linksJson?.optString("privacy").orEmpty(),
          refund = linksJson?.optString("refund").orEmpty(),
          terms = linksJson?.optString("terms").orEmpty(),
          contact = linksJson?.optString("contact").orEmpty(),
        )
      val transition =
        viewModel.onPresentationAppliedWithTransition(
          session = session,
          discoveredLinks = links,
          authModalOpen = authModalOpen,
          authMode = authMode,
          razorpayActive = razorpayActive,
          entitlementModeRaw = entitlementMode,
          ownedCount = ownedCount,
          firstTestServerLocked = firstTestServerLocked,
          authStateRaw = authStateRaw,
          authJustCompleted = authJustCompleted,
          currentUrl = webView.url ?: UrlPolicy.HOME_URL,
        )
      viewModel.onCheckoutTransitionReported(
        active = checkoutTransitionActive,
        reason = checkoutTransitionReason,
        currentUrl = webView.url,
      )
      if (checkoutTransitionActive && !razorpayActive && !authModalOpen) {
        startCheckoutTransitionPolling(webView)
      } else if (!viewModel.uiState.value.isCheckoutTransitionActive || razorpayActive || authModalOpen) {
        stopCheckoutTransitionWatchers()
      }

      if (authStateRaw == "signed_in") {
        viewModel.onToggleBrowseOtherCourses(browseAllActive)
        stopAuthStatePolling()
      } else if (authModalOpen && !razorpayActive && authStateRaw == "signed_out") {
        startAuthStatePolling(webView)
      } else {
        stopAuthStatePolling()
      }

      // Splash handoff: dismiss immediately once auth state settles (signed_in or signed_out modal open) or Razorpay active
      if (!viewModel.uiState.value.isInitialLoadComplete) {
        if (authStateRaw == "signed_in" || authModalOpen || razorpayActive) {
          viewModel.onReadyToDismissSplash()
        }
      }

      // On genuine sign-in / signup success with session: force Home tab, stop polling, and navigate Home once if needed
      if (transition.justSignedIn) {
        viewModel.markAutoLoginCompleted()
        viewModel.onReadyToDismissSplash()
        if (transition.shouldNavigateHome && !UrlPolicy.isHomePage(webView.url)) {
          webView.loadUrl(UrlPolicy.HOME_URL)
        }
      }

      // If user just logged out from My account, reset to Sign Up first and reopen full-screen auth
      if (transition.justLoggedOut) {
        webView.evaluateJavascript(AppPresentationScript.RESET_TO_SIGNUP_VIEW_JS, null)
        if (UrlPolicy.isHomePage(webView.url)) {
          mainHandler.postDelayed({ openAccountOrLoginModal(selectAccountTab = false) }, 250L)
        }
      }
    }
  }

  private fun startAuthStatePolling(webView: WebView) {
    if (isPollingAuthState) return
    isPollingAuthState = true
    val poll =
      object : Runnable {
        override fun run() {
          if (!isPollingAuthState || activeWebView !== webView) return
          if (!viewModel.uiState.value.isFullscreenAuthActive) {
            stopAuthStatePolling()
            return
          }
          injectPresentationCustomization(webView, webView.url)
          mainHandler.postDelayed(this, 650L)
        }
      }
    authSyncRunnable = poll
    mainHandler.postDelayed(poll, 650L)
  }

  private fun stopAuthStatePolling() {
    isPollingAuthState = false
    authSyncRunnable?.let { mainHandler.removeCallbacks(it) }
    authSyncRunnable = null
  }

  private fun startRazorpayPolling(webView: WebView) {
    if (isPollingRazorpay) return
    isPollingRazorpay = true
    val poll =
      object : Runnable {
        override fun run() {
          if (!isPollingRazorpay || activeWebView !== webView) return
          val url = webView.url
          if (!UrlPolicy.isFirstPartyHttps(url) || UrlPolicy.isHomePage(url) || UrlPolicy.isActiveExamPage(url)) {
            stopRazorpayPolling()
            return
          }
          webView.evaluateJavascript(AppPresentationScript.CHECK_RAZORPAY_STATE_JS) { raw ->
            val active = raw?.trim('"') == "1"
            viewModel.onRazorpayVisibilityChanged(active)
          }
          mainHandler.postDelayed(this, 1000L)
        }
      }
    razorpayPollRunnable = poll
    mainHandler.postDelayed(poll, 1000L)
  }

  private fun stopRazorpayPolling() {
    isPollingRazorpay = false
    razorpayPollRunnable?.let { mainHandler.removeCallbacks(it) }
    razorpayPollRunnable = null
  }

  private fun scheduleCheckoutTransitionTimeout(webView: WebView) {
    checkoutTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
    val timeout = Runnable {
      if (activeWebView !== webView) return@Runnable
      stopCheckoutTransitionWatchers()
      viewModel.clearCheckoutTransition()
      webView.evaluateJavascript(AppPresentationScript.CLEAR_CHECKOUT_TRANSITION_JS, null)
    }
    checkoutTimeoutRunnable = timeout
    mainHandler.postDelayed(timeout, 12_000L)
  }

  private fun startCheckoutTransitionPolling(webView: WebView) {
    if (isPollingCheckout) return
    isPollingCheckout = true
    val poll =
      object : Runnable {
        override fun run() {
          if (!isPollingCheckout || activeWebView !== webView) return
          if (!viewModel.uiState.value.isCheckoutTransitionActive) {
            stopCheckoutTransitionWatchers()
            return
          }
          injectPresentationCustomization(webView, webView.url)
          mainHandler.postDelayed(this, 350L)
        }
      }
    checkoutPollRunnable = poll
    mainHandler.postDelayed(poll, 350L)
  }

  private fun stopCheckoutTransitionWatchers() {
    isPollingCheckout = false
    checkoutPollRunnable?.let { mainHandler.removeCallbacks(it) }
    checkoutPollRunnable = null
    checkoutTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
    checkoutTimeoutRunnable = null
  }

  private fun routeTopLevelUrl(rawUrl: String?): Boolean {
    return when (val action = UrlPolicy.classify(rawUrl)) {
      is UrlPolicy.UrlAction.AllowInWebView -> {
        viewModel.onNavigationStartedClearingError()
        false
      }
      is UrlPolicy.UrlAction.OpenInCustomTab -> {
        if (action.isCheckoutProvider) {
          viewModel.markReturnedFromExternalPaymentPending()
        }
        val launched = ExternalLinkLauncher.openInCustomTab(context, action.url)
        if (!launched && action.isCheckoutProvider) {
          viewModel.showBrowserCheckoutFallback(action.url)
        }
        true
      }
      is UrlPolicy.UrlAction.ConfirmExternalPayment -> {
        viewModel.requestPaymentConfirmation(action.url, action.scheme)
        true
      }
      is UrlPolicy.UrlAction.HandleAndroidIntent -> {
        routeIntentUrl(action.rawUrl)
        true
      }
      is UrlPolicy.UrlAction.OpenSystemContact -> {
        ExternalLinkLauncher.openContact(context, action.url)
        true
      }
      is UrlPolicy.UrlAction.Block -> {
        if (!rawUrl.isNullOrBlank() && rawUrl != "about:blank") {
          Toast.makeText(context, R.string.toast_blocked_unsafe_link, Toast.LENGTH_SHORT).show()
        }
        true
      }
    }
  }

  private fun routeIntentUrl(rawIntentUrl: String) {
    ExternalLinkLauncher.handleIntentUri(
      context = context,
      rawIntentUrl = rawIntentUrl,
      onConfirmPayment = { url, scheme ->
        viewModel.requestPaymentConfirmation(url, scheme)
      },
      onOpenHttpsFallback = { safeHttps ->
        viewModel.markReturnedFromExternalPaymentPending()
        val launched = ExternalLinkLauncher.openInCustomTab(context, safeHttps)
        if (!launched) {
          viewModel.showBrowserCheckoutFallback(safeHttps)
        }
      },
      onBlocked = {
        Toast.makeText(context, R.string.toast_blocked_unsafe_link, Toast.LENGTH_SHORT).show()
      },
    )
  }

  private fun scheduleOncePerLaunchAutoLogin(webView: WebView, url: String?) {
    if (!viewModel.shouldRunAutoLogin(url)) {
      viewModel.onReadyToDismissSplash()
      return
    }

    cancelPendingAutoLogin()
    val runnable = Runnable {
      if (!viewModel.shouldRunAutoLogin(webView.url)) {
        viewModel.onReadyToDismissSplash()
        return@Runnable
      }
      // Wait for website SDK/auth state hydration before ever clicking Login / Sign Up
      if (viewModel.uiState.value.authState == AuthState.LOADING) {
        if (viewModel.canRetryAutoLoginOnce()) {
          viewModel.consumeAutoLoginRetry()
          injectPresentationCustomization(webView, webView.url)
          scheduleOncePerLaunchAutoLogin(webView, webView.url)
        } else {
          viewModel.onReadyToDismissSplash()
        }
        return@Runnable
      }
      if (viewModel.uiState.value.authState == AuthState.SIGNED_IN) {
        viewModel.markAutoLoginCompleted()
        viewModel.onReadyToDismissSplash()
        return@Runnable
      }

      webView.evaluateJavascript(AutoLoginScript.CLICK_LOGIN_IF_VISIBLE_JS) { rawResult ->
        val result = rawResult?.trim('"').orEmpty()
        when (result) {
          AutoLoginScript.RESULT_CLICKED -> {
            viewModel.markAutoLoginCompleted()
            // Apply full-screen branded auth immediately before dismissing splash so home never flashes!
            mainHandler.postDelayed({
              injectPresentationCustomization(webView, webView.url)
              mainHandler.postDelayed({ viewModel.onReadyToDismissSplash() }, 160L)
            }, 140L)
          }
          AutoLoginScript.RESULT_ALREADY_SIGNED_IN,
          AutoLoginScript.RESULT_NOT_FOUND -> {
            viewModel.markAutoLoginCompleted()
            viewModel.onReadyToDismissSplash()
          }
          AutoLoginScript.RESULT_NOT_READY -> {
            if (viewModel.canRetryAutoLoginOnce()) {
              viewModel.consumeAutoLoginRetry()
              val retry = Runnable {
                if (!viewModel.shouldRunAutoLogin(webView.url)) {
                  viewModel.onReadyToDismissSplash()
                  return@Runnable
                }
                if (viewModel.uiState.value.authState == AuthState.SIGNED_IN) {
                  viewModel.markAutoLoginCompleted()
                  viewModel.onReadyToDismissSplash()
                  return@Runnable
                }
                webView.evaluateJavascript(AutoLoginScript.CLICK_LOGIN_IF_VISIBLE_JS) { retryRaw ->
                  val retryRes = retryRaw?.trim('"').orEmpty()
                  viewModel.markAutoLoginCompleted()
                  if (retryRes == AutoLoginScript.RESULT_CLICKED) {
                    mainHandler.postDelayed({
                      injectPresentationCustomization(webView, webView.url)
                      mainHandler.postDelayed({ viewModel.onReadyToDismissSplash() }, 160L)
                    }, 140L)
                  } else {
                    viewModel.onReadyToDismissSplash()
                  }
                }
              }
              pendingAutoLoginRunnable = retry
              mainHandler.postDelayed(retry, 700L)
            } else {
              viewModel.markAutoLoginCompleted()
              viewModel.onReadyToDismissSplash()
            }
          }
          else -> {
            viewModel.markAutoLoginCompleted()
            viewModel.onReadyToDismissSplash()
          }
        }
      }
    }
    pendingAutoLoginRunnable = runnable
    mainHandler.postDelayed(runnable, 320L)
  }

  private fun schedulePresentationReapplyPasses(webView: WebView, url: String?) {
    if (!UrlPolicy.isFirstPartyHttps(url) || UrlPolicy.isActiveExamPage(url)) return
    cancelPendingStylePasses()
    val delays = listOf(250L, 900L, 1800L)
    delays.forEach { delayMs ->
      val runnable = Runnable {
        if (activeWebView === webView) {
          injectPresentationCustomization(webView, webView.url ?: url)
        }
      }
      pendingStyleRunnables.add(runnable)
      mainHandler.postDelayed(runnable, delayMs)
    }
  }

  private fun cancelPendingStylePasses() {
    pendingStyleRunnables.forEach { mainHandler.removeCallbacks(it) }
    pendingStyleRunnables.clear()
  }

  private fun cancelPendingAutoLogin() {
    pendingAutoLoginRunnable?.let { mainHandler.removeCallbacks(it) }
    pendingAutoLoginRunnable = null
  }

  fun openHomeAndScrollTop() {
    val webView = activeWebView ?: return
    recentNewsArticleUrl = null
    viewModel.closeRecentNewsToHome()
    viewModel.onNavigationStartedClearingError()
    viewModel.onTabSelected(BepTab.HOME)
    if (UrlPolicy.isHomePage(webView.url)) {
      webView.evaluateJavascript("window.scrollTo({ top: 0, behavior: 'smooth' });", null)
    } else {
      webView.loadUrl(UrlPolicy.HOME_URL)
    }
  }

  fun openArticleFromRecentNews(url: String) {
    val webView = activeWebView ?: return
    if (!UrlPolicy.isFirstPartyHttps(url)) {
      Toast.makeText(context, R.string.toast_blocked_unsafe_link, Toast.LENGTH_SHORT).show()
      return
    }
    recentNewsArticleUrl = url
    viewModel.onNavigationStartedClearingError()
    viewModel.onRecentNewsArticleOpened(url)
    webView.loadUrl(url)
  }

  fun isOnRecentNewsEntryArticle(): Boolean {
    val entry = recentNewsArticleUrl ?: return false
    val current = activeWebView?.url ?: return false
    return normalizeComparableUrl(current) == normalizeComparableUrl(entry)
  }

  private fun normalizeComparableUrl(raw: String): String {
    val withoutFragment = raw.substringBefore('#').trim()
    return withoutFragment.trimEnd('/').lowercase()
  }

  private fun scrollToCourses() {
    val webView = activeWebView ?: return
    injectPresentationCustomization(webView, webView.url)
    webView.evaluateJavascript(AppPresentationScript.SCROLL_TO_COURSES_JS, null)
  }

  fun openAccountOrLoginModal(selectAccountTab: Boolean = true) {
    val webView = activeWebView ?: return
    recentNewsArticleUrl = null
    if (selectAccountTab) {
      viewModel.closeRecentNewsToAccount()
      viewModel.onTabSelected(BepTab.ACCOUNT)
    }
    if (!UrlPolicy.isFirstPartyHttps(webView.url)) {
      viewModel.setPendingOpenAccount()
      webView.loadUrl(UrlPolicy.HOME_URL)
      return
    }
    webView.evaluateJavascript(AutoLoginScript.OPEN_ACCOUNT_OR_LOGIN_JS) { rawResult ->
      val result = rawResult?.trim('"').orEmpty()
      when (result) {
        AutoLoginScript.RESULT_OPENED_ACCOUNT -> {
          // Signed-in My account modal remains accessible normally (no full-screen login takeover)
          mainHandler.postDelayed({ injectPresentationCustomization(webView, webView.url) }, 160L)
        }
        AutoLoginScript.RESULT_OPENED_LOGIN -> {
          // Signed-out Login modal immediately transitions to full-screen branded auth
          mainHandler.postDelayed({ injectPresentationCustomization(webView, webView.url) }, 140L)
        }
        else -> {
          if (!UrlPolicy.isHomePage(webView.url)) {
            viewModel.setPendingOpenAccount()
            webView.loadUrl(UrlPolicy.HOME_URL)
          } else {
            Toast.makeText(context, R.string.toast_account_unavailable, Toast.LENGTH_SHORT).show()
          }
        }
      }
    }
  }

  fun openPolicyPage(type: PolicyLinkType) {
    val webView = activeWebView ?: return
    val url = viewModel.uiState.value.policyLinks.urlFor(type)
    if (url.isNotBlank() && UrlPolicy.isFirstPartyHttps(url)) {
      viewModel.onNavigationStartedClearingError()
      webView.loadUrl(url)
    } else {
      Toast.makeText(context, R.string.toast_policy_unavailable, Toast.LENGTH_SHORT).show()
    }
  }

  fun openWebsitePrivacyChoices() {
    val webView = activeWebView ?: return
    if (!UrlPolicy.isFirstPartyHttps(webView.url)) {
      Toast.makeText(context, R.string.toast_site_consent_unavailable, Toast.LENGTH_SHORT).show()
      return
    }
    webView.evaluateJavascript(AppPresentationScript.OPEN_PRIVACY_PREFERENCES_JS) { rawResult ->
      val result = rawResult?.trim('"').orEmpty()
      if (result != "opened") {
        Toast.makeText(context, R.string.toast_site_consent_unavailable, Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun setRefreshing(refreshing: Boolean) {
    activeSwipeLayout?.isRefreshing = refreshing
  }

  fun setPullToRefreshEnabled(enabled: Boolean) {
    activeSwipeLayout?.isEnabled = enabled
  }

  fun reloadCurrentOrHome() {
    val webView = activeWebView ?: return
    viewModel.onNavigationStartedClearingError()
    val current = webView.url
    if (UrlPolicy.isFirstPartyHttps(current)) {
      webView.reload()
    } else {
      webView.loadUrl(UrlPolicy.HOME_URL)
    }
  }

  fun loadHome() {
    val webView = activeWebView ?: return
    recentNewsArticleUrl = null
    viewModel.closeRecentNewsToHome()
    viewModel.onNavigationStartedClearingError()
    viewModel.onTabSelected(BepTab.HOME)
    webView.loadUrl(UrlPolicy.HOME_URL)
  }

  fun canGoBack(): Boolean = activeWebView?.canGoBack() == true

  fun cancelCheckoutTransitionAndGoBack() {
    stopCheckoutTransitionWatchers()
    viewModel.clearCheckoutTransition()
    activeWebView?.evaluateJavascript(AppPresentationScript.CLEAR_CHECKOUT_TRANSITION_JS, null)
    goBack()
  }

  fun goBack() {
    val webView = activeWebView ?: return
    stopCheckoutTransitionWatchers()
    viewModel.clearCheckoutTransition()
    webView.evaluateJavascript(AppPresentationScript.CLEAR_CHECKOUT_TRANSITION_JS, null)
    if (webView.canGoBack()) {
      viewModel.onNavigationStartedClearingError()
      webView.goBack()
      viewModel.onBackAvailabilityChanged(webView.canGoBack())
    }
  }

  fun flushCookies() {
    runCatching { CookieManager.getInstance().flush() }
  }

  fun onResume() {
    activeWebView?.let { wv ->
      wv.onResume()
      val url = wv.url
      if (UrlPolicy.isFirstPartyHttps(url) && !UrlPolicy.isHomePage(url) && !UrlPolicy.isActiveExamPage(url)) {
        startRazorpayPolling(wv)
      }
    }
  }

  fun onPause() {
    stopRazorpayPolling()
    flushCookies()
    activeWebView?.onPause()
  }

  private fun destroyActiveWebViewOnly() {
    cancelPendingAutoLogin()
    cancelPendingStylePasses()
    stopAuthStatePolling()
    stopRazorpayPolling()
    stopCheckoutTransitionWatchers()
    activeWebView?.let { wv ->
      wv.stopLoading()
      (wv.parent as? ViewGroup)?.removeView(wv)
      wv.destroy()
    }
    activeWebView = null
  }

  fun destroy() {
    cancelPendingAutoLogin()
    cancelPendingStylePasses()
    stopAuthStatePolling()
    stopRazorpayPolling()
    stopCheckoutTransitionWatchers()
    flushCookies()
    destroyActiveWebViewOnly()
    activeSwipeLayout = null
  }
}
