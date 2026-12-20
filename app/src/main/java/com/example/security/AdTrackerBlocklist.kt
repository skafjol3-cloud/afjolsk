package com.example.security

import java.net.URI
import java.util.Locale

/**
 * Narrow, explicit third-party advertising and optional analytics denylist.
 *
 * Safeguards:
 * - Always allows first-party hosts, Supabase, Razorpay/payment providers,
 *   Google Fonts, and standard asset CDNs so courses, tests, images, auth,
 *   and checkout are NEVER blocked.
 * - Blocks only known optional ad/analytics tracker endpoints when the user
 *   keeps "Limit optional ads & trackers" enabled in Privacy Preferences.
 */
object AdTrackerBlocklist {

  private val PROTECTED_ALLOW_SUFFIXES =
    listOf(
      "banglaexampreparation.in",
      "supabase.co",
      "supabase.in",
      "razorpay.com",
      "rzp.io",
      "npci.org.in",
      "payu.in",
      "paytm.com",
      "phonepe.com",
      "billdesk.com",
      "fonts.googleapis.com",
      "fonts.gstatic.com",
      "blogger.googleusercontent.com",
      "googleusercontent.com",
      "bp.blogspot.com",
      "cdn.jsdelivr.net",
      "cdnjs.cloudflare.com",
      "unpkg.com",
      "gstatic.com",
      "recaptcha.net",
    )

  private val OPTIONAL_TRACKER_EXACT_HOSTS =
    setOf(
      "pagead2.googlesyndication.com",
      "tpc.googlesyndication.com",
      "googleads.g.doubleclick.net",
      "securepubads.g.doubleclick.net",
      "pubads.g.doubleclick.net",
      "adservice.google.com",
      "adservice.google.co.in",
      "stats.g.doubleclick.net",
      "cm.g.doubleclick.net",
      "fundingchoicesmessages.google.com",
      "www.google-analytics.com",
      "ssl.google-analytics.com",
      "analytics.google.com",
      "www.googletagmanager.com",
      "connect.facebook.net",
      "static.hotjar.com",
      "vars.hotjar.com",
      "clarity.ms",
      "www.clarity.ms",
      "bat.bing.com",
      "ads.pubmatic.com",
      "hbopenbid.pubmatic.com",
      "ib.adnxs.com",
      "c.amazon-adsystem.com",
      "aax.amazon-adsystem.com",
      "eus.rubiconproject.com",
      "pixel.advertising.com",
      "cdn.taboola.com",
      "trc.taboola.com",
      "widgets.outbrain.com",
      "static.ads-twitter.com",
      "analytics.tiktok.com",
      "sc-static.net",
    )

  private val OPTIONAL_TRACKER_SUFFIXES =
    listOf(
      ".googlesyndication.com",
      ".doubleclick.net",
      ".google-analytics.com",
      ".hotjar.com",
      ".taboola.com",
      ".outbrain.com",
      ".adnxs.com",
      ".criteo.com",
      ".criteo.net",
      ".media.net",
      ".adsterra.com",
      ".highperformanceformat.com",
      ".profitableratecpm.com",
      ".popads.net",
      ".propellerads.com",
      ".mgid.com",
    )

  fun extractHost(rawUrl: String?): String? {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return try {
      URI(trimmed).host?.lowercase(Locale.ROOT)?.trimEnd('.')
    } catch (_: Exception) {
      null
    }
  }

  fun isProtectedHost(host: String): Boolean {
    val normalized = host.lowercase(Locale.ROOT).trimEnd('.')
    // Never block recaptcha/fonts/storage/auth/payments even if subdomain matches google
    if (normalized == "www.google.com" || normalized == "google.com" || normalized == "accounts.google.com") {
      return true
    }
    return PROTECTED_ALLOW_SUFFIXES.any { suffix ->
      normalized == suffix || normalized.endsWith(".$suffix")
    }
  }

  /**
   * Returns true ONLY if the request targets a known optional third-party ad/tracker
   * host and is NOT in the protected allowlist.
   */
  fun shouldBlockRequest(rawUrl: String?, blockingEnabled: Boolean): Boolean {
    if (!blockingEnabled) return false
    val host = extractHost(rawUrl) ?: return false
    if (isProtectedHost(host)) return false
    if (host in OPTIONAL_TRACKER_EXACT_HOSTS) return true
    return OPTIONAL_TRACKER_SUFFIXES.any { suffix -> host.endsWith(suffix) }
  }
}
