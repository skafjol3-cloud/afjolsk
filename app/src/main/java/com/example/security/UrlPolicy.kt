package com.example.security

import java.net.URI
import java.util.Locale

/**
 * Pure, testable URL security policy for BanglaExamPreparation.
 * Enforces HTTPS-only first-party content inside WebView and routes external
 * or payment flows safely outside the primary WebView.
 */
object UrlPolicy {
  const val HOME_URL = "https://www.banglaexampreparation.in/"

  private val FIRST_PARTY_HOSTS =
    setOf("www.banglaexampreparation.in", "banglaexampreparation.in")

  private val CHECKOUT_HOSTS =
    setOf("razorpay.com", "rzp.io")

  val PAYMENT_SCHEMES =
    setOf(
      "upi",
      "tez",
      "phonepe",
      "paytmmp",
      "paytm",
      "bhim",
      "gpay",
      "credpay",
      "amazonpay",
      "whatsapp",
    )

  private val CONTACT_SCHEMES = setOf("mailto", "tel")

  private val BLOCKED_SCHEMES =
    setOf("http", "javascript", "data", "file", "content", "blob", "vbscript", "ftp", "about")

  private val SENSITIVE_PATH_KEYWORDS =
    listOf("checkout", "razorpay", "payment", "/pay", "/attempt", "/quiz", "start-test", "live-test")

  private val PAYMENT_PATH_KEYWORDS =
    listOf("checkout", "razorpay", "payment", "/pay", "order", "purchase")

  sealed class UrlAction {
    data class AllowInWebView(val url: String) : UrlAction()

    data class OpenInCustomTab(val url: String, val isCheckoutProvider: Boolean) : UrlAction()

    data class ConfirmExternalPayment(val url: String, val scheme: String) : UrlAction()

    data class HandleAndroidIntent(val rawUrl: String) : UrlAction()

    data class OpenSystemContact(val url: String) : UrlAction()

    data class Block(val reason: String) : UrlAction()
  }

  fun classify(rawUrl: String?): UrlAction {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) return UrlAction.Block("empty_url")

    // Reject control characters and embedded credentials
    if (trimmed.any { it.code < 0x20 || it.code == 0x7F }) {
      return UrlAction.Block("control_char")
    }

    val colonIdx = trimmed.indexOf(':')
    if (colonIdx <= 0) return UrlAction.Block("missing_scheme")
    val scheme = trimmed.substring(0, colonIdx).lowercase(Locale.ROOT)

    if (scheme == "intent") {
      return UrlAction.HandleAndroidIntent(trimmed)
    }

    if (scheme in PAYMENT_SCHEMES) {
      return UrlAction.ConfirmExternalPayment(trimmed, scheme)
    }

    if (scheme in CONTACT_SCHEMES) {
      return UrlAction.OpenSystemContact(trimmed)
    }

    if (scheme in BLOCKED_SCHEMES || scheme != "https") {
      return UrlAction.Block("disallowed_scheme:$scheme")
    }

    val uri =
      try {
        URI(trimmed)
      } catch (_: Exception) {
        return UrlAction.Block("malformed_uri")
      }

    // Reject userinfo tricks like https://www.banglaexampreparation.in@attacker.example
    if (!uri.rawUserInfo.isNullOrEmpty()) {
      return UrlAction.Block("userinfo_present")
    }

    val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return UrlAction.Block("missing_host")

    // Restrict HTTPS to default or explicit 443 port
    if (uri.port != -1 && uri.port != 443) {
      return UrlAction.Block("non_standard_port")
    }

    return if (isFirstPartyHost(host)) {
      UrlAction.AllowInWebView(trimmed)
    } else {
      UrlAction.OpenInCustomTab(url = trimmed, isCheckoutProvider = isCheckoutHost(host))
    }
  }

  fun isFirstPartyHttps(rawUrl: String?): Boolean {
    return classify(rawUrl) is UrlAction.AllowInWebView
  }

  fun isHomePage(rawUrl: String?): Boolean {
    val action = classify(rawUrl)
    if (action !is UrlAction.AllowInWebView) return false
    val uri =
      try {
        URI(action.url)
      } catch (_: Exception) {
        return false
      }
    val path = uri.rawPath.orEmpty().lowercase(Locale.ROOT)
    return path.isEmpty() || path == "/" || path == "/index.html" || path == "/index.php"
  }

  fun isCheckoutHost(host: String): Boolean {
    val normalized = host.lowercase(Locale.ROOT).trimEnd('.')
    return CHECKOUT_HOSTS.any { base -> normalized == base || normalized.endsWith(".$base") }
  }

  fun isFirstPartyHost(host: String): Boolean {
    return host.lowercase(Locale.ROOT).trimEnd('.') in FIRST_PARTY_HOSTS
  }

  fun isPullToRefreshAllowed(rawUrl: String?): Boolean {
    val trimmed = rawUrl?.lowercase(Locale.ROOT).orEmpty()
    if (trimmed.isEmpty()) return true
    return SENSITIVE_PATH_KEYWORDS.none { keyword -> trimmed.contains(keyword) }
  }

  /**
   * Returns true on active exam/quiz/checkout routes where native bottom navigation
   * should auto-hide so zero app chrome covers test timers, options, or payment controls.
   */
  fun isActiveExamPage(rawUrl: String?): Boolean {
    val trimmed = rawUrl?.lowercase(Locale.ROOT).orEmpty()
    if (trimmed.isEmpty()) return false
    return SENSITIVE_PATH_KEYWORDS.any { keyword -> trimmed.contains(keyword) }
  }

  fun isPaymentRelatedUrl(rawUrl: String?): Boolean {
    val trimmed = rawUrl?.lowercase(Locale.ROOT).orEmpty()
    if (trimmed.isEmpty()) return false
    if (PAYMENT_PATH_KEYWORDS.any { trimmed.contains(it) }) return true
    val host =
      try {
        URI(trimmed).host?.lowercase(Locale.ROOT).orEmpty()
      } catch (_: Exception) {
        ""
      }
    return isCheckoutHost(host)
  }

  fun sanitizeHttpsUrl(rawUrl: String?): String? {
    val action = classify(rawUrl)
    return when (action) {
      is UrlAction.AllowInWebView -> action.url
      is UrlAction.OpenInCustomTab -> action.url
      else -> null
    }
  }
}
