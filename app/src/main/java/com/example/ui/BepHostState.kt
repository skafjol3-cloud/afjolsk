package com.example.ui

import com.example.security.UrlPolicy

enum class BepTab {
  HOME,
  COURSES,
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
