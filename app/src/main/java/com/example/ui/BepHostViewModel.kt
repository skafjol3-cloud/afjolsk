package com.example.ui

import androidx.lifecycle.ViewModel
import com.example.security.UrlPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class BepHostViewModel : ViewModel() {
  private val _uiState = MutableStateFlow(BepHostUiState())
  val uiState: StateFlow<BepHostUiState> = _uiState.asStateFlow()

  private var pendingPaymentReturn = false
  private var autoLoginRetryCount = 0
  private var pendingScrollToCourses = false
  private var pendingOpenAccount = false
  private var handledHomeRedirectForCurrentSession = false
  private var lastKnownAuthState = AuthState.LOADING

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
    _uiState.update { it.copy(activeTab = tab) }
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
      state.copy(
        authState = incomingAuthState,
        isSignedIn = signedInNow,
        activeTab = resolvedTab,
        isFullscreenAuthActive = effectiveFullscreenAuth,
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

  fun onPageStarted(url: String?) {
    val safeUrl = url ?: _uiState.value.currentUrl
    val isHome = UrlPolicy.isHomePage(safeUrl)
    val isExamOrCheckout = UrlPolicy.isActiveExamPage(safeUrl)
    _uiState.update {
      it.copy(
        currentUrl = safeUrl,
        isHomePage = isHome,
        isExamOrCheckoutPage = isExamOrCheckout,
        pullToRefreshEnabled = UrlPolicy.isPullToRefreshAllowed(safeUrl),
      )
    }
  }

  fun onPageCommitted() {
    // On non-home pages dismiss splash immediately; on home wait briefly for session/auth detection
    // so signed-out users enter full-screen branded login without flashing the homepage first.
    if (!_uiState.value.isHomePage) {
      _uiState.update { it.copy(isInitialLoadComplete = true) }
    }
  }

  fun onPageFinished(url: String?, canGoBack: Boolean) {
    val safeUrl = url ?: _uiState.value.currentUrl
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
