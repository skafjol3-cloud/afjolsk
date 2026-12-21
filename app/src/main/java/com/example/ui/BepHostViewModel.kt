package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.news.NewsArticle
import com.example.news.RecentNewsFeed
import com.example.news.RecentNewsUiState
import com.example.security.UrlPolicy
import java.io.IOException
import java.net.URI
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val CHECKOUT_TRANSITION_TTL_MS = 12_000L

class BepHostViewModel(
  private val newsFetcher: suspend () -> Result<List<NewsArticle>> = {
    RecentNewsFeed.fetchLatestArticles()
  },
  private val clockMs: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {
  private val _uiState = MutableStateFlow(BepHostUiState())
  val uiState: StateFlow<BepHostUiState> = _uiState.asStateFlow()

  private var pendingPaymentReturn = false
  private var autoLoginRetryCount = 0
  private var pendingScrollToCourses = false
  private var pendingOpenAccount = false
  private var handledHomeRedirectForCurrentSession = false
  private var lastKnownAuthState = AuthState.LOADING
  private var newsFetchJob: Job? = null
  private var verifiedCheckoutOrigin: String = ""
  private var verifiedCheckoutCoursePath: String = ""
  private var verifiedCheckoutTestPath: String = ""
  private var verifiedCheckoutExpiresAtMs: Long = 0L

  private fun normalizePathForCheckout(rawPath: String?): String {
    val trimmed = rawPath.orEmpty().trim().lowercase(Locale.ROOT)
    if (trimmed.isEmpty() || trimmed == "/") return "/"
    return trimmed.trimEnd('/')
  }

  private fun parseFirstPartyOriginAndPath(rawUrl: String?): Triple<String, String, String>? {
    if (!UrlPolicy.isFirstPartyHttps(rawUrl)) return null
    val uri =
      try {
        URI(rawUrl!!.trim())
      } catch (_: Exception) {
        return null
      }
    val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
    val origin = "https://$host"
    val path = normalizePathForCheckout(uri.rawPath)
    val fragment = uri.rawFragment.orEmpty().lowercase(Locale.ROOT)
    return Triple(origin, path, fragment)
  }

  /**
   * Arms the one-shot checkout transition ONLY when navigating from a trusted first-party
   * course-series page (/p/...) to a DIFFERENT first-party test page (/p/...) carrying #bep-pay.
   * Direct links (no course source page or no #bep-pay hash) never arm this state.
   */
  fun onPotentialBepPayNavigation(targetUrl: String?, sourceUrl: String?): Boolean {
    val target = parseFirstPartyOriginAndPath(targetUrl) ?: return false
    val (targetOrigin, targetPath, targetFragment) = target
    if (targetFragment != "bep-pay" || !targetPath.startsWith("/p/")) {
      return false
    }
    val source = parseFirstPartyOriginAndPath(sourceUrl)
    if (source == null || source.first != targetOrigin) {
      clearCheckoutTransition()
      return false
    }
    val sourcePath = source.second
    if (!sourcePath.startsWith("/p/") || sourcePath == targetPath) {
      clearCheckoutTransition()
      return false
    }
    val expiresAt = clockMs() + CHECKOUT_TRANSITION_TTL_MS
    verifiedCheckoutOrigin = targetOrigin
    verifiedCheckoutCoursePath = sourcePath
    verifiedCheckoutTestPath = targetPath
    verifiedCheckoutExpiresAtMs = expiresAt
    _uiState.update {
      it.copy(
        isCheckoutTransitionActive = true,
        checkoutTransitionTestPath = targetPath,
        checkoutTransitionCoursePath = sourcePath,
        checkoutTransitionExpiresAtMs = expiresAt,
      )
    }
    return true
  }

  /**
   * Returns the verified test pathname only while the one-shot handoff is unexpired and matches
   * the exact trusted origin + test pathname.
   */
  fun verifiedCheckoutPathFor(url: String?): String? {
    if (verifiedCheckoutTestPath.isEmpty()) return null
    if (clockMs() >= verifiedCheckoutExpiresAtMs) {
      clearCheckoutTransition()
      return null
    }
    val parsed = parseFirstPartyOriginAndPath(url) ?: return null
    return if (parsed.first == verifiedCheckoutOrigin && parsed.second == verifiedCheckoutTestPath) {
      verifiedCheckoutTestPath
    } else {
      null
    }
  }

  fun onCheckoutTransitionReported(
    active: Boolean,
    reason: String,
    currentUrl: String?,
  ) {
    if (!active) {
      // Only keep native overlay armed before the page DOM has committed/decided;
      // once JS reports a definitive non-active reason, clear immediately.
      if (
        reason == "razorpay_opened" ||
          reason == "auth_required" ||
          reason == "already_entitled" ||
          reason == "error_restored" ||
          reason == "expired" ||
          reason == "direct_link" ||
          reason == "mismatch" ||
          reason == "none"
      ) {
        clearCheckoutTransition()
      }
      return
    }
    val verifiedPath = verifiedCheckoutPathFor(currentUrl)
    if (verifiedPath == null) {
      clearCheckoutTransition()
      return
    }
    _uiState.update {
      it.copy(
        isCheckoutTransitionActive = true,
        checkoutTransitionTestPath = verifiedPath,
        checkoutTransitionCoursePath = verifiedCheckoutCoursePath,
        checkoutTransitionExpiresAtMs = verifiedCheckoutExpiresAtMs,
      )
    }
  }

  fun clearCheckoutTransition() {
    verifiedCheckoutOrigin = ""
    verifiedCheckoutCoursePath = ""
    verifiedCheckoutTestPath = ""
    verifiedCheckoutExpiresAtMs = 0L
    _uiState.update { state ->
      if (
        !state.isCheckoutTransitionActive &&
          state.checkoutTransitionTestPath.isEmpty() &&
          state.checkoutTransitionCoursePath.isEmpty() &&
          state.checkoutTransitionExpiresAtMs == 0L
      ) {
        state
      } else {
        state.copy(
          isCheckoutTransitionActive = false,
          checkoutTransitionTestPath = "",
          checkoutTransitionCoursePath = "",
          checkoutTransitionExpiresAtMs = 0L,
        )
      }
    }
  }

  fun setInitialTrackerBlockingPreference(enabled: Boolean) {
    _uiState.update { it.copy(blockOptionalTrackers = enabled) }
  }

  fun onToggleBlockOptionalTrackers(enabled: Boolean) {
    _uiState.update { it.copy(blockOptionalTrackers = enabled) }
  }

  fun showPrivacyPreferences() {
    _uiState.update { it.copy(showPrivacyPreferencesDialog = true) }
  }

  fun dismissPrivacyPreferences() {
    _uiState.update { it.copy(showPrivacyPreferencesDialog = false) }
  }

  fun onTabSelected(tab: BepTab) {
    _uiState.update { state ->
      when (tab) {
        BepTab.RECENT_NEWS -> state.copy(activeTab = BepTab.RECENT_NEWS)
        BepTab.HOME ->
          state.copy(
            activeTab = BepTab.HOME,
            isRecentNewsOpen = false,
            openedFromRecentNews = false,
          )
        BepTab.ACCOUNT ->
          state.copy(
            activeTab = BepTab.ACCOUNT,
            isRecentNewsOpen = false,
            openedFromRecentNews = false,
          )
      }
    }
  }

  fun openRecentNews() {
    _uiState.update {
      it.copy(
        activeTab = BepTab.RECENT_NEWS,
        isRecentNewsOpen = true,
        openedFromRecentNews = false,
      )
    }
    refreshRecentNews()
  }

  fun refreshRecentNews() {
    newsFetchJob?.cancel()
    _uiState.update { state ->
      val current = state.recentNewsState
      val next =
        if (current is RecentNewsUiState.Success) {
          current.copy(isRefreshing = true)
        } else {
          RecentNewsUiState.Loading
        }
      state.copy(recentNewsState = next)
    }
    newsFetchJob =
      viewModelScope.launch {
        val result = newsFetcher()
        _uiState.update { state ->
          val next =
            result.fold(
              onSuccess = { articles ->
                if (articles.isEmpty()) RecentNewsUiState.Empty
                else RecentNewsUiState.Success(articles = articles, isRefreshing = false)
              },
              onFailure = { error ->
                val isOffline = error is IOException
                RecentNewsUiState.Error(isOffline = isOffline)
              },
            )
          state.copy(recentNewsState = next)
        }
      }
  }

  fun onRecentNewsArticleOpened(articleUrl: String? = null) {
    _uiState.update { state ->
      val nextUrl = articleUrl?.takeIf { it.isNotBlank() } ?: state.currentUrl
      val isHome = if (articleUrl != null) UrlPolicy.isHomePage(nextUrl) else state.isHomePage
      val isExamOrCheckout =
        if (articleUrl != null) UrlPolicy.isActiveExamPage(nextUrl) else state.isExamOrCheckoutPage
      state.copy(
        activeTab = BepTab.RECENT_NEWS,
        isRecentNewsOpen = false,
        openedFromRecentNews = true,
        currentUrl = nextUrl,
        isHomePage = isHome,
        isExamOrCheckoutPage = isExamOrCheckout,
        pullToRefreshEnabled =
          if (articleUrl != null) UrlPolicy.isPullToRefreshAllowed(nextUrl)
          else state.pullToRefreshEnabled,
        errorState = null,
      )
    }
  }

  fun returnFromArticleToRecentNews() {
    _uiState.update {
      it.copy(
        activeTab = BepTab.RECENT_NEWS,
        isRecentNewsOpen = true,
        openedFromRecentNews = false,
        errorState = null,
      )
    }
  }

  fun closeRecentNewsToHome() {
    _uiState.update {
      it.copy(
        activeTab = BepTab.HOME,
        isRecentNewsOpen = false,
        openedFromRecentNews = false,
      )
    }
  }

  fun closeRecentNewsToAccount() {
    _uiState.update {
      it.copy(
        activeTab = BepTab.ACCOUNT,
        isRecentNewsOpen = false,
        openedFromRecentNews = false,
      )
    }
  }

  fun setPendingScrollToCourses() {
    pendingScrollToCourses = true
  }

  fun consumePendingScrollToCourses(): Boolean {
    val pending = pendingScrollToCourses
    pendingScrollToCourses = false
    return pending
  }

  fun setPendingOpenAccount() {
    pendingOpenAccount = true
  }

  fun consumePendingOpenAccount(): Boolean {
    val pending = pendingOpenAccount
    pendingOpenAccount = false
    return pending
  }

  data class PresentationTransition(
    val justSignedIn: Boolean = false,
    val justLoggedOut: Boolean = false,
    val shouldNavigateHome: Boolean = false,
  )

  /**
   * Updates session state machine, policy links, authoritative entitlement mode,
   * and full-screen auth overlay visibility.
   * Returns transition flags so the host controller can reconcile WebView route & tab cleanly.
   */
  fun onPresentationAppliedWithTransition(
    session: String,
    discoveredLinks: PolicyLinks,
    authModalOpen: Boolean = false,
    authMode: String = "none",
    razorpayActive: Boolean = false,
    entitlementModeRaw: String = "all_courses",
    ownedCount: Int = 0,
    firstTestServerLocked: Boolean = false,
    authStateRaw: String = session,
    authJustCompleted: Boolean = false,
    currentUrl: String = _uiState.value.currentUrl,
  ): PresentationTransition {
    val validLinks =
      PolicyLinks(
        privacy = discoveredLinks.privacy.takeIf { UrlPolicy.isFirstPartyHttps(it) }.orEmpty(),
        refund = discoveredLinks.refund.takeIf { UrlPolicy.isFirstPartyHttps(it) }.orEmpty(),
        terms = discoveredLinks.terms.takeIf { UrlPolicy.isFirstPartyHttps(it) }.orEmpty(),
        contact = discoveredLinks.contact.takeIf { UrlPolicy.isFirstPartyHttps(it) }.orEmpty(),
      )

    val incomingAuthState =
      when (authStateRaw) {
        "signed_in" -> AuthState.SIGNED_IN
        "signed_out" -> AuthState.SIGNED_OUT
        "loading" -> AuthState.LOADING
        else ->
          when (session) {
            "signed_in" -> AuthState.SIGNED_IN
            "signed_out" -> AuthState.SIGNED_OUT
            else -> lastKnownAuthState
          }
      }

    val justLoggedOut =
      (lastKnownAuthState == AuthState.SIGNED_IN && incomingAuthState == AuthState.SIGNED_OUT)
    val justSignedIn =
      (lastKnownAuthState != AuthState.SIGNED_IN && incomingAuthState == AuthState.SIGNED_IN) ||
        (authJustCompleted && incomingAuthState == AuthState.SIGNED_IN)

    if (incomingAuthState == AuthState.SIGNED_OUT) {
      handledHomeRedirectForCurrentSession = false
    }
    val shouldNavigateHome =
      if (justSignedIn && !handledHomeRedirectForCurrentSession) {
        handledHomeRedirectForCurrentSession = true
        pendingOpenAccount = false
        !UrlPolicy.isHomePage(currentUrl)
      } else {
        false
      }
    if (justSignedIn) {
      pendingOpenAccount = false
    }
    lastKnownAuthState = incomingAuthState

    // STRICT STATE MACHINE: never show fullscreen signup/login when authenticated or still hydrating
    val effectiveFullscreenAuth =
      authModalOpen && !razorpayActive && incomingAuthState == AuthState.SIGNED_OUT
    val parsedEntitlementMode =
      when (entitlementModeRaw) {
        "legacy_all_pass" -> EntitlementDisplayMode.LEGACY_ALL_PASS
        "purchased_only" -> EntitlementDisplayMode.PURCHASED_ONLY
        else -> EntitlementDisplayMode.ALL_COURSES
      }

    _uiState.update { state ->
      val signedInNow = incomingAuthState == AuthState.SIGNED_IN
      val resolvedPaymentState =
        if (state.paymentCheckState == PaymentCheckState.PENDING_VERIFICATION &&
          ownedCount > state.ownedCourseCount
        ) {
          PaymentCheckState.IDLE
        } else {
          state.paymentCheckState
        }
      val resolvedTab =
        when {
          justSignedIn -> BepTab.HOME
          justLoggedOut -> BepTab.HOME
          else -> state.activeTab
        }
      if (effectiveFullscreenAuth || razorpayActive || justLoggedOut) {
        verifiedCheckoutOrigin = ""
        verifiedCheckoutCoursePath = ""
        verifiedCheckoutTestPath = ""
        verifiedCheckoutExpiresAtMs = 0L
      }
      val keepCheckoutTransition =
        !effectiveFullscreenAuth &&
          !razorpayActive &&
          !justLoggedOut &&
          state.isCheckoutTransitionActive &&
          clockMs() < state.checkoutTransitionExpiresAtMs
      state.copy(
        authState = incomingAuthState,
        isSignedIn = signedInNow,
        activeTab = resolvedTab,
        isFullscreenAuthActive = effectiveFullscreenAuth,
        isRazorpayActive = razorpayActive,
        isCheckoutTransitionActive = keepCheckoutTransition,
        checkoutTransitionTestPath = if (keepCheckoutTransition) state.checkoutTransitionTestPath else "",
        checkoutTransitionCoursePath = if (keepCheckoutTransition) state.checkoutTransitionCoursePath else "",
        checkoutTransitionExpiresAtMs = if (keepCheckoutTransition) state.checkoutTransitionExpiresAtMs else 0L,
        isRecentNewsOpen =
          if (effectiveFullscreenAuth || razorpayActive || justSignedIn || justLoggedOut) false
          else state.isRecentNewsOpen,
        openedFromRecentNews =
          if (effectiveFullscreenAuth || razorpayActive || justSignedIn || justLoggedOut) false
          else state.openedFromRecentNews,
        authMode = if (effectiveFullscreenAuth) authMode else "none",
        entitlementMode = if (signedInNow) parsedEntitlementMode else EntitlementDisplayMode.ALL_COURSES,
        ownedCourseCount = if (signedInNow) ownedCount.coerceAtLeast(0) else 0,
        browseOtherCourses = if (signedInNow && !justLoggedOut) state.browseOtherCourses else false,
        paymentCheckState = if (justLoggedOut) PaymentCheckState.IDLE else resolvedPaymentState,
        firstTestServerLocked = firstTestServerLocked,
        policyLinks = state.policyLinks.merge(validLinks),
      )
    }
    return PresentationTransition(
      justSignedIn = justSignedIn,
      justLoggedOut = justLoggedOut,
      shouldNavigateHome = shouldNavigateHome,
    )
  }

  /**
   * Compatibility wrapper returning true if a signed_in -> signed_out logout transition just occurred.
   */
  fun onPresentationApplied(
    session: String,
    discoveredLinks: PolicyLinks,
    authModalOpen: Boolean = false,
    authMode: String = "none",
    razorpayActive: Boolean = false,
    entitlementModeRaw: String = "all_courses",
    ownedCount: Int = 0,
    firstTestServerLocked: Boolean = false,
  ): Boolean {
    return onPresentationAppliedWithTransition(
      session = session,
      discoveredLinks = discoveredLinks,
      authModalOpen = authModalOpen,
      authMode = authMode,
      razorpayActive = razorpayActive,
      entitlementModeRaw = entitlementModeRaw,
      ownedCount = ownedCount,
      firstTestServerLocked = firstTestServerLocked,
    ).justLoggedOut
  }

  fun onToggleBrowseOtherCourses(enabled: Boolean) {
    _uiState.update { it.copy(browseOtherCourses = enabled) }
  }

  fun markPaymentCheckPending() {
    _uiState.update { it.copy(paymentCheckState = PaymentCheckState.PENDING_VERIFICATION) }
  }

  fun markPaymentFailedOrCancelled() {
    _uiState.update { it.copy(paymentCheckState = PaymentCheckState.FAILED_OR_CANCELLED) }
  }

  fun onAuthModalClosed() {
    _uiState.update { it.copy(isFullscreenAuthActive = false, authMode = "none") }
  }

  fun onReadyToDismissSplash() {
    _uiState.update { it.copy(isInitialLoadComplete = true) }
  }

  fun onProgressChanged(newProgress: Int) {
    val clamped = newProgress.coerceIn(0, 100)
    _uiState.update { it.copy(progress = clamped) }
  }

  fun onRazorpayVisibilityChanged(active: Boolean) {
    if (active) {
      verifiedCheckoutOrigin = ""
      verifiedCheckoutCoursePath = ""
      verifiedCheckoutTestPath = ""
      verifiedCheckoutExpiresAtMs = 0L
    }
    _uiState.update { state ->
      if (
        state.isRazorpayActive == active &&
          (!active || (!state.isRecentNewsOpen && !state.isCheckoutTransitionActive))
      ) {
        state
      } else {
        state.copy(
          isRazorpayActive = active,
          isCheckoutTransitionActive = if (active) false else state.isCheckoutTransitionActive,
          checkoutTransitionTestPath = if (active) "" else state.checkoutTransitionTestPath,
          checkoutTransitionCoursePath = if (active) "" else state.checkoutTransitionCoursePath,
          checkoutTransitionExpiresAtMs = if (active) 0L else state.checkoutTransitionExpiresAtMs,
          isRecentNewsOpen = if (active) false else state.isRecentNewsOpen,
          openedFromRecentNews = if (active) false else state.openedFromRecentNews,
        )
      }
    }
  }

  fun onPageStarted(url: String?) {
    val previousUrl = _uiState.value.currentUrl
    val safeUrl = url?.takeIf { it.isNotBlank() } ?: previousUrl
    val isHome = UrlPolicy.isHomePage(safeUrl)
    val isExamOrCheckout = UrlPolicy.isActiveExamPage(safeUrl)
    if (!onPotentialBepPayNavigation(safeUrl, previousUrl)) {
      if (verifiedCheckoutPathFor(safeUrl) == null) {
        clearCheckoutTransition()
      }
    }
    _uiState.update {
      it.copy(
        currentUrl = safeUrl,
        isHomePage = isHome,
        isExamOrCheckoutPage = isExamOrCheckout,
        isRazorpayActive = if (isHome) false else it.isRazorpayActive,
        pullToRefreshEnabled = UrlPolicy.isPullToRefreshAllowed(safeUrl),
      )
    }
  }

  fun onPageCommitted(url: String? = null) {
    val targetUrl = url?.takeIf { it.isNotBlank() }
    val resolvedUrlForCheck = targetUrl ?: _uiState.value.currentUrl
    if (verifiedCheckoutPathFor(resolvedUrlForCheck) == null) {
      clearCheckoutTransition()
    }
    _uiState.update { state ->
      val resolvedUrl = targetUrl ?: state.currentUrl
      val isHome = UrlPolicy.isHomePage(resolvedUrl)
      val isExamOrCheckout = UrlPolicy.isActiveExamPage(resolvedUrl)
      state.copy(
        currentUrl = resolvedUrl,
        isHomePage = isHome,
        isExamOrCheckoutPage = isExamOrCheckout,
        isRazorpayActive = if (isHome) false else state.isRazorpayActive,
        pullToRefreshEnabled = UrlPolicy.isPullToRefreshAllowed(resolvedUrl),
        // On non-home pages dismiss splash immediately; on home wait briefly for session/auth detection
        // so signed-out users enter full-screen branded login without flashing the homepage first.
        isInitialLoadComplete = if (isHome) state.isInitialLoadComplete else true,
      )
    }
  }

  fun onPageFinished(url: String?, canGoBack: Boolean) {
    val safeUrl = url?.takeIf { it.isNotBlank() } ?: _uiState.value.currentUrl
    if (verifiedCheckoutPathFor(safeUrl) == null) {
      clearCheckoutTransition()
    }
    val isHome = UrlPolicy.isHomePage(safeUrl)
    val isExamOrCheckout = UrlPolicy.isActiveExamPage(safeUrl)
    _uiState.update { state ->
      state.copy(
        isInitialLoadComplete = if (isHome) state.isInitialLoadComplete else true,
        isRefreshing = false,
        progress = 100,
        currentUrl = safeUrl,
        isHomePage = isHome,
        isExamOrCheckoutPage = isExamOrCheckout,
        isRazorpayActive = if (isHome) false else state.isRazorpayActive,
        isFullscreenAuthActive = if (isExamOrCheckout) false else state.isFullscreenAuthActive,
        canGoBack = canGoBack,
        pullToRefreshEnabled = UrlPolicy.isPullToRefreshAllowed(safeUrl),
      )
    }
  }

  fun onSplashTimeoutReached() {
    _uiState.update { it.copy(isInitialLoadComplete = true) }
  }

  fun onNavigationStartedClearingError() {
    _uiState.update { it.copy(errorState = null) }
  }

  fun onRefreshRequested() {
    clearCheckoutTransition()
    _uiState.update {
      it.copy(
        isRefreshing = true,
        errorState = null,
        showPaymentReturnBanner = false,
      )
    }
  }

  fun onRefreshCompleted() {
    _uiState.update { it.copy(isRefreshing = false) }
  }

  fun onBackAvailabilityChanged(canGoBack: Boolean) {
    _uiState.update { it.copy(canGoBack = canGoBack) }
  }

  fun onMainFrameError(failingUrl: String, isOffline: Boolean) {
    clearCheckoutTransition()
    val checkoutRelated = UrlPolicy.isPaymentRelatedUrl(failingUrl)
    val error =
      if (isOffline) {
        WebErrorState.Offline(failingUrl, checkoutRelated)
      } else {
        WebErrorState.Connection(failingUrl, checkoutRelated)
      }
    _uiState.update {
      it.copy(
        isInitialLoadComplete = true,
        isRefreshing = false,
        progress = 0,
        errorState = error,
      )
    }
  }

  fun onSslError(failingUrl: String) {
    clearCheckoutTransition()
    _uiState.update {
      it.copy(
        isInitialLoadComplete = true,
        isRefreshing = false,
        progress = 0,
        errorState = WebErrorState.SslBlocked(failingUrl),
      )
    }
  }

  fun requestPaymentConfirmation(url: String, scheme: String) {
    _uiState.update { it.copy(pendingPaymentConfirm = PendingPaymentRequest(url, scheme)) }
  }

  fun dismissPaymentConfirmation() {
    _uiState.update { it.copy(pendingPaymentConfirm = null) }
  }

  fun markReturnedFromExternalPaymentPending() {
    pendingPaymentReturn = true
    _uiState.update { it.copy(paymentCheckState = PaymentCheckState.PENDING_VERIFICATION) }
  }

  fun onActivityResumed() {
    if (pendingPaymentReturn) {
      pendingPaymentReturn = false
      _uiState.update { it.copy(showPaymentReturnBanner = true) }
    }
  }

  fun dismissPaymentReturnBanner() {
    _uiState.update { it.copy(showPaymentReturnBanner = false) }
  }

  fun showBrowserCheckoutFallback(url: String) {
    val safeUrl =
      UrlPolicy.sanitizeHttpsUrl(url)
        ?: UrlPolicy.sanitizeHttpsUrl(_uiState.value.currentUrl)
        ?: UrlPolicy.HOME_URL
    _uiState.update {
      it.copy(
        pendingPaymentConfirm = null,
        showBrowserCheckoutDialog = true,
        checkoutFallbackUrl = safeUrl,
      )
    }
  }

  fun dismissBrowserCheckoutDialog() {
    _uiState.update { it.copy(showBrowserCheckoutDialog = false) }
  }

  fun shouldRunAutoLogin(url: String?): Boolean {
    return !_uiState.value.hasAttemptedAutoLogin &&
      _uiState.value.authState != AuthState.SIGNED_IN &&
      UrlPolicy.isHomePage(url)
  }

  fun canRetryAutoLoginOnce(): Boolean {
    return !_uiState.value.hasAttemptedAutoLogin && autoLoginRetryCount < 3
  }

  fun consumeAutoLoginRetry() {
    autoLoginRetryCount += 1
  }

  fun markAutoLoginCompleted() {
    _uiState.update { it.copy(hasAttemptedAutoLogin = true) }
  }
}
