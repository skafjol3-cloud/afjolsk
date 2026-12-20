package com.example.security

/**
 * App-local, idempotent WebView presentation customization strictly scoped to
 * the exact first-party HTTPS host (www.banglaexampreparation.in / banglaexampreparation.in).
 *
 * Implements:
 * 1) Exact live structural selector `#HTML2 .grid > a` FIRST so ALL 11 course tiles
 *    (including the 7 plain titles: JENPAS-UG 2026, ANM GNM 2026, CULET 2026, JECA 2026,
 *    JELET 2026, JEMScN 2026, JEPBN 2026, plus AIBE (21) 2026, Pharmacist Grade-III MockTest,
 *    WB CHO MockTest, NORCET 12 MockTest) receive identical clean white rounded card styling
 *    with bold centered typography and a non-overlapping red "New" pill where applicable.
 * 2) Authoritative Home entitlement filtering (0 owned -> all 11, 1+ owned -> purchased only
 *    with opt-in "Browse other courses" toggle, legacy all-pass -> all 11). Never infers
 *    purchases from signup metadata, caches, or client-side flags.
 * 3) Full-screen branded navy/teal onboarding opening SIGN UP first (course-less: exactly
 *    User name, Email, Password, Sign up, and prominent "Already registered? Log in" link)
 *    using ONLY the first-party page's existing public Supabase client or public anon key.
 *    Never embeds secrets, never assigns a fake course, never triggers checkout on signup,
 *    and explicitly reports any backend blocker requiring a course.
 * 4) Authoritative Mock Test 1 "Free" / Mock Test 2+ locked visual badges on course list pages
 *    with matching clean white rounded card styling without modifying test URLs, click handlers,
 *    or server paywalls. Reports `firstTestServerLocked` honestly if Mock Test 1 is locked.
 * 5) Clean white rounded Breaking News card with red "BREAKING" lightning pill, clutter removal,
 *    and loop-guarded MutationObserver.
 */
object AppPresentationScript {

  fun buildInjectScript(blockOptionalTrackers: Boolean): String {
    val hideBannerFlag = if (blockOptionalTrackers) "true" else "false"
    return """
    (function() {
      try {
        var host = (window.location.hostname || '').toLowerCase();
        if (host !== 'www.banglaexampreparation.in' && host !== 'banglaexampreparation.in') {
          return JSON.stringify({ applied: false, reason: 'non_first_party' });
        }

        var path = (window.location.pathname || '/').toLowerCase();
        var hrefLower = (window.location.href || '').toLowerCase();

        var isProtected =
          /checkout|razorpay|\/payment|\/pay\b|\/attempt|\/quiz|start-test|live-test/.test(hrefLower);
        var isHome =
          !isProtected &&
          (path === '/' || path === '' || path === '/index.html' || path === '/index.php');

        var root = document.documentElement;
        root.setAttribute('data-bep-app', '1');
        root.setAttribute('data-bep-page', isProtected ? 'protected' : (isHome ? 'home' : 'inner'));
        root.setAttribute('data-bep-hide-optional-banner', '$hideBannerFlag');

        if (isProtected) {
          cleanupAuthTakeover();
          var oldStyle = document.getElementById('bep-app-style');
          if (oldStyle && oldStyle.parentNode) oldStyle.parentNode.removeChild(oldStyle);
          var oldHeading = document.getElementById('bep-mock-test-heading');
          if (oldHeading && oldHeading.parentNode) oldHeading.parentNode.removeChild(oldHeading);
          var oldBrowse = document.getElementById('bep-browse-more-btn');
          if (oldBrowse && oldBrowse.parentNode) oldBrowse.parentNode.removeChild(oldBrowse);
          return JSON.stringify({
            applied: false,
            reason: 'protected_page',
            isProtected: true,
            authModalOpen: false,
            authMode: 'none',
            razorpayActive: false
          });
        }

        var SUPABASE_URL = 'https://hebeqacyfoljzrpyjbtr.supabase.co';
        var SUPABASE_PUBLISHABLE_KEY = 'sb_publishable_AOSenLxyrOUOqOWS9T7xtA_C6x8xxVJ';
        var SUPABASE_SDK_URL = 'https://esm.sh/@supabase/supabase-js@2.49.4?bundle';
        var SUPABASE_STORAGE_KEY = 'sb-hebeqacyfoljzrpyjbtr-auth-token';
        var SITE_REDIRECT_URL = 'https://www.banglaexampreparation.in/';

        var PALETTES = [
          { name: 'teal',   bg: 'linear-gradient(145deg, #E8FBF7 0%, #D5F5EF 100%)', border: '#89DCCB', iconBg: '#0F766E', accent: '#0F766E', glow: 'rgba(15,118,110,0.12)' },
          { name: 'blue',   bg: 'linear-gradient(145deg, #EFF6FF 0%, #DAE9FF 100%)', border: '#9EC3F8', iconBg: '#2563EB', accent: '#1D4ED8', glow: 'rgba(37,99,235,0.12)' },
          { name: 'indigo', bg: 'linear-gradient(145deg, #F3EEFE 0%, #E7E0FC 100%)', border: '#BFB0F4', iconBg: '#6D28D9', accent: '#5B21B6', glow: 'rgba(109,40,217,0.12)' },
          { name: 'amber',  bg: 'linear-gradient(145deg, #FFF8EC 0%, #FFF0D5 100%)', border: '#F1C77B', iconBg: '#D97706', accent: '#B45309', glow: 'rgba(217,119,6,0.12)' },
          { name: 'rose',   bg: 'linear-gradient(145deg, #FEF1F3 0%, #FCE4E7 100%)', border: '#F0ABB6', iconBg: '#E11D48', accent: '#BE123C', glow: 'rgba(225,29,72,0.12)' }
        ];

        var ICONS = {
          medical: '<svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 12h-4l-3 9L9 3l-3 9H2"/></svg>',
          pharmacy: '<svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M10.5 20.5 3.5 13.5a4.95 4.95 0 1 1 7-7l7 7a4.95 4.95 0 1 1-7 7Z"/><path d="m8.5 8.5 7 7"/></svg>',
          law: '<svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v18"/><path d="m4 7 16 0"/><path d="m4 7-2.5 6h5Z"/><path d="m20 7-2.5 6h5Z"/><path d="M8 21h8"/></svg>',
          tech: '<svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m16 18 6-6-6-6"/><path d="m8 6-6 6 6 6"/></svg>',
          book: '<svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/></svg>'
        };

        var BEP_BRAND_LOGO_SVG =
          '<svg width="72" height="72" viewBox="0 0 108 108" fill="none" role="img" aria-label="BanglaExamPreparation logo">' +
            '<defs>' +
              '<linearGradient id="bepHeroGrad" x1="0" y1="0" x2="108" y2="108" gradientUnits="userSpaceOnUse">' +
                '<stop offset="0%" stop-color="#0E1A2B"/>' +
                '<stop offset="58%" stop-color="#152B3E"/>' +
                '<stop offset="100%" stop-color="#0F5E5C"/>' +
              '</linearGradient>' +
              '<radialGradient id="bepHeroSheen" cx="76" cy="28" r="62" gradientUnits="userSpaceOnUse">' +
                '<stop offset="0%" stop-color="#14B8A6" stop-opacity="0.18"/>' +
                '<stop offset="100%" stop-color="#14B8A6" stop-opacity="0"/>' +
              '</radialGradient>' +
            '</defs>' +
            '<rect width="108" height="108" rx="24" fill="url(#bepHeroGrad)"/>' +
            '<rect width="108" height="108" rx="24" fill="url(#bepHeroSheen)"/>' +
            '<rect x="1.2" y="1.2" width="105.6" height="105.6" rx="22.8" stroke="#FFFFFF" stroke-opacity="0.14" stroke-width="1.5"/>' +
            '<g transform="translate(54 54) scale(1.12) translate(-54 -54)">' +
              '<path fill="#0D9488" d="M41.5,45.2 L54,50.3 L66.5,45.2 L66.5,50.4 C66.5,50.4 61.2,54.2 54,54.2 C46.8,54.2 41.5,50.4 41.5,50.4 Z"/>' +
              '<path fill="#14B8A6" d="M54,30.5 L75.5,39.5 L54,48.5 L32.5,39.5 Z"/>' +
              '<path fill="#FFFFFF" fill-opacity="0.16" d="M54,30.5 L32.5,39.5 L54,48.5 Z"/>' +
              '<path fill="none" stroke="#FBBF24" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" d="M54,39.5 L35.5,40.4 L35.5,48.2"/>' +
              '<circle cx="54" cy="39.5" r="1.7" fill="#FBBF24"/>' +
              '<path fill="#FBBF24" d="M33.4,50.4 C33.4,48.6 34.3,47.6 35.5,47.6 C36.7,47.6 37.6,48.6 37.6,50.4 L37.1,52.8 L33.9,52.8 Z"/>' +
              '<path fill="#FBBF24" d="M71.5,26.0 Q72.0,30.5 76.5,31.0 Q72.0,31.5 71.5,36.0 Q71.0,31.5 66.5,31.0 Q71.0,30.5 71.5,26.0 Z"/>' +
              '<path fill="#14B8A6" d="M30.5,73.2 C30.5,72.4 31.3,71.8 32.2,72.0 C39.4,70.9 47.0,71.8 53.1,75.5 C53.7,75.9 54.3,75.9 54.9,75.5 C61.0,71.8 68.6,70.9 75.8,72.0 C76.7,71.8 77.5,72.4 77.5,73.2 L77.5,74.8 C77.5,75.8 76.7,76.5 75.7,76.3 C68.8,75.1 61.6,75.9 55.3,79.5 C54.5,80.0 53.5,80.0 52.7,79.5 C46.4,75.9 39.2,75.1 32.3,76.3 C31.3,76.5 30.5,75.8 30.5,74.8 Z"/>' +
              '<path fill="#FFFFFF" d="M53.4,59.8 C47.8,56.1 40.0,55.2 33.4,56.4 C32.5,56.6 31.8,57.4 31.8,58.4 L31.8,71.2 C31.8,72.2 32.7,73.0 33.7,72.8 C40.2,71.6 47.6,72.4 53.4,76.2 Z"/>' +
              '<path fill="#E6EEF5" d="M54.6,59.8 C60.2,56.1 68.0,55.2 74.6,56.4 C75.5,56.6 76.2,57.4 76.2,58.4 L76.2,71.2 C76.2,72.2 75.3,73.0 74.3,72.8 C67.8,71.6 60.4,72.4 54.6,76.2 Z"/>' +
              '<path fill="none" stroke="#0F766E" stroke-width="1.1" stroke-linecap="round" d="M54,60.2 L54,75.8"/>' +
            '</g>' +
          '</svg>';

        function chevronSvg(color) {
          return '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="' + color + '" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><path d="m9 18 6-6-6-6"/></svg>';
        }

        var CLASSIFIERS = [
          { id: 'jenpas_ug',  icon: 'medical',  re: /\bjenpas(?:[-\s]*ug)?\b/ },
          { id: 'anm_gnm',    icon: 'medical',  re: /\banm\s*(?:&|and|[-\/])?\s*gnm\b/ },
          { id: 'culet',      icon: 'law',      re: /\bculet\b/ },
          { id: 'jeca',       icon: 'tech',     re: /\bjeca\b/ },
          { id: 'jelet',      icon: 'tech',     re: /\bjelet\b/ },
          { id: 'jemscn',     icon: 'medical',  re: /\bjemscn\b/ },
          { id: 'jepbn',      icon: 'medical',  re: /\bjepbn\b/ },
          { id: 'aibe',       icon: 'law',      re: /\baibe(?:\s*\(?\d+\)?)?\b/ },
          { id: 'pharmacist', icon: 'pharmacy', re: /\bpharmacist\b/ },
          { id: 'wb_cho',     icon: 'medical',  re: /\bwb\s*cho\b/ },
          { id: 'norcet',     icon: 'medical',  re: /\bnorcet\b/ }
        ];

        function norm(str) {
          return (str || '').replace(/[\u200B-\u200D\uFEFF]/g, '').replace(/\s+/g, ' ').trim().toLowerCase();
        }

        function setImp(el, prop, val) {
          if (el && el.style && el.style.setProperty) {
            el.style.setProperty(prop, val, 'important');
          }
        }

        function remProp(el, prop) {
          if (el && el.style && el.style.removeProperty) {
            el.style.removeProperty(prop);
          }
        }

        function isElementDisplayed(el) {
          if (!el) return false;
          if (el.hasAttribute && el.hasAttribute('hidden')) return false;
          if (el.getAttribute && el.getAttribute('aria-hidden') === 'true') return false;
          var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
          if (style) {
            if (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') return false;
          }
          if (el.style && el.style.display === 'none') return false;
          return true;
        }

        function isSocialOrAuxLink(el) {
          if (!el) return true;
          var href = (el.getAttribute('href') || '').trim().toLowerCase();
          if (/^(mailto:|tel:|javascript:)/.test(href)) return true;
          if (/(t\.me|telegram\.me|telegram\.org|youtube\.com|youtu\.be|facebook\.com|instagram\.com|twitter\.com|x\.com|whatsapp\.com)/.test(href)) {
            return true;
          }
          var txt = norm(el.textContent);
          if (!txt && !el.querySelector('img, svg')) return true;
          if (/^(share|close|view\s*all|more|back|menu|login|sign\s*up|log\s*in|my\s*account|join\s*on\s*telegram|subscribe\s*on\s*youtube)$/.test(txt)) {
            return true;
          }
          return false;
        }

        function containsProtectedModalOrPayment(el) {
          if (!el || !el.querySelector) return false;
          if (el.matches && el.matches('[role="dialog"], [aria-modal="true"], .modal, [id*="razorpay" i], [data-bep-auth-overlay="1"]')) {
            return true;
          }
          return !!el.querySelector(
            '[role="dialog"], [aria-modal="true"], .modal, [class*="modal-overlay" i], ' +
            '[id*="authModal" i], [id*="loginModal" i], [id*="accountModal" i], ' +
            '[id*="razorpay" i], iframe[src*="razorpay"], iframe[src*="checkout"]'
          );
        }

        function classifyForVisuals(rawText, rawHref) {
          var txt = norm(rawText);
          if (txt.length > 0 && txt.length <= 160) {
            for (var i = 0; i < CLASSIFIERS.length; i++) {
              if (CLASSIFIERS[i].re.test(txt)) return CLASSIFIERS[i];
            }
          }
          var href = (rawHref || '').toLowerCase().replace(/[-_]/g, ' ');
          if (href.length > 0) {
            for (var j = 0; j < CLASSIFIERS.length; j++) {
              if (CLASSIFIERS[j].re.test(href)) return CLASSIFIERS[j];
            }
          }
          return { id: 'course', icon: 'book' };
        }

        function countCourseMatches(rawText) {
          var txt = norm(rawText);
          var count = 0;
          for (var i = 0; i < CLASSIFIERS.length; i++) {
            if (CLASSIFIERS[i].re.test(txt)) count++;
          }
          return count;
        }

        function isHeaderAuthText(txt) {
          if (!txt) return false;
          return txt.indexOf('my account') !== -1 ||
            txt === 'account' ||
            txt.indexOf('logout') !== -1 ||
            txt.indexOf('log out') !== -1 ||
            txt.indexOf('sign out') !== -1 ||
            /^(log\s*in\s*\/\s*sign\s*up|sign\s*in\s*\/\s*sign\s*up|login\s*\/\s*signup|log\s*in|sign\s*in)$/.test(txt);
        }

        function tagAuthButtons() {
          var areas = document.querySelectorAll('header, nav, [role="banner"], .header-wrapper, #header-wrapper');
          var signedIn = false;
          var hasLoginBtn = false;

          for (var i = 0; i < areas.length; i++) {
            var btns = areas[i].querySelectorAll('button, a, [role="button"]');
            for (var j = 0; j < btns.length; j++) {
              var b = btns[j];
              var txt = norm(b.textContent);
              var aria = norm(b.getAttribute && b.getAttribute('aria-label'));
              if (txt.indexOf('my account') !== -1 || txt.indexOf('logout') !== -1 || txt.indexOf('log out') !== -1 || txt.indexOf('sign out') !== -1 || aria.indexOf('my account') !== -1) {
                b.setAttribute('data-bep-auth-role', 'account');
                signedIn = true;
              } else if (/^(log\s*in\s*\/\s*sign\s*up|sign\s*in\s*\/\s*sign\s*up|login\s*\/\s*signup)$/.test(txt) || (aria.indexOf('login') !== -1 && aria.indexOf('sign') !== -1)) {
                b.setAttribute('data-bep-auth-role', 'login');
                hasLoginBtn = true;
              } else if (isHeaderAuthText(txt) && !b.hasAttribute('data-bep-auth-role')) {
                b.setAttribute('data-bep-auth-role', 'login');
                hasLoginBtn = true;
              }
            }
          }
          root.setAttribute('data-bep-session', signedIn ? 'signed_in' : (hasLoginBtn ? 'signed_out' : 'unknown'));
        }

        function ensureStylesheet() {
          var styleId = 'bep-app-style';
          var css = '' +
            /* Visually collapse original site header keeping auth buttons callable & modals intact */
            'html[data-bep-app="1"] [data-bep-hide="header"]{' +
              'position:fixed!important;top:-9999px!important;left:-9999px!important;' +
              'width:1px!important;height:1px!important;max-height:0!important;' +
              'overflow:hidden!important;opacity:0!important;margin:0!important;' +
              'padding:0!important;border:0!important;pointer-events:none!important;' +
            '}' +
            'html[data-bep-app="1"] [data-bep-hide="clutter"],' +
            'html[data-bep-page="home"] [data-bep-hide="social"],' +
            'html[data-bep-page="home"] [data-bep-unowned-hidden="1"],' +
            'html[data-bep-auth-active="1"] [data-bep-orig-form-hidden="1"]{' +
              'display:none!important;margin:0!important;padding:0!important;' +
              'height:0!important;min-height:0!important;overflow:hidden!important;' +
            '}' +
            /* Full-width edge-to-edge canvas on Home & inner Courses pages */
            'html[data-bep-page="home"],' +
            'html[data-bep-page="home"] body,' +
            'html[data-bep-page="home"] #outer-wrapper,' +
            'html[data-bep-page="home"] .outer-wrapper,' +
            'html[data-bep-page="home"] #content-wrapper,' +
            'html[data-bep-page="home"] .content-wrapper,' +
            'html[data-bep-page="home"] #main-wrapper,' +
            'html[data-bep-page="home"] .main-wrapper,' +
            'html[data-bep-page="home"] #main,' +
            'html[data-bep-page="home"] .main,' +
            'html[data-bep-page="home"] #HTML2,' +
            'html[data-bep-page="home"] #HTML2 .widget-content,' +
            'html[data-bep-page="home"] .blog-posts,' +
            'html[data-bep-page="home"] .post-outer,' +
            'html[data-bep-page="home"] .post-body,' +
            'html[data-bep-page="home"] main,' +
            'html[data-bep-page="inner"],' +
            'html[data-bep-page="inner"] body{' +
              'background:#FFFFFF!important;' +
              'background-color:#FFFFFF!important;' +
              'background-image:none!important;' +
              'overflow-x:hidden!important;' +
              'max-width:100vw!important;' +
              'width:100%!important;' +
              'box-sizing:border-box!important;' +
            '}' +
            'html[data-bep-page="home"] body,' +
            'html[data-bep-page="inner"] body{' +
              'margin:0!important;padding:0 0 20px 0!important;' +
            '}' +
            'html[data-bep-page="home"] .main-wrapper,' +
            'html[data-bep-page="home"] #main-wrapper,' +
            'html[data-bep-page="home"] .content-wrapper,' +
            'html[data-bep-page="home"] #content-wrapper,' +
            'html[data-bep-page="home"] #outer-wrapper,' +
            'html[data-bep-page="home"] .outer-wrapper,' +
            'html[data-bep-page="home"] #HTML2,' +
            'html[data-bep-page="home"] #HTML2 .widget-content{' +
              'width:100%!important;max-width:100%!important;min-width:0!important;' +
              'margin-top:0!important;margin-left:0!important;margin-right:0!important;' +
              'padding-top:4px!important;padding-bottom:8px!important;padding-left:0!important;padding-right:0!important;' +
              'border:0!important;box-shadow:none!important;box-sizing:border-box!important;' +
            '}' +
            /* Strip wasted horizontal margins/padding/max-width from all Blogger/Tailwind wrappers around Mock Test cards */
            'html[data-bep-page="home"] [data-bep-fullwidth="1"],' +
            'html[data-bep-page="inner"] [data-bep-fullwidth="1"]{' +
              'width:100%!important;max-width:100%!important;min-width:0!important;' +
              'margin-left:0!important;margin-right:0!important;' +
              'padding-left:0!important;padding-right:0!important;' +
              'border-left:0!important;border-right:0!important;' +
              'box-sizing:border-box!important;box-shadow:none!important;' +
              'overflow:visible!important;' +
            '}' +
            /* Subtle English section heading: Mock Test Series / My Purchased Courses */
            'html[data-bep-page="home"] #bep-mock-test-heading{' +
              'display:flex!important;align-items:center!important;gap:8px!important;' +
              'width:100%!important;padding:12px 12px 10px 12px!important;margin:0!important;' +
              'background:transparent!important;box-sizing:border-box!important;' +
            '}' +
            'html[data-bep-page="home"] #bep-mock-test-heading .bep-heading-accent{' +
              'display:inline-block!important;width:4px!important;height:18px!important;' +
              'border-radius:3px!important;background:#0F766E!important;flex-shrink:0!important;' +
            '}' +
            'html[data-bep-page="home"] #bep-mock-test-heading .bep-heading-text{' +
              'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif!important;' +
              'font-size:17.5px!important;font-weight:700!important;line-height:1.25!important;' +
              'letter-spacing:-0.15px!important;color:#1F2937!important;margin:0!important;' +
            '}' +
            /* Full-width 2-column course grid matching reference screenshot */
            'html[data-bep-page="home"] .bep-course-grid,' +
            'html[data-bep-page="home"] #HTML2 .grid{' +
              'display:grid!important;' +
              'grid-template-columns:repeat(2,minmax(0,1fr))!important;' +
              'gap:12px!important;' +
              'padding:2px 12px 18px 12px!important;' +
              'margin:0!important;' +
              'width:100%!important;max-width:none!important;' +
              'box-sizing:border-box!important;' +
              'align-items:stretch!important;' +
              'background:transparent!important;' +
              'border:0!important;box-shadow:none!important;' +
            '}' +
            /* Opt-in Browse other courses toggle button */
            'html[data-bep-page="home"] #bep-browse-more-btn{' +
              'display:flex!important;align-items:center!important;justify-content:center!important;' +
              'width:calc(100% - 24px)!important;min-height:48px!important;' +
              'margin:4px 12px 20px 12px!important;padding:12px 16px!important;' +
              'border-radius:16px!important;border:1px solid #D1D5DB!important;' +
              'background:#FFFFFF!important;color:#0F766E!important;' +
              'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif!important;' +
              'font-size:14.5px!important;font-weight:700!important;cursor:pointer!important;' +
              'box-sizing:border-box!important;box-shadow:0 3px 12px rgba(15,23,42,0.06)!important;' +
            '}' +
            /* Individual clean white rounded course card (centered bold title) */
            'html[data-bep-page="home"] .bep-course-card{' +
              'position:relative!important;' +
              'display:flex!important;' +
              'flex-direction:column!important;' +
              'justify-content:center!important;' +
              'align-items:center!important;' +
              'min-height:88px!important;' +
              'width:100%!important;' +
              'min-width:0!important;' +
              'padding:18px 14px!important;' +
              'margin:0!important;' +
              'border-radius:16px!important;' +
              'background:#FFFFFF!important;' +
              'background-image:none!important;' +
              'background-color:#FFFFFF!important;' +
              'border:1px solid #E5E7EB!important;' +
              'box-shadow:0 4px 14px rgba(15,23,42,0.07),0 1px 2px rgba(15,23,42,0.04)!important;' +
              'box-sizing:border-box!important;' +
              'text-decoration:none!important;' +
              'text-align:center!important;' +
              'color:#1F2937!important;' +
              'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif!important;' +
              'font-size:16px!important;' +
              'font-weight:700!important;' +
              'line-height:1.3!important;' +
              'overflow:hidden!important;' +
              'overflow-wrap:break-word!important;' +
              'word-break:break-word!important;' +
              'transition:transform 120ms ease,box-shadow 120ms ease,background-color 120ms ease!important;' +
              '-webkit-tap-highlight-color:transparent!important;' +
              'cursor:pointer!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-course-card.bep-course-card-new{' +
              'padding:30px 14px 16px 14px!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-course-card:active{' +
              'transform:scale(0.975)!important;' +
              'background:#F9FAFB!important;' +
              'box-shadow:0 2px 6px rgba(15,23,42,0.06)!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-course-grid > .bep-course-card{' +
              'height:100%!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-card-title{' +
              'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif!important;' +
              'font-size:16px!important;font-weight:700!important;line-height:1.3!important;' +
              'color:#1F2937!important;margin:0!important;padding:0!important;' +
              'white-space:normal!important;overflow-wrap:break-word!important;' +
              'text-align:center!important;background:transparent!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-new-badge{' +
              'position:absolute!important;top:7px!important;right:8px!important;' +
              'display:inline-flex!important;align-items:center!important;justify-content:center!important;' +
              'background:#DC2626!important;color:#FFFFFF!important;' +
              'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif!important;' +
              'font-size:10.5px!important;font-weight:700!important;line-height:1!important;' +
              'letter-spacing:0.15px!important;text-transform:none!important;' +
              'padding:3px 9px!important;border-radius:999px!important;' +
              'box-shadow:0 2px 6px rgba(220,38,38,0.24)!important;' +
              'flex-shrink:0!important;margin:0!important;z-index:2!important;' +
              'pointer-events:none!important;' +
            '}' +
            /* Full-width clean white card polish for inner Courses / mock test list items */
            'html[data-bep-page="inner"] .bep-test-card{' +
              'display:flex!important;align-items:center!important;justify-content:space-between!important;' +
              'gap:10px!important;width:calc(100% - 24px)!important;margin:0 12px 10px 12px!important;' +
              'background:#FFFFFF!important;border:1px solid #E5E7EB!important;' +
              'border-radius:14px!important;padding:15px 14px!important;' +
              'box-shadow:0 3px 10px rgba(15,23,42,0.06)!important;box-sizing:border-box!important;' +
              'text-decoration:none!important;color:#1F2937!important;font-weight:700!important;' +
            '}' +
            /* Test list Free / Locked pills */
            'html[data-bep-page="inner"] .bep-test-free-badge{' +
              'display:inline-flex!important;align-items:center!important;gap:4px!important;' +
              'background:#E6F7F4!important;color:#0F766E!important;' +
              'border:1px solid #99E2D4!important;border-radius:999px!important;' +
              'font-size:11px!important;font-weight:700!important;line-height:1!important;' +
              'padding:5px 10px!important;margin-left:8px!important;flex-shrink:0!important;' +
              'text-transform:uppercase!important;letter-spacing:0.35px!important;' +
            '}' +
            'html[data-bep-page="inner"] .bep-test-locked-badge{' +
              'display:inline-flex!important;align-items:center!important;gap:4px!important;' +
              'background:#F3F4F6!important;color:#4B5563!important;' +
              'border:1px solid #D1D5DB!important;border-radius:999px!important;' +
              'font-size:11px!important;font-weight:700!important;line-height:1!important;' +
              'padding:5px 10px!important;margin-left:8px!important;flex-shrink:0!important;' +
            '}' +
            /* Full-width clean white rounded Breaking News card matching 12px screen gutters */
            'html[data-bep-page="home"] .bep-breaking-strip{' +
              'display:flex!important;flex-direction:row!important;align-items:center!important;' +
              'gap:14px!important;width:calc(100% - 24px)!important;margin:12px 12px 10px 12px!important;' +
              'padding:16px!important;border-radius:18px!important;' +
              'background:#FFFFFF!important;background-color:#FFFFFF!important;background-image:none!important;' +
              'border:1px solid #E5E7EB!important;' +
              'box-shadow:0 6px 20px rgba(15,23,42,0.08),0 1px 3px rgba(15,23,42,0.04)!important;' +
              'box-sizing:border-box!important;overflow:hidden!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-breaking-badge{' +
              'display:inline-flex!important;align-items:center!important;justify-content:center!important;gap:5px!important;' +
              'background:#DC2626!important;color:#FFFFFF!important;' +
              'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif!important;' +
              'font-size:11px!important;font-weight:800!important;line-height:1!important;' +
              'letter-spacing:0.45px!important;text-transform:uppercase!important;' +
              'padding:7px 12px!important;border-radius:999px!important;flex-shrink:0!important;' +
              'white-space:nowrap!important;margin:0!important;' +
              'box-shadow:0 3px 10px rgba(220,38,38,0.22)!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-breaking-strip a,' +
            'html[data-bep-page="home"] .bep-breaking-strip p,' +
            'html[data-bep-page="home"] .bep-breaking-strip div:not(.bep-breaking-badge),' +
            'html[data-bep-page="home"] .bep-breaking-strip span:not(.bep-breaking-badge){' +
              'color:#111827!important;font-size:14.5px!important;font-weight:500!important;' +
              'line-height:1.45!important;margin:0!important;padding:0!important;' +
              'background:transparent!important;border:0!important;' +
              'text-align:left!important;text-decoration:none!important;' +
              'min-width:0!important;overflow-wrap:break-word!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-breaking-strip .bep-breaking-headline{' +
              'flex:1 1 auto!important;min-width:0!important;' +
            '}' +
            'html[data-bep-page="home"] .bep-empty-spacer{' +
              'display:none!important;height:0!important;margin:0!important;padding:0!important;' +
            '}' +
            /* =========================================================
               FULL-SCREEN BRANDED AUTH TAKEOVER (Sign Up first / Login / Reset)
               Applied ONLY when unauthenticated live auth modal is open
               ========================================================= */
            'html[data-bep-auth-active="1"] [data-bep-auth-overlay="1"]{' +
              'position:fixed!important;inset:0!important;top:0!important;right:0!important;' +
              'bottom:0!important;left:0!important;width:100vw!important;' +
              'height:100dvh!important;min-height:100vh!important;max-width:none!important;' +
              'z-index:2147483000!important;margin:0!important;padding:0!important;' +
              'background:#EDF3F8!important;background-color:#EDF3F8!important;' +
              'backdrop-filter:none!important;-webkit-backdrop-filter:none!important;' +
              'display:flex!important;flex-direction:column!important;' +
              'align-items:stretch!important;justify-content:flex-start!important;' +
              'overflow-y:auto!important;overflow-x:hidden!important;' +
              '-webkit-overflow-scrolling:touch!important;' +
              'border-radius:0!important;box-shadow:none!important;' +
            '}' +
            'html[data-bep-auth-active="1"] #bep-auth-hero{' +
              'width:100%!important;box-sizing:border-box!important;flex-shrink:0!important;' +
              'background:linear-gradient(150deg,#1F2937 0%,#163244 52%,#0F766E 100%)!important;' +
              'padding:34px 22px 38px 22px!important;' +
              'border-radius:0 0 28px 28px!important;' +
              'color:#FFFFFF!important;text-align:center!important;' +
              'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif!important;' +
              'box-shadow:0 8px 24px rgba(15,23,42,0.16)!important;' +
            '}' +
            'html[data-bep-auth-active="1"] #bep-auth-hero .bep-hero-logo-wrap{' +
              'display:inline-flex!important;align-items:center!important;justify-content:center!important;' +
              'width:72px!important;height:72px!important;border-radius:16px!important;' +
              'background:transparent!important;border:0!important;padding:0!important;overflow:hidden!important;' +
              'margin:0 auto 14px auto!important;box-shadow:0 8px 20px rgba(0,0,0,0.28)!important;' +
            '}' +
            'html[data-bep-auth-active="1"] #bep-auth-hero .bep-hero-brand{' +
              'font-size:21px!important;font-weight:800!important;line-height:1.2!important;' +
              'color:#FFFFFF!important;margin:0 0 4px 0!important;letter-spacing:-0.25px!important;' +
              'white-space:nowrap!important;overflow:hidden!important;text-overflow:ellipsis!important;' +
            '}' +
            'html[data-bep-auth-active="1"] #bep-auth-hero .bep-hero-sub{' +
              'font-size:13.5px!important;font-weight:500!important;color:#CBD5E1!important;' +
              'margin:0!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"]{' +
              'width:100%!important;max-width:100%!important;min-width:0!important;' +
              'margin:-20px 0 0 0!important;padding:26px 20px 36px 20px!important;' +
              'border-radius:24px 24px 0 0!important;background:#FFFFFF!important;' +
              'border:0!important;box-shadow:0 -6px 22px rgba(15,23,42,0.08)!important;' +
              'box-sizing:border-box!important;flex:1 0 auto!important;' +
              'transform:none!important;position:relative!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] input:not([type="checkbox"]):not([type="radio"]):not([type="hidden"]),' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] select,' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] textarea{' +
              'width:100%!important;min-height:50px!important;box-sizing:border-box!important;' +
              'border-radius:12px!important;border:1.5px solid #CBD5E1!important;' +
              'background:#F8FAFC!important;color:#1F2937!important;' +
              'padding:12px 14px!important;font-size:16px!important;line-height:1.35!important;' +
              'margin-top:4px!important;margin-bottom:10px!important;outline:none!important;' +
              'box-shadow:none!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] input:focus,' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] select:focus{' +
              'border-color:#0F766E!important;background:#FFFFFF!important;' +
              'box-shadow:0 0 0 3px rgba(15,118,110,0.16)!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] label{' +
              'font-size:13.5px!important;font-weight:700!important;color:#334155!important;' +
              'display:block!important;text-align:left!important;margin-top:6px!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] button[type="submit"],' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] .bep-auth-primary-btn{' +
              'width:100%!important;min-height:52px!important;border-radius:14px!important;' +
              'background:linear-gradient(135deg,#0F766E 0%,#0D9488 100%)!important;' +
              'color:#FFFFFF!important;border:0!important;' +
              'font-size:16px!important;font-weight:800!important;letter-spacing:0.1px!important;' +
              'margin-top:12px!important;margin-bottom:10px!important;' +
              'box-shadow:0 6px 16px rgba(15,118,110,0.28)!important;cursor:pointer!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] button[type="submit"]:active{' +
              'transform:scale(0.985)!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] h1,' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] h2,' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] h3{' +
              'color:#1F2937!important;font-weight:800!important;text-align:left!important;' +
              'margin-top:0!important;margin-bottom:10px!important;line-height:1.25!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] a{' +
              'color:#0F766E!important;font-weight:700!important;text-decoration:none!important;' +
            '}' +
            'html[data-bep-auth-active="1"] [data-bep-auth-card="1"] .bep-auth-link-btn,' +
            'html[data-bep-auth-active="1"] #bep-switch-to-login-btn,' +
            'html[data-bep-auth-active="1"] #bep-switch-to-signup-btn,' +
            'html[data-bep-auth-active="1"] #bep-back-to-signup-btn{' +
              'display:flex!important;align-items:center!important;justify-content:center!important;' +
              'width:100%!important;min-height:48px!important;color:#0F766E!important;font-weight:700!important;' +
              'font-size:14.5px!important;background:transparent!important;border:0!important;' +
              'padding:8px 4px!important;cursor:pointer!important;box-sizing:border-box!important;' +
            '}' +
            'html[data-bep-auth-active="1"] #bep-su-msg{' +
              'margin:8px 0 4px 0!important;padding:11px 12px!important;border-radius:10px!important;' +
              'font-size:13.5px!important;font-weight:600!important;line-height:1.38!important;' +
              'display:none;box-sizing:border-box!important;' +
            '}' +
            'html[data-bep-auth-active="1"] #bep-su-msg[data-state="error"]{' +
              'display:block!important;background:#FEF2F2!important;color:#991B1B!important;border:1px solid #FECACA!important;' +
            '}' +
            'html[data-bep-auth-active="1"] #bep-su-msg[data-state="success"]{' +
              'display:block!important;background:#F0FDFA!important;color:#115E59!important;border:1px solid #99F6E4!important;' +
            '}' +
            /* Clean white surface for live dialog#bep-account siblings in login/reset modes ONLY */
            'html[data-bep-auth-active="1"][data-bep-auth-mode="login"] dialog#bep-account,' +
            'html[data-bep-auth-active="1"][data-bep-auth-mode="reset"] dialog#bep-account{' +
              'background:#FFFFFF!important;background-color:#FFFFFF!important;' +
            '}' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-dismiss:not([data-bep-orig-form-hidden="1"]){' +
              'position:absolute!important;top:10px!important;right:10px!important;z-index:2!important;' +
              'margin:0!important;padding:0!important;background:transparent!important;border:0!important;' +
            '}' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-close:not([data-bep-orig-form-hidden="1"]){' +
              'width:40px!important;height:40px!important;min-width:40px!important;min-height:40px!important;' +
              'border-radius:999px!important;border:0!important;padding:0!important;' +
              'background:rgba(255,255,255,0.16)!important;color:#FFFFFF!important;' +
              'font-size:22px!important;line-height:1!important;cursor:pointer!important;' +
            '}' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-heading:not([data-bep-orig-form-hidden="1"]){' +
              'margin:20px 20px 6px 20px!important;padding:0!important;' +
              'font-size:21px!important;font-weight:800!important;color:#1F2937!important;' +
              'text-align:left!important;' +
            '}' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-form:not([data-bep-orig-form-hidden="1"]){' +
              'margin-top:0!important;border-radius:0!important;box-shadow:none!important;' +
              'padding:10px 20px 8px 20px!important;flex:0 0 auto!important;' +
            '}' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-switch:not([data-bep-orig-form-hidden="1"]),' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-reset:not([data-bep-orig-form-hidden="1"]),' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-switch-to-signup-btn,' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-back-to-signup-btn{' +
              'width:auto!important;margin:0 20px!important;min-height:48px!important;' +
              'display:flex!important;align-items:center!important;justify-content:center!important;' +
              'color:#0F766E!important;font-weight:700!important;font-size:14.5px!important;' +
              'background:transparent!important;border:0!important;cursor:pointer!important;' +
            '}' +
            'html[data-bep-auth-active="1"] dialog#bep-account #bep-status:not([data-bep-orig-form-hidden="1"]){' +
              'margin:8px 20px 24px 20px!important;font-size:13.5px!important;line-height:1.4!important;' +
              'color:#334155!important;' +
            '}' +
            /* High-specificity hide rules so stale Create an account / Reset password / headings NEVER leak in signup mode */
            'html[data-bep-auth-active="1"][data-bep-auth-mode="signup"] dialog#bep-account > *:not(#bep-auth-hero):not(#bep-app-signup-panel),' +
            'html[data-bep-auth-active="1"] dialog#bep-account [data-bep-orig-form-hidden="1"],' +
            'html[data-bep-auth-active="1"] [data-bep-orig-form-hidden="1"]{' +
              'display:none!important;visibility:hidden!important;' +
              'margin:0!important;padding:0!important;border:0!important;' +
              'height:0!important;min-height:0!important;max-height:0!important;' +
              'overflow:hidden!important;pointer-events:none!important;' +
            '}' +
            /* Optional tracker / consent banner rules */
            'html[data-bep-hide-optional-banner="true"] [data-bep-hide="privacy-banner"],' +
            'html[data-bep-hide-optional-banner="true"] ins.adsbygoogle,' +
            'html[data-bep-hide-optional-banner="true"] .adsbygoogle,' +
            'html[data-bep-hide-optional-banner="true"] [id^="google_ads_iframe"],' +
            'html[data-bep-hide-optional-banner="true"] .AdSense{' +
              'display:none!important;height:0!important;margin:0!important;padding:0!important;' +
            '}';

          var styleEl = document.getElementById(styleId);
          if (!styleEl) {
            styleEl = document.createElement('style');
            styleEl.id = styleId;
            (document.head || root).appendChild(styleEl);
          }
          if (styleEl.textContent !== css) {
            styleEl.textContent = css;
          }
        }

        function collapseWebsiteHeader() {
          var candidates = document.querySelectorAll(
            'header, [role="banner"], #header-wrapper, .header-wrapper, #header, .site-header, #bep-header, .bep-header, #navbar-iframe'
          );
          for (var i = 0; i < candidates.length; i++) {
            var el = candidates[i];
            if (el.getAttribute('data-bep-hide') === 'header') continue;
            if (containsProtectedModalOrPayment(el)) {
              var children = el.children;
              for (var c = 0; c < children.length; c++) {
                var child = children[c];
                if (!containsProtectedModalOrPayment(child) && countCourseMatches(child.textContent) < 2) {
                  if (child.tagName === 'NAV' || child.querySelector('button, a')) {
                    child.setAttribute('data-bep-hide', 'header');
                  }
                }
              }
              continue;
            }
            if (countCourseMatches(el.textContent) >= 2) continue;
            el.setAttribute('data-bep-hide', 'header');
          }
        }

        function hideHomeClutter() {
          if (!isHome) return;

          var widgetSelectors = [
            '[id^="PopularPosts"]', '.PopularPosts',
            '[id^="FollowByEmail"]', '.FollowByEmail',
            '#Attribution1', '.Attribution',
            '#BlogSearch1',
            'footer', '#footer', '#footer-wrapper', '.footer-wrapper', '.site-footer', '[role="contentinfo"]'
          ];
          var widgets = document.querySelectorAll(widgetSelectors.join(','));
          for (var i = 0; i < widgets.length; i++) {
            var w = widgets[i];
            if (containsProtectedModalOrPayment(w) || countCourseMatches(w.textContent) >= 2) continue;
            w.setAttribute('data-bep-hide', 'clutter');
          }

          var sections = document.querySelectorAll('section, aside, .widget, [id^="HTML"], [class*="widget"], [class*="sidebar"]');
          for (var s = 0; s < sections.length; s++) {
            var sec = sections[s];
            if (sec.id === 'HTML2') continue;
            if (sec.getAttribute('data-bep-hide') === 'clutter') continue;
            if (containsProtectedModalOrPayment(sec) || countCourseMatches(sec.textContent) >= 2) continue;
            var heading = sec.querySelector('h2, h3, h4, .title, .widget-title');
            if (!heading) continue;
            var hTxt = norm(heading.textContent);
            if (/popular\s*(hot\s*)?posts|hot\s*posts|trending\s*posts|^recent\s*posts|^latest\s*posts|^follow\s*us|^join\s*our\s*community/.test(hTxt)) {
              sec.setAttribute('data-bep-hide', 'clutter');
            }
          }

          var socialLinks = document.querySelectorAll(
            'a[href*="t.me"], a[href*="telegram.me"], a[href*="telegram.org"], a[href*="youtube.com"], a[href*="youtu.be"]'
          );
          for (var k = 0; k < socialLinks.length; k++) {
            var link = socialLinks[k];
            if (link.closest('.bep-course-card')) continue;
            if (containsProtectedModalOrPayment(link)) continue;
            var linkTxt = norm(link.textContent);
            if (/telegram|youtube|subscribe|join\s*(on|us|channel)/.test(linkTxt) || link.querySelector('svg, img')) {
              link.setAttribute('data-bep-hide', 'social');
              var parent = link.parentElement;
              for (var d = 0; d < 2 && parent && parent !== document.body; d++) {
                if (parent.id === 'HTML2' || containsProtectedModalOrPayment(parent) || countCourseMatches(parent.textContent) >= 2) break;
                var nonHidden = parent.querySelectorAll('a:not([data-bep-hide="social"]), button:not([data-bep-hide="social"])');
                var remText = norm(parent.textContent)
                  .replace(/join\s*(on|us)?\s*telegram/g, '')
                  .replace(/subscribe\s*(on)?\s*youtube/g, '')
                  .replace(/follow\s*us/g, '')
                  .trim();
                if (nonHidden.length === 0 && remText.length < 40) {
                  parent.setAttribute('data-bep-hide', 'social');
                }
                parent = parent.parentElement;
              }
            }
          }
        }

        function handlePrivacyBannerPresentation() {
          var bannerSelectors = [
            '#cookieChoiceInfo', '.cookie-choices-info',
            '.fc-consent-root', '.fc-ab-root',
            '[id*="cookie-consent" i]', '[class*="cookie-consent" i]',
            '[class*="cookie-banner" i]', '[id*="cookie-banner" i]'
          ];
          var banners = document.querySelectorAll(bannerSelectors.join(','));
          for (var i = 0; i < banners.length; i++) {
            var b = banners[i];
            if (countCourseMatches(b.textContent) >= 2) continue;
            b.setAttribute('data-bep-hide', 'privacy-banner');
          }
          if ('$hideBannerFlag' === 'true' && root.getAttribute('data-bep-auth-active') !== '1' && document.body && document.body.style.overflow === 'hidden') {
            var openModal = document.querySelector('[role="dialog"]:not(.fc-dialog), [aria-modal="true"]:not(.fc-dialog)');
            if (!openModal) document.body.style.overflow = '';
          }
        }

        function neutralizeHorizontalGutters(el) {
          var cur = el ? el.parentElement : null;
          while (cur && cur !== document.body && cur !== document.documentElement) {
            if (cur.getAttribute && (cur.getAttribute('data-bep-auth-overlay') === '1' || cur.getAttribute('role') === 'dialog')) break;
            cur.setAttribute('data-bep-fullwidth', '1');
            setImp(cur, 'width', '100%');
            setImp(cur, 'max-width', '100%');
            setImp(cur, 'min-width', '0');
            setImp(cur, 'margin-left', '0');
            setImp(cur, 'margin-right', '0');
            setImp(cur, 'padding-left', '0');
            setImp(cur, 'padding-right', '0');
            setImp(cur, 'border-left', '0');
            setImp(cur, 'border-right', '0');
            setImp(cur, 'box-sizing', 'border-box');
            setImp(cur, 'overflow', 'visible');
            cur = cur.parentElement;
          }
        }

        function styleBreakingNewsStrip() {
          if (!isHome) return false;
          var already = document.querySelector('.bep-breaking-strip');
          if (already) {
            neutralizeHorizontalGutters(already);
            return true;
          }

          var candidates = document.querySelectorAll(
            '[class*="breaking" i], [id*="breaking" i], [class*="ticker" i], [id*="ticker" i], marquee, div, section, p'
          );
          for (var i = 0; i < candidates.length; i++) {
            var el = candidates[i];
            if (el.id === 'HTML2' || el.closest('#HTML2 .grid')) continue;
            if (el.getAttribute('data-bep-hide') || el.closest('.bep-course-card, [data-bep-hide="header"], [data-bep-hide="clutter"], [data-bep-auth-overlay="1"]')) continue;
            if (containsProtectedModalOrPayment(el) || countCourseMatches(el.textContent) >= 2) continue;

            var txt = norm(el.textContent);
            if (txt.length < 15 || txt.length > 420) continue;

            var clsId = ((el.className || '') + ' ' + (el.id || '')).toLowerCase();
            var looksLikeBreaking =
              /breaking|ticker|marquee/.test(clsId) ||
              /^breaking\s*news[:\s-]/.test(txt) ||
              (el.tagName === 'MARQUEE');
            if (!looksLikeBreaking) continue;

            var childMatches = el.querySelectorAll('[class*="breaking" i], [id*="breaking" i], marquee');
            if (childMatches.length > 0 && el.tagName !== 'MARQUEE') continue;

            el.classList.add('bep-breaking-strip');
            neutralizeHorizontalGutters(el);
            setImp(el, 'display', 'flex');
            setImp(el, 'flex-direction', 'row');
            setImp(el, 'align-items', 'center');
            setImp(el, 'gap', '14px');
            setImp(el, 'width', 'calc(100% - 24px)');
            setImp(el, 'margin', '12px 12px 10px 12px');
            setImp(el, 'padding', '16px');
            setImp(el, 'border-radius', '18px');
            setImp(el, 'background', '#FFFFFF');
            setImp(el, 'background-color', '#FFFFFF');
            setImp(el, 'background-image', 'none');
            setImp(el, 'border', '1px solid #E5E7EB');
            setImp(el, 'box-shadow', '0 6px 20px rgba(15,23,42,0.08), 0 1px 3px rgba(15,23,42,0.04)');

            // Reuse existing live BREAKING pill if present so we never show duplicates
            var existingBadge = null;
            var maybeBadges = el.querySelectorAll('span, strong, b, em, div');
            for (var mb = 0; mb < maybeBadges.length; mb++) {
              var cand = maybeBadges[mb];
              if (cand === el) continue;
              var ct = norm(cand.textContent).replace(/[^\w\s]/g, '').trim();
              if (ct === 'breaking' || ct === 'breaking news') {
                existingBadge = cand;
                break;
              }
            }
            var boltSvg = '<svg width="11" height="11" viewBox="0 0 24 24" fill="#FFFFFF" aria-hidden="true"><path d="M13 2L3 14h7l-1 8 10-12h-7l1-8z"/></svg>';
            if (existingBadge) {
              existingBadge.classList.add('bep-breaking-badge');
              existingBadge.setAttribute('data-bep-injected', '1');
              existingBadge.innerHTML = boltSvg + '<span>BREAKING</span>';
            } else if (!el.querySelector('.bep-breaking-badge')) {
              var badge = document.createElement('span');
              badge.className = 'bep-breaking-badge';
              badge.setAttribute('data-bep-injected', '1');
              badge.innerHTML = boltSvg + '<span>BREAKING</span>';
              el.insertBefore(badge, el.firstChild);
            }
            return true;
          }
          return false;
        }

        function hasNewBadge(el) {
          var nodes = el.querySelectorAll('span, small, sup, b, strong, em, div');
          for (var i = 0; i < nodes.length; i++) {
            if (nodes[i].getAttribute && nodes[i].getAttribute('data-bep-injected')) continue;
            if (/^new!?$/i.test(norm(nodes[i].textContent))) return true;
          }
          return /\bnew$/i.test(norm(el.textContent));
        }

        function extractCleanCourseTitle(el) {
          var clone = el.cloneNode(true);
          var injected = clone.querySelectorAll('[data-bep-injected="1"], svg, img, style, script');
          for (var i = 0; i < injected.length; i++) {
            if (injected[i].parentNode) injected[i].parentNode.removeChild(injected[i]);
          }
          var badges = clone.querySelectorAll('span, small, sup, b, strong, em');
          for (var j = 0; j < badges.length; j++) {
            if (/^new!?$/i.test(norm(badges[j].textContent))) {
              if (badges[j].parentNode) badges[j].parentNode.removeChild(badges[j]);
            }
          }
          return (clone.textContent || '').replace(/[\u200B-\u200D\uFEFF]/g, '').replace(/\s+/g, ' ').trim();
        }

        // Authoritative entitlement check from live DOM ONLY (never signup metadata, caches, or URLs)
        function isCourseTileOwned(cardEl) {
          if (!cardEl) return false;
          var attrs = ['data-owned', 'data-purchased', 'data-unlocked', 'data-entitled', 'data-enrolled'];
          for (var i = 0; i < attrs.length; i++) {
            if ((cardEl.getAttribute(attrs[i]) || '').toLowerCase() === 'true') return true;
          }
          if ((cardEl.getAttribute('data-access') || '').toLowerCase() === 'granted') return true;
          var cls = ' ' + (cardEl.className || '').toLowerCase() + ' ';
          if (/\b(owned|purchased|unlocked|enrolled)\b/.test(cls)) return true;

          var innerBadges = cardEl.querySelectorAll('span, small, div, badge, strong, b, em');
          for (var j = 0; j < innerBadges.length; j++) {
            var n = innerBadges[j];
            if (n.getAttribute && n.getAttribute('data-bep-injected')) continue;
            var nt = norm(n.textContent);
            if (nt.length <= 32 && /\b(purchased|enrolled|unlocked|owned|my\s*course|all[\s-]*pass|all[\s-]*access)\b/.test(nt)) {
              return true;
            }
          }
          return false;
        }

        function hasLegacyAllPassSignal() {
          if (document.querySelector('[data-bep-all-pass="true"], [data-all-pass="true"]')) return true;
          var headerOrWidget = document.querySelectorAll('#HTML2, header, [role="banner"], #bep-all-pass-banner');
          for (var i = 0; i < headerOrWidget.length; i++) {
            var nodes = headerOrWidget[i].querySelectorAll('span, div, p, small, badge');
            for (var j = 0; j < nodes.length; j++) {
              var n = nodes[j];
              if (n.getAttribute && n.getAttribute('data-bep-injected')) continue;
              var nt = norm(n.textContent);
              if (nt.length <= 48 && /\b(all[\s-]*pass\s*(active|unlocked|member)?|legacy\s*all[\s-]*pass)\b/.test(nt)) {
                return true;
              }
            }
          }
          return false;
        }

        function applyCardVisuals(cardEl, visualInfo, index) {
          if (!cardEl) return false;
          var cardId = (visualInfo && visualInfo.id) ? visualInfo.id : ('course_' + index);
          var showNew = hasNewBadge(cardEl) || !!cardEl.querySelector('.bep-new-badge');

          cardEl.classList.add('bep-course-card');
          if (showNew) {
            cardEl.classList.add('bep-course-card-new');
          } else {
            cardEl.classList.remove('bep-course-card-new');
          }
          cardEl.setAttribute('data-bep-course-card', '1');
          cardEl.setAttribute('data-bep-card-id', cardId);

          // Direct inline !important guarantees uniform clean white card styling across ALL 11 cards
          setImp(cardEl, 'position', 'relative');
          setImp(cardEl, 'display', 'flex');
          setImp(cardEl, 'flex-direction', 'column');
          setImp(cardEl, 'justify-content', 'center');
          setImp(cardEl, 'align-items', 'center');
          setImp(cardEl, 'min-height', '88px');
          setImp(cardEl, 'width', '100%');
          setImp(cardEl, 'min-width', '0');
          setImp(cardEl, 'padding', showNew ? '30px 14px 16px 14px' : '18px 14px');
          setImp(cardEl, 'margin', '0');
          setImp(cardEl, 'border-radius', '16px');
          setImp(cardEl, 'background', '#FFFFFF');
          setImp(cardEl, 'background-image', 'none');
          setImp(cardEl, 'background-color', '#FFFFFF');
          setImp(cardEl, 'border', '1px solid #E5E7EB');
          setImp(cardEl, 'box-shadow', '0 4px 14px rgba(15,23,42,0.07), 0 1px 2px rgba(15,23,42,0.04)');
          setImp(cardEl, 'text-decoration', 'none');
          setImp(cardEl, 'text-align', 'center');
          setImp(cardEl, 'color', '#1F2937');
          setImp(cardEl, 'font-size', '16px');
          setImp(cardEl, 'font-weight', '700');
          setImp(cardEl, 'line-height', '1.3');
          setImp(cardEl, 'box-sizing', 'border-box');
          setImp(cardEl, 'overflow', 'hidden');

          // Neutralize inner wrappers and center headings while keeping live access/price pills intact
          var innerEls = cardEl.querySelectorAll('div, span, p, h1, h2, h3, h4, strong, b');
          for (var z = 0; z < innerEls.length; z++) {
            var inner = innerEls[z];
            if (inner.getAttribute && (inner.getAttribute('data-bep-injected') || inner.getAttribute('data-bep-orig-new'))) continue;
            if (inner.classList && inner.classList.contains('bep-new-badge')) continue;
            var iTxt = norm(inner.textContent);
            var isStatusOrPricePill =
              /\b(purchased|unlocked|active|enrolled|owned|buy\s*now|open|free)\b/.test(iTxt) && iTxt.length <= 28;
            if (isStatusOrPricePill) continue;
            var iStyle = window.getComputedStyle ? window.getComputedStyle(inner) : null;
            var bg = (iStyle && iStyle.backgroundColor) ? iStyle.backgroundColor.replace(/\s+/g, '') : '';
            if (bg === 'rgb(255,255,255)' || bg === '#fff' || bg === '#ffffff' || bg === 'rgba(255,255,255,1)') {
              setImp(inner, 'background', 'transparent');
              setImp(inner, 'background-color', 'transparent');
              setImp(inner, 'box-shadow', 'none');
              setImp(inner, 'border', '0');
            }
            if (inner.tagName === 'H1' || inner.tagName === 'H2' || inner.tagName === 'H3' || inner.tagName === 'H4') {
              inner.classList.add('bep-card-title');
              setImp(inner, 'font-size', '15.5px');
              setImp(inner, 'font-weight', '700');
              setImp(inner, 'line-height', '1.3');
              setImp(inner, 'color', '#1F2937');
              setImp(inner, 'text-align', 'center');
              setImp(inner, 'white-space', 'normal');
              setImp(inner, 'margin', '0');
            }
          }

          // Remove any legacy injected icon/chevron rows so card stays minimal & clean
          var oldDecor = cardEl.querySelectorAll('.bep-card-top, .bep-card-bottom, .bep-card-icon-badge, .bep-card-chevron');
          for (var od = 0; od < oldDecor.length; od++) {
            if (oldDecor[od].parentNode) oldDecor[od].parentNode.removeChild(oldDecor[od]);
          }

          // Hide raw live "New" text node so we show exactly one crisp non-overlapping red pill
          var rawBadges = cardEl.querySelectorAll('span, small, sup, b, strong, em');
          for (var b = 0; b < rawBadges.length; b++) {
            var rb = rawBadges[b];
            if (!(rb.getAttribute && rb.getAttribute('data-bep-injected')) && /^new!?$/i.test(norm(rb.textContent))) {
              rb.setAttribute('data-bep-orig-new', '1');
              setImp(rb, 'display', 'none');
            }
          }

          var existingNew = cardEl.querySelector('.bep-new-badge');
          if (showNew && !existingNew) {
            var newPill = document.createElement('span');
            newPill.className = 'bep-new-badge';
            newPill.setAttribute('data-bep-injected', '1');
            newPill.textContent = 'New';
            setImp(newPill, 'position', 'absolute');
            setImp(newPill, 'top', '6px');
            setImp(newPill, 'right', '8px');
            cardEl.appendChild(newPill);
          } else if (!showNew && existingNew && existingNew.parentNode) {
            existingNew.parentNode.removeChild(existingNew);
          }
          return true;
        }

        function insertMockTestHeading(targetContainer, headingText) {
          if (!targetContainer || !targetContainer.parentNode) return;
          var desiredText = headingText || 'Mock Test Series';
          var existing = document.getElementById('bep-mock-test-heading');
          if (existing) {
            var spanTxt = existing.querySelector('.bep-heading-text');
            if (spanTxt && spanTxt.textContent !== desiredText) {
              spanTxt.textContent = desiredText;
            }
            return;
          }

          var heading = document.createElement('div');
          heading.id = 'bep-mock-test-heading';
          heading.setAttribute('data-bep-injected', '1');

          var bar = document.createElement('span');
          bar.className = 'bep-heading-accent';
          bar.setAttribute('aria-hidden', 'true');

          var txt = document.createElement('h2');
          txt.className = 'bep-heading-text';
          txt.textContent = desiredText;

          heading.appendChild(bar);
          heading.appendChild(txt);
          targetContainer.parentNode.insertBefore(heading, targetContainer);
        }

        function syncBrowseMoreButton(gridEl, shouldShow, browseAllActive) {
          var existing = document.getElementById('bep-browse-more-btn');
          if (!shouldShow) {
            if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
            return;
          }
          if (!gridEl || !gridEl.parentNode) return;
          var label = browseAllActive ? 'Show my courses only' : 'Browse other courses';
          if (existing) {
            if (existing.textContent !== label) existing.textContent = label;
            return;
          }
          var btn = document.createElement('button');
          btn.id = 'bep-browse-more-btn';
          btn.type = 'button';
          btn.setAttribute('data-bep-injected', '1');
          btn.textContent = label;
          btn.addEventListener('click', function(ev) {
            if (ev && ev.preventDefault) ev.preventDefault();
            window.__bepBrowseAll = !window.__bepBrowseAll;
            applyAll();
          });
          if (gridEl.nextSibling) {
            gridEl.parentNode.insertBefore(btn, gridEl.nextSibling);
          } else {
            gridEl.parentNode.appendChild(btn);
          }
        }

        function styleGridContainer(gridEl, headingText) {
          neutralizeHorizontalGutters(gridEl);
          gridEl.classList.add('bep-course-grid');
          gridEl.setAttribute('data-bep-course-grid', '1');
          setImp(gridEl, 'display', 'grid');
          setImp(gridEl, 'grid-template-columns', 'repeat(2, minmax(0, 1fr))');
          setImp(gridEl, 'gap', '12px');
          setImp(gridEl, 'padding', '2px 12px 18px 12px');
          setImp(gridEl, 'margin', '0');
          setImp(gridEl, 'width', '100%');
          setImp(gridEl, 'max-width', 'none');
          setImp(gridEl, 'box-sizing', 'border-box');
          setImp(gridEl, 'align-items', 'stretch');
          setImp(gridEl, 'background', 'transparent');
          setImp(gridEl, 'border', '0');
          setImp(gridEl, 'box-shadow', 'none');
          insertMockTestHeading(gridEl, headingText);
        }

        function enhanceHomeCourseGrid() {
          if (!isHome) {
            return {
              gridFound: false, eligible: 0, styled: 0, skippedHidden: 0, excludedSocial: 0,
              entitlementMode: 'all_courses', ownedCount: 0, browseAllActive: false
            };
          }

          // PRIORITY 1: Exact live structural selector `#HTML2 .grid > a`
          var exactGrid =
            document.querySelector('#HTML2 .grid') ||
            document.querySelector('#HTML2 [class*="grid-cols-2"]');

          if (exactGrid) {
            var eligible = 0;
            var styled = 0;
            var skippedHidden = 0;
            var excludedSocial = 0;
            var candidateTiles = [];

            var directKids = exactGrid.children || [];
            for (var i = 0; i < directKids.length; i++) {
              var kid = directKids[i];
              if (!kid || kid.tagName !== 'A') continue;

              // Exclude only actual social/non-course auxiliary links
              if (isSocialOrAuxLink(kid)) {
                excludedSocial++;
                continue;
              }

              // Strictly preserve auth/site hidden state — ignore only OUR own previous unowned hiding
              var hiddenByUs = kid.getAttribute('data-bep-unowned-hidden') === '1';
              if (!hiddenByUs && !isElementDisplayed(kid)) {
                skippedHidden++;
                continue;
              }

              candidateTiles.push({ el: kid, owned: isCourseTileOwned(kid) });
            }

            var ownedCount = 0;
            for (var c = 0; c < candidateTiles.length; c++) {
              if (candidateTiles[c].owned) ownedCount++;
            }
            var allPass = hasLegacyAllPassSignal();
            var entitlementMode = 'all_courses';
            if (allPass || (candidateTiles.length >= 11 && ownedCount >= candidateTiles.length)) {
              entitlementMode = 'legacy_all_pass';
            } else if (ownedCount > 0) {
              entitlementMode = 'purchased_only';
            }

            var browseAllActive = window.__bepBrowseAll === true;
            var filterUnowned = entitlementMode === 'purchased_only' && !browseAllActive;
            var headingLabel = filterUnowned ? 'My Purchased Courses' : 'Mock Test Series';

            styleGridContainer(exactGrid, headingLabel);

            for (var t = 0; t < candidateTiles.length; t++) {
              var entry = candidateTiles[t];
              var tileEl = entry.el;
              if (filterUnowned && !entry.owned) {
                tileEl.setAttribute('data-bep-unowned-hidden', '1');
                setImp(tileEl, 'display', 'none');
                continue;
              }
              if (tileEl.getAttribute('data-bep-unowned-hidden') === '1') {
                tileEl.removeAttribute('data-bep-unowned-hidden');
                remProp(tileEl, 'display');
              }
              var visual = classifyForVisuals(extractCleanCourseTitle(tileEl), tileEl.getAttribute('href') || '');
              if (applyCardVisuals(tileEl, visual, eligible)) {
                styled++;
              }
              eligible++;
            }

            syncBrowseMoreButton(exactGrid, entitlementMode === 'purchased_only', browseAllActive);

            // Collapse empty <br>/spacer nodes directly preceding the heading
            var headingEl = document.getElementById('bep-mock-test-heading');
            if (headingEl && headingEl.previousElementSibling) {
              var prev = headingEl.previousElementSibling;
              for (var sp = 0; sp < 3 && prev; sp++) {
                if (
                  (prev.tagName === 'BR' || (norm(prev.textContent).length === 0 && !prev.querySelector('img, svg, input, a, button'))) &&
                  !prev.classList.contains('bep-breaking-strip')
                ) {
                  prev.classList.add('bep-empty-spacer');
                } else {
                  break;
                }
                prev = prev.previousElementSibling;
              }
            }

            return {
              gridFound: true,
              eligible: eligible,
              styled: styled,
              skippedHidden: skippedHidden,
              excludedSocial: excludedSocial,
              entitlementMode: entitlementMode,
              ownedCount: ownedCount,
              browseAllActive: browseAllActive
            };
          }

          // FALLBACK (only when #HTML2 .grid is absent): scan interactive links conservatively
          var allLinks = document.querySelectorAll('a[href]');
          var fbEligible = 0;
          var fbStyled = 0;
          for (var j = 0; j < allLinks.length; j++) {
            var a = allLinks[j];
            if (a.closest('[data-bep-hide="header"], [data-bep-hide="clutter"], [data-bep-hide="social"], .bep-breaking-strip, [data-bep-auth-overlay="1"]')) continue;
            if (isSocialOrAuxLink(a) || !isElementDisplayed(a)) continue;
            var txt = extractCleanCourseTitle(a);
            if (countCourseMatches(txt) !== 1) continue;
            var cls = classifyForVisuals(txt, a.getAttribute('href') || '');
            if (applyCardVisuals(a, cls, fbEligible)) fbStyled++;
            fbEligible++;
          }
          return {
            gridFound: false,
            eligible: fbEligible,
            styled: fbStyled,
            skippedHidden: 0,
            excludedSocial: 0,
            entitlementMode: 'all_courses',
            ownedCount: 0,
            browseAllActive: false
          };
        }

        // Course listing page: authoritative Mock Test 1 Free / Mock Test 2+ Locked visual badges
        function enhanceCourseTestList() {
          if (isHome || isProtected) {
            return { firstTestServerLocked: false };
          }
          var firstTestServerLocked = false;
          var candidates = document.querySelectorAll(
            'a, button, li, [role="button"], .test-card, .mock-test-item, [class*="test-item" i], [class*="mock-test" i]'
          );
          var matched = [];
          for (var i = 0; i < candidates.length; i++) {
            var el = candidates[i];
            if (el.closest('[data-bep-hide="header"], [data-bep-hide="clutter"], [data-bep-auth-overlay="1"]')) continue;
            var txt = norm(el.textContent);
            if (txt.length < 4 || txt.length > 180) continue;
            var m = txt.match(/\bmock\s*test\s*#?\s*(\d+)\b/i) || txt.match(/\btest\s*#?\s*(\d+)\b/i);
            if (!m) continue;
            matched.push({ el: el, num: parseInt(m[1], 10), txt: txt });
          }

          // Keep innermost element for nested matches so badges don't duplicate on li + a
          for (var j = 0; j < matched.length; j++) {
            var item = matched[j];
            var hasNestedMatch = false;
            for (var k = 0; k < matched.length; k++) {
              if (k !== j && item.el.contains(matched[k].el)) {
                hasNestedMatch = true;
                break;
              }
            }
            if (hasNestedMatch) continue;

            var el = item.el;
            var cls = (el.className || '').toLowerCase();
            var hasFreeAttr = el.getAttribute('data-free') === 'true' || el.getAttribute('data-locked') === 'false' || el.getAttribute('data-paid') === 'false';
            var hasLockAttr = el.getAttribute('data-locked') === 'true' || el.getAttribute('data-paid') === 'true';
            var hasFreeText = /\bfree\b/.test(cls) || /\bfree(\s+(mock\s*)?test)?\b/.test(item.txt);
            var hasLockText = /\b(locked|paid|premium|unlock|buy)\b/.test(cls) ||
              /\b(locked|unlock|₹\s*199|rs\.?\s*199|inr\s*199|buy\s*now|paid)\b/.test(item.txt) ||
              !!el.querySelector('[class*="lock" i], [data-icon="lock"]');

            var isAuthLocked = hasLockAttr || (!hasFreeAttr && hasLockText);
            var isAuthFree = (hasFreeAttr || hasFreeText) && !isAuthLocked;

            if (item.num === 1 && isAuthLocked) {
              firstTestServerLocked = true;
            }

            if (el.querySelector('[data-bep-test-badge="1"]')) continue;

            if (isAuthFree || isAuthLocked) {
              el.classList.add('bep-test-card');
              neutralizeHorizontalGutters(el);
            }
            if (isAuthFree) {
              var freeBadge = document.createElement('span');
              freeBadge.className = 'bep-test-free-badge';
              freeBadge.setAttribute('data-bep-injected', '1');
              freeBadge.setAttribute('data-bep-test-badge', '1');
              freeBadge.textContent = 'Free';
              el.appendChild(freeBadge);
            } else if (isAuthLocked) {
              var lockBadge = document.createElement('span');
              lockBadge.className = 'bep-test-locked-badge';
              lockBadge.setAttribute('data-bep-injected', '1');
              lockBadge.setAttribute('data-bep-test-badge', '1');
              lockBadge.textContent = item.num === 1 ? 'Locked • ₹199' : 'Locked';
              el.appendChild(lockBadge);
            }
          }

          return { firstTestServerLocked: firstTestServerLocked };
        }

        function isRazorpayVisible() {
          var rzp = document.querySelectorAll('iframe[src*="razorpay"], .razorpay-container, [id*="razorpay-checkout"]');
          for (var i = 0; i < rzp.length; i++) {
            if (isElementDisplayed(rzp[i])) return true;
          }
          return false;
        }

        function restoreHiddenOrigAuthNodes(container) {
          if (!container) return;
          var hidden = container.querySelectorAll('[data-bep-orig-form-hidden="1"]');
          for (var i = 0; i < hidden.length; i++) {
            hidden[i].removeAttribute('data-bep-orig-form-hidden');
          }
        }

        function removeCustomAuthHelpers() {
          var ids = ['bep-app-signup-panel', 'bep-switch-to-signup-btn', 'bep-back-to-signup-btn'];
          for (var i = 0; i < ids.length; i++) {
            var node = document.getElementById(ids[i]);
            if (node && node.parentNode) node.parentNode.removeChild(node);
          }
        }

        function isAccountProfileModalOpen(dialogEl) {
          if (!dialogEl) return false;
          var profileEl = dialogEl.querySelector ? dialogEl.querySelector('#bep-profile') : null;
          var logoutEl = dialogEl.querySelector ? dialogEl.querySelector('#bep-logout') : null;
          var formEl = dialogEl.querySelector ? dialogEl.querySelector('#bep-form') : null;
          var hasVisibleProfile = !!profileEl && isElementDisplayed(profileEl);
          var hasVisibleLogout = !!logoutEl && isElementDisplayed(logoutEl);
          var hasVisibleForm = !!formEl && isElementDisplayed(formEl);
          if (hasVisibleProfile && hasVisibleLogout && !hasVisibleForm) return true;
          var txt = norm(dialogEl.textContent);
          var hasVisiblePwd = false;
          var pwds = dialogEl.querySelectorAll ? dialogEl.querySelectorAll('input[type="password"]') : [];
          for (var p = 0; p < pwds.length; p++) {
            if (isElementDisplayed(pwds[p])) hasVisiblePwd = true;
          }
          return !hasVisiblePwd && /my\s*account/.test(txt) && /(logout|log\s*out|sign\s*out)/.test(txt);
        }

        function closeLiveAuthDialog(dialogEl) {
          if (!dialogEl) return;
          try {
            if (typeof dialogEl.close === 'function' && (dialogEl.open || (dialogEl.hasAttribute && dialogEl.hasAttribute('open')))) {
              dialogEl.close();
            }
          } catch (e) {}
          try {
            if (dialogEl.removeAttribute) dialogEl.removeAttribute('open');
          } catch (e) {}
        }

        function readVerifiedStoredSession() {
          try {
            if (!window.localStorage || typeof window.localStorage.getItem !== 'function') {
              return { hasStorage: false, valid: false, expired: false, userId: '' };
            }
            var raw = window.localStorage.getItem(SUPABASE_STORAGE_KEY);
            if (!raw) {
              return { hasStorage: true, valid: false, expired: false, userId: '' };
            }
            var parsed = JSON.parse(raw);
            var sess = (parsed && parsed.currentSession) ? parsed.currentSession : parsed;
            var accessToken = sess && typeof sess.access_token === 'string' ? sess.access_token.trim() : '';
            var refreshToken = sess && typeof sess.refresh_token === 'string' ? sess.refresh_token.trim() : '';
            var user = sess && sess.user && typeof sess.user === 'object' ? sess.user : null;
            var userId = user && typeof user.id === 'string' ? user.id.trim() : '';
            if (!accessToken || !userId) {
              return { hasStorage: true, valid: false, expired: false, userId: '' };
            }
            var expiresAt = Number(sess.expires_at);
            var nowSec = Math.floor(Date.now() / 1000);
            var isExpired = !isNaN(expiresAt) && expiresAt > 0 && expiresAt <= nowSec;
            if (isExpired && !refreshToken) {
              return { hasStorage: true, valid: false, expired: true, userId: '' };
            }
            return {
              hasStorage: true,
              valid: true,
              expired: isExpired,
              needsRefresh: isExpired && !!refreshToken,
              userId: userId
            };
          } catch (e) {
            return { hasStorage: false, valid: false, expired: false, userId: '' };
          }
        }

        function wireLogoutWatcher() {
          var logoutBtn = document.getElementById('bep-logout');
          if (logoutBtn && logoutBtn.getAttribute('data-bep-logout-wired') !== '1' && logoutBtn.addEventListener) {
            logoutBtn.setAttribute('data-bep-logout-wired', '1');
            logoutBtn.addEventListener('click', function() {
              window.__bepLogoutPending = true;
              window.__bepPendingSignup = false;
              window.__bepAuthRedirectTriggered = false;
              window.__bepPreferredAuthView = 'signup';
            });
          }
        }

        function resolveAuthoritativeAuthState() {
          var domSession = root.getAttribute('data-bep-session') || 'unknown';
          var stored = readVerifiedStoredSession();
          var prevState = window.__bepLastAuthState || 'loading';
          var state = 'loading';
          var sessionVerified = false;

          if (window.__bepLogoutPending && stored.valid) {
            state = 'loading';
          } else if (stored.valid) {
            window.__bepLogoutPending = false;
            window.__bepPendingSignup = false;
            state = 'signed_in';
            sessionVerified = true;
          } else if (window.__bepLogoutPending) {
            window.__bepLogoutPending = false;
            state = 'signed_out';
          } else if (!stored.hasStorage) {
            // Only fall back to DOM session indicator when WebView localStorage is inaccessible
            state = domSession === 'signed_in' ? 'signed_in' : (domSession === 'signed_out' ? 'signed_out' : 'loading');
          } else if (domSession === 'unknown') {
            // No stored session and header auth controls haven't hydrated yet -> stay in loading
            state = 'loading';
          } else {
            // Valid localStorage accessible and NO valid Supabase session with user -> ALWAYS signed_out (never trust stale DOM label alone)
            state = 'signed_out';
          }

          var transitionedToSignedIn = (prevState !== 'signed_in' && state === 'signed_in');
          window.__bepLastAuthState = state;
          root.setAttribute('data-bep-auth-state', state);
          if (state === 'signed_in') {
            root.setAttribute('data-bep-session', 'signed_in');
          } else if (state === 'signed_out') {
            root.setAttribute('data-bep-session', 'signed_out');
          }
          return {
            authState: state,
            sessionVerified: sessionVerified,
            transitionedToSignedIn: transitionedToSignedIn
          };
        }

        function cleanupAuthTakeover(opts) {
          var closeDialogs = !!(opts && opts.closeStaleAuthDialogs);
          var clearPrefs = !!(opts && opts.clearAuthPrefs);
          root.removeAttribute('data-bep-auth-active');
          root.removeAttribute('data-bep-auth-mode');
          var prevCards = document.querySelectorAll('[data-bep-auth-card="1"]');
          for (var j = 0; j < prevCards.length; j++) {
            restoreHiddenOrigAuthNodes(prevCards[j]);
            prevCards[j].removeAttribute('data-bep-auth-card');
          }
          var prevOverlay = document.querySelectorAll('[data-bep-auth-overlay="1"]');
          for (var i = 0; i < prevOverlay.length; i++) {
            restoreHiddenOrigAuthNodes(prevOverlay[i]);
            prevOverlay[i].removeAttribute('data-bep-auth-overlay');
          }
          removeCustomAuthHelpers();
          var hero = document.getElementById('bep-auth-hero');
          if (hero && hero.parentNode) hero.parentNode.removeChild(hero);
          if (document.body && document.body.getAttribute('data-bep-locked-scroll') === '1') {
            document.body.style.overflow = '';
            document.body.removeAttribute('data-bep-locked-scroll');
          }
          if (clearPrefs) {
            window.__bepPreferredAuthView = '';
            window.__bepPendingSignup = false;
          }
          if (closeDialogs) {
            var liveDialog = document.getElementById('bep-account');
            if (liveDialog && !isAccountProfileModalOpen(liveDialog)) {
              closeLiveAuthDialog(liveDialog);
            }
          }
        }

        function loadAppSupabaseClient() {
          if (
            window.__bepAppSupabaseClient &&
            window.__bepAppSupabaseClient.auth &&
            typeof window.__bepAppSupabaseClient.auth.signUp === 'function'
          ) {
            return Promise.resolve(window.__bepAppSupabaseClient);
          }
          if (window.__bepAppSupabaseClientPromise) {
            return window.__bepAppSupabaseClientPromise;
          }
          var loader = (typeof window.__bepSupabaseLoader === 'function')
            ? function() { return Promise.resolve(window.__bepSupabaseLoader(SUPABASE_SDK_URL)); }
            : function() {
                var dynImport = new Function('u', 'return import(u);');
                return dynImport(SUPABASE_SDK_URL);
              };
          var p = Promise.resolve().then(loader).then(function(mod) {
            var createFn = (mod && typeof mod.createClient === 'function') ? mod.createClient : null;
            if (!createFn) return null;
            var client = createFn(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY);
            if (client && client.auth && typeof client.auth.signUp === 'function') {
              window.__bepAppSupabaseClient = client;
              return client;
            }
            return null;
          }).catch(function() {
            window.__bepAppSupabaseClientPromise = null;
            return null;
          });
          window.__bepAppSupabaseClientPromise = p;
          return p;
        }

        function persistSupabaseSession(session, user) {
          if (!window.localStorage || typeof window.localStorage.setItem !== 'function') return false;
          if (!session || !session.access_token || !session.refresh_token || !user) return false;
          var expiresIn = Number(session.expires_in) || 3600;
          var nowSec = Math.floor(Date.now() / 1000);
          var expiresAt = Number(session.expires_at) || (nowSec + expiresIn);
          var payload = {
            access_token: session.access_token,
            token_type: session.token_type || 'bearer',
            expires_in: expiresIn,
            expires_at: expiresAt,
            refresh_token: session.refresh_token,
            user: user
          };
          try {
            window.localStorage.setItem(SUPABASE_STORAGE_KEY, JSON.stringify(payload));
            return true;
          } catch (e) {
            return false;
          }
        }

        function setSignupMessage(msgEl, text, state) {
          if (!msgEl) return;
          msgEl.textContent = text || '';
          if (!text) {
            msgEl.removeAttribute('data-state');
          } else {
            msgEl.setAttribute('data-state', state || 'error');
          }
        }

        function formatSignupError(err) {
          if (!err) return 'Could not create account. Please try again.';
          var rawMsg = '';
          var code = '';
          if (typeof err === 'string') {
            rawMsg = err;
          } else {
            rawMsg = err.msg || err.error_description || err.message || err.error || '';
            code = String(err.error_code || err.code || '').toLowerCase();
          }
          var low = String(rawMsg).toLowerCase();
          if (code === 'user_already_exists' || low.indexOf('already registered') !== -1 || low.indexOf('already exists') !== -1) {
            return 'This email is already registered. Please tap "Already registered? Log in".';
          }
          if (code === 'over_email_send_rate_limit' || low.indexOf('rate limit') !== -1) {
            return 'Too many signup attempts. Please wait a minute and try again.';
          }
          return String(rawMsg || 'Could not create account. Please try again.');
        }

        function isDuplicateIdentityResult(user, session) {
          return !session && user && Array.isArray(user.identities) && user.identities.length === 0;
        }

        function buildCourselessSignupPanel() {
          var existing = document.getElementById('bep-app-signup-panel');
          if (existing) return existing;

          var panel = document.createElement('div');
          panel.id = 'bep-app-signup-panel';
          panel.setAttribute('data-bep-injected', '1');

          var heading = document.createElement('h2');
          heading.textContent = 'Create Account';
          panel.appendChild(heading);

          var form = document.createElement('form');
          form.id = 'bep-su-form';
          form.setAttribute('novalidate', 'novalidate');

          var lblName = document.createElement('label');
          lblName.setAttribute('for', 'bep-su-name');
          lblName.textContent = 'User name';
          var inpName = document.createElement('input');
          inpName.id = 'bep-su-name';
          inpName.type = 'text';
          inpName.setAttribute('type', 'text');
          inpName.setAttribute('name', 'user_name');
          inpName.setAttribute('autocomplete', 'name');
          inpName.setAttribute('placeholder', 'Enter your full name');
          inpName.setAttribute('required', 'required');

          var lblEmail = document.createElement('label');
          lblEmail.setAttribute('for', 'bep-su-email');
          lblEmail.textContent = 'Email';
          var inpEmail = document.createElement('input');
          inpEmail.id = 'bep-su-email';
          inpEmail.type = 'email';
          inpEmail.setAttribute('type', 'email');
          inpEmail.setAttribute('name', 'email');
          inpEmail.setAttribute('autocomplete', 'email');
          inpEmail.setAttribute('placeholder', 'you@example.com');
          inpEmail.setAttribute('required', 'required');

          var lblPwd = document.createElement('label');
          lblPwd.setAttribute('for', 'bep-su-password');
          lblPwd.textContent = 'Password';
          var inpPwd = document.createElement('input');
          inpPwd.id = 'bep-su-password';
          inpPwd.type = 'password';
          inpPwd.setAttribute('type', 'password');
          inpPwd.setAttribute('name', 'password');
          inpPwd.setAttribute('autocomplete', 'new-password');
          inpPwd.setAttribute('placeholder', 'At least 6 characters');
          inpPwd.setAttribute('minlength', '6');
          inpPwd.setAttribute('required', 'required');

          var msgEl = document.createElement('div');
          msgEl.id = 'bep-su-msg';
          msgEl.setAttribute('role', 'alert');

          var submitBtn = document.createElement('button');
          submitBtn.id = 'bep-su-submit';
          submitBtn.type = 'submit';
          submitBtn.className = 'bep-auth-primary-btn';
          submitBtn.textContent = 'Sign up';

          form.appendChild(lblName);
          form.appendChild(inpName);
          form.appendChild(lblEmail);
          form.appendChild(inpEmail);
          form.appendChild(lblPwd);
          form.appendChild(inpPwd);
          form.appendChild(msgEl);
          form.appendChild(submitBtn);

          var switchBtn = document.createElement('button');
          switchBtn.id = 'bep-switch-to-login-btn';
          switchBtn.type = 'button';
          switchBtn.className = 'bep-auth-link-btn';
          switchBtn.textContent = 'Already registered? Log in';
          switchBtn.addEventListener('click', function(ev) {
            if (ev && ev.preventDefault) ev.preventDefault();
            window.__bepPreferredAuthView = 'login';
            applyAll();
          });

          var isSubmitting = false;

          form.addEventListener('submit', function(ev) {
            if (ev && ev.preventDefault) ev.preventDefault();
            if (ev && ev.stopPropagation) ev.stopPropagation();
            if (isSubmitting) return;

            var name = (inpName.value || '').trim();
            var email = (inpEmail.value || '').trim();
            var password = inpPwd.value || '';

            if (!name) {
              setSignupMessage(msgEl, 'Please enter your user name.', 'error');
              return;
            }
            if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) {
              setSignupMessage(msgEl, 'Please enter a valid email address.', 'error');
              return;
            }
            if (password.length < 6) {
              setSignupMessage(msgEl, 'Password must be at least 6 characters.', 'error');
              return;
            }

            isSubmitting = true;
            window.__bepPendingSignup = true;
            submitBtn.disabled = true;
            submitBtn.textContent = 'Creating account...';
            setSignupMessage(msgEl, '', '');

            function done(errText, okText, shouldReloadHome) {
              isSubmitting = false;
              window.__bepPendingSignup = false;
              submitBtn.disabled = false;
              submitBtn.textContent = 'Sign up';
              if (errText) {
                setSignupMessage(msgEl, errText, 'error');
                return;
              }
              if (okText) {
                setSignupMessage(msgEl, okText, 'success');
              }
              if (shouldReloadHome) {
                // Confirm authoritative session exists before completing auth transition
                var confirmed = readVerifiedStoredSession();
                if (!confirmed.valid) {
                  setSignupMessage(msgEl, 'Account created, but your session could not be verified. Please tap "Already registered? Log in".', 'error');
                  return;
                }
                window.__bepLastAuthState = 'signed_in';
                window.__bepLogoutPending = false;
                root.setAttribute('data-bep-auth-state', 'signed_in');
                root.setAttribute('data-bep-session', 'signed_in');
                cleanupAuthTakeover({ closeStaleAuthDialogs: true, clearAuthPrefs: true });
                if (!window.__bepAuthRedirectTriggered) {
                  window.__bepAuthRedirectTriggered = true;
                  var curHref = (window.location && window.location.href) || '';
                  if (curHref === SITE_REDIRECT_URL && window.location && typeof window.location.reload === 'function') {
                    window.location.reload();
                  } else if (window.location) {
                    window.location.href = SITE_REDIRECT_URL;
                  }
                }
              }
            }

            function runRestFallback() {
              if (typeof fetch !== 'function') {
                done('Unable to reach the signup service right now. Please try again.', '', false);
                return;
              }
              var endpoint = SUPABASE_URL + '/auth/v1/signup?redirect_to=' + encodeURIComponent(SITE_REDIRECT_URL);
              fetch(endpoint, {
                method: 'POST',
                headers: {
                  'Content-Type': 'application/json',
                  'apikey': SUPABASE_PUBLISHABLE_KEY,
                  'Authorization': 'Bearer ' + SUPABASE_PUBLISHABLE_KEY
                },
                body: JSON.stringify({
                  email: email,
                  password: password,
                  data: { username: name }
                })
              }).then(function(res) {
                var parse = (typeof res.text === 'function')
                  ? res.text().then(function(raw) {
                      try { return raw ? JSON.parse(raw) : {}; } catch (e) { return {}; }
                    })
                  : res.json();
                return parse.then(function(body) { return { ok: res.ok, body: body }; });
              }).then(function(out) {
                var body = out.body || {};
                if (!out.ok || body.error || body.error_code) {
                  done(formatSignupError(body), '', false);
                  return;
                }
                var sessionObj = (body.session && body.session.access_token)
                  ? body.session
                  : ((body.access_token && body.refresh_token) ? body : null);
                var userObj = (sessionObj && sessionObj.user) || body.user || (body.id ? body : null);

                if (sessionObj && sessionObj.access_token && sessionObj.refresh_token && userObj) {
                  var saved = persistSupabaseSession(sessionObj, userObj);
                  if (saved) {
                    done('', 'Account created! Loading courses...', true);
                  } else {
                    done('Account created, but your session could not be saved. Please tap "Already registered? Log in".', '', false);
                  }
                } else if (isDuplicateIdentityResult(userObj, sessionObj)) {
                  done('This email may already be registered. Please tap "Already registered? Log in", or check your email for a confirmation link.', '', false);
                } else if (userObj) {
                  done('', 'Account created! Check your email to confirm your account, then tap "Already registered? Log in".', false);
                } else {
                  done('Could not confirm signup response. Please try again.', '', false);
                }
              }, function(err) {
                done(formatSignupError(err && err.message ? err.message : 'Network error. Please try again.'), '', false);
              });
            }

            loadAppSupabaseClient().then(function(client) {
              if (!client) {
                runRestFallback();
                return;
              }
              return Promise.resolve(
                client.auth.signUp({
                  email: email,
                  password: password,
                  options: {
                    emailRedirectTo: SITE_REDIRECT_URL,
                    data: { username: name }
                  }
                })
              ).then(function(resp) {
                var err = resp && resp.error;
                var data = (resp && resp.data) || resp || {};
                if (err) {
                  done(formatSignupError(err), '', false);
                  return;
                }
                var sessionObj = data.session || null;
                var userObj = data.user || (sessionObj && sessionObj.user) || null;
                if (sessionObj && sessionObj.access_token && sessionObj.refresh_token) {
                  var persistPromise = (typeof client.auth.setSession === 'function')
                    ? Promise.resolve(client.auth.setSession({
                        access_token: sessionObj.access_token,
                        refresh_token: sessionObj.refresh_token
                      }))
                    : Promise.resolve({ error: null });
                  return persistPromise.then(function(setRes) {
                    if (setRes && setRes.error) {
                      done(formatSignupError(setRes.error), '', false);
                      return;
                    }
                    // Ensure exact shared storage key holds valid session + user (in case SDK adapter deferred write)
                    if (!readVerifiedStoredSession().valid && userObj) {
                      persistSupabaseSession(sessionObj, userObj);
                    }
                    done('', 'Account created! Loading courses...', true);
                  });
                }
                if (isDuplicateIdentityResult(userObj, sessionObj)) {
                  done('This email may already be registered. Please tap "Already registered? Log in", or check your email for a confirmation link.', '', false);
                } else if (userObj) {
                  done('', 'Account created! Check your email to confirm your account, then tap "Already registered? Log in".', false);
                } else {
                  done('Could not confirm signup response. Please try again.', '', false);
                }
              }, function(err) {
                done(formatSignupError(err && err.message ? err.message : 'Could not create account. Please try again.'), '', false);
              });
            }, function() {
              runRestFallback();
            });
          });

          panel.appendChild(form);
          panel.appendChild(switchBtn);
          return panel;
        }

        function ensureSwitchToSignupButton(container, id, text) {
          if (document.getElementById(id)) return;
          var btn = document.createElement('button');
          btn.id = id;
          btn.type = 'button';
          btn.className = 'bep-auth-link-btn';
          btn.setAttribute('data-bep-injected', '1');
          btn.textContent = text;
          btn.addEventListener('click', function(ev) {
            if (ev && ev.preventDefault) ev.preventDefault();
            window.__bepPreferredAuthView = 'signup';
            applyAll();
          });
          container.appendChild(btn);
        }

        function applyFullScreenAuthTakeover(authStateInfo) {
          var rzpActive = isRazorpayVisible();
          if (rzpActive) {
            cleanupAuthTakeover({ closeStaleAuthDialogs: false, clearAuthPrefs: false });
            return { open: false, mode: 'none', razorpayActive: true };
          }

          var curAuthState = (authStateInfo && authStateInfo.authState) || 'loading';

          // STRICT STATE MACHINE GUARD:
          // Never open, keep open, or re-inject signup/login UI when authenticated (or while hydrating).
          if (curAuthState === 'signed_in') {
            cleanupAuthTakeover({ closeStaleAuthDialogs: true, clearAuthPrefs: true });
            return { open: false, mode: 'none', razorpayActive: false };
          }
          if (curAuthState === 'loading') {
            return { open: false, mode: 'none', razorpayActive: false };
          }

          // Default signed-out view is always SIGN UP first
          if (!window.__bepPreferredAuthView) {
            window.__bepPreferredAuthView = 'signup';
          }

          // Locate visible email or password input belonging to an unauthenticated auth modal
          // (Also keep tracking an open dialog whose original form was hidden solely by our own signup takeover)
          var inputs = document.querySelectorAll('input[type="email"], input[type="password"], input[name*="email" i], input[placeholder*="email" i]');
          var authInput = null;
          for (var i = 0; i < inputs.length; i++) {
            var inp = inputs[i];
            var hiddenAncestor = inp.closest ? inp.closest('[data-bep-orig-form-hidden="1"]') : null;
            var insideOpenOwnDialog = !!(hiddenAncestor && inp.closest && inp.closest('dialog[open], #bep-account[open]'));
            if (!isElementDisplayed(inp) && !insideOpenOwnDialog) continue;
            var check = inp.parentElement;
            var insideModal = false;
            while (check && check !== document.body && check !== document.documentElement) {
              var st = window.getComputedStyle ? window.getComputedStyle(check) : null;
              var clsId = ((check.className || '') + ' ' + (check.id || '')).toLowerCase();
              if (
                check.tagName === 'DIALOG' ||
                check.id === 'bep-account' ||
                check.getAttribute('role') === 'dialog' ||
                check.getAttribute('aria-modal') === 'true' ||
                (st && st.position === 'fixed') ||
                /modal|overlay|popup|auth|login/.test(clsId)
              ) {
                insideModal = true;
                break;
              }
              check = check.parentElement;
            }
            if (insideModal && check) {
              var modalTxt = norm(check.textContent);
              var hasPwd = !!check.querySelector('input[type="password"]');
              var isProfileOnly = !hasPwd && /my\s*account/.test(modalTxt) && /(logout|log\s*out|sign\s*out)/.test(modalTxt);
              if (!isProfileOnly && /(login|log\s*in|sign\s*up|sign\s*in|create\s*account|reset\s*password|forgot\s*password)/.test(modalTxt)) {
                authInput = inp;
                break;
              }
            }
          }

          if (!authInput) {
            cleanupAuthTakeover();
            return { open: false, mode: 'none', razorpayActive: false };
          }

          // Prefer <dialog id="bep-account"> when present so sibling headings/buttons are cleanly managed
          var liveDialog = authInput.closest ? authInput.closest('dialog, #bep-account') : null;
          var overlay = null;
          var card = null;
          if (liveDialog) {
            overlay = liveDialog;
            card = liveDialog.querySelector('#bep-form') || liveDialog;
          } else {
            var cur = authInput.parentElement;
            while (cur && cur !== document.body && cur !== document.documentElement) {
              var curStyle = window.getComputedStyle ? window.getComputedStyle(cur) : null;
              var curClsId = ((cur.className || '') + ' ' + (cur.id || '')).toLowerCase();
              var isFixedOrBackdrop = (curStyle && curStyle.position === 'fixed') || /overlay|backdrop|modal-bg|modal-wrap/.test(curClsId);
              var isDialogCard = cur.getAttribute('role') === 'dialog' || cur.getAttribute('aria-modal') === 'true' || /modal-content|modal-card|auth-card|auth-box|dialog|popup-box|rounded/.test(curClsId);

              if (!card && (isDialogCard || cur.tagName === 'FORM')) {
                card = cur;
              }
              if (isFixedOrBackdrop) {
                overlay = cur;
              }
              cur = cur.parentElement;
            }
            if (!overlay) overlay = card || authInput.parentElement;
            if (!card || card === overlay) {
              for (var ch = 0; ch < overlay.children.length; ch++) {
                var kid = overlay.children[ch];
                if (kid.id === 'bep-auth-hero' || kid.id === 'bep-app-signup-panel') continue;
                if (kid.contains(authInput)) {
                  card = kid;
                  break;
                }
              }
            }
            if (!card) card = overlay;
          }

          // Clear stale markers if modal changed
          if (root.getAttribute('data-bep-auth-active') === '1') {
            var oldOv = document.querySelector('[data-bep-auth-overlay="1"]');
            if (oldOv && oldOv !== overlay) {
              restoreHiddenOrigAuthNodes(oldOv);
              oldOv.removeAttribute('data-bep-auth-overlay');
            }
            var oldCd = document.querySelector('[data-bep-auth-card="1"]');
            if (oldCd && oldCd !== card) {
              restoreHiddenOrigAuthNodes(oldCd);
              oldCd.removeAttribute('data-bep-auth-card');
            }
          }

          overlay.setAttribute('data-bep-auth-overlay', '1');
          root.setAttribute('data-bep-auth-active', '1');

          if (document.body) {
            document.body.style.overflow = 'hidden';
            document.body.setAttribute('data-bep-locked-scroll', '1');
          }

          // Inspect non-injected content inside overlay (so sibling headings/controls are included)
          var origResetCheckTxt = '';
          var origHeadingTxt = '';
          var origSubmitTxt = '';
          var origHasSelect = false;
          var origHasName = false;
          var origHasLivePwdElement = false;
          var origNodes = liveDialog ? overlay.children : card.children;
          for (var c = 0; c < origNodes.length; c++) {
            var childNode = origNodes[c];
            if (
              childNode.id === 'bep-app-signup-panel' ||
              childNode.id === 'bep-auth-hero' ||
              childNode.getAttribute('data-bep-injected') === '1'
            ) continue;
            // Exclude secondary #bep-reset link button text so its constant presence on Login/Signup never triggers reset mode
            if (childNode.id !== 'bep-reset' && childNode.id !== 'bep-switch') {
              origResetCheckTxt += ' ' + norm(childNode.textContent);
            }
            if (!origHeadingTxt && /^H[1-3]$/.test(childNode.tagName)) origHeadingTxt = norm(childNode.textContent);
            if (!origHeadingTxt && childNode.querySelector) {
              var nh = childNode.querySelector('h1, h2, h3');
              if (nh) origHeadingTxt = norm(nh.textContent);
            }
            var subBtns = (childNode.tagName === 'BUTTON' && childNode.type === 'submit')
              ? [childNode]
              : (childNode.querySelectorAll ? childNode.querySelectorAll('button[type="submit"]') : []);
            for (var smb = 0; smb < subBtns.length; smb++) {
              if (subBtns[smb].id === 'bep-close' || subBtns[smb].getAttribute('data-bep-injected') === '1') continue;
              origSubmitTxt += ' ' + norm(subBtns[smb].textContent);
            }
            var selects = childNode.tagName === 'SELECT' ? [childNode] : (childNode.querySelectorAll ? childNode.querySelectorAll('select') : []);
            for (var sx = 0; sx < selects.length; sx++) {
              if (isElementDisplayed(selects[sx]) && isElementDisplayed(selects[sx].parentElement)) origHasSelect = true;
            }
            var nameInputs = childNode.querySelectorAll ? childNode.querySelectorAll('input[name*="name" i], input[placeholder*="name" i], #bep-username') : [];
            for (var nx = 0; nx < nameInputs.length; nx++) {
              if (isElementDisplayed(nameInputs[nx]) && isElementDisplayed(nameInputs[nx].parentElement)) origHasName = true;
            }
            // Check whether the website itself has a non-hidden password field (NEVER treat our own data-bep-orig-form-hidden="1" as hidden by the site!)
            var pwdInputs = (childNode.tagName === 'INPUT' && childNode.type === 'password') ? [childNode] : (childNode.querySelectorAll ? childNode.querySelectorAll('input[type="password"]') : []);
            for (var px = 0; px < pwdInputs.length; px++) {
              var pEl = pwdInputs[px];
              var hiddenBySite = (pEl.hasAttribute && pEl.hasAttribute('hidden')) ||
                (pEl.getAttribute && pEl.getAttribute('aria-hidden') === 'true') ||
                (pEl.style && pEl.style.display === 'none') ||
                (pEl.parentElement && pEl.parentElement.hasAttribute && pEl.parentElement.hasAttribute('hidden') && pEl.parentElement.getAttribute('data-bep-orig-form-hidden') !== '1');
              if (!hiddenBySite) origHasLivePwdElement = true;
            }
          }

          var isResetHeading = /(reset\s*password|forgot\s*password|password\s*reset|recover)/.test(origHeadingTxt);
          var isResetSubmit = /(send\s*reset|reset\s*password|send\s*link|recover)/.test(origSubmitTxt);
          var isResetLive = !window.__bepPendingSignup && (
            isResetHeading ||
            isResetSubmit ||
            (!origHasLivePwdElement && !origHasSelect && /(send\s*reset|forgot\s*password|recovery)/.test(origResetCheckTxt))
          );
          var mode = isResetLive ? 'reset' : (window.__bepPreferredAuthView === 'login' ? 'login' : 'signup');

          // Reset prior card marker before tagging active surface
          if (card !== overlay) card.removeAttribute('data-bep-auth-card');
          var activeCard = card;

          if (mode === 'signup') {
            var oldSw = document.getElementById('bep-switch-to-signup-btn');
            if (oldSw && oldSw.parentNode) oldSw.parentNode.removeChild(oldSw);
            var oldBk = document.getElementById('bep-back-to-signup-btn');
            if (oldBk && oldBk.parentNode) oldBk.parentNode.removeChild(oldBk);

            var suPanel = buildCourselessSignupPanel();
            if (liveDialog) {
              // Hide ALL direct siblings inside dialog#bep-account (including #bep-heading "Student login")
              for (var dh = 0; dh < overlay.children.length; dh++) {
                var dc = overlay.children[dh];
                if (dc.id === 'bep-auth-hero' || dc.id === 'bep-app-signup-panel') continue;
                dc.setAttribute('data-bep-orig-form-hidden', '1');
              }
              if (!overlay.contains(suPanel)) {
                overlay.appendChild(suPanel);
              }
              activeCard = suPanel;
            } else {
              for (var h = 0; h < card.children.length; h++) {
                var oc = card.children[h];
                if (oc.id === 'bep-app-signup-panel' || oc.getAttribute('data-bep-injected') === '1') continue;
                oc.setAttribute('data-bep-orig-form-hidden', '1');
              }
              if (!card.contains(suPanel)) {
                card.appendChild(suPanel);
              }
              activeCard = card;
            }
          } else if (mode === 'login') {
            var existingSu = document.getElementById('bep-app-signup-panel');
            if (existingSu && existingSu.parentNode) existingSu.parentNode.removeChild(existingSu);
            var oldBack = document.getElementById('bep-back-to-signup-btn');
            if (oldBack && oldBack.parentNode) oldBack.parentNode.removeChild(oldBack);
            restoreHiddenOrigAuthNodes(overlay);

            // If live modal defaulted to its own Sign Up tab (has course <select>/name), click its Login switch once
            var liveIsSignupTab = origHasSelect || origHasName || /(create\s*(an\s*)?account|student\s*sign\s*up|sign\s*up)/.test(origHeadingTxt);
            var switchScope = liveDialog ? overlay : card;
            if (liveIsSignupTab && switchScope.getAttribute('data-bep-switched-to-login') !== '1') {
              var btns = switchScope.querySelectorAll('button, a');
              for (var sb = 0; sb < btns.length; sb++) {
                var sBtn = btns[sb];
                if (sBtn.getAttribute('data-bep-injected') === '1') continue;
                var stTxt = norm(sBtn.textContent);
                if (sBtn.type !== 'submit' && /(already\s*(have|registered)|^log\s*in$|^login$|^sign\s*in$|back\s*to\s*login)/.test(stTxt)) {
                  switchScope.setAttribute('data-bep-switched-to-login', '1');
                  sBtn.click();
                  break;
                }
              }
            }
            if (liveDialog) {
              var liveSwitchBtn = overlay.querySelector('#bep-switch');
              if (liveSwitchBtn && /create\s*(an\s*)?account/.test(norm(liveSwitchBtn.textContent))) {
                liveSwitchBtn.setAttribute('data-bep-orig-form-hidden', '1');
              }
            }
            ensureSwitchToSignupButton(liveDialog ? overlay : card, 'bep-switch-to-signup-btn', 'New student? Sign up');
            activeCard = card;
          } else {
            // Reset password: leave live form untouched & accessible
            var suOnReset = document.getElementById('bep-app-signup-panel');
            if (suOnReset && suOnReset.parentNode) suOnReset.parentNode.removeChild(suOnReset);
            var swOnReset = document.getElementById('bep-switch-to-signup-btn');
            if (swOnReset && swOnReset.parentNode) swOnReset.parentNode.removeChild(swOnReset);
            restoreHiddenOrigAuthNodes(overlay);
            ensureSwitchToSignupButton(liveDialog ? overlay : card, 'bep-back-to-signup-btn', 'Back to Sign up');
            activeCard = card;
          }

          activeCard.setAttribute('data-bep-auth-card', '1');
          root.setAttribute('data-bep-auth-mode', mode);

          // Tag primary submit & secondary link buttons for crisp styling
          var btnScope = (liveDialog && mode !== 'signup') ? overlay : activeCard;
          var buttons = btnScope.querySelectorAll('button');
          for (var b = 0; b < buttons.length; b++) {
            var btn = buttons[b];
            if (btn.id === 'bep-close') continue;
            var bt = norm(btn.textContent);
            if (btn.type === 'submit' || /^(log\s*in|sign\s*in|sign\s*up|create\s*account|register|send\s*reset(\s*link)?|reset\s*password|submit)$/.test(bt)) {
              btn.classList.add('bep-auth-primary-btn');
            } else if (/(create\s*(an\s*)?account|forgot|reset|already\s*(have|registered)|back\s*to|new\s*student|sign\s*up|log\s*in)/.test(bt)) {
              btn.classList.add('bep-auth-link-btn');
            }
          }

          // Prepend idempotent branded navy/teal hero above form card
          var subtitle = mode === 'signup'
            ? 'Create your free student account'
            : (mode === 'reset' ? 'Reset your password' : 'Welcome back • Student Login');
          var existingHero = document.getElementById('bep-auth-hero');
          if (!existingHero) {
            var hero = document.createElement('div');
            hero.id = 'bep-auth-hero';
            hero.setAttribute('data-bep-injected', '1');
            hero.innerHTML =
              '<div class="bep-hero-logo-wrap">' + BEP_BRAND_LOGO_SVG + '</div>' +
              '<div class="bep-hero-brand">BanglaExamPreparation</div>' +
              '<div class="bep-hero-sub">' + subtitle + '</div>';
            if (liveDialog) {
              overlay.insertBefore(hero, overlay.firstChild);
            } else {
              overlay.insertBefore(hero, activeCard === overlay ? overlay.firstChild : activeCard);
            }
          } else {
            var subEl = existingHero.querySelector('.bep-hero-sub');
            if (subEl && subEl.textContent !== subtitle) subEl.textContent = subtitle;
            if (liveDialog && overlay.firstChild !== existingHero) {
              overlay.insertBefore(existingHero, overlay.firstChild);
            }
          }

          return { open: true, mode: mode, razorpayActive: false };
        }

        function discoverPolicyLinks() {
          var found = { privacy: '', refund: '', terms: '', contact: '' };
          var links = document.querySelectorAll('a[href]');
          for (var i = 0; i < links.length; i++) {
            var a = links[i];
            var href = a.href || '';
            if (href.indexOf('https://') !== 0) continue;
            var lHost = '';
            try { lHost = new URL(href).hostname.toLowerCase(); } catch (e) { continue; }
            if (lHost !== 'www.banglaexampreparation.in' && lHost !== 'banglaexampreparation.in') continue;

            var txt = norm(a.textContent);
            var hLow = href.toLowerCase();
            if (!found.privacy && (/privacy\s*policy|^privacy$/.test(txt) || hLow.indexOf('privacy-policy') !== -1)) {
              found.privacy = href;
            }
            if (!found.refund && (/refund|cancellation/.test(txt) || hLow.indexOf('refund') !== -1 || hLow.indexOf('cancellation') !== -1)) {
              found.refund = href;
            }
            if (!found.terms && (/terms/.test(txt) || hLow.indexOf('terms') !== -1)) {
              found.terms = href;
            }
            if (!found.contact && (/contact\s*us|^contact$/.test(txt) || hLow.indexOf('contact') !== -1)) {
              found.contact = href;
            }
          }
          return found;
        }

        var isApplying = false;
        function applyAll() {
          if (isApplying) {
            return {
              grid: {
                gridFound: false, eligible: 0, styled: 0, skippedHidden: 0, excludedSocial: 0,
                entitlementMode: 'all_courses', ownedCount: 0, browseAllActive: false
              },
              testList: { firstTestServerLocked: false },
              breakingStyled: false,
              auth: { open: false, mode: 'none', razorpayActive: false },
              authInfo: { authState: root.getAttribute('data-bep-auth-state') || 'loading', sessionVerified: false, transitionedToSignedIn: false }
            };
          }
          isApplying = true;
          var observer = window.__bepObserver;
          try {
            if (observer) observer.disconnect();
            tagAuthButtons();
            wireLogoutWatcher();
            var authInfo = resolveAuthoritativeAuthState();
            ensureStylesheet();
            collapseWebsiteHeader();
            hideHomeClutter();
            handlePrivacyBannerPresentation();
            var breakingStyled = styleBreakingNewsStrip();
            var gridRes = enhanceHomeCourseGrid();
            var testListRes = enhanceCourseTestList();
            var authRes = applyFullScreenAuthTakeover(authInfo);
            return {
              grid: gridRes,
              testList: testListRes,
              breakingStyled: breakingStyled,
              auth: authRes,
              authInfo: authInfo
            };
          } finally {
            if (observer && document.body) {
              observer.observe(document.body, { childList: true, subtree: true });
            }
            isApplying = false;
          }
        }

        var res = applyAll();

        if (!window.__bepObserverAttached && window.MutationObserver && document.body) {
          window.__bepObserverAttached = true;
          var timer = null;
          var obs = new window.MutationObserver(function() {
            if (timer || isApplying) return;
            timer = setTimeout(function() {
              timer = null;
              applyAll();
            }, 180);
          });
          window.__bepObserver = obs;
          obs.observe(document.body, { childList: true, subtree: true });
        }

        var reportedAuthState = (res.authInfo && res.authInfo.authState) || 'loading';
        var reportedJustSignedIn = !!(res.authInfo && res.authInfo.transitionedToSignedIn);

        return JSON.stringify({
          applied: true,
          isHome: isHome,
          isProtected: false,
          gridFound: res.grid.gridFound,
          eligibleCourses: res.grid.eligible,
          styledCourses: res.grid.styled,
          skippedHidden: res.grid.skippedHidden,
          excludedSocial: res.grid.excludedSocial,
          entitlementMode: res.grid.entitlementMode,
          ownedCount: res.grid.ownedCount,
          browseAllActive: res.grid.browseAllActive,
          firstTestServerLocked: res.testList.firstTestServerLocked,
          breakingStyled: res.breakingStyled,
          authModalOpen: res.auth.open,
          authMode: res.auth.mode,
          razorpayActive: res.auth.razorpayActive,
          authState: reportedAuthState,
          sessionVerified: !!(res.authInfo && res.authInfo.sessionVerified),
          authJustCompleted: reportedJustSignedIn,
          session: reportedAuthState === 'loading' ? 'unknown' : reportedAuthState,
          links: discoverPolicyLinks()
        });
      } catch (e) {
        return JSON.stringify({ applied: false, reason: 'error' });
      }
    })();
    """.trimIndent()
  }

  val SCROLL_TO_COURSES_JS: String =
    """
    (function() {
      try {
        var heading = document.getElementById('bep-mock-test-heading');
        if (heading && heading.scrollIntoView) {
          heading.scrollIntoView({ behavior: 'smooth', block: 'start' });
          return 'scrolled_heading';
        }
        var grid = document.querySelector('#HTML2 .grid, [data-bep-course-grid="1"]');
        if (grid && grid.scrollIntoView) {
          grid.scrollIntoView({ behavior: 'smooth', block: 'start' });
          return 'scrolled_grid';
        }
        window.scrollTo({ top: 0, behavior: 'smooth' });
        return 'top';
      } catch (e) {
        return 'error';
      }
    })();
    """
      .trimIndent()

  val OPEN_PRIVACY_PREFERENCES_JS: String =
    """
    (function() {
      try {
        var candidates = document.querySelectorAll('button, a, [role="button"]');
        for (var i = 0; i < candidates.length; i++) {
          var el = candidates[i];
          var txt = (el.textContent || '').replace(/\s+/g, ' ').trim().toLowerCase();
          if (/privacy\s*preferences|cookie\s*settings|manage\s*consent|your\s*privacy\s*choices|privacy\s*settings/.test(txt)) {
            el.click();
            return 'opened';
          }
        }
        if (window.googlefc && window.googlefc.callbackQueue) {
          window.googlefc.callbackQueue.push(function() {
            if (window.googlefc.showRevocationMessage) {
              window.googlefc.showRevocationMessage();
            }
          });
          return 'opened';
        }
        return 'not_found';
      } catch (e) {
        return 'not_found';
      }
    })();
    """
      .trimIndent()

  val RESET_TO_SIGNUP_VIEW_JS: String =
    """
    (function() {
      try {
        window.__bepPreferredAuthView = 'signup';
        window.__bepBrowseAll = false;
        window.__bepPendingSignup = false;
        window.__bepAuthRedirectTriggered = false;
        window.__bepLogoutPending = false;
      } catch (e) {}
    })();
    """
      .trimIndent()

  val REMOVE_APP_STYLES_FOR_PROTECTED_JS: String =
    """
    (function() {
      try {
        var root = document.documentElement;
        root.setAttribute('data-bep-page', 'protected');
        root.removeAttribute('data-bep-auth-active');
        root.removeAttribute('data-bep-auth-mode');
        var s = document.getElementById('bep-app-style');
        if (s && s.parentNode) s.parentNode.removeChild(s);
        var h = document.getElementById('bep-mock-test-heading');
        if (h && h.parentNode) h.parentNode.removeChild(h);
        var br = document.getElementById('bep-browse-more-btn');
        if (br && br.parentNode) br.parentNode.removeChild(br);
        var hero = document.getElementById('bep-auth-hero');
        if (hero && hero.parentNode) hero.parentNode.removeChild(hero);
        var su = document.getElementById('bep-app-signup-panel');
        if (su && su.parentNode) su.parentNode.removeChild(su);
        var hidden = document.querySelectorAll('[data-bep-hide]');
        for (var i = 0; i < hidden.length; i++) {
          hidden[i].removeAttribute('data-bep-hide');
        }
        var unowned = document.querySelectorAll('[data-bep-unowned-hidden]');
        for (var u = 0; u < unowned.length; u++) {
          unowned[u].removeAttribute('data-bep-unowned-hidden');
        }
        var fw = document.querySelectorAll('[data-bep-fullwidth]');
        for (var f = 0; f < fw.length; f++) {
          fw[f].removeAttribute('data-bep-fullwidth');
        }
      } catch (e) {}
    })();
    """
      .trimIndent()
}
