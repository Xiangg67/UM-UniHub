'use strict';
/*
 * UniHub web GUI.
 * This file only displays data. Every rule (sorting, merging duplicates,
 * priorities, reminders, AI, saving files) runs in the Java backend, which
 * this page talks to with fetch() calls to /api/... (see docs/API.md).
 */

const state = { view: 'home', channel: '', category: '', unreadOnly: false, q: '', selectedId: null };

const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => Array.from(document.querySelectorAll(selector));
const field = (form, name) => form.elements.namedItem(name);

// view name -> [page title, subtitle, small label above the title]
const VIEWS = {
  home: ['Home', '', ''],
  inbox: ['Inbox', 'Every notice from Spectrum, WhatsApp and Telegram in one place, most important first.', '// 01 Notices'],
  upcoming: ['Upcoming', 'Reminders UniHub created from the dates in your notices, plus your own.', '// 02 Reminders'],
  digest: ['Daily digest', 'A short AI summary of what needs your attention.', '// 03 AI briefing'],
  sources: ['Sources', 'Where UniHub collects notices from.', '// 04 Inputs'],
  reports: ['Reports', 'Reports are saved as .txt files in the reports folder.', '// 05 Weekly report'],
};
const TRUST_TEXT = { OFFICIAL: 'Official', CONFIRMED: 'Confirmed', UNVERIFIED: 'Unverified', USER_ADDED: 'Added by you' };
const APP_NAMES = { WHATSAPP: 'WhatsApp', TELEGRAM: 'Telegram', ANY: 'Both' };
const BUCKETS = [['OVERDUE', 'Overdue'], ['TODAY', 'Today'], ['THIS_WEEK', 'Next 7 days'], ['LATER', 'Later']];
const AI_TEXT = { READY: 'AI ready', OFFLINE: 'AI offline', NOT_SET_UP: 'AI not set up' };
// words worth highlighting in the "Latest signals" quotes (run on already-escaped text)
const KEY_WORDS = new RegExp('\\b(exams?|quiz(?:zes)?|tests?|midterms?|finals?|deadlines?|due|submit\\w*|submission'
  + '|cancel+ed|postponed|replac\\w+|resched\\w*|moved|venue|today|tomorrow|tonight'
  + '|(?:mon|tues|wednes|thurs|fri|satur|sun)day|\\d{1,2}(?::\\d{2})?\\s?(?:am|pm)|\\d{1,2}:\\d{2}'
  + '|\\d{1,2}\\s(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\w*)\\b', 'gi');

/* ---------- talking to the Java backend ---------- */

async function api(path, method = 'GET', body = null) {
  const options = { method, headers: { 'X-UniHub': '1' } };
  if (body !== null) {
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(body);
  }
  let response;
  try {
    response = await fetch('/api' + path, options);
  } catch (e) {
    throw new Error('Cannot reach the UniHub backend. Is the Java program still running?');
  }
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(data.error || 'Request failed (' + response.status + ')');
  }
  return data;
}

/* ---------- small helpers ---------- */

function esc(value) {
  return String(value ?? '').replace(/[&<>"']/g, (c) => (
    { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

let toastTimer = null;
function toast(message, kind = 'info') {
  const box = $('#toast');
  box.textContent = message;
  box.className = 'toast ' + kind;
  box.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { box.hidden = true; }, kind === 'error' ? 7000 : 4500);
}

function showBanner(message, kind = 'warn') {
  $('#banner-text').textContent = message;
  $('#banner').className = 'banner ' + kind;
  $('#banner').hidden = false;
}

function setBusy(button, busy, label) {
  if (busy) {
    button.dataset.label = button.textContent;
    button.textContent = label;
    button.disabled = true;
  } else {
    button.textContent = button.dataset.label || button.textContent;
    button.disabled = false;
  }
}

function setBadge(selector, count) {
  const badge = $(selector);
  badge.textContent = count;
  badge.hidden = !count;
}

function trustExplain(n) {
  switch (n.trust) {
    case 'OFFICIAL':
      return 'Official: posted on Spectrum, UM\'s official learning platform.'
        + (n.alsoSeenOn ? ' Also seen on ' + n.alsoSeenOn + '.' : '');
    case 'CONFIRMED':
      return 'Confirmed: first seen on ' + n.sourceLabel + ', and Spectrum carried the same notice.';
    case 'UNVERIFIED':
      return 'Unverified: only seen on ' + n.sourceLabel + (n.alsoSeenOn ? ' and ' + n.alsoSeenOn : '')
        + '. Check Spectrum or ask your lecturer before acting on it.';
    default:
      return 'You added this notice yourself.' + (n.alsoSeenOn ? ' Also seen on ' + n.alsoSeenOn + '.' : '');
  }
}

/* ---------- views ---------- */

function showView(view) {
  state.view = view;
  $('#banner').hidden = true;
  Object.keys(VIEWS).forEach((name) => { $('#view-' + name).hidden = name !== view; });
  $$('.nav-item').forEach((b) => b.classList.toggle('active', b.dataset.view === view));
  const [title, sub, eyebrow] = VIEWS[view];
  $('#topbar').hidden = view === 'home';
  $('#view-title').textContent = title;
  $('#view-sub').textContent = sub;
  $('#view-eyebrow').textContent = eyebrow;
  document.title = view === 'home' ? 'UniHub - one inbox for UM notices' : title + ' - UniHub';
  refreshView(true);
}

async function refreshView(full) {
  try {
    if (state.view === 'home') await loadHome();
    else if (state.view === 'inbox') await loadNotices();
    else if (state.view === 'upcoming') await loadReminders();
    else if (state.view === 'sources') await loadSources(full);
  } catch (e) {
    toast(e.message, 'error');
  }
}

/** Sets a status light (dot + optional text) to ok / warn / muted / offline. */
function setLight(selector, kind, text) {
  const light = $(selector);
  light.className = 'status-ind' + (kind === 'ok' ? '' : ' ' + kind);
  const label = light.querySelector('.status-text');
  if (label && text !== undefined) label.textContent = text;
}

function setOffline() {
  setLight('#ai-pill', 'offline', 'Offline');
  setLight('#foot-status', 'offline', 'Backend offline');
  setLight('#hero-status', 'offline');
  $('#ai-pill').title = 'Cannot reach the UniHub backend.';
}

async function loadStatus() {
  let s;
  try {
    s = await api('/status');
  } catch (e) {
    setOffline();
    throw e;
  }
  setBadge('#nav-unread', s.unread);
  setBadge('#nav-overdue', s.overdue);

  const aiText = AI_TEXT[s.aiState] || s.aiState;
  setLight('#ai-pill', s.aiState === 'READY' ? 'ok' : s.aiState === 'OFFLINE' ? 'warn' : 'muted', aiText);
  $('#ai-pill').title = s.aiMessage;
  setLight('#foot-status', 'ok', 'System online');
  setLight('#hero-status', 'ok');

  // home: stat strip and footer
  $('#stat-unread').textContent = s.unread;
  $('#stat-overdue').textContent = s.overdue;
  $('#stat-total').textContent = s.total;
  $('#stat-overdue-box').classList.toggle('alert', s.overdue > 0);
  $('#who').textContent = s.student || 'Not set';
  $('#foot-ai').textContent = aiText;
  $('#foot-total').textContent = s.total;
  $('#foot-spectrum').textContent = s.spectrumConnected ? 'Connected' : 'Not connected';
  $('#foot-watch').textContent = s.watchCount + ' watched';
  return s;
}

/* ---------- home ---------- */

async function loadHome() {
  const [status, unread] = await Promise.all([loadStatus(), api('/notices?unread=true')]);
  renderSyslog(status);
  let notices = unread.notices;
  if (!notices.length && status.total > 0) notices = (await api('/notices')).notices;
  renderSignals(notices.slice(0, 2));
}

function renderSyslog(s) {
  // hide a notification source that only works on the other operating system
  const rows = s.sources.filter((src) => src.forThisComputer !== false).map((src) => {
    const [kind, label] = !src.ready ? ['off', 'OFF']
      : src.lastRun === 'never' ? ['idle', 'IDLE']
        : /missing|not found|first|could not|error|fail|unavailable/i.test(src.status || '') ? ['warn', 'WARN'] : ['ok', 'OK'];
    const when = src.lastRun === 'never' ? 'not checked yet' : 'last check ' + src.lastRun;
    const detail = src.status && src.status.toLowerCase() !== when ? ' - ' + esc(src.status) : '';
    return `<li><span class="log-tag ${kind}">[${label}]</span><span><b>${esc(src.name)}</b>: ${esc(when)}${detail}</span></li>`;
  });
  const aiKind = s.aiState === 'READY' ? ['ok', 'OK'] : s.aiState === 'OFFLINE' ? ['warn', 'WARN'] : ['off', 'OFF'];
  rows.push(`<li><span class="log-tag ${aiKind[0]}">[${aiKind[1]}]</span><span><b>AI helper</b>: ${esc(s.aiMessage || AI_TEXT[s.aiState] || '')}</span></li>`);
  $('#syslog-list').innerHTML = rows.join('');
  $('#syslog-time').textContent = 'updated ' + new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
}

function highlight(text) {
  return esc(text).replace(KEY_WORDS, '<mark>$&</mark>');
}

function renderSignals(notices) {
  const box = $('#signals');
  if (!notices.length) {
    box.innerHTML = `<article class="signal-card example">
        <span class="quote-mark" aria-hidden="true">&ldquo;</span>
        <blockquote>Your inbox is empty. <mark>Import the demo notices</mark>, connect Spectrum or paste a notice,
          and the most important ones will show up here.</blockquote>
        <div class="sig-meta"><button class="btn small primary" data-goto="sources">Go to sources &rarr;</button></div>
      </article>`;
    return;
  }
  box.innerHTML = notices.map((n) => {
    const due = n.eventFriendly ? `<span class="due${n.eventPassed ? ' passed' : ''}">${esc(n.eventFriendly)}</span>` : '';
    return `<article class="signal-card p-${esc(n.priority)}" data-open-notice="${esc(n.id)}" tabindex="0" role="button"
        aria-label="Open notice: ${esc(n.title)}">
        <span class="quote-mark" aria-hidden="true">&ldquo;</span>
        <blockquote>${highlight(n.summary || n.preview || n.title)}</blockquote>
        <div class="sig-meta"><span class="chan c-${esc(n.channel)}">${esc(n.sourceLabel)}</span>
          <span class="prio">${esc(n.priority)}</span>${due}
          <span class="trust t-${esc(n.trust)}">${esc(TRUST_TEXT[n.trust] || n.trust)}</span>
          <span class="sig-title">${esc(n.title)}</span></div>
      </article>`;
  }).join('');
}

/* ---------- inbox ---------- */

async function loadNotices() {
  const params = new URLSearchParams();
  if (state.channel) params.set('channel', state.channel);
  if (state.category) params.set('category', state.category);
  if (state.unreadOnly) params.set('unread', 'true');
  if (state.q) params.set('q', state.q);
  const data = await api('/notices?' + params.toString());
  const list = $('#notice-list');
  if (data.notices.length === 0) {
    const filtered = state.channel || state.category || state.unreadOnly || state.q;
    list.innerHTML = '<li class="empty-state">' + (filtered
      ? 'No notices match these filters.'
      : 'Your inbox is empty.<br><br>Import the demo notices from <a href="#" data-goto="sources">Sources</a>, '
        + 'paste a notice, or connect Spectrum.') + '</li>';
    return;
  }
  list.innerHTML = data.notices.map(noticeItem).join('');
}

function noticeItem(n) {
  const classes = ['notice', 'p-' + n.priority];
  if (!n.read) classes.push('unread');
  if (n.id === state.selectedId) classes.push('selected');
  const due = n.eventFriendly ? `<span class="due${n.eventPassed ? ' passed' : ''}">${esc(n.eventFriendly)}</span>` : '';
  const multi = n.confirmations > 1 ? `<span class="tag multi">${n.confirmations} channels</span>` : '';
  return `<li class="${classes.join(' ')}" data-id="${esc(n.id)}" tabindex="0">
      <div class="notice-top"><span class="chan c-${esc(n.channel)}">${esc(n.sourceLabel)}</span><span>${esc(n.received)}</span></div>
      <div class="notice-title">${esc(n.title)}</div>
      <div class="notice-meta"><span class="prio">${esc(n.priority)}</span>${due}<span class="tag">${esc(n.category)}</span>`
    + `<span class="trust t-${esc(n.trust)}">${esc(TRUST_TEXT[n.trust] || n.trust)}</span>${multi}</div>
    </li>`;
}

const CATEGORY_NAMES = ['EXAM', 'ASSIGNMENT', 'CLASS', 'EVENT', 'ADMIN', 'FINANCE', 'OTHER'];

/** <option> tags for a list of values, with the current one selected. */
function optionsFor(values, current) {
  return values.map((v) => `<option${v === current ? ' selected' : ''}>${esc(v)}</option>`).join('');
}

/**
 * Replaces the notice detail with a form to correct a notice the student
 * added (only shown when the backend says it is editable). Java checks every
 * field again and moves the notice's reminder when the date changes.
 */
function renderEditForm(n) {
  const [date, time] = n.eventTime ? n.eventTime.split(' ') : ['', ''];
  const channels = ['WhatsApp', 'Telegram', 'Email', 'Spectrum', 'Other'];
  const detail = $('#notice-detail');
  detail.innerHTML = `
    <span class="eyebrow">// Edit notice ${esc(n.id)}</span>
    <h2>Edit your notice</h2>
    <p class="muted small">Correct anything you or the AI got wrong. If you change the date, the reminder moves with it.</p>
    <form id="edit-form" class="stack edit-form">
      <label>Title <input name="title" value="${esc(n.title)}" maxlength="120" required></label>
      <div class="form-row">
        <label>Where did you see it? <select name="channel">${optionsFor(channels, n.pastedFrom || 'Other')}</select></label>
        <label>Sender <input name="from" value="${esc(n.sender)}" placeholder="optional"></label>
      </div>
      <div class="form-row">
        <label>Category <select name="category">${optionsFor(CATEGORY_NAMES, n.category)}</select></label>
        <label>Importance <select name="priority">${optionsFor(['HIGH', 'MEDIUM', 'LOW'], n.aiPriority)}</select></label>
      </div>
      <div class="form-row">
        <label>Date <input type="date" name="eventDate" value="${esc(date)}"></label>
        <label>Start time <input type="time" name="eventTime" value="${esc(time)}"></label>
        <label>Venue <input name="venue" value="${esc(n.venue)}" placeholder="optional"></label>
      </div>
      <p class="muted small">Leave the date empty if the notice has no date. Without a time, 9:00 AM is used (11:59 PM for a deadline).</p>
      <label>Summary <textarea name="summary" rows="2" maxlength="300">${esc(n.summary)}</textarea></label>
      <label>Notice text <textarea name="text" rows="8">${esc(n.body)}</textarea></label>
      <div class="dialog-actions">
        <button type="button" class="btn" id="edit-cancel">Cancel</button>
        <button type="submit" class="btn primary" id="edit-save">Save changes</button>
      </div>
    </form>`;
  $('#edit-cancel').addEventListener('click', () => openNotice(n.id));
  $('#edit-form').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    const form = ev.target;
    const button = $('#edit-save');
    setBusy(button, true, 'Saving…');
    try {
      const values = {};
      ['title', 'channel', 'from', 'category', 'priority', 'eventDate', 'eventTime', 'venue', 'summary', 'text']
        .forEach((name) => { values[name] = field(form, name).value; });
      const r = await api('/notices/' + encodeURIComponent(n.id) + '/edit', 'POST', values);
      toast(r.message + (r.reminder ? ' Reminder set for ' + r.reminder.dueFriendly + '.' : ''), 'ok');
      await loadNotices();
      openNotice(n.id);
    } catch (e) {
      toast(e.message, 'error');
      setBusy(button, false);
    }
  });
  field($('#edit-form'), 'title').focus();
}

async function openNotice(id) {
  state.selectedId = id;
  $$('#notice-list .notice').forEach((li) => li.classList.toggle('selected', li.dataset.id === id));
  try {
    const data = await api('/notices/' + encodeURIComponent(id));
    renderDetail(data.notice, data.reminders);
    const li = $$('#notice-list .notice').find((item) => item.dataset.id === id);
    if (li) li.classList.remove('unread');
    loadStatus();
  } catch (e) {
    toast(e.message, 'error');
  }
}

function renderDetail(n, reminders) {
  const byAI = n.analysedBy === 'AI';
  const aiLabel = byAI ? 'AI summary'
    : n.analysedBy === 'SPECTRUM' ? 'From the Spectrum calendar'
    : n.analysedBy === 'EDITED' ? 'Your checked details (edited by you)'
    : 'Summary (keyword rules, AI was unavailable)';
  const facts = [['Category', n.category], ['Priority', n.priority]];
  if (n.eventFriendly) facts.push(['When', n.eventFriendly + (n.eventPassed ? ' (passed)' : '')]);
  if (n.venue) facts.push(['Where', n.venue]);
  const reminderRows = reminders.length
    ? reminders.map((r) => `<li><span class="${r.status === 'DONE' ? 'done' : ''}">${esc(r.dueFriendly)} - ${esc(r.title)}</span>
        <span class="muted small">${esc(r.id)}${r.status === 'DONE' ? ' · done' : ''}</span></li>`).join('')
    : '<li class="muted small">No reminder for this notice yet.</li>';
  const link = n.link ? `<a class="btn" href="${esc(n.link)}" target="_blank" rel="noopener">Open on Spectrum</a>` : '';
  const multi = n.confirmations > 1 ? `<span class="tag multi">${n.confirmations} channels</span>` : '';
  const defaultDue = n.eventTime && !n.eventPassed ? n.eventTime.replace(' ', 'T') : '';

  const detail = $('#notice-detail');
  detail.innerHTML = `
    <div class="notice-meta"><span class="chan c-${esc(n.channel)}">${esc(n.sourceLabel)}</span>
      <span class="trust t-${esc(n.trust)}">${esc(TRUST_TEXT[n.trust] || n.trust)}</span>${multi}</div>
    <h2>${esc(n.title)}</h2>
    <div class="muted small">${esc(n.sender || 'Unknown sender')} · received ${esc(n.received)} · ${esc(n.id)}</div>
    <div class="trust-note trust t-${esc(n.trust)}">${esc(trustExplain(n))}</div>
    <div class="ai-box${byAI ? '' : ' rules'}">
      <div class="ai-label">${esc(aiLabel)}</div>
      ${n.summary ? `<p>${esc(n.summary)}</p>` : ''}
      <dl class="facts">${facts.map(([k, v]) => `<dt>${esc(k)}</dt><dd>${esc(v)}</dd>`).join('')}</dl>
    </div>
    <h3>Reminders</h3>
    <ul class="mini-list">${reminderRows}</ul>
    <form class="form-row" id="detail-reminder">
      <input type="datetime-local" name="due" value="${esc(defaultDue)}" aria-label="Reminder time">
      <button class="btn" type="submit">Add reminder</button>
    </form>
    <h3>Original message</h3>
    <div class="original">${esc(n.body)}</div>
    <div class="detail-actions">${link}
      ${n.editable ? '<button class="btn primary" id="btn-edit">Edit</button>' : ''}
      <button class="btn" id="btn-unread">Mark unread</button>
      <button class="btn danger" id="btn-delete">Delete</button>
    </div>`;

  $('#detail-reminder').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    try {
      const r = await api('/reminders', 'POST', { noticeId: n.id, due: field(ev.target, 'due').value });
      toast('Reminder ' + r.reminder.id + ' set for ' + r.reminder.dueFriendly, 'ok');
      openNotice(n.id);
    } catch (e) {
      toast(e.message, 'error');
    }
  });
  if (n.editable) {
    $('#btn-edit').addEventListener('click', () => renderEditForm(n));
  }
  $('#btn-unread').addEventListener('click', async () => {
    try {
      await api('/notices/' + encodeURIComponent(n.id) + '/unread', 'POST', {});
      toast('Marked as unread.');
      await loadNotices();
      loadStatus();
    } catch (e) {
      toast(e.message, 'error');
    }
  });
  $('#btn-delete').addEventListener('click', async () => {
    if (!confirm('Delete "' + n.title + '" and its pending reminders?')) return;
    try {
      const r = await api('/notices/' + encodeURIComponent(n.id), 'DELETE');
      toast('Deleted ' + n.id + (r.removedReminders ? ' and ' + r.removedReminders + ' reminder(s).' : '.'), 'ok');
      state.selectedId = null;
      $('#notice-detail').innerHTML = '<div class="empty-state">Select a notice to read it.</div>';
      await loadNotices();
      loadStatus();
    } catch (e) {
      toast(e.message, 'error');
    }
  });
}

/* ---------- upcoming ---------- */

async function loadReminders() {
  const data = await api('/reminders');
  const box = $('#reminder-groups');
  if (!data.reminders.length) {
    box.innerHTML = '<div class="card empty-state">No upcoming reminders. UniHub creates them automatically when a notice has a date.</div>';
    return;
  }
  box.innerHTML = BUCKETS.map(([key, label]) => {
    const items = data.reminders.filter((r) => r.bucket === key);
    if (!items.length) return '';
    return `<div class="group g-${key}">
      <div class="group-head"><span class="step-num" aria-hidden="true">${items.length}</span>
        <h3>${label} <span class="muted">(${items.length})</span></h3></div>
      <ul class="reminders">${items.map(reminderItem).join('')}</ul></div>`;
  }).join('');
}

function reminderItem(r) {
  return `<li class="reminder">
      <div class="when">${esc(r.dueFriendly)}</div>
      <div class="what"><div>${esc(r.title)}</div>${r.venue ? `<div class="muted small">${esc(r.venue)}</div>` : ''}</div>
      ${r.noticeId ? `<button class="btn small ghost" data-open="${esc(r.noticeId)}">View notice</button>` : ''}
      <button class="btn small" data-done="${esc(r.id)}">Done</button>
    </li>`;
}

/* ---------- sources ---------- */

async function loadSources(full) {
  const [status, spectrum, watch] = await Promise.all([api('/status'), api('/spectrum'), api('/watchlist')]);
  const find = (prefix) => status.sources.find((s) => s.name.startsWith(prefix));
  const describe = (s) => (s && s.lastRun !== 'never' ? 'Last check: ' + s.lastRun + ' – ' + s.status : '');

  $('#spectrum-state').textContent = spectrum.connected ? 'Connected' : 'Not connected';
  $('#spectrum-state').className = 'pill ' + (spectrum.connected ? 'ok' : 'muted');
  $('#spectrum-status').textContent = spectrum.connected ? describe(find('Spectrum')) : '';
  $('#spectrum-connect').hidden = spectrum.connected;
  $('#spectrum-connected').hidden = !spectrum.connected;
  if (full) $('#spectrum-launch').href = spectrum.launchUrl;

  // there is one WhatsApp/Telegram source per operating system: use this computer's one
  const chats = status.sources.filter((s) => s.name.startsWith('WhatsApp'));
  const chat = chats.find((s) => s.forThisComputer) || chats[0];
  const chatOk = chat && chat.ready && chat.lastRun !== 'never' && !/missing|not found|first|could not/i.test(chat.status);
  $('#chat-state').textContent = !chat || !chat.ready ? 'Off' : chatOk ? 'Watching' : 'Needs setup';
  $('#chat-state').className = 'pill ' + (chatOk ? 'ok' : 'warn');
  $('#chat-status').textContent = describe(chat);
  renderWatchlist(watch.items);

  $('#demo-status').textContent = describe(find('Demo'));

  if (full) {
    const profile = await api('/profile');
    const form = $('#profile-form');
    field(form, 'student').value = profile.name;
    field(form, 'matric').value = profile.matric;
  }
}

function renderWatchlist(items) {
  const list = $('#watch-list');
  if (!items.length) {
    list.innerHTML = '<li class="muted small">No groups yet. Nothing is captured until you add one.</li>';
    return;
  }
  list.innerHTML = items.map((i) => `<li>
      <span class="chan c-${i.app === 'ANY' ? 'MANUAL' : esc(i.app)}">${esc(APP_NAMES[i.app] || i.app)}</span>
      <span>${esc(i.name)}</span>
      <button class="icon-btn" data-unwatch="${i.index}" aria-label="Stop watching ${esc(i.name)}">&times;</button>
    </li>`).join('');
}

/* ---------- actions ---------- */

async function syncNow() {
  const button = $('#btn-sync');
  setBusy(button, true, 'Syncing…');
  try {
    const r = await api('/sync', 'POST', {});
    showBanner(r.message, 'info');
    await loadStatus();
    await refreshView(false);
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    setBusy(button, false);
  }
}

async function importDemo() {
  const button = $('#btn-demo');
  setBusy(button, true, 'Importing…');
  try {
    const r = await api('/demo', 'POST', {});
    showBanner(r.message, /AI unavailable/.test(r.message) ? 'warn' : 'info');
    await loadStatus();
    await loadSources(false);
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    setBusy(button, false);
  }
}

async function writeDigest() {
  const button = $('#btn-digest');
  setBusy(button, true, 'Writing…');
  try {
    const r = await api('/digest', 'POST', {});
    $('#digest-out').hidden = false;
    $('#digest-meta').innerHTML = (r.usedAI ? '<span class="pill ok">Written by AI</span>' : '<span class="pill warn">Basic digest (no AI)</span>')
      + (r.file ? ` <span class="muted small">Saved to ${esc(r.file)}</span>` : '');
    $('#digest-text').textContent = r.text;
    if (!r.usedAI) showBanner(r.message, 'warn');
    loadStatus();
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    setBusy(button, false);
  }
}

async function writeReport() {
  const button = $('#btn-report');
  setBusy(button, true, 'Generating…');
  try {
    const r = await api('/report', 'POST', {});
    $('#report-out').hidden = false;
    $('#report-meta').innerHTML = `<span class="pill ok">Saved</span> <span class="muted small">${esc(r.file)}</span>`;
    $('#report-text').textContent = r.text;
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    setBusy(button, false);
  }
}

/* ---------- wiring ---------- */

function openPaste() {
  $('#paste-form').reset();
  clearPicture();
  $('#paste-dialog').showModal();
}

/* ---------- paste dialog: screenshots and files ---------- */

// pictures waiting to be read ({id, name, dataUrl}) and the notices to add (one card each), or null before any
const paste = { images: [], found: null, nextId: 1 };
const MAX_PICTURE_SIDE = 2000;   // longest side in pixels after shrinking; keeps chat text readable
const MAX_PICTURES = 10;         // pictures waiting at once; each one is a separate AI request
const PASTE_CHANNELS = ['WhatsApp', 'Telegram', 'Email', 'Spectrum', 'Other'];

/** Forgets every picture and card, and shows the plain text box again. */
function clearPicture() {
  paste.images = [];
  paste.found = null;
  renderQueue();
  $('#paste-review').hidden = true;
  $('#paste-found').innerHTML = '';
  $('#paste-file').value = '';
  field($('#paste-form'), 'text').hidden = false;
  $('#paste-meta').hidden = false;
  $('#paste-submit').textContent = 'Add notice';
}

/**
 * Files from the picker, a drop or Ctrl+V. Pictures wait in the queue until
 * "Read pictures"; each .txt file becomes a notice card straight away.
 */
async function takeFiles(fileList) {
  const files = Array.from(fileList || []);
  const skipped = [];
  for (const file of files) {
    if (['image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
      if (paste.images.length >= MAX_PICTURES) {
        skipped.push(file.name + ' (at most ' + MAX_PICTURES + ' pictures at a time)');
        continue;
      }
      try {
        paste.images.push({ id: paste.nextId++, name: file.name || 'Pasted screenshot', dataUrl: await shrinkPicture(file) });
      } catch (e) {
        skipped.push(file.name + ' (could not be opened)');
      }
    } else if (file.type === 'text/plain' || /\.txt$/i.test(file.name)) {
      if (file.size > 60000) {
        skipped.push(file.name + ' (too long for one notice)');
        continue;
      }
      appendCard({ sender: '', channel: '', posted: '', text: await file.text(), source: file.name });
    } else {
      skipped.push(file.name + ' (use PNG, JPG, WebP or .txt)');
    }
  }
  renderQueue();
  if (skipped.length) toast('Not added: ' + skipped.join(', ') + '.', 'error');
}

/** Shows the waiting pictures as thumbnails, each with its own remove button. */
function renderQueue() {
  $('#paste-thumbs').innerHTML = paste.images.map((p) => `
    <li>
      <img src="${p.dataUrl}" alt="">
      <span class="mono small">${esc(p.name)}</span>
      <button type="button" class="icon-btn" data-unqueue="${p.id}" aria-label="Remove ${esc(p.name)}" title="Remove">&times;</button>
    </li>`).join('');
  $('#paste-queue').hidden = paste.images.length === 0;
  const n = paste.images.length;
  $('#paste-read').textContent = n === 1 ? 'Read picture' : 'Read ' + n + ' pictures';
}

/** Draws the picture on a canvas no bigger than MAX_PICTURE_SIDE and returns it as a JPEG data: URL. */
async function shrinkPicture(file) {
  const url = URL.createObjectURL(file);
  try {
    const img = new Image();
    img.src = url;
    await img.decode();
    const scale = Math.min(1, MAX_PICTURE_SIDE / Math.max(img.naturalWidth, img.naturalHeight));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(img.naturalWidth * scale);
    canvas.height = Math.round(img.naturalHeight * scale);
    const g = canvas.getContext('2d');
    g.fillStyle = '#fff';   // transparent PNGs get a white background, not black
    g.fillRect(0, 0, canvas.width, canvas.height);
    g.drawImage(img, 0, 0, canvas.width, canvas.height);
    return canvas.toDataURL('image/jpeg', 0.85);
  } finally {
    URL.revokeObjectURL(url);
  }
}

/**
 * Sends the pictures to Java one at a time; the AI copies out the notices in
 * each, and they are added as cards. A picture that fails stays in the queue
 * so it can be tried again.
 */
async function readPictures() {
  const button = $('#paste-read');
  const waiting = paste.images.slice();
  const total = waiting.length;
  let found = 0;
  const empty = [];
  let error = null;
  button.disabled = true;
  try {
    for (let i = 0; i < waiting.length; i++) {
      button.textContent = total === 1 ? 'Reading…' : 'Reading ' + (i + 1) + ' of ' + total + '…';
      try {
        const r = await api('/notices/read-image', 'POST', { image: waiting[i].dataUrl });
        r.notices.forEach((n) => appendCard({ ...n, source: waiting[i].name, fromPicture: true }));
        found += r.count;
        if (!r.count) empty.push(waiting[i].name);
        paste.images = paste.images.filter((p) => p.id !== waiting[i].id);
      } catch (e) {
        error = e.message;
        break;   // usually the same problem for every picture (no key, offline)
      }
    }
  } finally {
    button.disabled = false;
    renderQueue();
  }
  let text = 'Found ' + found + (found === 1 ? ' notice' : ' notices') + '.';
  if (empty.length) text += ' No notice found in ' + empty.join(', ') + '.';
  if (error) {
    toast((found ? text + ' ' : '') + error, 'error');
  } else {
    toast(text, empty.length ? 'error' : 'ok');
  }
}

/** Switches the dialog to the card list; text already typed in the box becomes the first card. */
function ensureReview() {
  if (paste.found) return;
  paste.found = [];
  $('#paste-review').hidden = false;
  const box = field($('#paste-form'), 'text');
  box.hidden = true;
  $('#paste-meta').hidden = true;
  if (box.value.trim()) {
    appendCard({ sender: field($('#paste-form'), 'from').value, channel: field($('#paste-form'), 'channel').value,
      posted: '', text: box.value, source: 'Typed' });
    box.value = '';
  }
}

/** Adds one notice card to the list. */
function appendCard(n) {
  ensureReview();
  paste.found.push(n);
  $('#paste-found').insertAdjacentHTML('beforeend', foundCard(n, paste.found.length - 1));
  describeWhen($('#paste-found li:last-child'));
  updateAddButton();
}

/**
 * Writes the card's date in words ("Tuesday 8 December, 7:00 PM") so a wrong
 * weekday is easy to spot, and says when no time or no date was found.
 */
function describeWhen(li) {
  const note = li.querySelector('.found-when');
  const date = li.querySelector('input[name="found-date"]').value;
  const time = li.querySelector('input[name="found-time"]').value;
  const fromPicture = note.dataset.picture === '1';
  if (!date) {
    note.textContent = fromPicture
      ? 'No date found in this notice. Add one if it has a date.'
      : 'Leave the date empty to let UniHub find it in the text.';
    note.className = 'found-when small muted';
    return;
  }
  const day = new Date(date + 'T00:00');
  let text = day.toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
  if (time) {
    const [h, m] = time.split(':').map(Number);
    text += ', ' + ((h + 11) % 12 + 1) + ':' + String(m).padStart(2, '0') + (h < 12 ? ' AM' : ' PM');
  } else {
    text += '. No time is written in this notice, so none was guessed: add one if you know it, '
      + 'otherwise the reminder uses 9:00 AM (11:59 PM for a deadline).';
  }
  note.textContent = text;
  note.className = 'found-when small' + (time ? '' : ' warn');
}

/**
 * One notice card: where it was seen (the AI's guess, or the dialog's choice),
 * its own sender, which picture or file it came from, the posted time if the
 * picture showed one, the text, and Remove.
 */
function foundCard(n, i) {
  const guess = PASTE_CHANNELS.find((c) => c.toLowerCase() === String(n.channel || '').toLowerCase());
  const chosen = guess || field($('#paste-form'), 'channel').value;
  const options = PASTE_CHANNELS.map((c) => `<option${c === chosen ? ' selected' : ''}>${c}</option>`).join('');
  const details = [n.source ? 'From ' + n.source : '', n.posted ? 'Posted ' + n.posted : ''].filter(Boolean).join(' · ');
  return `
    <li data-index="${i}">
      <div class="found-head">
        <span class="found-no mono"></span>
        <span class="posted">${esc(details)}</span>
        <button type="button" class="btn small danger" data-discard>Remove</button>
      </div>
      <div class="found-meta">
        <label>Where did you see it? <select name="found-channel">${options}</select></label>
        <label>Sender <input name="found-sender" value="${esc(n.sender)}" placeholder="optional"></label>
      </div>
      <div class="found-meta">
        <label>Date <input type="date" name="found-date" value="${esc(n.eventDate || '')}"></label>
        <label>Start time <input type="time" name="found-time" value="${esc(n.eventTime || '')}"></label>
      </div>
      <p class="found-when small" data-picture="${n.fromPicture ? '1' : ''}" data-stated="${n.timeStated ? '1' : ''}"></p>
      <textarea name="found-text" rows="5" aria-label="Notice text" placeholder="Type or paste the notice">${esc(n.text)}</textarea>
    </li>`;
}

/** Adds an empty card for a notice the AI missed. */
function addEmptyCard() {
  appendCard({ sender: '', channel: '', posted: '', text: '', source: '' });
  $('#paste-found li:last-child textarea').focus();
}

/** Numbers the cards and shows "Add 2 notices" on the button. */
function updateAddButton() {
  const cards = $$('#paste-found li');
  cards.forEach((li, i) => { li.querySelector('.found-no').textContent = 'Notice ' + (i + 1); });
  $('#paste-submit').textContent = 'Add ' + cards.length + (cards.length === 1 ? ' notice' : ' notices');
}

/**
 * The date fields to send for a card. A card read from a picture always sends
 * its date ("" means it has none); a typed or .txt card sends one only when the
 * student picked a date, otherwise the AI finds it in the text.
 */
function cardDate(li, found) {
  const eventDate = li.querySelector('input[name="found-date"]').value;
  const eventTime = li.querySelector('input[name="found-time"]').value;
  if (!found.fromPicture && !eventDate) return {};
  return { eventDate, eventTime };
}

/** Adds every card through the normal POST /api/notices, one after another, each with its own channel and sender. */
async function addFoundNotices() {
  const items = $$('#paste-found li');
  if (!items.length) {
    throw new Error('There are no notices left. Add one, or take the picture away to type a notice instead.');
  }
  const empty = items.findIndex((li) => !li.querySelector('textarea').value.trim());
  if (empty >= 0) {
    throw new Error('Notice ' + (empty + 1) + ' is empty. Type its text or take it out with Remove.');
  }
  const done = { added: 0, merged: 0, reminders: 0, failed: 0, lastId: null, aiMessage: null, error: null };
  for (const li of items) {
    const found = paste.found[Number(li.dataset.index)];
    try {
      const r = await api('/notices', 'POST', {
        text: li.querySelector('textarea').value,
        channel: li.querySelector('select[name="found-channel"]').value,
        from: li.querySelector('input[name="found-sender"]').value,
        posted: found.posted,
        ...cardDate(li, found),
      });
      if (r.merged) done.merged++; else done.added++;
      if (r.reminder) done.reminders++;
      if (!r.usedAI) done.aiMessage = r.message;
      done.lastId = r.notice.id;
    } catch (e) {
      done.failed++;
      done.error = e.message;
    }
  }
  return done;
}

/** Shows the inbox filtered to one channel (footer icon boxes). */
function gotoChannel(channel) {
  state.channel = channel;
  $$('#channel-chips .chip').forEach((c) => c.classList.toggle('active', c.dataset.channel === channel));
  showView('inbox');
}

/** Links and buttons anywhere on the page: data-goto, data-action, data-channel-goto, data-open-notice. */
function handleShortcut(target) {
  if (target.dataset.goto) {
    showView(target.dataset.goto);
  } else if (target.dataset.action === 'paste') {
    openPaste();
  } else if (target.dataset.channelGoto !== undefined) {
    gotoChannel(target.dataset.channelGoto);
  } else if (target.dataset.openNotice) {
    showView('inbox');
    openNotice(target.dataset.openNotice);
  }
}

function wireEvents() {
  $$('.nav-item').forEach((b) => b.addEventListener('click', () => showView(b.dataset.view)));
  document.addEventListener('click', (ev) => {
    const target = ev.target.closest('[data-goto], [data-action], [data-channel-goto], [data-open-notice]');
    if (!target) return;
    ev.preventDefault();
    handleShortcut(target);
  });
  document.addEventListener('keydown', (ev) => {
    const card = ev.target.closest && ev.target.closest('[data-open-notice]');
    if (card && (ev.key === 'Enter' || ev.key === ' ')) {
      ev.preventDefault();
      handleShortcut(card);
    }
  });
  $('#banner-close').addEventListener('click', () => { $('#banner').hidden = true; });
  $('#btn-sync').addEventListener('click', syncNow);
  $('#btn-demo').addEventListener('click', importDemo);
  $('#btn-digest').addEventListener('click', writeDigest);
  $('#btn-report').addEventListener('click', writeReport);

  // inbox filters
  $('#channel-chips').addEventListener('click', (ev) => {
    const chip = ev.target.closest('.chip');
    if (!chip) return;
    state.channel = chip.dataset.channel;
    $$('#channel-chips .chip').forEach((c) => c.classList.toggle('active', c === chip));
    loadNotices().catch((e) => toast(e.message, 'error'));
  });
  $('#category-filter').addEventListener('change', (ev) => {
    state.category = ev.target.value;
    loadNotices().catch((e) => toast(e.message, 'error'));
  });
  $('#unread-filter').addEventListener('change', (ev) => {
    state.unreadOnly = ev.target.checked;
    loadNotices().catch((e) => toast(e.message, 'error'));
  });
  let searchTimer = null;
  $('#search').addEventListener('input', (ev) => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => {
      state.q = ev.target.value.trim();
      loadNotices().catch((e) => toast(e.message, 'error'));
    }, 250);
  });

  // inbox list: open a notice by click or Enter
  $('#notice-list').addEventListener('click', (ev) => {
    const item = ev.target.closest('.notice');
    if (item) openNotice(item.dataset.id);
  });
  $('#notice-list').addEventListener('keydown', (ev) => {
    const item = ev.target.closest('.notice');
    if (item && ev.key === 'Enter') openNotice(item.dataset.id);
  });

  // upcoming: done buttons, view notice, add reminder
  $('#reminder-groups').addEventListener('click', async (ev) => {
    const done = ev.target.closest('[data-done]');
    const open = ev.target.closest('[data-open]');
    try {
      if (done) {
        const r = await api('/reminders/' + encodeURIComponent(done.dataset.done) + '/done', 'POST', {});
        toast('Done: ' + r.reminder.title, 'ok');
        await loadReminders();
        loadStatus();
      } else if (open) {
        showView('inbox');
        openNotice(open.dataset.open);
      }
    } catch (e) {
      toast(e.message, 'error');
    }
  });
  $('#reminder-form').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    const form = ev.target;
    try {
      const r = await api('/reminders', 'POST', {
        title: field(form, 'title').value, due: field(form, 'due').value, venue: field(form, 'venue').value,
      });
      toast('Reminder ' + r.reminder.id + ' set for ' + r.reminder.dueFriendly, 'ok');
      form.reset();
      await loadReminders();
      loadStatus();
    } catch (e) {
      toast(e.message, 'error');
    }
  });

  // sources
  $('#spectrum-form').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    const button = ev.target.querySelector('button');
    setBusy(button, true, 'Checking…');
    try {
      const r = await api('/spectrum/connect', 'POST', { link: field(ev.target, 'link').value });
      toast('Spectrum connected as ' + r.user, 'ok');
      ev.target.reset();
      await loadSources(true);
    } catch (e) {
      toast(e.message, 'error');
    } finally {
      setBusy(button, false);
    }
  });
  $('#spectrum-disconnect').addEventListener('click', async () => {
    if (!confirm('Disconnect Spectrum? The token is removed from config.txt.')) return;
    try {
      await api('/spectrum/disconnect', 'POST', {});
      toast('Spectrum disconnected.');
      await loadSources(true);
    } catch (e) {
      toast(e.message, 'error');
    }
  });
  $('#watch-form').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    try {
      const r = await api('/watchlist', 'POST', { app: field(ev.target, 'app').value, name: field(ev.target, 'group').value });
      renderWatchlist(r.items);
      field(ev.target, 'group').value = '';
      toast('Group added to the watchlist.', 'ok');
    } catch (e) {
      toast(e.message, 'error');
    }
  });
  $('#watch-list').addEventListener('click', async (ev) => {
    const button = ev.target.closest('[data-unwatch]');
    if (!button) return;
    try {
      const r = await api('/watchlist/' + button.dataset.unwatch, 'DELETE');
      renderWatchlist(r.items);
    } catch (e) {
      toast(e.message, 'error');
    }
  });
  $('#profile-form').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    try {
      await api('/profile', 'POST', { name: field(ev.target, 'student').value, matric: field(ev.target, 'matric').value });
      toast('Profile saved.', 'ok');
      loadStatus();
    } catch (e) {
      toast(e.message, 'error');
    }
  });

  // paste dialog (opened by any [data-action="paste"] button)
  $('#paste-cancel').addEventListener('click', () => $('#paste-dialog').close());
  $('#paste-file-btn').addEventListener('click', () => $('#paste-file').click());
  $('#paste-file').addEventListener('change', async (ev) => {
    await takeFiles(ev.target.files);
    ev.target.value = '';   // so choosing the same file again still works
  });
  $('#paste-read').addEventListener('click', readPictures);
  $('#paste-clear').addEventListener('click', () => {
    paste.images = [];
    renderQueue();
  });
  $('#paste-thumbs').addEventListener('click', (ev) => {
    const button = ev.target.closest('[data-unqueue]');
    if (button) {
      paste.images = paste.images.filter((p) => p.id !== Number(button.dataset.unqueue));
      renderQueue();
    }
  });
  $('#paste-add-card').addEventListener('click', addEmptyCard);
  $('#paste-found').addEventListener('input', (ev) => {
    if (ev.target.name === 'found-date' || ev.target.name === 'found-time') describeWhen(ev.target.closest('li'));
  });
  $('#paste-found').addEventListener('click', (ev) => {
    const button = ev.target.closest('[data-discard]');
    if (button) {
      button.closest('li').remove();
      updateAddButton();
    }
  });
  // Ctrl+V of a screenshot anywhere in the dialog (pasting text still goes into the text box)
  $('#paste-dialog').addEventListener('paste', (ev) => {
    const pictures = Array.from(ev.clipboardData?.files || []).filter((f) => f.type.startsWith('image/'));
    if (pictures.length) {
      ev.preventDefault();
      takeFiles(pictures);
    }
  });
  // a file dropped anywhere on the dialog (so the browser never opens the picture itself)
  const dialog = $('#paste-dialog');
  const drop = $('#paste-drop');
  ['dragenter', 'dragover'].forEach((type) => dialog.addEventListener(type, (ev) => {
    ev.preventDefault();
    drop.classList.add('dragging');
  }));
  dialog.addEventListener('dragleave', (ev) => {
    if (!dialog.contains(ev.relatedTarget)) drop.classList.remove('dragging');
  });
  dialog.addEventListener('drop', (ev) => {
    ev.preventDefault();
    drop.classList.remove('dragging');
    takeFiles(ev.dataTransfer.files);
  });

  $('#paste-form').addEventListener('submit', async (ev) => {
    ev.preventDefault();
    const form = ev.target;
    const button = $('#paste-submit');
    if (paste.images.length) {
      toast('Click "' + $('#paste-read').textContent + '" first, or remove the pictures you don\'t need.', 'error');
      return;
    }
    if (paste.found) {
      await submitFound(form, button);
      return;
    }
    setBusy(button, true, 'Sorting…');
    try {
      const r = await api('/notices', 'POST', {
        text: field(form, 'text').value, channel: field(form, 'channel').value, from: field(form, 'from').value,
      });
      $('#paste-dialog').close();
      if (state.view !== 'inbox') showView('inbox');
      if (!r.usedAI) showBanner(r.message, 'warn');
      toast(r.merged
        ? 'Already in your inbox, so it was merged into ' + r.notice.id + '.'
        : 'Added ' + r.notice.id + ': ' + r.notice.title + (r.reminder ? ' (reminder set)' : ''), 'ok');
      await loadNotices();
      loadStatus();
      openNotice(r.notice.id);
    } catch (e) {
      toast(e.message, 'error');
    } finally {
      setBusy(button, false);
    }
  });
}

/** Adds the ticked notices from a picture and tells the student what happened in one message. */
async function submitFound(form, button) {
  setBusy(button, true, 'Sorting…');
  try {
    const done = await addFoundNotices();
    if (done.added + done.merged > 0) {
      $('#paste-dialog').close();
      if (state.view !== 'inbox') showView('inbox');
      if (done.aiMessage) showBanner(done.aiMessage, 'warn');
      let text = 'Added ' + done.added + (done.added === 1 ? ' notice' : ' notices');
      if (done.merged) text += ', merged ' + done.merged + ' into notices you already had';
      if (done.reminders) text += ', ' + done.reminders + (done.reminders === 1 ? ' reminder' : ' reminders') + ' set';
      if (done.failed) text += '. ' + done.failed + ' could not be added: ' + done.error;
      toast(text + '.', done.failed ? 'error' : 'ok');
      await loadNotices();
      loadStatus();
      openNotice(done.lastId);
    } else {
      toast(done.error, 'error');
    }
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    setBusy(button, false);
    if (paste.found) updateAddButton();
  }
}

async function init() {
  wireEvents();
  showView('home');
  try {
    await loadStatus();
  } catch (e) {
    showBanner(e.message, 'error');
  }
  // keep the page fresh while the background sync collects new notices
  setInterval(() => {
    loadStatus().catch(() => {});
    if (state.view !== 'sources' || document.activeElement.tagName !== 'INPUT') refreshView(false);
  }, 20000);
}

init();
