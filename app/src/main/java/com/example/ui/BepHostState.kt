package com.example.ui

import com.example.news.RecentNewsUiState
import com.example.security.UrlPolicy

enum class BepTab {
  HOME,
  RECENT_NEWS,
  ACCOUNT,
}

enum class AuthState {
  LOADING,
  SIGNED_OUT,
  SIGNED_IN,
}

enum class PolicyLinkType {
  PRIVACY,
  REFUND,
  TERMS,
  CONTACT,
}

enum class EntitlementDisplayMode {
  ALL_COURSES,
  PURCHASED_ONLY,
  LEGACY_ALL_PASS,
}

enum class PaymentCheckState {
  IDLE,
  PENDING_VERIFICATION,
  FAILED_OR_CANCELLED,
}

data class PolicyLinks(
  val privacy: String = "",
  val refund: String = "",
  val terms: String = "",
  val contact: String = "",
) {
  fun urlFor(type: PolicyLinkType): String =
    when (type) {
      PolicyLinkType.PRIVACY -> privacy
      PolicyLinkType.REFUND -> refund
      PolicyLinkType.TERMS -> terms
      PolicyLinkType.CONTACT -> contact
    }

  fun merge(other: PolicyLinks): PolicyLinks =
    PolicyLinks(
      privacy = other.privacy.ifBlank { privacy },
      refund = other.refund.ifBlank { refund },
      terms = other.terms.ifBlank { terms },
      contact = other.contact.ifBlank { contact },
    )
}

sealed class WebErrorState(open val failingUrl: String, open val isCheckoutRelated: Boolean) {
  data class Offline(override val failingUrl: String, override val isCheckoutRelated: Boolean) :
    WebErrorState(failingUrl, isCheckoutRelated)

  data class Connection(
    override val failingUrl: String,
    override val isCheckoutRelated: Boolean,
  ) : WebErrorState(failingUrl, isCheckoutRelated)

  data class SslBlocked(override val failingUrl: String) :
    WebErrorState(failingUrl, isCheckoutRelated = false)
}

data class PendingPaymentRequest(val url: String, val scheme: String)

data class BepHostUiState(
  val isInitialLoadComplete: Boolean = false,
  val progress: Int = 0,
  val isRefreshing: Boolean = false,
  val currentUrl: String = UrlPolicy.HOME_URL,
  val isHomePage: Boolean = true,
  val isExamOrCheckoutPage: Boolean = false,
  val isRazorpayActive: Boolean = false,
  val isCheckoutTransitionActive: Boolean = false,
  val checkoutTransitionTestPath: String = "",
  val checkoutTransitionCoursePath: String = "",
  val checkoutTransitionExpiresAtMs: Long = 0L,
  val isRecentNewsOpen: Boolean = false,
  val openedFromRecentNews: Boolean = false,
  val recentNewsState: RecentNewsUiState = RecentNewsUiState.Loading,
  val activeTab: BepTab = BepTab.HOME,
  val authState: AuthState = AuthState.LOADING,
  val isSignedIn: Boolean = false,
  val isFullscreenAuthActive: Boolean = false,
  val authMode: String = "none",
  val entitlementMode: EntitlementDisplayMode = EntitlementDisplayMode.ALL_COURSES,
  val ownedCourseCount: Int = 0,
  val browseOtherCourses: Boolean = false,
  val paymentCheckState: PaymentCheckState = PaymentCheckState.IDLE,
  val firstTestServerLocked: Boolean = false,
  val policyLinks: PolicyLinks = PolicyLinks(),
  val blockOptionalTrackers: Boolean = true,
  val showPrivacyPreferencesDialog: Boolean = false,
  val errorState: WebErrorState? = null,
  val pendingPaymentConfirm: PendingPaymentRequest? = null,
  val showBrowserCheckoutDialog: Boolean = false,
  val checkoutFallbackUrl: String = UrlPolicy.HOME_URL,
  val showPaymentReturnBanner: Boolean = false,
  val canGoBack: Boolean = false,
  val pullToRefreshEnabled: Boolean = true,
  val hasAttemptedAutoLogin: Boolean = false,
)

/**
 * Single authoritative rule for native Home / Recent News / Account bottom bar visibility.
 *
 * Higher-priority hides (Razorpay checkout, exam/checkout routes, checkout transition,
 * fullscreen auth, IME) always win. Otherwise, the bar is shown ONLY on root destinations:
 *   - Root Home catalog (and the Home-hosted signed-in Account modal)
 *   - Native Recent News list screen
 * It stays hidden on ALL inner course-series pages, mock tests, exam/question/review/result pages,
 * and drill-down articles (including articles opened from Recent News).
 */
fun BepHostUiState.shouldShowBottomNav(isImeVisible: Boolean): Boolean {
  if (
    isRazorpayActive ||
      isCheckoutTransitionActive ||
      isExamOrCheckoutPage ||
      isFullscreenAuthActive ||
      isImeVisible
  ) {
    return false
  }
  if (isRecentNewsOpen) {
    return true
  }
  return isHomePage && !openedFromRecentNews
}
