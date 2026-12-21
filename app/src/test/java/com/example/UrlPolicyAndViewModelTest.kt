package com.example

import com.example.security.AdTrackerBlocklist
import com.example.security.AppPresentationScript
import com.example.security.AutoLoginScript
import com.example.security.UrlPolicy
import com.example.ui.BepHostViewModel
import com.example.ui.BepTab
import com.example.ui.PolicyLinkType
import com.example.ui.PolicyLinks
import com.example.ui.WebErrorState
import com.example.ui.shouldShowBottomNav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlPolicyAndViewModelTest {

  @Test
  fun firstPartyHttpsUrls_areAllowedInWebView() {
    val withWww = UrlPolicy.classify("https://www.banglaexampreparation.in/")
    assertTrue(withWww is UrlPolicy.UrlAction.AllowInWebView)

    val apex = UrlPolicy.classify("https://banglaexampreparation.in/norcet-12/")
    assertTrue(apex is UrlPolicy.UrlAction.AllowInWebView)
  }

  @Test
  fun insecureAndDangerousSchemes_areBlocked() {
    val dangerous =
      listOf(
        "http://www.banglaexampreparation.in/",
        "javascript:alert(1)",
        "data:text/html,<script>alert(1)</script>",
        "file:///etc/passwd",
        "content://com.android.contacts/data",
        "blob:https://www.banglaexampreparation.in/uuid",
        "vbscript:msgbox(1)",
        "ftp://www.banglaexampreparation.in/",
        "https://www.banglaexampreparation.in@evil.example/",
        "https://www.banglaexampreparation.in:8443/",
        "",
      )
    dangerous.forEach { url ->
      assertTrue("Expected blocked for $url", UrlPolicy.classify(url) is UrlPolicy.UrlAction.Block)
    }
  }

  @Test
  fun razorpayAndExternalHttps_openInCustomTab() {
    val razorpay = UrlPolicy.classify("https://api.razorpay.com/v1/checkout/embedded")
    assertTrue(razorpay is UrlPolicy.UrlAction.OpenInCustomTab)
    assertTrue((razorpay as UrlPolicy.UrlAction.OpenInCustomTab).isCheckoutProvider)

    val rzpShort = UrlPolicy.classify("https://rzp.io/l/test")
    assertTrue(rzpShort is UrlPolicy.UrlAction.OpenInCustomTab)
    assertTrue((rzpShort as UrlPolicy.UrlAction.OpenInCustomTab).isCheckoutProvider)

    val youtube = UrlPolicy.classify("https://www.youtube.com/@banglaexampreparation")
    assertTrue(youtube is UrlPolicy.UrlAction.OpenInCustomTab)
    assertFalse((youtube as UrlPolicy.UrlAction.OpenInCustomTab).isCheckoutProvider)
  }

  @Test
  fun paymentAndIntentUrls_routeSafely() {
    val upi = UrlPolicy.classify("upi://pay?pa=merchant@bank&am=199&cu=INR")
    assertTrue(upi is UrlPolicy.UrlAction.ConfirmExternalPayment)
    assertEquals("upi", (upi as UrlPolicy.UrlAction.ConfirmExternalPayment).scheme)

    val phonePe = UrlPolicy.classify("phonepe://pay?pa=merchant@bank")
    assertTrue(phonePe is UrlPolicy.UrlAction.ConfirmExternalPayment)

    val intentUrl =
      UrlPolicy.classify(
        "intent://pay?pa=m@b#Intent;scheme=upi;package=com.google.android.apps.nbu.paisa.user;end"
      )
    assertTrue(intentUrl is UrlPolicy.UrlAction.HandleAndroidIntent)

    val mail = UrlPolicy.classify("mailto:support@banglaexampreparation.in")
    assertTrue(mail is UrlPolicy.UrlAction.OpenSystemContact)

    val tel = UrlPolicy.classify("tel:+919876543210")
    assertTrue(tel is UrlPolicy.UrlAction.OpenSystemContact)
  }

  @Test
  fun trackerBlocklist_blocksOptionalAdsAndNeverBlocksCoreServices() {
    // Must block known optional ad/analytics trackers when enabled
    assertTrue(
      AdTrackerBlocklist.shouldBlockRequest(
        "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
        blockingEnabled = true,
      )
    )
    assertTrue(
      AdTrackerBlocklist.shouldBlockRequest(
        "https://www.google-analytics.com/g/collect?v=2",
        blockingEnabled = true,
      )
    )
    assertTrue(
      AdTrackerBlocklist.shouldBlockRequest(
        "https://fundingchoicesmessages.google.com/i/pub-123",
        blockingEnabled = true,
      )
    )

    // Must respect user opt-out / disabled toggle
    assertFalse(
      AdTrackerBlocklist.shouldBlockRequest(
        "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
        blockingEnabled = false,
      )
    )

    // Must NEVER block first-party, Supabase, Razorpay, fonts, or Blogger image assets
    val protectedUrls =
      listOf(
        "https://www.banglaexampreparation.in/",
        "https://hebeqacyfoljzrpyjbtr.supabase.co/auth/v1/token",
        "https://api.razorpay.com/v1/checkout/embedded",
        "https://checkout.razorpay.com/v1/checkout.js",
        "https://rzp.io/i/abc",
        "https://fonts.googleapis.com/css2?family=Inter",
        "https://blogger.googleusercontent.com/img/b/test.png",
        "https://cdn.jsdelivr.net/npm/@supabase/supabase-js",
        "https://accounts.google.com/o/oauth2/v2/auth",
      )
    protectedUrls.forEach { url ->
      assertFalse(
        "Must NEVER block core URL: $url",
        AdTrackerBlocklist.shouldBlockRequest(url, blockingEnabled = true),
      )
    }
  }

  @Test
  fun presentationAndAuthScripts_preserveSafetyGuarantees() {
    val authJs = AutoLoginScript.CLICK_LOGIN_IF_VISIBLE_JS.lowercase()
    assertFalse(authJs.contains("document.cookie"))
    assertFalse(authJs.contains("localstorage"))
    assertFalse(authJs.contains("sessionstorage"))
    assertFalse(authJs.contains("password"))
    assertTrue(authJs.contains("data-bep-auth-state"))
    assertTrue(authJs.contains("my account"))
    assertTrue(authJs.contains("already_signed_in"))

    val openAccountJs = AutoLoginScript.OPEN_ACCOUNT_OR_LOGIN_JS.lowercase()
    assertFalse(openAccountJs.contains("document.cookie"))
    assertFalse(openAccountJs.contains("localstorage"))
    assertTrue(openAccountJs.contains("opened_account"))
    assertTrue(openAccountJs.contains("opened_login"))

    val cssJs = AppPresentationScript.buildInjectScript(blockOptionalTrackers = true)
    assertTrue(cssJs.contains("bep-app-style"))
    assertTrue(cssJs.contains("__bepObserverAttached"))
    assertTrue(cssJs.contains("norcet"))
    assertTrue(cssJs.contains("repeat(2,minmax(0,1fr))"))
    assertTrue(cssJs.contains("#bep-switch:not([data-bep-orig-form-hidden=\"1\"])"))
    assertTrue(cssJs.contains("#bep-reset:not([data-bep-orig-form-hidden=\"1\"])"))
    assertFalse(cssJs.lowercase().contains("document.cookie"))
    assertFalse(cssJs.lowercase().contains("accept all"))
    assertFalse(cssJs.contains("console.log"))
    assertTrue(cssJs.contains("sb-hebeqacyfoljzrpyjbtr-auth-token"))
  }

  @Test
  fun pullToRefreshAndBottomBar_hideOnActiveExamsAndCheckout() {
    assertTrue(UrlPolicy.isPullToRefreshAllowed("https://www.banglaexampreparation.in/"))
    assertFalse(UrlPolicy.isActiveExamPage("https://www.banglaexampreparation.in/"))

    assertFalse(UrlPolicy.isPullToRefreshAllowed("https://www.banglaexampreparation.in/checkout?course=norcet"))
    assertTrue(UrlPolicy.isActiveExamPage("https://www.banglaexampreparation.in/checkout?course=norcet"))

    assertFalse(UrlPolicy.isPullToRefreshAllowed("https://www.banglaexampreparation.in/mock-test/attempt/1"))
    assertTrue(UrlPolicy.isActiveExamPage("https://www.banglaexampreparation.in/mock-test/attempt/1"))
  }

  @Test
  fun viewModel_filtersDiscoveredPolicyLinksAndManagesState() {
    val vm = BepHostViewModel()
    vm.onPresentationApplied(
      session = "signed_in",
      discoveredLinks =
        PolicyLinks(
          privacy = "https://www.banglaexampreparation.in/p/privacy-policy.html",
          refund = "https://evil.example/refund",
          terms = "http://www.banglaexampreparation.in/p/terms.html",
          contact = "https://banglaexampreparation.in/p/contact-us.html",
        ),
    )

    assertTrue(vm.uiState.value.isSignedIn)
    assertFalse(vm.uiState.value.isFullscreenAuthActive)
    assertEquals(
      "https://www.banglaexampreparation.in/p/privacy-policy.html",
      vm.uiState.value.policyLinks.urlFor(PolicyLinkType.PRIVACY),
    )
    assertEquals("", vm.uiState.value.policyLinks.urlFor(PolicyLinkType.REFUND))
    assertEquals("", vm.uiState.value.policyLinks.urlFor(PolicyLinkType.TERMS))
    assertEquals(
      "https://banglaexampreparation.in/p/contact-us.html",
      vm.uiState.value.policyLinks.urlFor(PolicyLinkType.CONTACT),
    )

    // Logout transition (signed_in -> signed_out) returns true and allows full-screen login
    val justLoggedOut =
      vm.onPresentationApplied(
        session = "signed_out",
        discoveredLinks = PolicyLinks(),
        authModalOpen = true,
        authMode = "login",
        razorpayActive = false,
      )
    assertTrue(justLoggedOut)
    assertTrue(vm.uiState.value.isFullscreenAuthActive)
    assertEquals("login", vm.uiState.value.authMode)

    // Razorpay checkout opening immediately exits full-screen auth mode and hides native chrome
    vm.onPresentationApplied(
      session = "signed_out",
      discoveredLinks = PolicyLinks(),
      authModalOpen = true,
      authMode = "signup",
      razorpayActive = true,
    )
    assertFalse(vm.uiState.value.isFullscreenAuthActive)
    assertTrue(vm.uiState.value.isRazorpayActive)

    vm.onRazorpayVisibilityChanged(false)
    assertFalse(vm.uiState.value.isRazorpayActive)

    vm.onRazorpayVisibilityChanged(true)
    assertTrue(vm.uiState.value.isRazorpayActive)
    vm.onPageStarted(UrlPolicy.HOME_URL)
    assertFalse(vm.uiState.value.isRazorpayActive)

    assertTrue(AppPresentationScript.CHECK_RAZORPAY_STATE_JS.contains("razorpay-container"))
    assertFalse(AppPresentationScript.CHECK_RAZORPAY_STATE_JS.lowercase().contains("document.cookie"))

    vm.onSslError("https://www.banglaexampreparation.in/")
    assertTrue(vm.uiState.value.errorState is WebErrorState.SslBlocked)
  }

  @Test
  fun viewModel_managesEntitlementModesPaymentStatesAndLogoutReset() {
    val vm = BepHostViewModel()

    // 0 purchased -> ALL_COURSES
    vm.onPresentationApplied(
      session = "signed_in",
      discoveredLinks = PolicyLinks(),
      entitlementModeRaw = "all_courses",
      ownedCount = 0,
      firstTestServerLocked = false,
    )
    assertEquals(com.example.ui.EntitlementDisplayMode.ALL_COURSES, vm.uiState.value.entitlementMode)
    assertEquals(0, vm.uiState.value.ownedCourseCount)

    // User initiates Razorpay checkout -> PENDING_VERIFICATION
    vm.markReturnedFromExternalPaymentPending()
    assertEquals(com.example.ui.PaymentCheckState.PENDING_VERIFICATION, vm.uiState.value.paymentCheckState)

    // Failed/cancelled payment keeps 0 owned courses
    vm.markPaymentFailedOrCancelled()
    assertEquals(com.example.ui.PaymentCheckState.FAILED_OR_CANCELLED, vm.uiState.value.paymentCheckState)
    assertEquals(0, vm.uiState.value.ownedCourseCount)

    // Verified payment increases ownedCount -> PURCHASED_ONLY and clears pending verification
    vm.markPaymentCheckPending()
    vm.onPresentationApplied(
      session = "signed_in",
      discoveredLinks = PolicyLinks(),
      entitlementModeRaw = "purchased_only",
      ownedCount = 1,
      firstTestServerLocked = true,
    )
    assertEquals(com.example.ui.EntitlementDisplayMode.PURCHASED_ONLY, vm.uiState.value.entitlementMode)
    assertEquals(1, vm.uiState.value.ownedCourseCount)
    assertEquals(com.example.ui.PaymentCheckState.IDLE, vm.uiState.value.paymentCheckState)
    assertTrue(vm.uiState.value.firstTestServerLocked)

    // Opt-in Browse other courses toggle
    vm.onToggleBrowseOtherCourses(true)
    assertTrue(vm.uiState.value.browseOtherCourses)

    // Multiple owned courses stay PURCHASED_ONLY
    vm.onPresentationApplied(
      session = "signed_in",
      discoveredLinks = PolicyLinks(),
      entitlementModeRaw = "purchased_only",
      ownedCount = 3,
    )
    assertEquals(3, vm.uiState.value.ownedCourseCount)
    assertEquals(com.example.ui.EntitlementDisplayMode.PURCHASED_ONLY, vm.uiState.value.entitlementMode)

    // Legacy all-pass retains LEGACY_ALL_PASS
    vm.onPresentationApplied(
      session = "signed_in",
      discoveredLinks = PolicyLinks(),
      entitlementModeRaw = "legacy_all_pass",
      ownedCount = 11,
    )
    assertEquals(com.example.ui.EntitlementDisplayMode.LEGACY_ALL_PASS, vm.uiState.value.entitlementMode)

    // Logout resets entitlement state and browse toggle cleanly
    val loggedOut =
      vm.onPresentationApplied(
        session = "signed_out",
        discoveredLinks = PolicyLinks(),
        authModalOpen = true,
        authMode = "signup",
      )
    assertTrue(loggedOut)
    assertEquals(com.example.ui.EntitlementDisplayMode.ALL_COURSES, vm.uiState.value.entitlementMode)
    assertEquals(0, vm.uiState.value.ownedCourseCount)
    assertFalse(vm.uiState.value.browseOtherCourses)
    assertEquals(com.example.ui.PaymentCheckState.IDLE, vm.uiState.value.paymentCheckState)
    assertEquals("signup", vm.uiState.value.authMode)
  }

  @Test
  fun presentationScript_enforcesCourselessSignupAndNoServiceRole() {
    val js = AppPresentationScript.buildInjectScript(blockOptionalTrackers = true)
    assertTrue(js.contains("bep-app-signup-panel"))
    assertTrue(js.contains("Already registered? Log in"))
    assertTrue(js.contains("Browse other courses"))
    assertTrue(js.contains("firstTestServerLocked"))
    assertTrue(js.contains("sb_publishable_AOSenLxyrOUOqOWS9T7xtA_C6x8xxVJ"))
    assertTrue(js.contains("sb-hebeqacyfoljzrpyjbtr-auth-token"))
    assertFalse(js.contains("isCourseRequirementError"))
    assertFalse(js.contains("server requires a course selection"))
    assertFalse(js.contains("decodeJwtRole"))
    assertFalse(js.contains("console.log"))
    assertTrue(AppPresentationScript.RESET_TO_SIGNUP_VIEW_JS.contains("'signup'"))
    assertFalse(js.contains("service_role"))
  }

  @Test
  fun authStateMachine_reconcilesScreenshotRegressionAndPreventsReopenLoops() {
    val vm = BepHostViewModel()

    // 1) Initial LOADING state must NEVER force fullscreen signup prematurely
    val loadingRes =
      vm.onPresentationAppliedWithTransition(
        session = "unknown",
        discoveredLinks = PolicyLinks(),
        authModalOpen = true,
        authMode = "signup",
        authStateRaw = "loading",
      )
    assertEquals(com.example.ui.AuthState.LOADING, vm.uiState.value.authState)
    assertFalse(vm.uiState.value.isFullscreenAuthActive)
    assertFalse(loadingRes.justSignedIn)
    assertFalse(loadingRes.shouldNavigateHome)

    // 2) User lands on Account tab and signs up (non-home URL)
    vm.onPresentationAppliedWithTransition(
      session = "signed_out",
      discoveredLinks = PolicyLinks(),
      authModalOpen = true,
      authMode = "signup",
      authStateRaw = "signed_out",
      currentUrl = "https://www.banglaexampreparation.in/",
    )
    vm.onTabSelected(com.example.ui.BepTab.ACCOUNT)
    assertEquals(com.example.ui.BepTab.ACCOUNT, vm.uiState.value.activeTab)
    assertTrue(vm.uiState.value.isFullscreenAuthActive)

    // 3) Genuine Supabase session arrives while stale dialog reports authModalOpen=true
    val signedInRes =
      vm.onPresentationAppliedWithTransition(
        session = "signed_in",
        discoveredLinks = PolicyLinks(),
        authModalOpen = true, // stale dialog still open in DOM callback!
        authMode = "signup",
        ownedCount = 0,
        entitlementModeRaw = "all_courses",
        authStateRaw = "signed_in",
        authJustCompleted = true,
        currentUrl = "https://www.banglaexampreparation.in/p/account.html",
      )
    assertTrue(signedInRes.justSignedIn)
    assertTrue(signedInRes.shouldNavigateHome)
    assertEquals(com.example.ui.AuthState.SIGNED_IN, vm.uiState.value.authState)
    assertTrue(vm.uiState.value.isSignedIn)
    assertEquals(com.example.ui.BepTab.HOME, vm.uiState.value.activeTab)
    assertFalse(vm.uiState.value.isFullscreenAuthActive)
    assertEquals("none", vm.uiState.value.authMode)
    assertEquals(com.example.ui.EntitlementDisplayMode.ALL_COURSES, vm.uiState.value.entitlementMode)
    assertFalse(vm.shouldRunAutoLogin("https://www.banglaexampreparation.in/"))

    // 4) Subsequent repeated callbacks / delayed hydration MUST NOT reload Home again or reopen signup
    val repeatRes =
      vm.onPresentationAppliedWithTransition(
        session = "signed_in",
        discoveredLinks = PolicyLinks(),
        authModalOpen = true,
        authMode = "signup",
        authStateRaw = "signed_in",
        authJustCompleted = false,
        currentUrl = "https://www.banglaexampreparation.in/p/account.html",
      )
    assertFalse(repeatRes.justSignedIn)
    assertFalse(repeatRes.shouldNavigateHome)
    assertFalse(vm.uiState.value.isFullscreenAuthActive)
    assertEquals(com.example.ui.BepTab.HOME, vm.uiState.value.activeTab)

    // 5) Signed-in user intentionally taps Account tab -> tab stays ACCOUNT (profile mode)
    vm.onTabSelected(com.example.ui.BepTab.ACCOUNT)
    vm.onPresentationAppliedWithTransition(
      session = "signed_in",
      discoveredLinks = PolicyLinks(),
      authModalOpen = false,
      authStateRaw = "signed_in",
      currentUrl = "https://www.banglaexampreparation.in/",
    )
    assertEquals(com.example.ui.BepTab.ACCOUNT, vm.uiState.value.activeTab)

    // 6) Real logout transitions cleanly back to SIGNED_OUT & HOME and resets redirect guard
    val logoutRes =
      vm.onPresentationAppliedWithTransition(
        session = "signed_out",
        discoveredLinks = PolicyLinks(),
        authModalOpen = true,
        authMode = "signup",
        authStateRaw = "signed_out",
        currentUrl = "https://www.banglaexampreparation.in/",
      )
    assertTrue(logoutRes.justLoggedOut)
    assertEquals(com.example.ui.AuthState.SIGNED_OUT, vm.uiState.value.authState)
    assertEquals(com.example.ui.BepTab.HOME, vm.uiState.value.activeTab)
    assertTrue(vm.uiState.value.isFullscreenAuthActive)
  }

  @Test
  fun urlPolicy_isHomePage_normalizesRootVariantsAndRejectsInnerRoutes() {
    val rootUrls =
      listOf(
        "https://www.banglaexampreparation.in/",
        "https://www.banglaexampreparation.in",
        "https://banglaexampreparation.in/",
        "https://www.banglaexampreparation.in/?m=1",
        "https://banglaexampreparation.in/?m=1#mock-tests",
        "https://www.banglaexampreparation.in/index.html",
        "https://www.banglaexampreparation.in/index.html?m=1",
        "https://www.banglaexampreparation.in/INDEX.HTML",
        "https://www.banglaexampreparation.in/index.php",
      )
    rootUrls.forEach { url ->
      assertTrue("Expected root Home for $url", UrlPolicy.isHomePage(url))
    }

    val nonRootUrls =
      listOf(
        "https://www.banglaexampreparation.in/p/blog-page_15.html",
        "https://www.banglaexampreparation.in/p/blog-page_15.html?m=1",
        "https://www.banglaexampreparation.in/p/norcet-mocktest-2-100-qs-body-font.html",
        "https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_7.html",
        "https://www.banglaexampreparation.in/2026/03/dlsa-notice.html",
        "https://www.banglaexampreparation.in/checkout?course=norcet",
        "https://www.banglaexampreparation.in/mock-test/attempt/1",
        "https://www.banglaexampreparation.in/p/privacy-policy.html",
        "http://www.banglaexampreparation.in/",
      )
    nonRootUrls.forEach { url ->
      assertFalse("Expected non-root for $url", UrlPolicy.isHomePage(url))
    }
  }

  @Test
  fun bottomNavVisibility_showsOnlyOnRootHomeNewsAndAccount_andHidesOnCourseTestArticleAndCheckout() {
    val vm = BepHostViewModel()

    // Root Home with ?m=1 shows bottom bar
    vm.onPageStarted("https://www.banglaexampreparation.in/?m=1")
    vm.onPageFinished("https://www.banglaexampreparation.in/?m=1", canGoBack = false)
    assertTrue(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Navigating to JENPAS course series hides bottom bar on start, commit, and finish
    val jenpasCourse = "https://www.banglaexampreparation.in/p/blog-page_15.html?m=1"
    vm.onPageStarted(jenpasCourse)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    vm.onPageCommitted(jenpasCourse)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    vm.onPageFinished(jenpasCourse, canGoBack = true)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Opening NORCET question page keeps bottom bar hidden
    val norcetQuestion = "https://www.banglaexampreparation.in/p/norcet-mocktest-2-100-qs-body-font.html"
    vm.onPageStarted(norcetQuestion)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    vm.onPageFinished(norcetQuestion, canGoBack = true)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Back to course keeps bottom bar hidden
    vm.onPageStarted(jenpasCourse)
    vm.onPageCommitted(jenpasCourse)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Back to root Home restores bottom bar
    vm.onPageStarted("https://www.banglaexampreparation.in/")
    vm.onPageFinished("https://www.banglaexampreparation.in/", canGoBack = false)
    assertTrue(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Redirect from root Home to course page in onPageCommitted hides bar immediately
    vm.onPageCommitted(jenpasCourse)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Back to root Home then signed-in Account root modal keeps bottom bar visible
    vm.onPageFinished("https://www.banglaexampreparation.in/", canGoBack = false)
    vm.onPresentationAppliedWithTransition(
      session = "signed_in",
      discoveredLinks = PolicyLinks(),
      authModalOpen = false,
      authStateRaw = "signed_in",
      currentUrl = "https://www.banglaexampreparation.in/",
    )
    vm.onTabSelected(BepTab.ACCOUNT)
    assertTrue(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Opening a drill-down article directly from Home hides bottom bar immediately, even if WebView URL hasn't updated
    vm.onRecentNewsArticleOpened()
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    vm.closeRecentNewsToHome()
    assertTrue(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Higher-priority hides always win over root Home
    vm.onRazorpayVisibilityChanged(true)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    vm.onRazorpayVisibilityChanged(false)
    assertTrue(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = true))

    vm.onPageStarted("https://www.banglaexampreparation.in/checkout?course=norcet")
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))

    // Signed-out fullscreen auth hides bottom bar on root Home
    vm.onPageFinished("https://www.banglaexampreparation.in/", canGoBack = false)
    vm.onPresentationAppliedWithTransition(
      session = "signed_out",
      discoveredLinks = PolicyLinks(),
      authModalOpen = true,
      authMode = "login",
      authStateRaw = "signed_out",
      currentUrl = "https://www.banglaexampreparation.in/",
    )
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
  }

  @Test
  fun checkoutTransition_armsOnlyForCourseToTestBepPay_expires_andClearsOnBackErrorAuthRedirectAndRazorpay() {
    var nowMs = 1_000L
    val vm = BepHostViewModel(clockMs = { nowMs })
    val courseUrl = "https://www.banglaexampreparation.in/p/blog-page_15.html"
    val test2PayUrl = "https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay"
    val test2CleanUrl = "https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html"
    val otherCourseUrl = "https://www.banglaexampreparation.in/p/blog-page_329.html"

    // Direct link from Home (not a course page) MUST NOT arm transition
    assertFalse(vm.onPotentialBepPayNavigation(test2PayUrl, UrlPolicy.HOME_URL))
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)

    // Same-page reload or missing #bep-pay MUST NOT arm transition
    vm.onPageStarted(courseUrl)
    assertFalse(vm.onPotentialBepPayNavigation(test2CleanUrl, courseUrl))
    assertFalse(vm.onPotentialBepPayNavigation("$courseUrl#bep-pay", courseUrl))
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)

    // Cross-origin mismatch MUST NOT arm transition
    assertFalse(
      vm.onPotentialBepPayNavigation(
        "https://banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay",
        courseUrl,
      )
    )

    // Valid explicit course -> test #bep-pay arms transition and hides bottom nav
    assertTrue(vm.onPotentialBepPayNavigation(test2PayUrl, courseUrl))
    assertTrue(vm.uiState.value.isCheckoutTransitionActive)
    assertFalse(vm.uiState.value.shouldShowBottomNav(isImeVisible = false))
    assertEquals(
      "/p/jenpas-ug-body-font-family-hind_12.html",
      vm.verifiedCheckoutPathFor(test2CleanUrl),
    )

    // Redirect stripping #bep-pay via replaceState preserves transition on same test path
    vm.onPageStarted(test2CleanUrl)
    assertTrue(vm.uiState.value.isCheckoutTransitionActive)

    // Redirect to different test/course clears transition immediately
    vm.onPageStarted(otherCourseUrl)
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)
    assertEquals("", vm.uiState.value.checkoutTransitionTestPath)

    // Razorpay opening clears transition immediately
    vm.onPageStarted(courseUrl)
    assertTrue(vm.onPotentialBepPayNavigation(test2PayUrl, courseUrl))
    vm.onRazorpayVisibilityChanged(true)
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)
    vm.onRazorpayVisibilityChanged(false)

    // Error / SSL / refresh / explicit JS report clear transition immediately
    vm.onPageStarted(courseUrl)
    assertTrue(vm.onPotentialBepPayNavigation(test2PayUrl, courseUrl))
    vm.onCheckoutTransitionReported(active = false, reason = "error_restored", currentUrl = test2CleanUrl)
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)

    vm.onPageStarted(courseUrl)
    assertTrue(vm.onPotentialBepPayNavigation(test2PayUrl, courseUrl))
    vm.onMainFrameError(test2CleanUrl, isOffline = true)
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)

    // Direct link reported by JS clears transition immediately
    vm.onPageStarted(courseUrl)
    assertTrue(vm.onPotentialBepPayNavigation(test2PayUrl, courseUrl))
    vm.onCheckoutTransitionReported(active = false, reason = "direct_link", currentUrl = test2CleanUrl)
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)

    // TTL expiry clears transition automatically
    vm.onPageStarted(courseUrl)
    assertTrue(vm.onPotentialBepPayNavigation(test2PayUrl, courseUrl))
    nowMs += 13_000L
    assertEquals(null, vm.verifiedCheckoutPathFor(test2CleanUrl))
    assertFalse(vm.uiState.value.isCheckoutTransitionActive)
  }
}
