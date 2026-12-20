package com.example.security

/**
 * Narrowly scoped DOM click helpers for the visible/tagged first-party
 * "Login / Sign Up" and "My account" controls on the live website.
 *
 * Safeguards:
 * - Never reads cookies, localStorage, sessionStorage, tokens, or input/password values.
 * - Never injects forms, markup, or styles into the page.
 * - Never simulates login or bypasses auth.
 * - On first launch, clicks Login / Sign Up ONLY when signed out (never if My account is present).
 */
object AutoLoginScript {
  const val RESULT_CLICKED = "clicked"
  const val RESULT_ALREADY_SIGNED_IN = "already_signed_in"
  const val RESULT_NOT_READY = "not_ready"
  const val RESULT_NOT_FOUND = "not_found"

  const val RESULT_OPENED_ACCOUNT = "opened_account"
  const val RESULT_OPENED_LOGIN = "opened_login"

  val CLICK_LOGIN_IF_VISIBLE_JS: String =
    """
    (function() {
      try {
        var host = (window.location.hostname || '').toLowerCase();
        if (host !== 'www.banglaexampreparation.in' && host !== 'banglaexampreparation.in') {
          return 'not_found';
        }

        function norm(text) {
          return (text || '').replace(/\s+/g, ' ').trim().toLowerCase();
        }

        function isCallable(el) {
          return el && !el.disabled && typeof el.click === 'function';
        }

        function isNormallyVisible(el) {
          if (!el || el.disabled) return false;
          if (el.getAttribute && el.getAttribute('aria-hidden') === 'true') return false;
          var style = window.getComputedStyle(el);
          if (!style || style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') {
            return false;
          }
          var rect = el.getBoundingClientRect();
          return rect.width > 0 && rect.height > 0;
        }

        // Authoritative session state check (populated by AppPresentationScript from Supabase session)
        var authState = document.documentElement && document.documentElement.getAttribute
          ? document.documentElement.getAttribute('data-bep-auth-state')
          : null;
        if (authState === 'signed_in') {
          return 'already_signed_in';
        }
        if (authState === 'loading') {
          return 'not_ready';
        }

        // First check for existing tagged controls (kept callable even when header chrome is collapsed in-app)
        var taggedAccount = document.querySelector('[data-bep-auth-role="account"]');
        if (taggedAccount && isCallable(taggedAccount)) {
          return 'already_signed_in';
        }

        var headers = document.querySelectorAll('header, nav, [role="banner"], .header-wrapper, #header-wrapper');
        if (!headers || headers.length === 0) {
          return 'not_ready';
        }

        var loginCandidates = [];
        for (var i = 0; i < headers.length; i++) {
          var hdr = headers[i];
          var isAppCollapsed = hdr.getAttribute && hdr.getAttribute('data-bep-hide') === 'header';
          if (!isAppCollapsed && !isNormallyVisible(hdr)) continue;

          var controls = hdr.querySelectorAll('button, a, [role="button"]');
          for (var j = 0; j < controls.length; j++) {
            var el = controls[j];
            if (!isCallable(el)) continue;
            if (!isAppCollapsed && !isNormallyVisible(el)) continue;

            var txt = norm(el.textContent);
            if (!txt) continue;

            if (txt.indexOf('my account') !== -1 ||
                txt === 'account' ||
                txt.indexOf('logout') !== -1 ||
                txt.indexOf('log out') !== -1 ||
                txt.indexOf('sign out') !== -1) {
              return 'already_signed_in';
            }

            if (/^(log\s*in\s*\/\s*sign\s*up|sign\s*in\s*\/\s*sign\s*up|login\s*\/\s*signup)$/.test(txt)) {
              loginCandidates.push(el);
            }
          }
        }

        if (loginCandidates.length > 0) {
          loginCandidates[0].click();
          return 'clicked';
        }

        var taggedLogin = document.querySelector('[data-bep-auth-role="login"]');
        if (taggedLogin && isCallable(taggedLogin)) {
          taggedLogin.click();
          return 'clicked';
        }

        return 'not_ready';
      } catch (e) {
        return 'not_found';
      }
    })();
    """
      .trimIndent()

  /**
   * Called explicitly when the user taps the native "Account" tab or "Account settings" menu item.
   * Clicks the live site's own "My account" modal button when signed in, or "Login / Sign Up" when signed out.
   */
  val OPEN_ACCOUNT_OR_LOGIN_JS: String =
    """
    (function() {
      try {
        var host = (window.location.hostname || '').toLowerCase();
        if (host !== 'www.banglaexampreparation.in' && host !== 'banglaexampreparation.in') {
          return 'not_found';
        }

        function norm(text) {
          return (text || '').replace(/\s+/g, ' ').trim().toLowerCase();
        }

        function isCallable(el) {
          return el && !el.disabled && typeof el.click === 'function';
        }

        var taggedAccount = document.querySelector('[data-bep-auth-role="account"]');
        if (taggedAccount && isCallable(taggedAccount)) {
          taggedAccount.click();
          return 'opened_account';
        }

        var accountMatches = [];
        var loginMatches = [];
        var areas = document.querySelectorAll('header, nav, [role="banner"], .header-wrapper, #header-wrapper, main, body');
        for (var i = 0; i < areas.length; i++) {
          var controls = areas[i].querySelectorAll('button, a, [role="button"]');
          for (var j = 0; j < controls.length; j++) {
            var el = controls[j];
            if (!isCallable(el)) continue;
            var txt = norm(el.textContent);
            var aria = norm(el.getAttribute && el.getAttribute('aria-label'));
            if (txt.indexOf('my account') !== -1 || txt === 'account' || aria.indexOf('my account') !== -1) {
              accountMatches.push(el);
            } else if (/^(log\s*in\s*\/\s*sign\s*up|sign\s*in\s*\/\s*sign\s*up|login\s*\/\s*signup|log\s*in|sign\s*in)$/.test(txt)) {
              loginMatches.push(el);
            }
          }
          if (accountMatches.length > 0 || loginMatches.length > 0) break;
        }

        if (accountMatches.length > 0) {
          accountMatches[0].click();
          return 'opened_account';
        }
        if (loginMatches.length > 0) {
          loginMatches[0].click();
          return 'opened_login';
        }

        var taggedLogin = document.querySelector('[data-bep-auth-role="login"]');
        if (taggedLogin && isCallable(taggedLogin)) {
          taggedLogin.click();
          return 'opened_login';
        }

        return 'not_found';
      } catch (e) {
        return 'not_found';
      }
    })();
    """
      .trimIndent()
}
