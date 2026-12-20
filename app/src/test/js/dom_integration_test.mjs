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
  addEventListener(type, fn) {
    if (!this._listeners.has(type)) this._listeners.set(type, []);
    this._listeners.get(type).push(fn);
  }
  dispatchEvent(ev) {
    ev.defaultPrevented = false;
    ev.preventDefault = () => { ev.defaultPrevented = true; };
    ev.stopPropagation = () => { ev._stopped = true; };
    let cur = this;
    while (cur) {
      const fns = cur._listeners.get(ev.type) || [];
      for (const fn of fns) fn.call(cur, ev);
      if (ev._stopped) break;
      cur = cur.parentElement;
    }
  }
  click() {
    this.dispatchEvent({ type: 'click' });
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
  setup,
  windowExtras = {},
  fetchImpl = undefined,
}) {
  const html = new FakeElement('html');
  const head = new FakeElement('head');
  const body = new FakeElement('body');
  html.appendChild(head);
  html.appendChild(body);

  const document = {
    documentElement: html,
    head,
    body,
    createElement: (tag) => new FakeElement(tag),
    getElementById: (id) => html.querySelectorAll('*').find(e => e.id === id) || null,
    querySelector: (sel) => html.querySelector(sel),
    querySelectorAll: (sel) => html.querySelectorAll(sel),
  };

  class FakeMutationObserver {
    constructor(cb) { this.cb = cb; this.connected = false; }
    observe() { this.connected = true; }
    disconnect() { this.connected = false; }
  }

  setup({ document, html, head, body });

  const locationObj = {
    hostname: new URL(url).hostname,
    pathname: new URL(url).pathname,
    href: url,
  };

  const storageMap = new Map();
  const localStorageMock = {
    getItem: (k) => (storageMap.has(k) ? storageMap.get(k) : null),
    setItem: (k, v) => { storageMap.set(String(k), String(v)); },
    removeItem: (k) => { storageMap.delete(String(k)); },
    clear: () => { storageMap.clear(); },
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
      scrollTo: () => {},
      ...windowExtras,
    },
    localStorage: localStorageMock,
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
    setTimeout: () => 0,
    clearTimeout: () => {},
  };
  sandbox.window.document = document;
  const ctx = vm.createContext(sandbox);
  return {
    document,
    window: sandbox.window,
    location: locationObj,
    localStorage: localStorageMock,
    consoleLogs,
    run: () => JSON.parse(vm.runInContext(PRODUCTION_JS, ctx)),
    runAutoLogin: () => vm.runInContext(AUTO_LOGIN_JS, ctx),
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
    ['https://www.banglaexampreparation.in/p/anm-gnm-2026.html', 'ANM GNM\n  2026', false],
    ['https://www.banglaexampreparation.in/p/culet-2026.html', 'CULET 2026', true],
    ['https://www.banglaexampreparation.in/p/jeca-2026.html', 'JECA 2026', false],
    ['https://www.banglaexampreparation.in/p/jelet-2026.html', 'JELET 2026', false],
    ['https://www.banglaexampreparation.in/p/jemscn-2026.html', 'JEMScN 2026', false],
    ['https://www.banglaexampreparation.in/p/jepbn-2026.html', 'JEPBN 2026', false],
    ['https://www.banglaexampreparation.in/p/aibe-21-2026.html', 'AIBE (21) 2026', false],
    ['https://www.banglaexampreparation.in/p/pharmacist.html', 'Pharmacist Grade-III\nMockTest', false],
    ['https://www.banglaexampreparation.in/p/wb-cho.html', 'WB CHO MockTest', true],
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

test('styles ALL 11 direct #HTML2 .grid > a course cards uniformly and excludes social/hidden', () => {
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
  assert.equal(fixture.grid.style.getPropertyValue('padding'), '2px 12px 18px 12px');

  anchors.forEach((a, idx) => {
    const [expectedHref, , hasNew] = fixture.liveCourses[idx];
    assert.equal(a.getAttribute('href'), expectedHref, `href changed on card #${idx}`);
    assert.ok(a.classList.contains('bep-course-card'), `missing card class on card #${idx}`);
    assert.equal(a.querySelector('.bep-card-icon-badge'), null, `should not inject icon badge on card #${idx}`);
    assert.equal(a.querySelector('.bep-card-chevron'), null, `should not inject chevron on card #${idx}`);
    assert.equal(a.style.getPropertyValue('min-height'), '88px', `wrong min-height on card #${idx}`);
    assert.equal(a.style.getPropertyValue('text-align'), 'center', `must center title on card #${idx}`);
    assert.ok(a.style.isImportant('background'), `background must be !important on card #${idx}`);
    assert.equal(a.style.getPropertyValue('background'), '#FFFFFF', `must be clean white card #${idx}`);
    if (hasNew) {
      const badge = a.querySelector('.bep-new-badge');
      assert.ok(badge, `missing New badge on card #${idx}`);
      assert.equal(badge.textContent, 'New');
      assert.ok(a.classList.contains('bep-course-card-new'), `missing extra top padding class on New card #${idx}`);
      assert.equal(a.style.getPropertyValue('padding'), '30px 14px 16px 14px', `New badge needs non-overlapping top padding on card #${idx}`);
    } else {
      assert.equal(a.querySelector('.bep-new-badge'), null, `unexpected New badge on card #${idx}`);
      assert.equal(a.style.getPropertyValue('padding'), '18px 14px', `wrong padding on card #${idx}`);
    }
  });

  assert.equal(fixture.hiddenTile.style.getPropertyValue('display'), 'none');
  assert.ok(!fixture.hiddenTile.classList.contains('bep-course-card'));
  assert.ok(!fixture.tgTile.classList.contains('bep-course-card'));

  env.run();
  env.run();
  anchors.forEach((a, idx) => {
    const [, , hasNew] = fixture.liveCourses[idx];
    assert.equal(a.querySelectorAll('.bep-new-badge').length, hasNew ? 1 : 0, `duplicate New badge on card #${idx}`);
  });
  assert.equal(env.document.querySelectorAll('#bep-mock-test-heading').length, 1);
});

test('styles unclassified future course inside #HTML2 .grid as clean white card and BREAKING news card', () => {
  let card;
  let breaking;
  const env = createDocumentEnvironment({
    setup: ({ body }) => {
      breaking = new FakeElement('div', { class: 'breaking-news-box' }, 'Breaking News: Exam schedule published today');
      body.appendChild(breaking);
      const html2 = new FakeElement('div', { id: 'HTML2' });
      const grid = new FakeElement('div', { class: 'grid grid-cols-2' });
      card = new FakeElement('a', { href: 'https://www.banglaexampreparation.in/p/future-exam.html' }, 'WBCS 2027 Prelims');
      grid.appendChild(card);
      html2.appendChild(grid);
      body.appendChild(html2);
    },
  });

  const res = env.run();
  assert.equal(res.gridFound, true);
  assert.equal(res.eligibleCourses, 1);
  assert.equal(res.styledCourses, 1);
  assert.equal(res.breakingStyled, true);
  assert.ok(card.classList.contains('bep-course-card'));
  assert.equal(card.style.getPropertyValue('background'), '#FFFFFF');
  assert.equal(card.style.getPropertyValue('text-align'), 'center');
  assert.ok(breaking.classList.contains('bep-breaking-strip'));
  assert.equal(breaking.style.getPropertyValue('background'), '#FFFFFF');
  const pill = breaking.querySelector('.bep-breaking-badge');
  assert.ok(pill, 'missing BREAKING pill');
  assert.ok(pill.innerHTML.includes('BREAKING'));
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
