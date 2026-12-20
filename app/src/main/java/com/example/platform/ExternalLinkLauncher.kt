package com.example.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import com.example.R
import com.example.security.UrlPolicy

/**
 * Safely routes external HTTPS links, Custom Tabs checkout, downloads, contact links,
 * and UPI / Android payment intents outside the primary WebView.
 */
object ExternalLinkLauncher {

  fun openInCustomTab(context: Context, rawUrl: String): Boolean {
    val safeUrl = UrlPolicy.sanitizeHttpsUrl(rawUrl) ?: return false
    val uri = Uri.parse(safeUrl)
    val navyColor = ContextCompat.getColor(context, R.color.bep_navy)

    return try {
      val colorParams =
        CustomTabColorSchemeParams.Builder()
          .setToolbarColor(navyColor)
          .setNavigationBarColor(ContextCompat.getColor(context, R.color.white))
          .build()

      val customTabsIntent =
        CustomTabsIntent.Builder()
          .setShowTitle(true)
          .setDefaultColorSchemeParams(colorParams)
          .build()

      customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      customTabsIntent.launchUrl(context, uri)
      true
    } catch (_: ActivityNotFoundException) {
      openInExternalBrowserFallback(context, uri)
    } catch (_: SecurityException) {
      openInExternalBrowserFallback(context, uri)
    }
  }

  private fun openInExternalBrowserFallback(context: Context, uri: Uri): Boolean {
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme != "https") return false
    val fallback =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return try {
      context.startActivity(fallback)
      true
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(context, R.string.toast_no_app_for_link, Toast.LENGTH_SHORT).show()
      false
    } catch (_: SecurityException) {
      Toast.makeText(context, R.string.toast_no_app_for_link, Toast.LENGTH_SHORT).show()
      false
    }
  }

  fun openExternalPaymentIntent(context: Context, rawUrl: String): Boolean {
    val action = UrlPolicy.classify(rawUrl)
    if (action !is UrlPolicy.UrlAction.ConfirmExternalPayment) return false
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(action.url)).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return try {
      context.startActivity(intent)
      true
    } catch (_: ActivityNotFoundException) {
      false
    } catch (_: SecurityException) {
      false
    }
  }

  /**
   * Safely parses Android intent:// URLs commonly emitted by Razorpay UPI checkout.
   * Strips target component/selector, rejects self-targeting, restricts schemes strictly,
   * and routes valid payment schemes to user confirmation instead of auto-launching.
   */
  fun handleIntentUri(
    context: Context,
    rawIntentUrl: String,
    onConfirmPayment: (url: String, scheme: String) -> Unit,
    onOpenHttpsFallback: (url: String) -> Unit,
    onBlocked: () -> Unit,
  ) {
    val parsed =
      try {
        Intent.parseUri(rawIntentUrl, Intent.URI_INTENT_SCHEME)
      } catch (_: Exception) {
        onBlocked()
        return
      }

    // Security hardening: strip explicit component and selector
    parsed.component = null
    parsed.selector = null
    parsed.addCategory(Intent.CATEGORY_BROWSABLE)

    // Never allow intent:// to target our own app package
    val ownPackage = context.packageName
    if (parsed.`package` == ownPackage) {
      onBlocked()
      return
    }

    val dataUri = parsed.data
    val dataScheme = dataUri?.scheme?.lowercase().orEmpty()
    val fallbackUrl = parsed.getStringExtra("browser_fallback_url")

    if (dataUri != null && dataScheme in UrlPolicy.PAYMENT_SCHEMES) {
      val pm = context.packageManager
      val canResolve = parsed.resolveActivity(pm) != null
      if (canResolve) {
        onConfirmPayment(dataUri.toString(), dataScheme)
      } else {
        val safeFallback = UrlPolicy.sanitizeHttpsUrl(fallbackUrl)
        if (safeFallback != null) {
          onOpenHttpsFallback(safeFallback)
        } else {
          onConfirmPayment(dataUri.toString(), dataScheme)
        }
      }
      return
    }

    if (dataUri != null && dataScheme == "https") {
      val safeHttps = UrlPolicy.sanitizeHttpsUrl(dataUri.toString())
      if (safeHttps != null) {
        onOpenHttpsFallback(safeHttps)
        return
      }
    }

    val safeFallback = UrlPolicy.sanitizeHttpsUrl(fallbackUrl)
    if (safeFallback != null) {
      onOpenHttpsFallback(safeFallback)
      return
    }

    onBlocked()
  }

  fun openContact(context: Context, rawUrl: String): Boolean {
    val uri = Uri.parse(rawUrl)
    val scheme = uri.scheme?.lowercase().orEmpty()
    val intent =
      when (scheme) {
        "mailto" -> Intent(Intent.ACTION_SENDTO, uri)
        "tel" -> Intent(Intent.ACTION_DIAL, uri)
        else -> return false
      }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    return try {
      context.startActivity(intent)
      true
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(context, R.string.toast_no_app_for_link, Toast.LENGTH_SHORT).show()
      false
    } catch (_: SecurityException) {
      Toast.makeText(context, R.string.toast_no_app_for_link, Toast.LENGTH_SHORT).show()
      false
    }
  }

  fun openSecureDownload(context: Context, rawUrl: String): Boolean {
    val safeUrl = UrlPolicy.sanitizeHttpsUrl(rawUrl) ?: return false
    Toast.makeText(context, R.string.toast_opening_download, Toast.LENGTH_SHORT).show()
    return openInCustomTab(context, safeUrl)
  }

  fun paymentAppLabelRes(scheme: String): Int =
    when (scheme.lowercase()) {
      "tez", "gpay" -> R.string.payment_scheme_gpay
      "phonepe" -> R.string.payment_scheme_phonepe
      "paytmmp", "paytm" -> R.string.payment_scheme_paytm
      "bhim" -> R.string.payment_scheme_bhim
      "credpay" -> R.string.payment_scheme_cred
      "amazonpay" -> R.string.payment_scheme_amazon
      "whatsapp" -> R.string.payment_scheme_whatsapp
      else -> R.string.payment_scheme_upi
    }
}
