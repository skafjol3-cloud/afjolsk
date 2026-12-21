import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import vm from 'node:vm';

// 1. Extract the EXACT production JS from AppPresentationScript.kt
const kotlinPath = path.resolve(
  'app/src/main/java/com/example/security/AppPresentationScript.kt'
);
const kotlinSrc = fs.readFileSync(kotlinPath, 'utf8');
const match = kotlinSrc.match(
  /fun buildInjectScript\(blockOptionalTrackers: Boolean\): String \{[\s\S]*?return """([\s\S]*?)"""\.trimIndent\(\)/
);
assert.ok(match, 'Could not extract buildInjectScript JS from AppPresentationScript.kt');
const PRODUCTION_JS = match[1].replaceAll('$hideBannerFlag', 'true');

const autoLoginPath = path.resolve(
  'app/src/main/java/com/example/security/AutoLoginScript.kt'
);
const autoLoginSrc = fs.readFileSync(autoLoginPath, 'utf8');
const autoLoginMatch = autoLoginSrc.match(
  /val CLICK_LOGIN_IF_VISIBLE_JS: String =\s*"""([\s\S]*?)"""\s*\.trimIndent\(\)/
);
assert.ok(autoLoginMatch, 'Could not extract CLICK_LOGIN_IF_VISIBLE_JS');
const AUTO_LOGIN_JS = autoLoginMatch[1];

// 2. Minimal standards-faithful DOM implementation for running real WebView JS in Node
class FakeStyle {
  constructor() {
    this._map = new Map();
    this._imp = new Set();
  }
  setProperty(prop, val, priority) {
    const key = prop.toLowerCase();
    this._map.set(key, String(val));
    if (priority === 'important') this._imp.add(key);
  }
  getPropertyValue(prop) {
    return this._map.get(prop.toLowerCase()) || '';
  }
  removeProperty(prop) {
    const key = prop.toLowerCase();
    this._map.delete(key);
    this._imp.delete(key);
  }
  isImportant(prop) {
    return this._imp.has(prop.toLowerCase());
  }
  get display() { return this.getPropertyValue('display'); }
  set display(v) { this.setProperty('display', v); }
  get overflow() { return this.getPropertyValue('overflow'); }
  set overflow(v) { this.setProperty('overflow', v); }
  get visibility() { return this.getPropertyValue('visibility'); }
  set visibility(v) { this.setProperty('visibility', v); }
  get opacity() { return this.getPropertyValue('opacity'); }
  set opacity(v) { this.setProperty('opacity', v); }
  get position() { return this.getPropertyValue('position'); }
  set position(v) { this.setProperty('position', v); }
  get backgroundColor() { return this.getPropertyValue('background-color'); }
  set backgroundColor(v) { this.setProperty('background-color', v); }
}

class FakeClassList {
  constructor(el) { this.el = el; }
  _set() {
    return new Set((this.el.getAttribute('class') || '').split(/\s+/).filter(Boolean));
  }
  _write(s) { this.el.setAttribute('class', [...s].join(' ')); }
  add(...names) { const s = this._set(); names.forEach(n => s.add(n)); this._write(s); }
  remove(...names) { const s = this._set(); names.forEach(n => s.delete(n)); this._write(s); }
  contains(n) { return this._set().has(n); }
}

class FakeElement {
  constructor(tagName, attrs = {}, text = '') {
    this.tagName = tagName.toUpperCase();
    this.attributes = new Map();
    this.children = [];
    this.parentElement = null;
    this.parentNode = null;
    this.style = new FakeStyle();
    this._rawText = text;
    this.innerHTML = '';
    this.classList = new FakeClassList(this);
    this.type = attrs.type || '';
    this.value = attrs.value || '';
    this.disabled = false;
    this._listeners = new Map();
    for (const [k, v] of Object.entries(attrs)) {
      if (k === 'style') {
        v.split(';').forEach(pair => {
          const idx = pair.indexOf(':');
          if (idx > 0) this.style.setProperty(pair.slice(0, idx).trim(), pair.slice(idx + 1).trim());
        });
      } else {
        this.attributes.set(k.toLowerCase(), String(v));
      }
    }
  }
  get id() { return this.getAttribute('id') || ''; }
  set id(v) { this.setAttribute('id', v); }
  get className() { return this.getAttribute('class') || ''; }
  set className(v) { this.setAttribute('class', v); }
  get href() { return this.getAttribute('href') || ''; }
  get src() { return this.getAttribute('src') || ''; }
  getAttribute(k) { return this.attributes.has(k.toLowerCase()) ? this.attributes.get(k.toLowerCase()) : null; }
  setAttribute(k, v) { this.attributes.set(k.toLowerCase(), String(v)); }
  removeAttribute(k) { this.attributes.delete(k.toLowerCase()); }
  hasAttribute(k) { return this.attributes.has(k.toLowerCase()); }
  addEventListener(type, fn, useCapture = false) {
    if (!this._listeners.has(type)) this._listeners.set(type, []);
    this._listeners.get(type).push({ fn, useCapture: !!useCapture });
  }
  dispatchEvent(ev) {
    ev.defaultPrevented = false;
    ev._stopped = false;
    if (!ev.target) ev.target = this;
    ev.preventDefault = () => { ev.defaultPrevented = true; };
    ev.stopPropagation = () => { ev._stopped = true; };
    ev.stopImmediatePropagation = () => { ev._stopped = true; ev._immStopped = true; };
    const chain = [];
    let cur = this;
    while (cur) { chain.push(cur); cur = cur.parentElement; }
    // Capture phase from ownerDocument -> target
    const docListeners = this._ownerDoc && this._ownerDoc._listeners ? (this._ownerDoc._listeners.get(ev.type) || []) : [];
    for (const entry of docListeners) {
      if (entry.useCapture) {
        entry.fn.call(this._ownerDoc, ev);
        if (ev._immStopped) return;
      }
    }
    if (!ev._stopped) {
      for (let i = chain.length - 1; i >= 0; i--) {
        const node = chain[i];
        const fns = node._listeners.get(ev.type) || [];
        for (const entry of fns) {
          if (entry.useCapture) {
            entry.fn.call(node, ev);
            if (ev._immStopped) return;
          }
        }
        if (ev._stopped) break;
      }
    }
    // Bubble phase target -> ownerDocument
    if (!ev._stopped) {
      for (let i = 0; i < chain.length; i++) {
        const node = chain[i];
        const fns = node._listeners.get(ev.type) || [];
        for (const entry of fns) {
          if (!entry.useCapture) {
            entry.fn.call(node, ev);
            if (ev._immStopped) return;
          }
        }
        if (ev._stopped) break;
      }
    }
    if (!ev._stopped) {
      for (const entry of docListeners) {
        if (!entry.useCapture) {
          entry.fn.call(this._ownerDoc, ev);
          if (ev._immStopped) return;
        }
      }
    }
  }
  click() {
    this.dispatchEvent({ type: 'click', target: this });
  }
  get open() { return this.hasAttribute('open'); }
  close() {
    this.removeAttribute('open');
    this._closedCount = (this._closedCount || 0) + 1;
  }
  get firstChild() { return this.children[0] || null; }
  get previousElementSibling() {
    if (!this.parentElement) return null;
    const idx = this.parentElement.children.indexOf(this);
    return idx > 0 ? this.parentElement.children[idx - 1] : null;
  }
  get nextSibling() {
    if (!this.parentElement) return null;
    const idx = this.parentElement.children.indexOf(this);
    return idx !== -1 && idx + 1 < this.parentElement.children.length
      ? this.parentElement.children[idx + 1]
      : null;
  }
  appendChild(child) {
    if (child.parentElement) child.parentElement.removeChild(child);
    child.parentElement = this;
    child.parentNode = this;
    this.children.push(child);
    return child;
  }
  insertBefore(newNode, refNode) {
    if (newNode.parentElement) newNode.parentElement.removeChild(newNode);
    newNode.parentElement = this;
    newNode.parentNode = this;
    if (!refNode) { this.children.push(newNode); return newNode; }
    const idx = this.children.indexOf(refNode);
    if (idx === -1) this.children.push(newNode);
    else this.children.splice(idx, 0, newNode);
    return newNode;
  }
  removeChild(child) {
    const idx = this.children.indexOf(child);
    if (idx !== -1) {
      this.children.splice(idx, 1);
      child.parentElement = null;
      child.parentNode = null;
    }
    return child;
  }
  get textContent() {
    const childText = this.children.map(c => c.textContent).join(' ');
    return `${this._rawText} ${childText}`.trim();
  }
  set textContent(v) {
    this._rawText = String(v);
    this.children = [];
  }
  contains(node) {
    if (node === this) return true;
    return this.children.some(c => c.contains(node));
  }
  cloneNode(deep = false) {
    const copy = new FakeElement(this.tagName, Object.fromEntries(this.attributes), this._rawText);
    copy.innerHTML = this.innerHTML;
    if (deep) this.children.forEach(c => copy.appendChild(c.cloneNode(true)));
    return copy;
  }
  getBoundingClientRect() {
    return this.style.display === 'none'
      ? { width: 0, height: 0, top: 0, left: 0 }
      : { width: 160, height: 134, top: 0, left: 0 };
  }
  matches(selectorList) {
    return selectorList.split(',').some(sel => matchesSimpleChain(this, sel.trim()));
  }
  closest(selectorList) {
    let cur = this;
    while (cur) {
      if (cur.matches(selectorList)) return cur;
      cur = cur.parentElement;
    }
    return null;
  }
  querySelectorAll(selectorList) {
    const out = [];
    const seen = new Set();
    const visit = (node) => {
      for (const ch of node.children) {
        if (!seen.has(ch) && ch.matches(selectorList)) {
          seen.add(ch);
          out.push(ch);
        }
        visit(ch);
      }
    };
    visit(this);
    return out;
  }
  querySelector(selectorList) {
    return this.querySelectorAll(selectorList)[0] || null;
  }
}

function matchesSingleCompound(el, token) {
  let rem = token.trim();
  if (!rem || rem === '*') return true;
  const notMatches = [...rem.matchAll(/:not\(([^)]+)\)/g)];
  rem = rem.replace(/:not\(([^)]+)\)/g, '');
  for (const nm of notMatches) {
    if (matchesSingleCompound(el, nm[1])) return false;
  }
  const tagMatch = rem.match(/^[a-zA-Z0-9]+/);
  if (tagMatch) {
    if (el.tagName !== tagMatch[0].toUpperCase()) return false;
    rem = rem.slice(tagMatch[0].length);
  }
  for (const im of rem.matchAll(/#([a-zA-Z0-9_-]+)/g)) {
    if (el.id !== im[1]) return false;
  }
  rem = rem.replace(/#[a-zA-Z0-9_-]+/g, '');
  for (const cm of rem.matchAll(/\.([a-zA-Z0-9_:-]+)/g)) {
    if (!el.classList.contains(cm[1])) return false;
  }
  rem = rem.replace(/\.[a-zA-Z0-9_:-]+/g, '');
  for (const am of rem.matchAll(/\[([^\]=~*^$]+)(?:([*^$]?=)"([^"]*)"(?:\s+i)?)?\]/g)) {
    const attrName = am[1].trim().toLowerCase();
    const op = am[2];
    const val = am[3];
    const caseInsensitive = am[0].endsWith(' i]') || am[0].endsWith(' i ]');
    if (!el.hasAttribute(attrName)) return false;
    if (op) {
      let actual = el.getAttribute(attrName) || '';
      let target = val || '';
      if (caseInsensitive) { actual = actual.toLowerCase(); target = target.toLowerCase(); }
      if (op === '=' && actual !== target) return false;
      if (op === '*=' && !actual.includes(target)) return false;
      if (op === '^=' && !actual.startsWith(target)) return false;
      if (op === '$=' && !actual.endsWith(target)) return false;
    }
  }
  return true;
}

function matchesSimpleChain(el, selector) {
  if (!selector) return false;
  const parts = selector.trim().split(/\s+/);
  let cur = el;
  if (!matchesSingleCompound(cur, parts[parts.length - 1])) return false;
  for (let i = parts.length - 2; i >= 0; i--) {
    let anc = cur.parentElement;
    let found = false;
    while (anc) {
      if (matchesSingleCompound(anc, parts[i])) {
        cur = anc;
        found = true;
        break;
      }
      anc = anc.parentElement;
    }
    if (!found) return false;
  }
  return true;
}

function makeFakeJwt(payloadObj) {
  const b64 = (obj) => Buffer.from(JSON.stringify(obj)).toString('base64url');
  return `${b64({ alg: 'HS256', typ: 'JWT' })}.${b64(payloadObj)}.fake_signature_part`;
}

function createDocumentEnvironment({
  url = 'https://www.banglaexampreparation.in/',
  referrer = '',
  setup,
  windowExtras = {},
  fetchImpl = undefined,
  sharedSessionStorage = undefined,
}) {
  const html = new FakeElement('html');
  const head = new FakeElement('head');
  const body = new FakeElement('body');
  html.appendChild(head);
  html.appendChild(body);

  const docListeners = new Map();
  const document = {
    documentElement: html,
    head,
    body,
    referrer,
    _listeners: docListeners,
    addEventListener: (type, fn, useCapture = false) => {
      if (!docListeners.has(type)) docListeners.set(type, []);
      docListeners.get(type).push({ fn, useCapture: !!useCapture });
    },
    createElement: (tag) => {
      const el = new FakeElement(tag);
      el._ownerDoc = document;
      return el;
    },
    getElementById: (id) => html.querySelectorAll('*').find(e => e.id === id) || null,
    querySelector: (sel) => html.querySelector(sel),
    querySelectorAll: (sel) => html.querySelectorAll(sel),
  };
  const tagDoc = (node) => {
    node._ownerDoc = document;
    for (const ch of node.children) tagDoc(ch);
  };

  class FakeMutationObserver {
    constructor(cb) { this.cb = cb; this.connected = false; }
    observe() { this.connected = true; }
    disconnect() { this.connected = false; }
  }

  setup({ document, html, head, body });
  tagDoc(html);

  const parsedUrl = new URL(url);
  const locationObj = {
    origin: parsedUrl.origin,
    hostname: parsedUrl.hostname,
    pathname: parsedUrl.pathname,
    search: parsedUrl.search,
    hash: parsedUrl.hash,
    href: url,
  };

  const storageMap = new Map();
  const localStorageMock = {
    getItem: (k) => (storageMap.has(k) ? storageMap.get(k) : null),
    setItem: (k, v) => { storageMap.set(String(k), String(v)); },
    removeItem: (k) => { storageMap.delete(String(k)); },
    clear: () => { storageMap.clear(); },
  };
  const sessionMap = sharedSessionStorage || new Map();
  const sessionStorageMock = {
    getItem: (k) => (sessionMap.has(k) ? sessionMap.get(k) : null),
    setItem: (k, v) => { sessionMap.set(String(k), String(v)); },
    removeItem: (k) => { sessionMap.delete(String(k)); },
    clear: () => { sessionMap.clear(); },
  };
  const winListeners = new Map();
  const timers = [];
  let nextTimerId = 1;
  const fakeSetTimeout = (fn, ms) => {
    const id = nextTimerId++;
    timers.push({ id, fn, ms, cleared: false });
    return id;
  };
  const fakeClearTimeout = (id) => {
    const t = timers.find(item => item.id === id);
    if (t) t.cleared = true;
  };
  const consoleLogs = [];
  const fakeConsole = {
    log: (...args) => consoleLogs.push(args),
    warn: (...args) => consoleLogs.push(args),
    error: (...args) => consoleLogs.push(args),
  };

  const sandbox = {
    document,
    window: {
      location: locationObj,
      getComputedStyle: (el) => el.style,
      MutationObserver: FakeMutationObserver,
      localStorage: localStorageMock,
      sessionStorage: sessionStorageMock,
      scrollTo: () => {},
      addEventListener: (type, fn) => {
        if (!winListeners.has(type)) winListeners.set(type, []);
        winListeners.get(type).push(fn);
      },
      dispatchEvent: (ev) => {
        const fns = winListeners.get(ev.type) || [];
        for (const fn of fns) fn(ev);
      },
      ...windowExtras,
    },
    localStorage: localStorageMock,
    sessionStorage: sessionStorageMock,
    console: fakeConsole,
    URL,
    JSON,
    Object,
    RegExp,
    Array,
    Number,
    Date,
    Math,
    Promise,
    parseInt,
    encodeURIComponent,
    atob: (s) => Buffer.from(s, 'base64').toString('utf8'),
    fetch: fetchImpl,
    setTimeout: fakeSetTimeout,
    clearTimeout: fakeClearTimeout,
  };
  sandbox.window.document = document;
  sandbox.window.setTimeout = fakeSetTimeout;
  sandbox.window.clearTimeout = fakeClearTimeout;
  const ctx = vm.createContext(sandbox);
  return {
    document,
    window: sandbox.window,
    location: locationObj,
    localStorage: localStorageMock,
    sessionStorage: sessionStorageMock,
    sessionMap,
    timers,
    flushTimers: () => {
      const pending = timers.filter(t => !t.cleared);
      pending.forEach(t => { t.cleared = true; t.fn(); });
    },
    consoleLogs,
    run: () => JSON.parse(vm.runInContext(PRODUCTION_JS, ctx)),
    runAutoLogin: () => vm.runInContext(AUTO_LOGIN_JS, ctx),
    runJs: (src) => vm.runInContext(src, ctx),
    seedSession: (opts = {}) => {
      const expiresAt = opts.expiresAt ?? Math.floor(Date.now() / 1000) + 3600;
      localStorageMock.setItem(
        'sb-hebeqacyfoljzrpyjbtr-auth-token',
        JSON.stringify({
          access_token: opts.accessToken ?? 'valid-test-access-token',
          refresh_token: opts.refreshToken ?? 'valid-test-refresh-token',
          token_type: 'bearer',
          expires_in: 3600,
          expires_at: expiresAt,
          user: { id: opts.userId ?? 'u-verified-1', email: 'student@example.com' },
        })
      );
    },
  };
}

function buildLiveHomeFixture({ document, body }, { ownedIndices = [], allPass = false } = {}) {
  const header = new FakeElement('header', { id: 'header-wrapper' });
  const loginBtn = new FakeElement('button', { type: 'button' }, ownedIndices.length > 0 || allPass ? 'My Account' : 'Login / Sign Up');
  header.appendChild(loginBtn);
  if (allPass) {
    header.appendChild(new FakeElement('span', { 'data-bep-all-pass': 'true' }, 'All-Pass Active'));
  }
  body.appendChild(header);

  const html2 = new FakeElement('div', { id: 'HTML2', class: 'widget HTML' });
  const grid = new FakeElement('div', { class: 'grid grid-cols-2 md:grid-cols-4 gap-4' });

  const liveCourses = [
    ['https://www.banglaexampreparation.in/p/jenpas-ug-2026.html', 'JENPAS-UG 2026', false],
    ['https://www.banglaexampreparation.in/p/anm-gnm-2026.html', 'ANM GNM\n  2026', true],
    ['https://www.banglaexampreparation.in/p/culet-2026.html', 'CULET 2026', false],
    ['https://www.banglaexampreparation.in/p/jeca-2026.html', 'JECA 2026', true],
    ['https://www.banglaexampreparation.in/p/jelet-2026.html', 'JELET 2026', false],
    ['https://www.banglaexampreparation.in/p/jemscn-2026.html', 'JEMScN 2026', false],
    ['https://www.banglaexampreparation.in/p/jepbn-2026.html', 'JEPBN 2026', false],
    ['https://www.banglaexampreparation.in/p/aibe-21-2026.html', 'AIBE (21) 2026', false],
    ['https://www.banglaexampreparation.in/p/pharmacist.html', 'Pharmacist Grade-III\nMockTest', false],
    ['https://www.banglaexampreparation.in/p/wb-cho.html', 'WB CHO MockTest', false],
    ['https://www.banglaexampreparation.in/p/norcet-12.html', 'NORCET 12 MockTest', false],
  ];

  liveCourses.forEach(([href, title, hasNew], idx) => {
    const isOwned = ownedIndices.includes(idx);
    const attrs = { href, style: 'background-color: rgb(255,255,255)' };
    if (isOwned) attrs['data-purchased'] = 'true';
    const a = new FakeElement('a', attrs, title);
    if (hasNew) a.appendChild(new FakeElement('span', { class: 'badge' }, 'New'));
    if (isOwned) a.appendChild(new FakeElement('span', { class: 'pill' }, 'Purchased'));
    grid.appendChild(a);
  });

  // Hidden / filtered course tile must STAY hidden and unstyled
  const hiddenTile = new FakeElement(
    'a',
    { href: 'https://www.banglaexampreparation.in/p/locked.html', style: 'display:none' },
    'Hidden Locked Course'
  );
  grid.appendChild(hiddenTile);

  // Social Telegram link inside grid must be EXCLUDED from course cards
  const tgTile = new FakeElement('a', { href: 'https://t.me/banglaexampreparation' }, 'Join on Telegram');
  grid.appendChild(tgTile);

  html2.appendChild(grid);
  body.appendChild(html2);

  return { grid, liveCourses, hiddenTile, tgTile };
}

const flushAsync = () => new Promise(resolve => setImmediate(resolve));

test('styles ALL 11 direct #HTML2 .grid > a course cards with exact Modern pastel identity colors and excludes social/hidden', () => {
  let fixture;
  const env = createDocumentEnvironment({
    setup: (ctx) => { fixture = buildLiveHomeFixture(ctx); },
  });

  const result = env.run();
  assert.equal(result.applied, true);
  assert.equal(result.gridFound, true);
  assert.equal(result.entitlementMode, 'all_courses');
  assert.equal(result.ownedCount, 0);
  assert.equal(result.eligibleCourses, 11);
  assert.equal(result.styledCourses, 11);
  assert.equal(result.skippedHidden, 1);
  assert.equal(result.excludedSocial, 1);
  assert.equal(env.document.getElementById('bep-browse-more-btn'), null);

  const heading = env.document.getElementById('bep-mock-test-heading');
  assert.ok(heading, 'Mock Test Series heading must be inserted');
  assert.match(heading.textContent, /Mock Test Series/);

  const anchors = fixture.grid.children.filter(c => c.tagName === 'A').slice(0, 11);
  assert.equal(anchors.length, 11);

  assert.equal(fixture.grid.parentElement.getAttribute('data-bep-fullwidth'), '1', 'parent #HTML2 must be flattened full-width');
  assert.equal(fixture.grid.parentElement.style.getPropertyValue('padding-left'), '0');
  assert.equal(fixture.grid.parentElement.style.getPropertyValue('padding-right'), '0');
  assert.equal(fixture.grid.style.getPropertyValue('padding'), '0 12px 18px 12px');

  const expectedByIndex = [
    ['jenpas_ug',  '#087d79', '#e7f8f5'],
    ['anm_gnm',    '#d34b78', '#fff0f5'],
    ['culet',      '#7755c8', '#f2edff'],
    ['jeca',       '#3168d0', '#edf3ff'],
    ['jelet',      '#c77d19', '#fff6e4'],
    ['jemscn',     '#147f9c', '#eaf8fe'],
    ['jepbn',      '#228a5a', '#eaf8f0'],
    ['aibe',       '#7852d0', '#f3edff'],
    ['pharmacist', '#c17b19', '#fff7e5'],
    ['wb_cho',     '#cf4e54', '#fff0ef'],
    ['norcet',     '#087d79', '#e7f8f5'],
  ];

  anchors.forEach((a, idx) => {
    const [expectedHref, , hasNew] = fixture.liveCourses[idx];
    const [expectedId, expectedAccent, expectedBg] = expectedByIndex[idx];
    assert.equal(a.getAttribute('href'), expectedHref, `href changed on card #${idx}`);
    assert.ok(a.classList.contains('bep-course-card'), `missing card class on card #${idx}`);
    assert.equal(a.getAttribute('data-bep-card-id'), expectedId, `wrong id on card #${idx}`);
    assert.equal(a.getAttribute('data-bep-accent'), expectedAccent, `wrong accent on ${expectedId}`);
    assert.equal(a.style.getPropertyValue('background'), expectedBg, `wrong pastel bg on ${expectedId}`);
    assert.equal(a.style.getPropertyValue('border-radius'), '15px', `wrong radius on ${expectedId}`);
    assert.equal(a.style.getPropertyValue('padding'), '12px', `wrong padding on ${expectedId}`);
    assert.equal(a.style.getPropertyValue('min-height'), '106px', `wrong min-height on ${expectedId}`);
    assert.equal(a.style.getPropertyValue('text-align'), 'left', `must left-align title on ${expectedId}`);
    assert.equal(a.style.getPropertyValue('color'), '#102a3a', `wrong navy title color on ${expectedId}`);
    assert.ok(a.style.isImportant('background'), `background must be !important on ${expectedId}`);

    const icon = a.querySelector('.bep-card-icon-badge');
    const chev = a.querySelector('.bep-card-chevron');
    assert.ok(icon, `missing icon badge on ${expectedId}`);
    assert.equal(icon.style.getPropertyValue('background'), expectedAccent, `wrong icon square color on ${expectedId}`);
    assert.equal(icon.style.getPropertyValue('width'), '33px', `wrong icon size on ${expectedId}`);
    assert.ok(chev, `missing chevron on ${expectedId}`);
    assert.ok(chev.innerHTML.includes(expectedAccent), `chevron stroke must match accent on ${expectedId}`);

    const topRow = a.querySelector('.bep-card-top');
    if (hasNew) {
      const badge = topRow.querySelector('.bep-new-badge');
      assert.ok(badge, `missing top-right New badge inside .bep-card-top on ${expectedId}`);
      assert.equal(badge.textContent, 'New');
    } else {
      assert.equal(a.querySelector('.bep-new-badge'), null, `unexpected New badge on ${expectedId}`);
    }
  });

  assert.equal(fixture.hiddenTile.style.getPropertyValue('display'), 'none');
  assert.ok(!fixture.hiddenTile.classList.contains('bep-course-card'));
  assert.ok(!fixture.tgTile.classList.contains('bep-course-card'));

  // Idempotence across repeated observer passes
  env.run();
  env.run();
  anchors.forEach((a, idx) => {
    const [, , hasNew] = fixture.liveCourses[idx];
    assert.equal(a.querySelectorAll('.bep-card-icon-badge').length, 1, `duplicate icon on card #${idx}`);
    assert.equal(a.querySelectorAll('.bep-card-chevron').length, 1, `duplicate chevron on card #${idx}`);
    assert.equal(a.querySelectorAll('.bep-new-badge').length, hasNew ? 1 : 0, `duplicate New badge on card #${idx}`);
  });
  assert.equal(env.document.querySelectorAll('#bep-mock-test-heading').length, 1);
});

test('styles unclassified future course inside #HTML2 .grid with default teal fallback and hides Breaking News completely on Home', () => {
  let card;
  let breaking;
  let hiddenClassCard;
  const env = createDocumentEnvironment({
    setup: ({ body }) => {
      breaking = new FakeElement('div', { class: 'breaking-news-box' }, 'Breaking News: Exam schedule published today');
      body.appendChild(breaking);
      const html2 = new FakeElement('div', { id: 'HTML2' });
      const grid = new FakeElement('div', { class: 'grid grid-cols-2' });
      card = new FakeElement('a', { href: 'https://www.banglaexampreparation.in/p/future-exam.html' }, 'WBCS 2027 Prelims');
      hiddenClassCard = new FakeElement('a', { href: 'https://www.banglaexampreparation.in/p/hidden.html', class: 'hidden' }, 'Hidden By Class');
      grid.appendChild(card);
      grid.appendChild(hiddenClassCard);
      html2.appendChild(grid);
      body.appendChild(html2);
    },
  });

  const res = env.run();
  assert.equal(res.gridFound, true);
  assert.equal(res.eligibleCourses, 1);
  assert.equal(res.styledCourses, 1);
  assert.equal(res.skippedHidden, 1);
  assert.equal(res.breakingHidden, true);
  assert.equal(res.breakingStyled, false);
  assert.ok(card.classList.contains('bep-course-card'));
  assert.equal(card.style.getPropertyValue('background'), '#e7f8f5');
  assert.ok(card.querySelector('.bep-card-icon-badge').innerHTML.includes('M4 19.5'));
  assert.ok(!hiddenClassCard.classList.contains('bep-course-card'), 'Tailwind .hidden card must stay untouched');
  assert.equal(breaking.getAttribute('data-bep-hide'), 'breaking');
  assert.equal(breaking.style.getPropertyValue('display'), 'none');
  assert.equal(breaking.style.getPropertyValue('height'), '0');
  assert.equal(breaking.style.getPropertyValue('margin'), '0');
  assert.equal(breaking.style.getPropertyValue('padding'), '0');
  assert.equal(env.document.querySelector('.bep-breaking-badge'), null);
});

function buildLiveDialogFixture({ body }, { startInSignup = false, startInReset = false } = {}) {
  const dialog = new FakeElement('dialog', { id: 'bep-account', 'aria-labelledby': 'bep-heading' });
  const dismissForm = new FakeElement('form', { id: 'bep-dismiss', method: 'dialog' });
  const closeBtn = new FakeElement('button', { id: 'bep-close', type: 'submit', 'aria-label': 'Close student account' }, '×');
  dismissForm.appendChild(closeBtn);

  const heading = new FakeElement(
    'h2',
    { id: 'bep-heading' },
    startInReset ? 'Reset password' : (startInSignup ? 'Create an account' : 'Student login')
  );

  const form = new FakeElement('form', { id: 'bep-form' });
  const userLabel = new FakeElement('label', { id: 'bep-username-label' }, 'User name');
  if (!startInSignup) userLabel.setAttribute('hidden', 'hidden');
  userLabel.appendChild(new FakeElement('input', { id: 'bep-username', type: 'text' }));

  const courseLabel = new FakeElement('label', { id: 'bep-course-label' }, 'Course');
  if (!startInSignup) courseLabel.setAttribute('hidden', 'hidden');
  const courseSelect = new FakeElement('select', { id: 'bep-course' });
  courseSelect.appendChild(new FakeElement('option', { value: 'NORCET 12' }, 'NORCET 12'));
  courseLabel.appendChild(courseSelect);

  const emailLabel = new FakeElement('label', {}, 'Email');
  emailLabel.appendChild(new FakeElement('input', { id: 'bep-email', type: 'email', required: 'required' }));

  const pwdLabel = new FakeElement('label', {}, 'Password');
  if (startInReset) pwdLabel.setAttribute('hidden', 'hidden');
  const pwdInput = new FakeElement('input', { id: 'bep-password', type: 'password', required: 'required' });
  if (startInReset) pwdInput.setAttribute('hidden', 'hidden');
  pwdLabel.appendChild(pwdInput);

  const submitBtn = new FakeElement(
    'button',
    { id: 'bep-submit', type: 'submit' },
    startInReset ? 'Send reset link' : (startInSignup ? 'Sign up' : 'Log in')
  );

  form.appendChild(userLabel);
  form.appendChild(courseLabel);
  form.appendChild(emailLabel);
  form.appendChild(pwdLabel);
  form.appendChild(submitBtn);

  const switchBtn = new FakeElement(
    'button',
    { id: 'bep-switch', type: 'button' },
    startInSignup ? 'Already registered? Log in' : 'Create an account'
  );
  let switchClicked = false;
  switchBtn.addEventListener('click', () => {
    switchClicked = true;
    heading.textContent = 'Student login';
    userLabel.setAttribute('hidden', 'hidden');
    courseLabel.setAttribute('hidden', 'hidden');
    submitBtn.textContent = 'Log in';
    switchBtn.textContent = 'Create an account';
  });

  const resetBtn = new FakeElement('button', { id: 'bep-reset', type: 'button' }, 'Reset password');
  const profileDiv = new FakeElement('div', { id: 'bep-profile', hidden: 'hidden' });
  const logoutBtn = new FakeElement('button', { id: 'bep-logout', hidden: 'hidden' }, 'Logout');
  const statusP = new FakeElement('p', { id: 'bep-status' });

  dialog.appendChild(dismissForm);
  dialog.appendChild(heading);
  dialog.appendChild(form);
  dialog.appendChild(switchBtn);
  dialog.appendChild(resetBtn);
  dialog.appendChild(profileDiv);
  dialog.appendChild(logoutBtn);
  dialog.appendChild(statusP);
  body.appendChild(dialog);

  return {
    dialog,
    dismissForm,
    heading,
    form,
    courseLabel,
    courseSelect,
    switchBtn,
    resetBtn,
    statusP,
    wasSwitchClicked: () => switchClicked,
  };
}

test('live dialog#bep-account hides redundant Student login heading in Sign Up mode and toggles cleanly to Login/Reset', () => {
  let dlg;
  let env = createDocumentEnvironment({
    setup: (ctx) => {
      buildLiveHomeFixture(ctx);
      dlg = buildLiveDialogFixture(ctx, { startInSignup: false });
    },
  });

  // Default signed-out view MUST be course-less Sign Up with NO redundant "Student login" heading visible
  let res = env.run();
  assert.equal(res.authModalOpen, true);
  assert.equal(res.authMode, 'signup');
  assert.equal(env.document.documentElement.getAttribute('data-bep-auth-active'), '1');
  assert.equal(dlg.heading.getAttribute('data-bep-orig-form-hidden'), '1', '#bep-heading "Student login" MUST be hidden in signup mode');
  assert.equal(dlg.dismissForm.getAttribute('data-bep-orig-form-hidden'), '1');
  assert.equal(dlg.form.getAttribute('data-bep-orig-form-hidden'), '1');
  assert.equal(dlg.switchBtn.getAttribute('data-bep-orig-form-hidden'), '1');
  assert.equal(dlg.resetBtn.getAttribute('data-bep-orig-form-hidden'), '1');
  assert.equal(dlg.statusP.getAttribute('data-bep-orig-form-hidden'), '1');

  const suPanel = env.document.getElementById('bep-app-signup-panel');
  assert.ok(suPanel, 'Course-less Sign Up panel must render');
  assert.equal(suPanel.parentElement, dlg.dialog, 'Signup panel mounts directly inside dialog#bep-account');
  assert.equal(suPanel.querySelector('select'), null, 'NO Course dropdown in course-less Sign Up');
  assert.ok(suPanel.querySelector('#bep-su-name'));
  assert.ok(suPanel.querySelector('#bep-su-email'));
  assert.ok(suPanel.querySelector('#bep-su-password'));
  assert.equal(suPanel.querySelector('#bep-su-submit').textContent, 'Sign up');
  assert.equal(env.document.getElementById('bep-switch-to-login-btn').textContent, 'Already registered? Log in');

  const hero = env.document.getElementById('bep-auth-hero');
  assert.ok(hero);
  assert.ok(hero.innerHTML.includes('width="72" height="72"'), '72px brand vector logo preserved');
  assert.ok(hero.innerHTML.includes('BanglaExamPreparation'), 'Wordmark preserved');
  assert.equal(dlg.dialog.firstChild, hero);

  // Toggling to Login restores live #bep-heading, #bep-form, #bep-reset, hides live #bep-switch ("Create an account")
  env.document.getElementById('bep-switch-to-login-btn').click();
  assert.equal(env.document.documentElement.getAttribute('data-bep-auth-mode'), 'login');
  assert.equal(env.document.getElementById('bep-app-signup-panel'), null);
  assert.equal(dlg.heading.getAttribute('data-bep-orig-form-hidden'), null);
  assert.equal(dlg.form.getAttribute('data-bep-orig-form-hidden'), null);
  assert.equal(dlg.resetBtn.getAttribute('data-bep-orig-form-hidden'), null);
  assert.equal(dlg.switchBtn.getAttribute('data-bep-orig-form-hidden'), '1', 'Avoid duplicate Create an account button');
  assert.ok(env.document.getElementById('bep-switch-to-signup-btn'));

  // Toggling back to Sign Up hides #bep-heading again cleanly
  env.document.getElementById('bep-switch-to-signup-btn').click();
  assert.equal(env.document.documentElement.getAttribute('data-bep-auth-mode'), 'signup');
  assert.equal(dlg.heading.getAttribute('data-bep-orig-form-hidden'), '1');

  // If live dialog defaulted to its own Sign Up tab, switching to Login triggers live #bep-switch once
  env = createDocumentEnvironment({
    setup: (ctx) => {
      buildLiveHomeFixture(ctx);
      dlg = buildLiveDialogFixture(ctx, { startInSignup: true });
    },
  });
  env.run();
  env.document.getElementById('bep-switch-to-login-btn').click();
  assert.equal(dlg.wasSwitchClicked(), true);
  assert.equal(dlg.heading.textContent, 'Student login');

  // Reset password mode stays intact and unhijacked
  env = createDocumentEnvironment({
    setup: (ctx) => {
      buildLiveHomeFixture(ctx);
      dlg = buildLiveDialogFixture(ctx, { startInReset: true });
    },
  });
  res = env.run();
  assert.equal(res.authMode, 'reset');
  assert.equal(dlg.heading.getAttribute('data-bep-orig-form-hidden'), null);
  assert.equal(env.document.getElementById('bep-app-signup-panel'), null);
  assert.ok(env.document.getElementById('bep-back-to-signup-btn'));

  // Signed-in My account modal must NOT trigger takeover
  env = createDocumentEnvironment({
    setup: (ctx) => {
      buildLiveHomeFixture(ctx);
      const overlay = new FakeElement('div', { class: 'modal-overlay', style: 'position:fixed' });
      const card = new FakeElement('div', { class: 'modal-card' });
      card.appendChild(new FakeElement('h2', {}, 'My Account'));
      card.appendChild(new FakeElement('p', {}, 'student@example.com'));
      card.appendChild(new FakeElement('button', { type: 'button' }, 'Logout'));
      overlay.appendChild(card);
      ctx.body.appendChild(overlay);
    },
  });
  res = env.run();
  assert.equal(res.authModalOpen, false);
  assert.equal(env.document.getElementById('bep-auth-hero'), null);

  // Razorpay checkout visible must cleanly exit takeover
  env = createDocumentEnvironment({
    setup: (ctx) => {
      buildLiveHomeFixture(ctx);
      buildLiveDialogFixture(ctx);
      ctx.body.appendChild(new FakeElement('iframe', { src: 'https://api.razorpay.com/v1/checkout/embedded' }));
    },
  });
  res = env.run();
  assert.equal(res.razorpayActive, true);
  assert.equal(res.authModalOpen, false);
  assert.equal(env.document.getElementById('bep-auth-hero'), null);
});

test('explicit publishable-key SDK signup uses username metadata, calls setSession, and reloads Home', async () => {
  let createArgs = null;
  let signupArgs = null;
  let setSessionArgs = null;
  let env = createDocumentEnvironment({
    windowExtras: {
      __bepSupabaseLoader: async (url) => {
        assert.equal(url, 'https://esm.sh/@supabase/supabase-js@2.49.4?bundle');
        return {
          createClient: (projUrl, pubKey) => {
            createArgs = { projUrl, pubKey };
            return {
              auth: {
                signUp: async (args) => {
                  signupArgs = args;
                  return {
                    data: {
                      user: { id: 'u-sdk-1', email: args.email, user_metadata: args.options.data },
                      session: {
                        access_token: 'tok-access',
                        refresh_token: 'tok-refresh',
                        expires_in: 3600,
                      },
                    },
                    error: null,
                  };
                },
                setSession: async (sess) => {
                  setSessionArgs = sess;
                  return { data: { session: sess }, error: null };
                },
              },
            };
          },
        };
      },
    },
    setup: (ctx) => { buildLiveHomeFixture(ctx); buildLiveDialogFixture(ctx); },
  });
  env.location.href = 'https://www.banglaexampreparation.in/#signup';
  env.run();
  env.document.getElementById('bep-su-name').value = 'Sdk Student';
  env.document.getElementById('bep-su-email').value = 'sdk@example.com';
  env.document.getElementById('bep-su-password').value = 'Secret123';
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  await flushAsync();
  await flushAsync();

  assert.equal(createArgs.projUrl, 'https://hebeqacyfoljzrpyjbtr.supabase.co');
  assert.equal(createArgs.pubKey, 'sb_publishable_AOSenLxyrOUOqOWS9T7xtA_C6x8xxVJ');
  assert.equal(signupArgs.email, 'sdk@example.com');
  assert.equal(signupArgs.options.emailRedirectTo, 'https://www.banglaexampreparation.in/');
  assert.equal(signupArgs.options.data.username, 'Sdk Student');
  assert.equal(signupArgs.options.data.course, undefined, 'Must NOT pass fake course');
  assert.deepEqual(
    { access_token: setSessionArgs.access_token, refresh_token: setSessionArgs.refresh_token },
    { access_token: 'tok-access', refresh_token: 'tok-refresh' }
  );
  assert.equal(env.location.href, 'https://www.banglaexampreparation.in/');
  assert.equal(env.consoleLogs.length, 0, 'Must NEVER log credentials or tokens');
});

test('REST fallback persists exact Supabase v2 session schema and handles confirmation, duplicates, invalid inputs, and double-submit', async () => {
  const STORAGE_KEY = 'sb-hebeqacyfoljzrpyjbtr-auth-token';

  // 1) Valid REST session persists to exact website localStorage key and reloads Home
  let capturedUrl = '';
  let capturedHeaders = null;
  let capturedBody = null;
  let env = createDocumentEnvironment({
    windowExtras: {
      __bepSupabaseLoader: async () => { throw new Error('CDN blocked'); },
    },
    fetchImpl: async (u, opts) => {
      capturedUrl = u;
      capturedHeaders = opts.headers;
      capturedBody = JSON.parse(opts.body);
      return {
        ok: true,
        text: async () => JSON.stringify({
          access_token: 'rest-access-tok',
          refresh_token: 'rest-refresh-tok',
          token_type: 'bearer',
          expires_in: 3600,
          user: { id: 'u-rest-1', email: 'rest@example.com', user_metadata: { username: 'Rest Student' } },
        }),
      };
    },
    setup: (ctx) => { buildLiveHomeFixture(ctx); buildLiveDialogFixture(ctx); },
  });
  env.location.href = 'https://www.banglaexampreparation.in/#signup';
  env.run();
  env.document.getElementById('bep-su-name').value = 'Rest Student';
  env.document.getElementById('bep-su-email').value = 'rest@example.com';
  env.document.getElementById('bep-su-password').value = 'Secret123';
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  await flushAsync();
  await flushAsync();

  assert.equal(
    capturedUrl,
    'https://hebeqacyfoljzrpyjbtr.supabase.co/auth/v1/signup?redirect_to=https%3A%2F%2Fwww.banglaexampreparation.in%2F'
  );
  assert.equal(capturedHeaders.apikey, 'sb_publishable_AOSenLxyrOUOqOWS9T7xtA_C6x8xxVJ');
  assert.equal(capturedHeaders.Authorization, 'Bearer sb_publishable_AOSenLxyrOUOqOWS9T7xtA_C6x8xxVJ');
  assert.deepEqual(capturedBody.data, { username: 'Rest Student' });
  const stored = JSON.parse(env.localStorage.getItem(STORAGE_KEY));
  assert.equal(stored.access_token, 'rest-access-tok');
  assert.equal(stored.refresh_token, 'rest-refresh-tok');
  assert.equal(stored.token_type, 'bearer');
  assert.equal(stored.expires_in, 3600);
  assert.equal(typeof stored.expires_at, 'number');
  assert.equal(stored.user.id, 'u-rest-1');
  assert.equal(env.location.href, 'https://www.banglaexampreparation.in/');
  assert.equal(env.consoleLogs.length, 0);

  // 2) Email confirmation required (session == null) -> NO storage write, NO redirect
  env = createDocumentEnvironment({
    windowExtras: { __bepSupabaseLoader: async () => null },
    fetchImpl: async () => ({
      ok: true,
      text: async () => JSON.stringify({
        id: 'u-confirm-1',
        email: 'confirm@example.com',
        identities: [{ id: 'id-1' }],
      }),
    }),
    setup: (ctx) => { buildLiveHomeFixture(ctx); buildLiveDialogFixture(ctx); },
  });
  env.location.href = 'https://www.banglaexampreparation.in/#stay';
  env.run();
  env.document.getElementById('bep-su-name').value = 'Confirm User';
  env.document.getElementById('bep-su-email').value = 'confirm@example.com';
  env.document.getElementById('bep-su-password').value = 'Secret123';
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  await flushAsync();
  await flushAsync();
  assert.equal(env.localStorage.getItem(STORAGE_KEY), null);
  assert.equal(env.location.href, 'https://www.banglaexampreparation.in/#stay');
  assert.equal(env.document.getElementById('bep-su-msg').getAttribute('data-state'), 'success');
  assert.match(env.document.getElementById('bep-su-msg').textContent, /check your email to confirm/i);

  // 3) Duplicate email error -> real error shown, NEVER misleading "course selection" blocker
  env = createDocumentEnvironment({
    windowExtras: { __bepSupabaseLoader: async () => null },
    fetchImpl: async () => ({
      ok: false,
      text: async () => JSON.stringify({
        code: 422,
        error_code: 'user_already_exists',
        msg: 'User already registered',
      }),
    }),
    setup: (ctx) => { buildLiveHomeFixture(ctx); buildLiveDialogFixture(ctx); },
  });
  env.run();
  env.document.getElementById('bep-su-name').value = 'Dup User';
  env.document.getElementById('bep-su-email').value = 'dup@example.com';
  env.document.getElementById('bep-su-password').value = 'Secret123';
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  await flushAsync();
  await flushAsync();
  const dupMsg = env.document.getElementById('bep-su-msg');
  assert.equal(dupMsg.getAttribute('data-state'), 'error');
  assert.match(dupMsg.textContent, /already registered/i);
  assert.doesNotMatch(dupMsg.textContent, /course selection/i);

  // 4) Invalid inputs rejected client-side without any network call
  let callCount = 0;
  env = createDocumentEnvironment({
    windowExtras: { __bepSupabaseLoader: async () => null },
    fetchImpl: async () => {
      callCount++;
      return { ok: true, text: async () => '{}' };
    },
    setup: (ctx) => { buildLiveHomeFixture(ctx); buildLiveDialogFixture(ctx); },
  });
  env.run();
  env.document.getElementById('bep-su-name').value = 'Bad Email';
  env.document.getElementById('bep-su-email').value = 'not-an-email';
  env.document.getElementById('bep-su-password').value = 'Secret123';
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  assert.equal(callCount, 0);
  assert.match(env.document.getElementById('bep-su-msg').textContent, /valid email/i);

  env.document.getElementById('bep-su-email').value = 'good@example.com';
  env.document.getElementById('bep-su-password').value = '123';
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  assert.equal(callCount, 0);
  assert.match(env.document.getElementById('bep-su-msg').textContent, /6 characters/i);

  // 5) Double-submit race guard sends only ONE network request
  let resolveSlowFetch;
  let fetchCalls = 0;
  env = createDocumentEnvironment({
    windowExtras: { __bepSupabaseLoader: async () => null },
    fetchImpl: () => {
      fetchCalls++;
      return new Promise((resolve) => { resolveSlowFetch = resolve; });
    },
    setup: (ctx) => { buildLiveHomeFixture(ctx); buildLiveDialogFixture(ctx); },
  });
  env.run();
  env.document.getElementById('bep-su-name').value = 'Race User';
  env.document.getElementById('bep-su-email').value = 'race@example.com';
  env.document.getElementById('bep-su-password').value = 'Secret123';
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  env.document.getElementById('bep-su-form').dispatchEvent({ type: 'submit' });
  await flushAsync();
  assert.equal(fetchCalls, 1, 'Double submit must send ONLY one signup request');
  resolveSlowFetch({
    ok: true,
    text: async () => JSON.stringify({ id: 'u-race-1', identities: [{ id: 'id-r' }] }),
  });
  await flushAsync();
  await flushAsync();
  assert.equal(env.document.getElementById('bep-su-submit').disabled, false);
  assert.equal(env.consoleLogs.length, 0);
});

test('screenshot regression: confirmed session closes stale open signup dialog, resists repeated observer passes, and shows all 11 courses', () => {
  let dlg;
  let env = createDocumentEnvironment({
    setup: (ctx) => {
      // Header STILL shows stale "Login / Sign Up" (delayed website SDK hydration)
      buildLiveHomeFixture(ctx, { ownedIndices: [] });
      dlg = buildLiveDialogFixture(ctx, { startInSignup: false });
      dlg.dialog.setAttribute('open', 'open');
      // Simulate stale injected signup panel & hero already sitting in DOM
      const staleHero = new FakeElement('div', { id: 'bep-auth-hero' });
      const staleSu = new FakeElement('div', { id: 'bep-app-signup-panel' });
      dlg.dialog.appendChild(staleHero);
      dlg.dialog.appendChild(staleSu);
      ctx.html.setAttribute('data-bep-auth-active', '1');
      ctx.html.setAttribute('data-bep-auth-mode', 'signup');
      // Real Supabase session EXISTS in shared storage
      ctx.localStorage = null;
    },
  });
  env.seedSession({ userId: 'u-new-student-1' });

  // First pass reconciles immediately to signed_in, closes stale dialog, clears takeover UI
  const res1 = env.run();
  assert.equal(res1.authState, 'signed_in');
  assert.equal(res1.sessionVerified, true);
  assert.equal(res1.authJustCompleted, true);
  assert.equal(res1.authModalOpen, false);
  assert.equal(res1.authMode, 'none');
  assert.equal(res1.eligibleCourses, 11);
  assert.equal(res1.styledCourses, 11);
  assert.equal(dlg.dialog.open, false, 'Stale dialog#bep-account MUST be closed on confirmed session');
  assert.equal(env.document.getElementById('bep-app-signup-panel'), null);
  assert.equal(env.document.getElementById('bep-auth-hero'), null);
  assert.equal(env.document.documentElement.getAttribute('data-bep-auth-active'), null);
  assert.equal(env.runAutoLogin(), 'already_signed_in', 'Auto-login MUST NEVER reopen signup for signed-in user');

  // Repeated observer / delayed hydration passes MUST NEVER re-open or re-inject signup
  dlg.dialog.setAttribute('open', 'open'); // simulate delayed callback trying to reopen stale form
  const res2 = env.run();
  const res3 = env.run();
  assert.equal(res2.authState, 'signed_in');
  assert.equal(res2.authJustCompleted, false);
  assert.equal(res2.authModalOpen, false);
  assert.equal(res3.authModalOpen, false);
  assert.equal(dlg.dialog.open, false, 'Stale form reopened by delayed callback must stay closed');
  assert.equal(env.document.getElementById('bep-app-signup-panel'), null);

  // Verify stylesheet prevents #bep-switch / #bep-reset from overriding data-bep-orig-form-hidden
  const styleText = env.document.getElementById('bep-app-style').textContent;
  assert.ok(styleText.includes('#bep-switch:not([data-bep-orig-form-hidden="1"])'));
  assert.ok(styleText.includes('#bep-reset:not([data-bep-orig-form-hidden="1"])'));
  assert.ok(styleText.includes('dialog#bep-account > *:not(#bep-auth-hero):not(#bep-app-signup-panel)'));
});

test('video regression: repeated polling passes NEVER flicker between Create Account and Reset your password / Student login', () => {
  let dlg;
  const env = createDocumentEnvironment({
    setup: (ctx) => {
      buildLiveHomeFixture(ctx, { ownedIndices: [] });
      dlg = buildLiveDialogFixture(ctx, { startInSignup: false });
      dlg.dialog.setAttribute('open', 'open');
    },
  });
  // Emulate real Android WebView computed style: descendants inside [data-bep-orig-form-hidden="1"] are hidden
  const origGetComputedStyle = env.window.getComputedStyle;
  env.window.getComputedStyle = (el) => {
    let cur = el;
    while (cur) {
      if (cur.getAttribute && cur.getAttribute('data-bep-orig-form-hidden') === '1') {
        return { display: 'none', visibility: 'hidden', opacity: '0', position: 'static' };
      }
      cur = cur.parentElement;
    }
    return origGetComputedStyle(el);
  };

  for (let tick = 1; tick <= 10; tick++) {
    const res = env.run();
    assert.equal(res.authState, 'signed_out', `tick ${tick}: authState`);
    assert.equal(res.authModalOpen, true, `tick ${tick}: authModalOpen`);
    assert.equal(res.authMode, 'signup', `tick ${tick}: MUST stay on signup, never flicker to reset`);
    assert.ok(env.document.getElementById('bep-app-signup-panel'), `tick ${tick}: signup panel must stay mounted`);
    assert.equal(env.document.getElementById('bep-back-to-signup-btn'), null, `tick ${tick}: must never inject Back to Sign up`);
    assert.equal(dlg.heading.getAttribute('data-bep-orig-form-hidden'), '1', `tick ${tick}: #bep-heading stays hidden`);
    assert.equal(dlg.switchBtn.getAttribute('data-bep-orig-form-hidden'), '1', `tick ${tick}: #bep-switch stays hidden`);
    assert.equal(dlg.resetBtn.getAttribute('data-bep-orig-form-hidden'), '1', `tick ${tick}: #bep-reset stays hidden`);
    assert.ok(
      env.document.getElementById('bep-auth-hero').innerHTML.includes('Create your free student account'),
      `tick ${tick}: hero subtitle must never say Reset your password`
    );
  }
});

test('auth state machine handles loading hydration, login transition, profile preservation, and logout reset', () => {
  // 1) Loading state (no stored session AND header not hydrated yet) -> MUST NOT open signup prematurely
  let env = createDocumentEnvironment({
    setup: ({ body }) => {
      // No header auth buttons yet
      buildLiveDialogFixture({ body });
    },
  });
  let res = env.run();
  assert.equal(res.authState, 'loading');
  assert.equal(res.authModalOpen, false);
  assert.equal(env.runAutoLogin(), 'not_ready');

  // 2) Existing-user login via live dialog writes session -> next pass closes login & goes Home
  let dlg;
  env = createDocumentEnvironment({
    setup: (ctx) => {
      buildLiveHomeFixture(ctx, { ownedIndices: [] });
      dlg = buildLiveDialogFixture(ctx, { startInSignup: false });
      dlg.dialog.setAttribute('open', 'open');
    },
  });
  res = env.run();
  assert.equal(res.authState, 'signed_out');
  assert.equal(res.authModalOpen, true);
  // Live login succeeds and writes real Supabase session
  env.seedSession({ userId: 'u-existing-1' });
  res = env.run();
  assert.equal(res.authState, 'signed_in');
  assert.equal(res.authJustCompleted, true);
  assert.equal(res.authModalOpen, false);
  assert.equal(dlg.dialog.open, false);

  // 3) Signed-in user opens My account profile modal -> stays OPEN untouched
  const profileDiv = dlg.dialog.querySelector('#bep-profile');
  const logoutBtn = dlg.dialog.querySelector('#bep-logout');
  profileDiv.removeAttribute('hidden');
  logoutBtn.removeAttribute('hidden');
  dlg.form.setAttribute('hidden', 'hidden');
  dlg.dialog.setAttribute('open', 'open');
  res = env.run();
  assert.equal(res.authState, 'signed_in');
  assert.equal(res.authModalOpen, false);
  assert.equal(dlg.dialog.open, true, 'Signed-in profile modal MUST stay open');

  // 4) Real Logout clears session -> returns cleanly to signed_out and Sign Up preference
  logoutBtn.click();
  env.localStorage.removeItem('sb-hebeqacyfoljzrpyjbtr-auth-token');
  dlg.form.removeAttribute('hidden');
  profileDiv.setAttribute('hidden', 'hidden');
  logoutBtn.setAttribute('hidden', 'hidden');
  res = env.run();
  assert.equal(res.authState, 'signed_out');
  assert.equal(env.window.__bepPreferredAuthView, 'signup');
  assert.equal(res.authModalOpen, true);
  assert.equal(res.authMode, 'signup');
});

test('authoritative Home entitlement filtering handles 1, 3, and legacy all-pass courses plus Browse toggle', () => {
  // 1 purchased (NORCET = index 10)
  let fixture;
  let env = createDocumentEnvironment({
    setup: (ctx) => { fixture = buildLiveHomeFixture(ctx, { ownedIndices: [10] }); },
  });
  env.seedSession({ userId: 'u-buyer-1' });
  let res = env.run();
  assert.equal(res.authState, 'signed_in');
  assert.equal(res.entitlementMode, 'purchased_only');
  assert.equal(res.ownedCount, 1);
  assert.equal(res.eligibleCourses, 1);
  assert.match(env.document.getElementById('bep-mock-test-heading').textContent, /My Purchased Courses/);
  const browseBtn = env.document.getElementById('bep-browse-more-btn');
  assert.ok(browseBtn);
  assert.equal(browseBtn.textContent, 'Browse other courses');
  assert.equal(fixture.grid.children[0].getAttribute('data-bep-unowned-hidden'), '1');
  assert.equal(fixture.grid.children[10].getAttribute('data-bep-unowned-hidden'), null);

  // Toggle "Browse other courses" -> reveals all 11
  browseBtn.click();
  assert.equal(fixture.grid.children[0].getAttribute('data-bep-unowned-hidden'), null);
  assert.equal(browseBtn.textContent, 'Show my courses only');
  assert.match(env.document.getElementById('bep-mock-test-heading').textContent, /Mock Test Series/);

  // Toggle back -> purchased only
  browseBtn.click();
  assert.equal(fixture.grid.children[0].getAttribute('data-bep-unowned-hidden'), '1');
  assert.equal(browseBtn.textContent, 'Browse other courses');

  // Multiple purchased (3 courses)
  env = createDocumentEnvironment({
    setup: (ctx) => { fixture = buildLiveHomeFixture(ctx, { ownedIndices: [0, 7, 10] }); },
  });
  env.seedSession({ userId: 'u-buyer-3' });
  res = env.run();
  assert.equal(res.entitlementMode, 'purchased_only');
  assert.equal(res.ownedCount, 3);
  assert.equal(res.eligibleCourses, 3);

  // Legacy all-pass retains all 11 with NO Browse other courses button
  env = createDocumentEnvironment({
    setup: (ctx) => { fixture = buildLiveHomeFixture(ctx, { allPass: true }); },
  });
  env.seedSession({ userId: 'u-legacy-1' });
  res = env.run();
  assert.equal(res.entitlementMode, 'legacy_all_pass');
  assert.equal(res.eligibleCourses, 11);
  assert.equal(env.document.getElementById('bep-browse-more-btn'), null);
});

test('course list page labels authoritative Mock Test 1 Free, keeps Test 2+ locked, and reports server-locked Test 1', () => {
  // Authoritative Free Mock Test 1 + Locked Mock Test 2
  let t1;
  let t2;
  let env = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/norcet-12.html',
    setup: ({ body }) => {
      t1 = new FakeElement('a', { href: 'https://www.banglaexampreparation.in/quiz/1', 'data-free': 'true' }, 'Mock Test 1');
      t2 = new FakeElement('a', { href: 'https://www.banglaexampreparation.in/pay/2', 'data-locked': 'true' }, 'Mock Test 2 ₹199');
      body.appendChild(t1);
      body.appendChild(t2);
    },
  });
  let res = env.run();
  assert.equal(res.firstTestServerLocked, false);
  assert.equal(t1.querySelector('.bep-test-free-badge').textContent, 'Free');
  assert.equal(t2.querySelector('.bep-test-locked-badge').textContent, 'Locked');
  assert.equal(t2.getAttribute('href'), 'https://www.banglaexampreparation.in/pay/2');

  // Server-locked Mock Test 1 -> must NOT be labeled Free, reports discrepancy
  env = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jemscn-2026.html',
    setup: ({ body }) => {
      t1 = new FakeElement('a', { href: 'https://www.banglaexampreparation.in/pay/1', 'data-locked': 'true' }, 'Mock Test 1 ₹199');
      body.appendChild(t1);
    },
  });
  res = env.run();
  assert.equal(res.firstTestServerLocked, true);
  assert.equal(t1.querySelector('.bep-test-free-badge'), null);
  assert.equal(t1.querySelector('.bep-test-locked-badge').textContent, 'Locked • ₹199');
});

test('paywall modals and Razorpay checkout overlay stay untouched with body overflow preserved', () => {
  let paywallModal;
  let paywallTextBtn;
  let rzpContainer;
  const env = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-2026.html',
    setup: ({ body }) => {
      paywallModal = new FakeElement('div', { class: 'modal-overlay', role: 'dialog', 'aria-modal': 'true' });
      paywallTextBtn = new FakeElement(
        'div',
        { class: 'mock-test-paywall' },
        'Unlock All Mock Tests Only Mock Test 1 is free. Pay ₹199 once to unlock all mock tests.'
      );
      paywallModal.appendChild(paywallTextBtn);
      body.appendChild(paywallModal);
    },
  });

  // 1) Paywall modal mentioning "Mock Test 1" & "₹199" MUST NOT get test-card badges or firstTestServerLocked
  let res = env.run();
  assert.equal(res.firstTestServerLocked, false);
  assert.equal(paywallTextBtn.classList.contains('bep-test-card'), false);
  assert.equal(paywallTextBtn.querySelector('.bep-test-locked-badge'), null);
  assert.equal(paywallModal.getAttribute('data-bep-fullwidth'), null);

  // Verify inner CSS rules back off when data-bep-razorpay-active="1"
  const styleText = env.document.getElementById('bep-app-style').textContent;
  assert.ok(styleText.includes('html[data-bep-page="inner"]:not([data-bep-razorpay-active="1"])'));

  // 2) Razorpay inline checkout overlay opens and locks body overflow -> script backs off completely
  rzpContainer = new FakeElement('div', { class: 'razorpay-container' });
  const rzpIframe = new FakeElement('iframe', { src: 'https://api.razorpay.com/v1/checkout/public', class: 'razorpay-checkout-frame' });
  rzpContainer.appendChild(rzpIframe);
  env.document.body.appendChild(rzpContainer);
  env.document.body.style.overflow = 'hidden';

  res = env.run();
  assert.equal(res.razorpayActive, true);
  assert.equal(env.document.documentElement.getAttribute('data-bep-razorpay-active'), '1');
  assert.equal(env.document.body.style.overflow, 'hidden', 'Must preserve body overflow locked by Razorpay');

  // 3) Razorpay closes -> data-bep-razorpay-active cleared cleanly
  env.document.body.removeChild(rzpContainer);
  res = env.run();
  assert.equal(res.razorpayActive, false);
  assert.equal(env.document.documentElement.getAttribute('data-bep-razorpay-active'), null);
});

test('Home removes Breaking News container, stale chrome, and preceding blank spacers while keeping inner articles untouched and 11 tiles intact', () => {
  let wrapper;
  let breaking;
  let staleTop;
  let spacerBr;
  let grid;
  const env = createDocumentEnvironment({
    setup: (ctx) => {
      const { body } = ctx;
      wrapper = new FakeElement('div', { class: 'news-widget-outer', style: 'margin:16px;padding:12px;' });
      breaking = new FakeElement('div', { class: 'breaking-news-box' });
      staleTop = new FakeElement('div', { class: 'bep-breaking-top' });
      staleTop.appendChild(new FakeElement('span', { class: 'bep-breaking-badge' }, 'BREAKING NEWS'));
      breaking.appendChild(staleTop);
      breaking.appendChild(
        new FakeElement('a', { href: 'https://www.banglaexampreparation.in/2026/01/notice.html' }, 'DLSA Kolkata Recruitment 2026')
      );
      wrapper.appendChild(breaking);
      body.appendChild(wrapper);

      const html2 = new FakeElement('div', { id: 'HTML2' });
      spacerBr = new FakeElement('br');
      html2.appendChild(spacerBr);
      grid = new FakeElement('div', { class: 'grid grid-cols-2' });
      const titles = [
        ['https://www.banglaexampreparation.in/p/jenpas-ug-2026.html', 'JENPAS-UG 2026'],
        ['https://www.banglaexampreparation.in/p/anm-gnm-2026.html', 'ANM GNM 2026'],
        ['https://www.banglaexampreparation.in/p/culet-2026.html', 'CULET 2026'],
        ['https://www.banglaexampreparation.in/p/jeca-2026.html', 'JECA 2026'],
        ['https://www.banglaexampreparation.in/p/jelet-2026.html', 'JELET 2026'],
        ['https://www.banglaexampreparation.in/p/jemscn-2026.html', 'JEMScN 2026'],
        ['https://www.banglaexampreparation.in/p/jepbn-2026.html', 'JEPBN 2026'],
        ['https://www.banglaexampreparation.in/p/aibe-21-2026.html', 'AIBE (21) 2026'],
        ['https://www.banglaexampreparation.in/p/pharmacist.html', 'Pharmacist Grade-III MockTest'],
        ['https://www.banglaexampreparation.in/p/wb-cho.html', 'WB CHO MockTest'],
        ['https://www.banglaexampreparation.in/p/norcet-12.html', 'NORCET 12 MockTest'],
      ];
      titles.forEach(([href, title]) => {
        grid.appendChild(new FakeElement('a', { href }, title));
      });
      html2.appendChild(grid);
      body.appendChild(html2);
    },
  });

  const res = env.run();
  assert.equal(res.breakingHidden, true);
  assert.equal(res.breakingStyled, false);
  assert.equal(res.styledCourses, 11);

  // Breaking news box AND its pure wrapper ancestor are collapsed completely with zero height/margin/padding
  assert.equal(breaking.getAttribute('data-bep-hide'), 'breaking');
  assert.equal(breaking.style.getPropertyValue('display'), 'none');
  assert.equal(breaking.style.getPropertyValue('height'), '0');
  assert.equal(breaking.style.getPropertyValue('margin'), '0');
  assert.equal(breaking.style.getPropertyValue('padding'), '0');
  assert.equal(wrapper.getAttribute('data-bep-hide'), 'breaking');
  assert.equal(wrapper.style.getPropertyValue('display'), 'none');
  assert.equal(wrapper.style.getPropertyValue('margin'), '0');
  assert.equal(wrapper.style.getPropertyValue('padding'), '0');
  assert.equal(env.document.querySelector('.bep-breaking-top'), null);
  assert.equal(env.document.querySelector('.bep-breaking-badge'), null);
  assert.equal(env.document.querySelector('.bep-breaking-chevron'), null);

  // Blank spacer directly before Mock Test Series heading is collapsed
  assert.ok(spacerBr.classList.contains('bep-empty-spacer'));
  assert.equal(spacerBr.style.getPropertyValue('display'), 'none');

  // Heading sits cleanly at top with compact 6px spacing and all 11 course tiles stay styled & linked
  const styleText = env.document.getElementById('bep-app-style').textContent;
  assert.ok(styleText.includes('padding-top:0!important'));
  assert.ok(styleText.includes('padding:6px 12px 10px 12px!important'));
  assert.ok(styleText.includes('html[data-bep-page="home"] [data-bep-hide="breaking"]'));
  assert.equal(grid.querySelectorAll('.bep-course-card').length, 11);

  // Repeated runs remain idempotent
  const res2 = env.run();
  assert.equal(res2.styledCourses, 11);
  assert.equal(res2.breakingStyled, false);
  assert.equal(env.document.querySelector('.bep-breaking-badge'), null);

  // Inner article page MUST keep its own content / breaking-related markup untouched
  let articleBody;
  const articleEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/2026/01/dlsa-notice.html',
    setup: ({ body }) => {
      articleBody = new FakeElement('div', { class: 'breaking-news-box' }, 'Breaking News: Full Article Content');
      body.appendChild(articleBody);
    },
  });
  const articleRes = articleEnv.run();
  assert.equal(articleRes.isHome, false);
  assert.equal(articleRes.breakingHidden, false);
  assert.equal(articleBody.getAttribute('data-bep-hide'), null);
  assert.notEqual(articleBody.style.getPropertyValue('display'), 'none');
});

test('Home eliminates blank strip across EXACT live Blogger nested wrappers (container, min-h-screen, #header, main.p-4, #main-widgets, #HTML1, #HTML2 .widget-content.mt-6) including delayed mutations', () => {
  let container;
  let minHScreen;
  let headerSection;
  let mainEl;
  let mainWidgets;
  let html1;
  let html1Card;
  let ticker;
  let html2;
  let html2Content;
  let grid;
  const expectedHrefs = [
    'https://www.banglaexampreparation.in/p/blog-page_15.html',
    'https://www.banglaexampreparation.in/p/blog-page_570.html',
    'https://www.banglaexampreparation.in/p/blog-page_78.html',
    'https://www.banglaexampreparation.in/p/blog-page_845.html',
    'https://www.banglaexampreparation.in/p/blog-page_684.html',
    'https://www.banglaexampreparation.in/p/banglaexampreparation-jemscn-mock-test.html',
    'https://www.banglaexampreparation.in/p/jepbn-2026-free-mocktest.html',
    'https://www.banglaexampreparation.in/p/banglaexampreparation-aibe-20-2025-mock.html',
    'https://www.banglaexampreparation.in/p/banglaexampreparation-pharmacist-grade.html',
    'https://www.banglaexampreparation.in/p/blog-page_241.html',
    'https://www.banglaexampreparation.in/p/blog-page_329.html',
  ];
  const titles = [
    'JENPAS-UG 2026', 'ANM GNM 2026', 'CULET 2026', 'JECA 2026',
    'JELET 2026', 'JEMScN 2026', 'JEPBN 2026', 'AIBE (21) 2026',
    'Pharmacist Grade-III MockTest', 'WB CHO MockTest', 'NORCET 12 MockTest',
  ];

  const env = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/?m=1',
    setup: ({ body }) => {
      container = new FakeElement('div', { class: 'container mx-auto max-w-5xl' });
      minHScreen = new FakeElement('div', { class: 'bg-white shadow-xl min-h-screen' });

      headerSection = new FakeElement('div', { id: 'header', class: 'header section' });
      const headerWidget = new FakeElement('div', { id: 'Header1', class: 'widget Header' });
      headerWidget.appendChild(new FakeElement('header', { class: 'p-4 bg-gray-800 sticky top-0' }, 'BanglaExampreparation'));
      headerSection.appendChild(headerWidget);
      minHScreen.appendChild(headerSection);

      mainEl = new FakeElement('main', { class: 'p-4 md:p-6 lg:p-8', style: 'padding-top:16px;' });
      mainWidgets = new FakeElement('div', { id: 'main-widgets', class: 'section', style: 'margin-top:12px;padding-top:8px;' });

      // Exact live Breaking News #HTML1 structure (label is "BREAKING", NOT "BREAKING NEWS")
      html1 = new FakeElement('div', { id: 'HTML1', class: 'widget HTML', style: 'margin-top:8px;padding-top:8px;' });
      const html1Content = new FakeElement('div', { class: 'widget-content' });
      html1Card = new FakeElement('div', { class: 'flex items-center bg-white p-2 rounded-xl shadow-lg border border-gray-200', style: 'padding:8px;border:1px solid #e5e7eb;' });
      const badge = new FakeElement('span', { class: 'breaking-badge bg-red-600' }, 'BREAKING');
      const headlineWin = new FakeElement('div', { class: 'headline-window h-6' });
      ticker = new FakeElement('div', { id: 'breaking-ticker', class: 'ticker-wrap' });
      const tickerMove = new FakeElement('div', { id: 'ticker-move-container', class: 'ticker-move' });
      tickerMove.appendChild(new FakeElement('a', { href: '#recent-posts-title' }, 'সর্বশেষ পোস্ট দেখুন'));
      ticker.appendChild(tickerMove);
      headlineWin.appendChild(ticker);
      html1Card.appendChild(badge);
      html1Card.appendChild(headlineWin);
      html1Content.appendChild(html1Card);
      html1.appendChild(html1Content);
      mainWidgets.appendChild(html1);

      // Exact live #HTML2 with .mt-6 (24px top margin!)
      html2 = new FakeElement('div', { id: 'HTML2', class: 'widget HTML' });
      html2Content = new FakeElement('div', { class: 'widget-content mt-6', style: 'margin-top:24px;' });
      grid = new FakeElement('div', { class: 'grid grid-cols-2 md:grid-cols-4 gap-4' });
      expectedHrefs.forEach((href, idx) => {
        grid.appendChild(new FakeElement('a', { href }, titles[idx]));
      });
      html2Content.appendChild(grid);
      html2.appendChild(html2Content);
      mainWidgets.appendChild(html2);

      mainEl.appendChild(mainWidgets);
      minHScreen.appendChild(mainEl);
      container.appendChild(minHScreen);
      body.appendChild(container);
    },
  });

  const res = env.run();
  assert.equal(res.isHome, true);
  assert.equal(res.breakingHidden, true);
  assert.equal(res.styledCourses, 11);

  // Header wrapper, #HTML1, AND its inner white p-2/border breaking card MUST all be collapsed
  assert.equal(headerSection.getAttribute('data-bep-hide'), 'header');
  assert.equal(html1.getAttribute('data-bep-hide'), 'breaking');
  assert.equal(html1.style.getPropertyValue('display'), 'none');
  assert.equal(html1.style.getPropertyValue('height'), '0');
  assert.equal(html1.style.getPropertyValue('margin'), '0');
  assert.equal(html1.style.getPropertyValue('padding'), '0');
  assert.equal(html1Card.style.getPropertyValue('display'), 'none');
  assert.equal(html1Card.style.getPropertyValue('padding'), '0');
  assert.equal(html1Card.style.getPropertyValue('border'), '0');
  assert.equal(ticker.style.getPropertyValue('display'), 'none');

  // Every ancestor between #bep-mock-test-heading and <body> MUST have 0 top margin/padding/border
  for (const [name, node] of [
    ['container', container],
    ['minHScreen', minHScreen],
    ['main', mainEl],
    ['mainWidgets', mainWidgets],
    ['html2', html2],
    ['html2Content', html2Content],
  ]) {
    assert.equal(node.style.getPropertyValue('margin-top'), '0', `${name} margin-top must be 0`);
    assert.equal(node.style.getPropertyValue('padding-top'), '0', `${name} padding-top must be 0`);
    assert.equal(node.style.getPropertyValue('border-top'), '0', `${name} border-top must be 0`);
  }
  assert.equal(minHScreen.style.getPropertyValue('min-height'), '0');

  // Stylesheet explicitly covers main.p-4, #main-widgets, #HTML1, #HTML2 .widget-content.mt-6, and 6px heading padding
  const styleText = env.document.getElementById('bep-app-style').textContent;
  assert.ok(styleText.includes('html[data-bep-page="home"] body > .container main'));
  assert.ok(styleText.includes('html[data-bep-page="home"] #main-widgets'));
  assert.ok(styleText.includes('html[data-bep-page="home"] #HTML1'));
  assert.ok(styleText.includes('html[data-bep-page="home"] #HTML2 .widget-content.mt-6'));
  assert.ok(styleText.includes('padding:6px 12px 10px 12px!important'));
  assert.ok(!styleText.includes('translateY(-'), 'Must NEVER use negative translation');

  // Simulate delayed empty wrapper injection + site mutating margin-top/padding-top back on
  const delayedSpacer = new FakeElement('div', { class: 'empty-banner-slot', style: 'height:60px;margin:16px;' }, '   ');
  mainWidgets.insertBefore(delayedSpacer, html2);
  mainEl.style.setProperty('padding-top', '16px');
  html2Content.style.setProperty('margin-top', '24px');

  env.run();
  assert.equal(delayedSpacer.style.getPropertyValue('display'), 'none');
  assert.equal(delayedSpacer.style.getPropertyValue('height'), '0');
  assert.equal(mainEl.style.getPropertyValue('padding-top'), '0');
  assert.equal(html2Content.style.getPropertyValue('margin-top'), '0');

  // All 11 course links, icons, and exact hrefs remain 100% preserved
  const cards = grid.querySelectorAll('.bep-course-card');
  assert.equal(cards.length, 11);
  cards.forEach((card, idx) => {
    assert.equal(card.getAttribute('href'), expectedHrefs[idx], `href mismatch on card #${idx}`);
  });
});

// ---- Duplicate paywall suppression (one-shot explicit checkout handoff) ----
function extractClearCheckoutJs() {
  const m = kotlinSrc.match(
    /val CLEAR_CHECKOUT_TRANSITION_JS: String =\s*"""([\s\S]*?)"""\s*\.trimIndent\(\)/
  );
  assert.ok(m, 'Could not extract CLEAR_CHECKOUT_TRANSITION_JS');
  return m[1];
}

test('Checkout transition: explicit course Pay Now suppresses redundant 2nd modal, guards rapid taps, and reveals Razorpay', () => {
  const sharedSession = new Map();
  let coursePayBtn;
  let courseLink2;
  let sitePayCalls = 0;

  const courseEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: sharedSession,
    setup: ({ body }) => {
      const card = new FakeElement('div');
      card.appendChild(new FakeElement('h3', {}, 'JENPAS 2026 Special Mock Test 2'));
      courseLink2 = new FakeElement('a', { href: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html' }, 'Click Here');
      card.appendChild(courseLink2);
      body.appendChild(card);

      const dlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      coursePayBtn = new FakeElement('button', { id: 'pass-pay', type: 'button' }, 'Pay ₹199 Now');
      coursePayBtn.addEventListener('click', () => { sitePayCalls++; });
      dlg.appendChild(coursePayBtn);
      dlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      dlg.appendChild(new FakeElement('button', { id: 'pass-close' }, 'Close'));
      body.appendChild(dlg);
    },
  });
  courseEnv.seedSession();
  const cRes = courseEnv.run();
  assert.equal(cRes.checkoutTransitionActive, false);

  // User taps Test 2, then explicitly taps Pay ₹199 Now ONCE, then rapidly double-taps
  courseLink2.click();
  coursePayBtn.click();
  assert.equal(sitePayCalls, 1, 'First explicit Pay click MUST reach site handler');
  assert.equal(coursePayBtn.getAttribute('data-bep-pay-busy'), '1');
  assert.ok(sharedSession.has('__bep_app_pending_checkout_v1'), 'One-shot record must be saved');

  coursePayBtn.click();
  assert.equal(sitePayCalls, 1, 'Rapid duplicate Pay click MUST be blocked');

  // Now protected test page opens with #bep-pay (auto-start proven)
  let testPayBtn;
  let testDlg;
  const testEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: sharedSession,
    setup: ({ body }) => {
      const prot = new FakeElement('section', { 'data-bep-protected': '1' });
      prot.appendChild(new FakeElement('p', { id: 'pass-note' }, ''));
      body.appendChild(prot);
      testDlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      testPayBtn = new FakeElement('button', { id: 'pass-pay', type: 'button' }, 'Pay ₹199 Now');
      testPayBtn.disabled = true;
      testDlg.appendChild(testPayBtn);
      testDlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      testDlg.appendChild(new FakeElement('button', { id: 'pass-close' }, 'Close'));
      body.appendChild(testDlg);
    },
  });
  testEnv.seedSession();
  const tRes = testEnv.run();
  assert.equal(tRes.checkoutTransitionActive, true);
  assert.equal(tRes.checkoutTransitionReason, 'proven_bep_pay');
  assert.equal(testEnv.document.documentElement.getAttribute('data-bep-checkout-transition'), '1');
  assert.ok(testEnv.document.getElementById('bep-checkout-transition-pill'), 'Compact transition message must appear');
  // Dialog is still open/intact for site JS (never closed or removed by app script)
  assert.equal(testDlg.open, true);

  // Even after site strips #bep-pay with history.replaceState, auto-start remains suppressed
  testEnv.location.hash = '';
  const tRes2 = testEnv.run();
  assert.equal(tRes2.checkoutTransitionActive, true);

  // Razorpay opens -> clears suppression and one-shot state immediately, Razorpay untouched
  const rzp = new FakeElement('div', { class: 'razorpay-container' });
  testEnv.document.body.appendChild(rzp);
  const tRes3 = testEnv.run();
  assert.equal(tRes3.razorpayActive, true);
  assert.equal(tRes3.checkoutTransitionActive, false);
  assert.equal(tRes3.checkoutTransitionReason, 'razorpay_opened');
  assert.equal(testEnv.document.documentElement.getAttribute('data-bep-checkout-transition'), null);
  assert.equal(testEnv.document.getElementById('bep-checkout-transition-pill'), null);
  assert.equal(sharedSession.has('__bep_app_pending_checkout_v1'), false);
});

test('Checkout transition: direct paid link, different course referrer, and expired record NEVER suppress paywall', () => {
  // 1) Direct paid link (no prior explicit course Pay click)
  const directEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    setup: ({ body }) => {
      body.appendChild(new FakeElement('section', { 'data-bep-protected': '1' }));
      const dlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      dlg.appendChild(new FakeElement('button', { id: 'pass-pay' }, 'Pay ₹199 Now'));
      dlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      body.appendChild(dlg);
    },
  });
  const directRes = directEnv.run();
  assert.equal(directRes.checkoutTransitionActive, false);
  assert.equal(directRes.checkoutTransitionReason, 'direct_link');
  assert.equal(directEnv.document.documentElement.getAttribute('data-bep-checkout-transition'), null);

  // 2) Different course referrer mismatch
  const wrongCourseSession = new Map();
  wrongCourseSession.set('__bep_app_pending_checkout_v1', JSON.stringify({
    v: 1,
    origin: 'https://www.banglaexampreparation.in',
    coursePath: '/p/blog-page_15.html',
    testPath: '/p/jenpas-ug-body-font-family-hind_12.html',
    stage: 'clicked',
    expiresAt: Date.now() + 10000,
  }));
  const wrongCourseEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_329.html',
    sharedSessionStorage: wrongCourseSession,
    setup: ({ body }) => {
      body.appendChild(new FakeElement('section', { 'data-bep-protected': '1' }));
      const dlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      dlg.appendChild(new FakeElement('button', { id: 'pass-pay' }, 'Pay ₹199 Now'));
      dlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      body.appendChild(dlg);
    },
  });
  const wrongRes = wrongCourseEnv.run();
  assert.equal(wrongRes.checkoutTransitionActive, false);
  assert.equal(wrongRes.checkoutTransitionReason, 'mismatch');
  assert.equal(wrongCourseSession.has('__bep_app_pending_checkout_v1'), false);

  // 3) Expired pending checkout
  const expiredSession = new Map();
  expiredSession.set('__bep_app_pending_checkout_v1', JSON.stringify({
    v: 1,
    origin: 'https://www.banglaexampreparation.in',
    coursePath: '/p/blog-page_15.html',
    testPath: '/p/jenpas-ug-body-font-family-hind_12.html',
    stage: 'clicked',
    expiresAt: Date.now() - 1000,
  }));
  const expEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: expiredSession,
    setup: ({ body }) => {
      body.appendChild(new FakeElement('section', { 'data-bep-protected': '1' }));
      const dlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      dlg.appendChild(new FakeElement('button', { id: 'pass-pay' }, 'Pay ₹199 Now'));
      dlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      body.appendChild(dlg);
    },
  });
  const expRes = expEnv.run();
  assert.equal(expRes.checkoutTransitionActive, false);
  assert.equal(expiredSession.has('__bep_app_pending_checkout_v1'), false);
});

test('Checkout transition: error, silent exit, already entitled, auth required, and back/cancel restore actionable UI immediately', () => {
  const makeSession = () => {
    const m = new Map();
    m.set('__bep_app_pending_checkout_v1', JSON.stringify({
      v: 1,
      origin: 'https://www.banglaexampreparation.in',
      coursePath: '/p/blog-page_15.html',
      testPath: '/p/jenpas-ug-body-font-family-hind_12.html',
      stage: 'clicked',
      expiresAt: Date.now() + 10000,
    }));
    return m;
  };

  // 1) Error written to #pass-msg restores paywall immediately
  const errSess = makeSession();
  const errEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: errSess,
    setup: ({ body }) => {
      body.appendChild(new FakeElement('section', { 'data-bep-protected': '1' }));
      const dlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      dlg.appendChild(new FakeElement('button', { id: 'pass-pay' }, 'Pay ₹199 Now'));
      dlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      body.appendChild(dlg);
    },
  });
  assert.equal(errEnv.run().checkoutTransitionActive, true);
  errEnv.document.getElementById('pass-msg').textContent = 'Checkout could not load. Please retry.';
  const errAfter = errEnv.run();
  assert.equal(errAfter.checkoutTransitionActive, false);
  assert.equal(errAfter.checkoutTransitionReason, 'error_restored');
  assert.equal(errEnv.document.documentElement.getAttribute('data-bep-checkout-transition'), null);

  // 2) Already entitled (test iframe loaded) clears transition immediately
  const entSess = makeSession();
  const entEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: entSess,
    setup: ({ body }) => {
      const prot = new FakeElement('section', { 'data-bep-protected': '1' });
      prot.appendChild(new FakeElement('iframe', { title: 'Premium mock test' }));
      body.appendChild(prot);
    },
  });
  const entRes = entEnv.run();
  assert.equal(entRes.checkoutTransitionActive, false);
  assert.equal(entRes.checkoutTransitionReason, 'already_entitled');
  assert.equal(entSess.has('__bep_app_pending_checkout_v1'), false);

  // 3) Auth required (dialog#bep-account[open]) clears transition immediately
  const authSess = makeSession();
  const authEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: authSess,
    setup: ({ body }) => {
      body.appendChild(new FakeElement('section', { 'data-bep-protected': '1' }));
      body.appendChild(new FakeElement('dialog', { id: 'bep-account', open: '' }));
    },
  });
  const authRes = authEnv.run();
  assert.equal(authRes.checkoutTransitionActive, false);
  assert.equal(authRes.checkoutTransitionReason, 'auth_required');
  assert.equal(authSess.has('__bep_app_pending_checkout_v1'), false);

  // 4) Silent exit (pay.disabled returns false without Razorpay) clears via timer
  const silentSess = makeSession();
  let silentPay;
  const silentEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: silentSess,
    setup: ({ body }) => {
      body.appendChild(new FakeElement('section', { 'data-bep-protected': '1' }));
      const dlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      silentPay = new FakeElement('button', { id: 'pass-pay' }, 'Pay ₹199 Now');
      silentPay.disabled = true;
      dlg.appendChild(silentPay);
      dlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      body.appendChild(dlg);
    },
  });
  assert.equal(silentEnv.run().checkoutTransitionActive, true);
  silentPay.disabled = false;
  silentEnv.run();
  silentEnv.flushTimers();
  assert.equal(silentEnv.document.documentElement.getAttribute('data-bep-checkout-transition'), null);
  assert.equal(silentSess.has('__bep_app_pending_checkout_v1'), false);

  // 5) Back / CLEAR_CHECKOUT_TRANSITION_JS clears pill, attribute, and sessionStorage
  const clearSess = makeSession();
  const clearEnv = createDocumentEnvironment({
    url: 'https://www.banglaexampreparation.in/p/jenpas-ug-body-font-family-hind_12.html#bep-pay',
    referrer: 'https://www.banglaexampreparation.in/p/blog-page_15.html',
    sharedSessionStorage: clearSess,
    setup: ({ body }) => {
      body.appendChild(new FakeElement('section', { 'data-bep-protected': '1' }));
      const dlg = new FakeElement('dialog', { id: 'pass-dialog', open: '' });
      dlg.appendChild(new FakeElement('button', { id: 'pass-pay' }, 'Pay ₹199 Now'));
      dlg.appendChild(new FakeElement('p', { id: 'pass-msg' }, ''));
      body.appendChild(dlg);
    },
  });
  assert.equal(clearEnv.run().checkoutTransitionActive, true);
  clearEnv.runJs(extractClearCheckoutJs());
  assert.equal(clearEnv.document.documentElement.getAttribute('data-bep-checkout-transition'), null);
  assert.equal(clearEnv.document.getElementById('bep-checkout-transition-pill'), null);
  assert.equal(clearSess.has('__bep_app_pending_checkout_v1'), false);
});


