// Angela's Study Lock — web version. Screens follow the Compose UI in app/src/main (Study,
// Questions, Lock); rules, defaults and seed data come from the shared Kotlin module.

import * as S from './store.js';
import { requestPersistence } from './db.js';
import {
  Defaults, FlagReasons, AlbumPaths, CardDocument, LockRules, Palette, StudyStatus, COUNTED_STATUSES, status,
} from './kotlin.js';
import { icon } from './icons.js';
import { richHtml, hydrateMedia, escapeHtml, forgetMedia } from './html.js';
import { formatDuration } from './time.js';

const $main = document.getElementById('main');
const $nav = document.getElementById('nav');
const $modal = document.getElementById('modal');
const $block = document.getElementById('block');
const $toast = document.getElementById('toast');

const e = escapeHtml;
const TABS = [
  { id: 'study', label: 'Study', icon: 'study' },
  { id: 'questions', label: 'Questions', icon: 'folder' },
  { id: 'lock', label: 'Lock', icon: 'lock' },
];

const ui = {
  tab: 'study',
  study: { current: null, revealed: false, selected: new Set(), lastEarned: 0, loaded: false, allOnCooldown: false },
  questions: {
    view: 'overview', // overview | detail | import
    target: null,     // { kind: 'album', id } | { kind: 'uncategorized' } | { kind: 'flagged', folder?: string }
    statuses: new Set(COUNTED_STATUSES.map((s) => s.name)),
    collapsed: new Set(),
    importing: false,
    importMessage: null,
  },
  lock: { view: 'home' }, // home | schedule | quotes | apps
  modal: null,
  block: null,
};

// ---------------------------------------------------------------- helpers

const albumLeaf = (id) => {
  const a = S.state.albums.get(id);
  return a ? AlbumPaths.leafName(a.name) : null;
};

function statusBar(counts, { labels = false, toggle = false, selected = null } = {}) {
  return `<div class="status-bar">${COUNTED_STATUSES.map((st) => {
    const on = !selected || selected.has(st.name);
    const text = labels ? `${st.displayName} ${counts[st.name] || 0}` : `${counts[st.name] || 0}`;
    const attrs = toggle ? `data-action="toggle-status" data-status="${st.name}" role="button"` : '';
    return `<span class="chip status-${st.name}${on ? '' : ' dim'}" ${attrs}>${e(text)}</span>`;
  }).join('')}</div>`;
}

const section = (title, body) => `<section class="card section"><h3>${e(title)}</h3>${body}</section>`;

function numberRow(label, value, attrs, { suffix = 'min', disabled = false } = {}) {
  return `<label class="limit-row"><span>${e(label)}</span><span class="num-field">
    <input type="number" inputmode="numeric" min="0" max="${Defaults.MAX_LIMIT_MINUTES}" value="${value}" ${attrs} ${disabled ? 'disabled' : ''}>
    ${suffix ? `<span class="suffix">${suffix}</span>` : ''}</span></label>`;
}

function toast(text) {
  $toast.textContent = text;
  $toast.classList.add('show');
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => $toast.classList.remove('show'), 2500);
}

// ---------------------------------------------------------------- study

function loadNextQuestion() {
  const st = ui.study;
  st.current = S.getNextQuestion(st.selected);
  st.revealed = false;
  st.loaded = true;
  st.allOnCooldown = !st.current && S.getStudyableCount(st.selected) > 0;
}

function statsRow() {
  const s = S.usageStats();
  const stat = (ic, live, value, label, over = false) => `
    <div class="stat${over ? ' over' : ''}" data-live-wrap="${live}">${icon(ic, 16)}
      <b data-live="${live}">${value}</b><small>${label}</small></div>`;
  return `<div class="card stats">
    ${stat('schedule', 'today', `${s.usedTodayMinutes}m / ${s.dailyLimit}m`, 'Today', s.usedTodayMinutes >= s.dailyLimit)}
    ${stat('hourglass', 'hour', `${s.usedThisHourMinutes}m / ${s.hourlyLimit}m`, 'This hour', s.usedThisHourMinutes >= s.hourlyLimit)}
    <div class="stat accent">${icon('star', 16)}<b data-live="earned">${s.earnedMinutes}m</b><small>Earned</small></div>
    <div class="stat accent">${icon('fire', 16)}<b>${S.state.prefs.currentStreak}</b><small>Streak</small></div>
  </div>`;
}

function installHint() {
  const ios = /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const standalone = navigator.standalone || matchMedia('(display-mode: standalone)').matches;
  if (!ios || standalone || localStorage.getItem('installHintDismissed')) return '';
  return `<div class="card hint"><div><b>Add to Home Screen</b><br>
    Tap <b>Share</b> → <b>Add to Home Screen</b>. It then opens like an app and Safari keeps your questions and progress.</div>
    <button class="icon-btn" data-action="dismiss-hint" aria-label="Dismiss">${icon('close', 20)}</button></div>`;
}

function studyView() {
  const st = ui.study;
  if (!st.loaded || (st.current && !S.state.questions.has(st.current.id))) loadNextQuestion();
  let html = installHint() + statsRow();

  const albums = [...S.state.albums.values()];
  if (albums.length) {
    const n = st.selected.size;
    const label = n === 0 ? 'All Albums' : n === 1 ? (albumLeaf([...st.selected][0]) || '1 album') : `${n} albums`;
    html += `<button class="card filter" data-action="album-filter">
      <b>${e(label)}</b><span class="grow"></span>${statusBar(S.getStatusCounts(st.selected))}<span class="caret">▾</span></button>`;
  }

  if (!st.current) {
    html += st.allOnCooldown
      ? `<div class="empty">${icon('schedule', 48)}<h2>All questions are on cooldown</h2>
          <p>Recently answered questions need time before they reappear. Come back in a few minutes!</p>
          <button class="btn outline" data-action="retry">Check again</button></div>`
      : `<div class="empty"><h2>No questions available</h2><p>Add or import questions in the Questions tab to get started</p></div>`;
  } else {
    const q = st.current;
    const albumName = albumLeaf(q.albumId);
    html += `<div class="badges">${albumName ? `<span class="pill album">${e(albumName)}</span>` : ''}
      <span class="pill status">${e(status(q.studyStatus).displayName)}</span></div>
      <article class="card question" data-card></article>
      <div class="actions">
        <button class="icon-btn warn" data-action="flag" aria-label="Flag">${icon('flag')}</button>
        ${st.revealed
        ? `<button class="btn outline warn" data-action="wrong">${icon('close', 20)} Wrong</button>
           <button class="btn primary" data-action="correct">${icon('check', 20)} Correct</button>`
        : `<button class="btn primary grow" data-action="reveal">Show Answer</button>
           <button class="icon-btn" data-action="skip" aria-label="Skip">${icon('close')}</button>`}
      </div>`;
  }
  if (st.lastEarned > 0) html += `<div class="earned">+${st.lastEarned} min earned!</div>`;
  return `<div class="screen study">${html}</div>`;
}

function albumFilterModal() {
  const sel = ui.study.selected;
  const sorted = [...S.state.albums.values()].sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()));
  const box = (state) => `<span class="tri ${state}"></span>`;
  let rows = `<button class="menu-row" data-action="filter-all">${box(sel.size === 0 ? 'on' : 'mixed')}<b>All Albums</b></button>`;
  for (const a of sorted) {
    const ids = [a.id, ...sorted.filter((c) => AlbumPaths.isDescendant(c.name, a.name)).map((c) => c.id)];
    const state = ids.every((id) => sel.has(id)) ? 'on' : ids.some((id) => sel.has(id)) ? 'mixed' : 'off';
    rows += `<button class="menu-row" style="padding-left:${12 + AlbumPaths.depth(a.name) * 24}px"
      data-action="filter-album" data-id="${a.id}">${box(state)}<span class="${sel.has(a.id) ? 'bold' : ''}">${e(AlbumPaths.leafName(a.name))}</span></button>`;
  }
  return `<div class="sheet"><div class="sheet-title">Albums</div><div class="menu">${rows}</div>
    <div class="dialog-buttons"><button class="btn text" data-action="close-modal">Done</button></div></div>`;
}

function toggleAlbumFilter(id) {
  const sel = ui.study.selected;
  const album = S.state.albums.get(id);
  const ids = [id];
  for (const a of S.state.albums.values()) if (AlbumPaths.isDescendant(a.name, album.name)) ids.push(a.id);
  const all = ids.every((i) => sel.has(i));
  for (const i of ids) all ? sel.delete(i) : sel.add(i);
  loadNextQuestion();
}

function flagModal() {
  const m = ui.modal;
  return `<div class="dialog"><h2>Flag Question</h2><p class="muted">Select a reason:</p>
    ${FlagReasons.all.map((r) => `<button class="btn outline block${m.reason === r ? ' selected' : ''}" data-action="flag-reason" data-reason="${e(r)}">${e(r)}</button>`).join('')}
    ${m.reason === FlagReasons.OTHER ? `<textarea id="flag-description" placeholder="Describe the issue (optional)" rows="2">${e(m.description || '')}</textarea>` : ''}
    <div class="dialog-buttons"><button class="btn text" data-action="close-modal">Cancel</button>
    <button class="btn text" data-action="flag-confirm" ${m.reason ? '' : 'disabled'}>Flag</button></div></div>`;
}

// ---------------------------------------------------------------- questions

function buildTree(albums, statusCounts) {
  const sum = (c) => Object.values(c).reduce((a, b) => a + b, 0);
  const infos = albums
    .map((album) => ({ album, parts: album.name.split(AlbumPaths.SEPARATOR).map((p) => p.trim()) }))
    .sort((a, b) => a.album.name.toLowerCase().localeCompare(b.album.name.toLowerCase()));
  const level = (items, depth) => {
    const groups = new Map();
    for (const it of items) {
      const key = it.parts[depth] ?? '';
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push(it);
    }
    return [...groups].map(([name, group]) => {
      const exact = group.find((it) => it.parts.length === depth + 1);
      const deeper = group.filter((it) => it.parts.length > depth + 1);
      const children = deeper.length ? level(deeper, depth + 1) : [];
      const own = exact ? (statusCounts.get(exact.album.id) || {}) : {};
      const total = { ...own };
      for (const c of children) for (const [k, v] of Object.entries(c.total)) total[k] = (total[k] || 0) + v;
      return {
        album: exact ? exact.album : null, name,
        path: group[0].parts.slice(0, depth + 1).join(AlbumPaths.SEPARATOR),
        children, own, total, count: sum(total),
      };
    });
  };
  return level(infos, 0);
}

function filterTree(nodes, selected) {
  return nodes.map((n) => {
    const children = filterTree(n.children, selected);
    const pick = (c) => Object.fromEntries(Object.entries(c).filter(([k]) => selected.has(k)));
    const own = pick(n.own);
    const total = { ...own };
    for (const c of children) for (const [k, v] of Object.entries(c.total)) total[k] = (total[k] || 0) + v;
    const count = Object.values(total).reduce((a, b) => a + b, 0);
    return { ...n, children, own, total, count };
  }).filter((n) => n.count > 0);
}

function treeHtml(nodes, depth) {
  return nodes.map((n) => {
    const hasChildren = n.children.length > 0;
    const expanded = !ui.questions.collapsed.has(n.path);
    const open = n.album ? `data-action="open-album" data-id="${n.album.id}"` : hasChildren ? `data-action="toggle-tree" data-path="${e(n.path)}"` : '';
    return `<div class="tree" style="margin-left:${depth ? 16 : 0}px">
      <div class="card album-card" ${open} role="button">${icon('folder', 20, 'accent')}
        <div class="grow"><b>${e(n.name)}</b>${Object.keys(n.total).length ? statusBar(n.total) : ''}</div>
        ${hasChildren ? `<button class="icon-btn" data-action="toggle-tree" data-path="${e(n.path)}" aria-label="${expanded ? 'Collapse' : 'Expand'}">${icon(expanded ? 'expandLess' : 'expandMore', 20)}</button>` : ''}
      </div>
      ${hasChildren && expanded ? `<div class="tree-children">${treeHtml(n.children, depth + 1)}</div>` : ''}
    </div>`;
  }).join('');
}

function questionsOverview() {
  const qs = ui.questions;
  const global = S.getStatusCounts();
  const albumCounts = S.getAlbumStatusCounts();
  const filteredTotal = Object.entries(global).filter(([k]) => qs.statuses.has(k)).reduce((a, [, v]) => a + v, 0);
  const tree = filterTree(buildTree([...S.state.albums.values()], albumCounts), qs.statuses);
  const uncat = Object.fromEntries(Object.entries(albumCounts.get(null) || {}).filter(([k]) => qs.statuses.has(k)));
  const uncatCount = Object.values(uncat).reduce((a, b) => a + b, 0);
  const flagged = [...S.state.questions.values()].filter((q) => q.isFlagged).length;
  const p = S.state.prefs;
  const msg = qs.importMessage;

  return `<div class="screen">
    <h1>Albums</h1><p class="muted">${filteredTotal} questions total</p>
    ${Object.keys(global).length ? statusBar(global, { labels: true, toggle: true, selected: qs.statuses }) : ''}
    <div class="list">${treeHtml(tree, 0)}
    ${uncatCount ? `<div class="card album-card" data-action="open-uncategorized" role="button">${icon('folder', 20, 'accent')}
      <div class="grow"><b>Uncategorized</b>${statusBar(uncat)}</div><b class="count">${uncatCount}</b></div>` : ''}
    ${flagged ? flagCard('Flagged', flagged, 'data-action="open-flagged"') : ''}
    </div>
    <button class="btn outline block" data-action="new-album">${icon('add', 20)} New Album</button>

    ${section('Rewards', `<p class="small muted">Configure how many minutes are earned per correct answer</p>
      ${numberRow('Per correct', p.minutesPerCorrect, 'data-change="reward" data-key="minutesPerCorrect"')}
      ${numberRow('Streak', p.streakLength, 'data-change="reward" data-key="streakLength"', { suffix: '' })}
      ${numberRow('Bonus', p.streakBonus, 'data-change="reward" data-key="streakBonus"')}
      <p class="small muted">Every ${p.streakLength} correct in a row → +${p.streakBonus}m bonus</p>
      <p class="small muted">Cooldown before a question reappears</p>
      ${numberRow('After wrong', p.wrongCooldownMinutes, 'data-change="reward" data-key="wrongCooldownMinutes"')}
      ${numberRow('After correct', p.correctCooldownMinutes, 'data-change="reward" data-key="correctCooldownMinutes"')}`)}

    ${section('Questions', `
      ${qs.importing ? '<div class="importing"><span class="spinner"></span> Importing…</div>' : ''}
      ${msg ? `<div class="notice${msg.startsWith('Import failed') ? ' warn' : ''}">${e(msg)}</div>` : ''}
      <button class="btn outline block" data-action="show-import" ${qs.importing ? 'disabled' : ''}>${icon('add', 20)} Add / Import Questions</button>
      <button class="btn outline block danger" data-action="delete-all-questions">${icon('delete', 20)} Delete All Questions</button>`)}

    ${section('Backup', `<p class="small muted">Everything is stored in this browser only. Export a backup to move it to another device or browser.</p>
      <button class="btn outline block" data-action="export-backup">${icon('download', 20)} Export Backup</button>
      <label class="btn outline block">${icon('upload', 20)} Restore Backup
        <input type="file" accept=".json,application/json" data-change="import-backup" hidden></label>`)}

    <button class="btn outline block danger" data-action="reset-questions">Reset Questions &amp; Albums</button>
  </div>`;
}

const flagCard = (name, count, attrs) => `<div class="card album-card" ${attrs} role="button">${icon('flag', 20, 'warn')}
  <div class="grow"><b>${e(name)}</b></div><b class="count warn">${count}</b></div>`;

function flagFoldersHtml(questions) {
  return FlagReasons.all.map((folder) => {
    const count = questions.filter((q) => FlagReasons.folder(q.flagReason) === folder).length;
    return flagCard(folder, count, `data-action="open-flag-folder" data-folder="${e(folder)}"`);
  }).join('');
}

function detailQuestions() {
  const t = ui.questions.target;
  const all = [...S.state.questions.values()];
  if (t.kind === 'album') return all.filter((q) => q.albumId === t.id);
  if (t.kind === 'uncategorized') return all.filter((q) => q.albumId == null);
  return all.filter((q) => q.isFlagged && (!t.folder || FlagReasons.folder(q.flagReason) === t.folder));
}

function questionsDetail() {
  const qs = ui.questions;
  const t = qs.target;
  if (t.kind === 'album' && !S.state.albums.has(t.id)) { qs.view = 'overview'; return questionsOverview(); }
  const title = t.kind === 'album' ? S.state.albums.get(t.id).name : t.kind === 'uncategorized' ? 'Uncategorized' : t.folder || 'Flagged';
  const questions = detailQuestions();
  const filtered = questions.filter((q) => qs.statuses.has(q.studyStatus) || (t.kind === 'flagged'));
  const counts = {};
  for (const q of questions) if (!q.isFlagged) counts[q.studyStatus] = (counts[q.studyStatus] || 0) + 1;

  return `<div class="screen">
    <div class="header"><button class="icon-btn" data-action="back-detail" aria-label="Back">${icon('back')}</button>
      <div class="grow"><h2>${e(AlbumPaths.leafName(title))}</h2><p class="small muted">${filtered.length} questions</p></div>
      ${t.kind === 'album' ? `<button class="icon-btn" data-action="album-menu" aria-label="Options">${icon('more')}</button>` : ''}</div>
    ${Object.keys(counts).length ? statusBar(counts, { labels: true, toggle: true, selected: qs.statuses }) : ''}
    <div class="list">${t.kind === 'flagged' && !t.folder ? flagFoldersHtml(questions) : filtered.length ? filtered.map((q) => `
      <div class="card q-card">
        <span class="chip status-${q.studyStatus}">${e(status(q.studyStatus).displayName)}</span>
        ${q.isFlagged && q.flagReason && FlagReasons.folder(q.flagReason) !== q.flagReason ? `<span class="small warn-text"> ${e(q.flagReason)}</span>` : ''}
        <div class="rich left">${richHtml(q.questionText)}</div>
        <div class="rich left muted small">${richHtml(q.answerText)}</div>
        <div class="row-end">
          ${t.kind === 'flagged' ? `<button class="icon-btn accent" data-action="unflag" data-id="${q.id}" aria-label="Unflag">${icon('unflag')}</button>` : ''}
          <button class="icon-btn accent" data-action="edit-question" data-id="${q.id}" aria-label="Edit">${icon('edit')}</button>
          <button class="icon-btn danger" data-action="delete-question" data-id="${q.id}" aria-label="Delete">${icon('delete')}</button>
        </div>
      </div>`).join('') : '<p class="muted pad">No questions</p>'}</div>
  </div>`;
}

function importView() {
  return `<div class="screen">
    <div class="header"><button class="icon-btn" data-action="back-overview" aria-label="Back">${icon('back')}</button><h2>Add Questions</h2></div>
    <form class="card section" data-submit="add-question">
      <h3>Add Single Question</h3>
      <label class="field"><span>Question</span><textarea name="question" rows="2" required></textarea></label>
      <label class="field"><span>Answer</span><textarea name="answer" rows="2" required></textarea></label>
      <button class="btn primary block" type="submit">Add Question</button>
    </form>
    <section class="card section"><h3>Import Anki Deck</h3>
      <p class="small muted">Import .apkg files exported from Anki</p>
      <label class="btn outline block">${icon('upload', 20)} Choose .apkg File
        <input type="file" accept=".apkg,application/zip,application/octet-stream" data-change="import-apkg" hidden></label>
    </section>
  </div>`;
}

function textModal() {
  const m = ui.modal;
  return `<form class="dialog" data-submit="text-modal"><h2>${e(m.title)}</h2>
    <label class="field"><span>${e(m.label)}</span><input name="value" value="${e(m.value || '')}" required autocomplete="off"></label>
    <div class="dialog-buttons"><button type="button" class="btn text" data-action="close-modal">Cancel</button>
    <button class="btn text" type="submit">${e(m.confirm)}</button></div></form>`;
}

function editQuestionModal() {
  const q = S.state.questions.get(ui.modal.id);
  return `<form class="dialog" data-submit="edit-question"><h2>Edit Question</h2>
    <label class="field"><span>Question</span><textarea name="question" rows="4" required>${e(q.questionText)}</textarea></label>
    <label class="field"><span>Answer</span><textarea name="answer" rows="4" required>${e(q.answerText)}</textarea></label>
    <div class="dialog-buttons"><button type="button" class="btn text" data-action="close-modal">Cancel</button>
    <button class="btn text" type="submit">Save</button></div></form>`;
}

function confirmModal() {
  const m = ui.modal;
  return `<div class="dialog"><h2>${e(m.title)}</h2><p>${e(m.text)}</p>
    <div class="dialog-buttons wrap">${m.buttons.map((b, i) =>
      `<button class="btn text${b.danger ? ' danger' : ''}" data-action="modal-button" data-index="${i}">${e(b.label)}</button>`).join('')}</div></div>`;
}

function confirm(title, text, buttons) {
  ui.modal = { type: 'confirm', title, text, buttons: [{ label: 'Cancel' }, ...buttons] };
  renderModal();
}

// ---------------------------------------------------------------- lock

function sessionCard() {
  const s = S.usageStats();
  const over = s.running && s.limitReason && S.state.prefs.serviceEnabled;
  return section('Screen Time', `
    <div class="session">
      <div class="timer${s.running ? '' : ' idle'}" data-live="session">${s.running ? formatDuration(s.sessionMs) : 'Not running'}</div>
      <div class="small muted" data-live="session-note">${over ? 'Using earned time' : s.running ? 'Counting toward your limits' : ''}</div>
    </div>
    <button class="btn ${s.running ? 'outline warn' : 'primary'} block" data-action="${s.running ? 'stop-session' : 'start-session'}">
      ${icon(s.running ? 'stop' : 'play', 20)} ${s.running ? 'Stop' : 'Start using apps'}</button>
    <p class="small muted">A web app can't see or block other apps. Start the timer before you open the apps you
      want to limit and stop it when you're done: it counts against your limits, spends earned minutes once a
      limit is reached, and shows the block screen when your time is up. For a hard block on iPhone, pair it
      with Screen Time (Settings → Screen Time → App Limits).</p>`);
}

function lockHome() {
  const p = S.state.prefs;
  const locked = S.anyLimitReached();
  const lockedNote = locked ? '<p class="small error-text">Cannot edit while a limit is reached</p>' : '';
  const days = Defaults.dayNames;
  return `<div class="screen"><h1>Lock</h1>
    ${sessionCard()}
    ${section('Limit Enforcement', `<label class="switch-row"><span class="grow">Enforce limits<br>
        <small class="muted">${p.serviceEnabled ? 'Active' : 'Inactive'}</small>
        ${locked ? '<br><small class="error-text">Cannot disable while a limit is reached</small>' : ''}</span>
        <input type="checkbox" class="switch" data-change="service" ${p.serviceEnabled ? 'checked' : ''} ${locked && p.serviceEnabled ? 'disabled' : ''}></label>`)}
    ${section('Apps to Limit', `${S.state.blockedApps.length
        ? S.state.blockedApps.map((a) => `<div class="app-name">${e(a)}</div>`).join('')
        : '<p class="small muted">No apps listed</p>'}
      <button class="btn outline block" data-action="lock-view" data-view="apps">Manage Apps</button>`)}
    ${section('Daily Screen Time Limits', `<p class="small muted">Minutes per day (resets at ${LockRules.formatTime(Defaults.DAY_RESET_HOUR, 0)})</p>${lockedNote}
      ${days.map((d, i) => numberRow(d, S.state.limits.daily[i + 1], `data-change="limit" data-kind="daily" data-day="${i + 1}"`, { disabled: locked })).join('')}`)}
    ${section('Hourly Limits', `<p class="small muted">Minutes per hour</p>${lockedNote}
      ${days.map((d, i) => numberRow(d, S.state.limits.hourly[i + 1], `data-change="limit" data-kind="hourly" data-day="${i + 1}"`, { disabled: locked })).join('')}`)}
    ${section('Block Schedule', `<p class="small muted">Time ranges when apps are always blocked</p>${lockedNote}
      ${S.state.schedule.map((s) => `<div class="small">${days[s.dayOfWeek - 1]}: ${LockRules.formatTime(s.startHour, s.startMinute)} - ${LockRules.formatTime(s.endHour, s.endMinute)}</div>`).join('')}
      <button class="btn outline block" data-action="lock-view" data-view="schedule" ${locked ? 'disabled' : ''}>Edit Schedule</button>`)}
    ${section('Inspirational Quotes', `<p class="small muted">${S.state.quotes.length} quotes</p>
      <button class="btn outline block" data-action="lock-view" data-view="quotes">Manage Quotes</button>`)}
    <button class="btn outline block danger" data-action="reset-lock">Reset Lock Settings</button>
  </div>`;
}

function scheduleView() {
  const days = Defaults.dayNames;
  return `<div class="screen">
    <div class="header"><button class="icon-btn" data-action="lock-view" data-view="home" aria-label="Back">${icon('back')}</button><h2>Block Schedule</h2></div>
    <div class="list">${S.state.schedule.map((s) => `<div class="card row">
      <div class="grow"><b>${days[s.dayOfWeek - 1]}</b><div class="small muted">${LockRules.formatTime(s.startHour, s.startMinute)} - ${LockRules.formatTime(s.endHour, s.endMinute)}</div></div>
      <button class="icon-btn danger" data-action="delete-schedule" data-id="${s.id}" aria-label="Delete">${icon('delete')}</button></div>`).join('')}</div>
    <button class="btn primary block" data-action="add-schedule">${icon('add', 20)} Add Schedule Block</button>
  </div>`;
}

function addScheduleModal() {
  const day = ui.modal.day;
  return `<form class="dialog" data-submit="add-schedule"><h2>Add Schedule Block</h2><p>Day:</p>
    <div class="day-chips">${Defaults.dayNames.map((d, i) => `<button type="button" class="chip day${day === i + 1 ? ' selected' : ''}" data-action="pick-day" data-day="${i + 1}">${d}</button>`).join('')}</div>
    <div class="time-row"><input type="time" name="start" value="22:00" required><span>–</span><input type="time" name="end" value="07:00" required></div>
    <div class="dialog-buttons"><button type="button" class="btn text" data-action="close-modal">Cancel</button><button class="btn text" type="submit">Add</button></div></form>`;
}

function listEditor(title, items, { placeholder, submit, deleteAction, canDelete = true, note = '' }) {
  return `<div class="screen">
    <div class="header"><button class="icon-btn" data-action="lock-view" data-view="home" aria-label="Back">${icon('back')}</button><h2>${e(title)}</h2></div>
    ${note}
    <form data-submit="${submit}" class="stack"><textarea name="text" rows="2" placeholder="${e(placeholder)}" required></textarea>
      <button class="btn primary block" type="submit">${icon('add', 20)} Add</button></form>
    <p class="small muted">${items.length} ${title.toLowerCase().includes('quote') ? 'quotes' : 'apps'}</p>
    <div class="list">${items.map((it) => `<div class="card row"><div class="grow${submit === 'add-quote' ? ' italic' : ''}">${e(it.text)}</div>
      ${canDelete ? `<button class="icon-btn danger" data-action="${deleteAction}" data-id="${e(String(it.id))}" aria-label="Delete">${icon('delete')}</button>` : ''}</div>`).join('')}</div>
  </div>`;
}

// ---------------------------------------------------------------- block screen

function showBlock(reason) {
  ui.block = { reason, quote: S.randomQuote() };
  renderBlock();
}

function renderBlock() {
  if (!ui.block) { $block.hidden = true; $block.innerHTML = ''; return; }
  const s = S.usageStats();
  const apps = S.state.blockedApps;
  $block.hidden = false;
  $block.innerHTML = `<div class="block-inner">
    <div class="lock-circle">${icon('lock', 40)}</div>
    <h1>Blocked</h1>
    <div class="card block-card"><b>${apps.length ? e(apps.join(', ')) : 'Your apps'}</b>
      <div class="small muted">${s.usedTodayMinutes}m used today</div></div>
    <p class="reason">${e(ui.block.reason)}</p>
    <div class="small muted">Today ${s.usedTodayMinutes}m / ${s.dailyLimit}m · This hour ${s.usedThisHourMinutes}m / ${s.hourlyLimit}m · Earned ${s.earnedMinutes}m</div>
    <button class="btn primary block" data-action="block-study">Study to earn more time</button>
    ${ui.block.quote ? `<blockquote>${e(ui.block.quote)}</blockquote>` : ''}
    <button class="btn text" data-action="block-close">Close</button>
  </div>`;
}

// ---------------------------------------------------------------- render

function view() {
  if (ui.tab === 'study') return studyView();
  if (ui.tab === 'questions') {
    const v = ui.questions.view;
    return v === 'detail' ? questionsDetail() : v === 'import' ? importView() : questionsOverview();
  }
  const v = ui.lock.view;
  if (v === 'schedule') return scheduleView();
  if (v === 'quotes') return listEditor('Inspirational Quotes', S.state.quotes, { placeholder: 'New quote', submit: 'add-quote', deleteAction: 'delete-quote' });
  if (v === 'apps') {
    const enforced = S.state.prefs.serviceEnabled;
    return listEditor('Apps to Limit', S.state.blockedApps.map((text) => ({ id: text, text })), {
      placeholder: 'App name, e.g. TikTok', submit: 'add-app', deleteAction: 'delete-app', canDelete: !enforced,
      note: enforced ? '<p class="small error-text">Turn off limit enforcement to remove apps</p>' : '',
    });
  }
  return lockHome();
}

/**
 * Fills the study card as Anki shows it with its deck's CSS, in a shadow root so deck CSS and
 * app CSS stay apart (CardDocument).
 */
function mountCard() {
  const host = $main.querySelector('[data-card]');
  const q = ui.study.current;
  if (!host || !q) return;
  const html = (text) => richHtml(CardDocument.contentHtml(text), { keepClasses: true });
  const answer = ui.study.revealed ? html(q.answerText) : null;
  const root = host.attachShadow({ mode: 'open' });
  root.innerHTML = `<style>${CardDocument.styles(q.cardCss)}</style>${CardDocument.body(html(q.questionText), answer)}`;
  hydrateMedia(root);
}

function render() {
  const scroll = window.scrollY;
  $main.innerHTML = view();
  hydrateMedia($main);
  mountCard();
  $nav.innerHTML = TABS.map((t) => `<button class="${t.id === ui.tab ? 'active' : ''}" data-action="tab" data-tab="${t.id}">
    <span class="nav-icon">${icon(t.icon)}</span><span>${t.label}</span></button>`).join('');
  window.scrollTo(0, scroll);
  renderModal();
  renderBlock();
}

function renderModal() {
  const m = ui.modal;
  if (!m) { $modal.hidden = true; $modal.innerHTML = ''; return; }
  const body = { flag: flagModal, albumFilter: albumFilterModal, text: textModal, editQuestion: editQuestionModal, confirm: confirmModal, addSchedule: addScheduleModal }[m.type]();
  $modal.hidden = false;
  $modal.innerHTML = `<div class="scrim" data-action="close-modal"></div>${body}`;
  const first = $modal.querySelector('input:not([type=time]), textarea');
  if (first && m.type !== 'albumFilter') first.focus();
}

/** Updates the live numbers (timer, usage) without re-rendering inputs. */
function updateLive() {
  const s = S.usageStats();
  const set = (key, text) => document.querySelectorAll(`[data-live="${key}"]`).forEach((el) => { el.textContent = text; });
  set('today', `${s.usedTodayMinutes}m / ${s.dailyLimit}m`);
  set('hour', `${s.usedThisHourMinutes}m / ${s.hourlyLimit}m`);
  set('earned', `${s.earnedMinutes}m`);
  set('session', s.running ? formatDuration(s.sessionMs) : 'Not running');
  set('session-note', s.running && s.limitReason && S.state.prefs.serviceEnabled ? 'Using earned time' : s.running ? 'Counting toward your limits' : '');
  document.querySelector('[data-live-wrap="today"]')?.classList.toggle('over', s.usedTodayMinutes >= s.dailyLimit);
  document.querySelector('[data-live-wrap="hour"]')?.classList.toggle('over', s.usedThisHourMinutes >= s.hourlyLimit);
}

// ---------------------------------------------------------------- actions

const actions = {
  tab(el) {
    const tab = el.dataset.tab;
    if (tab === ui.tab) {
      if (tab === 'lock') ui.lock.view = 'home';
      if (tab === 'questions') { ui.questions.view = 'overview'; ui.questions.target = null; }
    }
    ui.tab = tab;
    if (tab === 'study' && !ui.study.current) loadNextQuestion();
    window.scrollTo(0, 0);
    render();
  },
  'dismiss-hint'() { localStorage.setItem('installHintDismissed', '1'); render(); },

  // study
  reveal() { ui.study.revealed = true; render(); },
  skip() { ui.study.lastEarned = 0; loadNextQuestion(); render(); },
  retry() { loadNextQuestion(); render(); },
  async correct() {
    const q = ui.study.current;
    ui.study.lastEarned = await S.markCorrect(q);
    loadNextQuestion();
    render();
  },
  async wrong() {
    await S.markWrong(ui.study.current);
    ui.study.lastEarned = 0;
    loadNextQuestion();
    render();
  },
  flag() { ui.modal = { type: 'flag', reason: null }; renderModal(); },
  'flag-reason'(el) {
    ui.modal.description = document.getElementById('flag-description')?.value ?? ui.modal.description;
    ui.modal.reason = el.dataset.reason;
    renderModal();
  },
  async 'flag-confirm'() {
    const { reason } = ui.modal;
    if (!reason) return;
    const description = document.getElementById('flag-description')?.value || '';
    ui.modal = null;
    await S.flagQuestion(ui.study.current, FlagReasons.withDescription(reason, description));
    loadNextQuestion();
    render();
  },
  'album-filter'() { ui.modal = { type: 'albumFilter' }; renderModal(); },
  'filter-all'() { ui.study.selected.clear(); loadNextQuestion(); render(); },
  'filter-album'(el) { toggleAlbumFilter(Number(el.dataset.id)); render(); },

  // questions
  'toggle-status'(el) {
    const set = ui.questions.statuses;
    set.has(el.dataset.status) ? set.delete(el.dataset.status) : set.add(el.dataset.status);
    render();
  },
  'toggle-tree'(el) {
    const set = ui.questions.collapsed;
    set.has(el.dataset.path) ? set.delete(el.dataset.path) : set.add(el.dataset.path);
    render();
  },
  'open-album'(el) { openDetail({ kind: 'album', id: Number(el.dataset.id) }); },
  'open-uncategorized'() { openDetail({ kind: 'uncategorized' }); },
  'open-flagged'() { openDetail({ kind: 'flagged' }); },
  'open-flag-folder'(el) { openDetail({ kind: 'flagged', folder: el.dataset.folder }); },
  'back-detail'() {
    if (ui.questions.target.folder) openDetail({ kind: 'flagged' });
    else actions['back-overview']();
  },
  'back-overview'() { ui.questions.view = 'overview'; ui.questions.target = null; render(); },
  'new-album'() {
    ui.modal = { type: 'text', title: 'New Album', label: 'Album name (use :: for sub-albums)', confirm: 'Create', onConfirm: (name) => S.getOrCreateAlbum(name) };
    renderModal();
  },
  'album-menu'() {
    const id = ui.questions.target.id;
    const album = S.state.albums.get(id);
    const count = detailQuestions().length;
    ui.modal = {
      type: 'confirm', title: AlbumPaths.leafName(album.name), text: 'Album options',
      buttons: [
        { label: 'Cancel' },
        { label: 'Rename', run: () => { ui.modal = { type: 'text', title: 'Rename Album', label: 'Album name', value: album.name, confirm: 'Rename', onConfirm: (name) => S.renameAlbum(id, name) }; } },
        { label: 'Delete album', run: () => confirm('Delete Album', `What should happen to the ${count} questions in this album?`, [
          { label: 'Keep questions', run: () => S.deleteAlbum(id, false) },
          { label: 'Delete questions too', danger: true, run: () => S.deleteAlbum(id, true) },
        ]) },
        ...(count ? [{ label: 'Delete all questions', danger: true, run: () => confirm('Delete All Questions', `Delete all ${count} questions in this album? This cannot be undone.`, [
          { label: 'Delete', danger: true, run: () => S.deleteQuestionsWhere((q) => q.albumId === id) },
        ]) }] : []),
      ],
    };
    renderModal();
  },
  async unflag(el) { await S.unflagQuestion(S.state.questions.get(Number(el.dataset.id))); render(); },
  'edit-question'(el) { ui.modal = { type: 'editQuestion', id: Number(el.dataset.id) }; renderModal(); },
  async 'delete-question'(el) { await S.deleteQuestion(Number(el.dataset.id)); render(); },
  'show-import'() { ui.questions.importMessage = null; ui.questions.view = 'import'; window.scrollTo(0, 0); render(); },
  'delete-all-questions'() {
    confirm('Delete All Questions', 'This will permanently delete all questions and cannot be undone.', [
      { label: 'Delete All', danger: true, run: () => S.deleteAllQuestions() },
    ]);
  },
  'reset-questions'() {
    confirm('Reset Questions', 'This will delete all questions, albums, and reward settings, then restore the default sample questions. Lock settings are not affected.', [
      { label: 'Reset', danger: true, run: async () => { forgetMedia(); await S.resetQuestions(); ui.study.loaded = false; } },
    ]);
  },
  async 'export-backup'() {
    const data = await S.exportBackup();
    const blob = new Blob([JSON.stringify(data)], { type: 'application/json' });
    const name = `study-lock-backup-${new Date().toISOString().slice(0, 10)}.json`;
    const file = new File([blob], name, { type: 'application/json' });
    if (navigator.canShare && navigator.canShare({ files: [file] })) {
      try { await navigator.share({ files: [file], title: name }); return; } catch (err) { if (err.name === 'AbortError') return; }
    }
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = name;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 10_000);
  },

  // modals
  'close-modal'() { ui.modal = null; renderModal(); },
  async 'modal-button'(el) {
    const button = ui.modal.buttons[Number(el.dataset.index)];
    ui.modal = null;
    if (button.run) await button.run();
    render();
  },

  // lock
  'lock-view'(el) { ui.lock.view = el.dataset.view; window.scrollTo(0, 0); render(); },
  'start-session'() {
    const reason = S.startSession();
    if (reason) showBlock(reason);
    render();
  },
  'stop-session'() { S.endSession(); render(); },
  'add-schedule'() { ui.modal = { type: 'addSchedule', day: 1 }; renderModal(); },
  'pick-day'(el) {
    const form = $modal.querySelector('form');
    const start = form.start.value;
    const end = form.end.value;
    ui.modal.day = Number(el.dataset.day);
    renderModal();
    const f = $modal.querySelector('form');
    f.start.value = start;
    f.end.value = end;
  },
  async 'delete-schedule'(el) { if (!S.anyLimitReached()) await S.deleteScheduleEntry(Number(el.dataset.id)); render(); },
  async 'delete-quote'(el) { await S.deleteQuote(Number(el.dataset.id)); render(); },
  async 'delete-app'(el) {
    if (S.state.prefs.serviceEnabled) return;
    await S.setBlockedApps(S.state.blockedApps.filter((a) => a !== el.dataset.id));
    render();
  },
  'reset-lock'() {
    confirm('Reset Lock Settings', 'This will reset all blocking settings, limits, schedules, and quotes to defaults. Questions and albums are not affected.', [
      { label: 'Reset', danger: true, run: () => S.resetLockSettings() },
    ]);
  },
  'block-study'() { ui.block = null; ui.tab = 'study'; ui.study.lastEarned = 0; window.scrollTo(0, 0); render(); },
  'block-close'() { ui.block = null; renderBlock(); },
};

function openDetail(target) {
  ui.questions.target = target;
  ui.questions.view = 'detail';
  window.scrollTo(0, 0);
  render();
}

const submits = {
  async 'add-question'(form) {
    const q = form.question.value.trim();
    const a = form.answer.value.trim();
    if (!q || !a) return;
    await S.addQuestion(q, a);
    form.reset();
    toast('Question added');
  },
  async 'text-modal'(form) {
    const value = form.value.value.trim();
    if (!value) return;
    const m = ui.modal;
    ui.modal = null;
    await m.onConfirm(value);
    render();
  },
  async 'edit-question'(form) {
    const q = form.question.value.trim();
    const a = form.answer.value.trim();
    if (!q || !a) return;
    const question = S.state.questions.get(ui.modal.id);
    ui.modal = null;
    await S.updateQuestionText(question, q, a);
    render();
  },
  async 'add-schedule'(form) {
    if (S.anyLimitReached()) return;
    const [sh, sm] = form.start.value.split(':').map(Number);
    const [eh, em] = form.end.value.split(':').map(Number);
    const day = ui.modal.day;
    ui.modal = null;
    await S.addScheduleEntry({ dayOfWeek: day, startHour: sh, startMinute: sm, endHour: eh, endMinute: em });
    render();
  },
  async 'add-quote'(form) { await S.addQuote(form.text.value.trim()); render(); },
  async 'add-app'(form) {
    const name = form.text.value.trim();
    if (name && !S.state.blockedApps.includes(name)) await S.setBlockedApps([...S.state.blockedApps, name]);
    render();
  },
};

const changes = {
  async reward(el) {
    const v = parseInt(el.value, 10);
    if (Number.isNaN(v)) { render(); return; }
    await S.setReward(el.dataset.key, v);
    render();
  },
  async limit(el) {
    const v = parseInt(el.value, 10);
    if (S.anyLimitReached() || Number.isNaN(v)) { render(); return; }
    await S.setLimit(el.dataset.kind, Number(el.dataset.day), v);
    render();
  },
  async service(el) {
    if (!el.checked && S.anyLimitReached()) { el.checked = true; return; }
    await S.setServiceEnabled(el.checked);
    if (el.checked) {
      const reason = S.tick();
      if (reason) showBlock(reason);
    }
    render();
  },
  async 'import-apkg'(el) {
    const file = el.files[0];
    if (!file) return;
    const qs = ui.questions;
    qs.view = 'overview';
    qs.importing = true;
    qs.importMessage = null;
    render();
    try {
      const { parseApkg } = await import('./anki.js');
      const result = await parseApkg(file);
      const total = await S.importQuestions(result.questionsByDeck, result.media);
      const decks = [...result.questionsByDeck.keys()].map((d) => `'${d}'`).join(', ');
      qs.importMessage = `Imported ${total} questions into ${decks}`;
      ui.study.loaded = false;
    } catch (err) {
      qs.importMessage = `Import failed: ${err.message}`;
    }
    qs.importing = false;
    render();
  },
  async 'import-backup'(el) {
    const file = el.files[0];
    if (!file) return;
    confirm('Restore Backup', 'This replaces all questions, albums, settings and usage in this browser with the backup.', [
      { label: 'Restore', danger: true, run: async () => {
        try {
          forgetMedia();
          await S.importBackup(JSON.parse(await file.text()));
          ui.study.loaded = false;
          ui.study.selected.clear();
          toast('Backup restored');
        } catch (err) {
          toast(`Restore failed: ${err.message}`);
        }
      } },
    ]);
  },
};

document.addEventListener('click', (ev) => {
  const el = ev.target.closest('[data-action]');
  if (!el || el.disabled) return;
  const fn = actions[el.dataset.action];
  if (!fn) return;
  ev.preventDefault();
  ev.stopPropagation();
  fn(el, ev);
});

document.addEventListener('submit', (ev) => {
  const form = ev.target.closest('[data-submit]');
  if (!form) return;
  ev.preventDefault();
  submits[form.dataset.submit](form);
});

document.addEventListener('change', (ev) => {
  const el = ev.target.closest('[data-change]');
  if (el) changes[el.dataset.change](el);
});

document.addEventListener('keydown', (ev) => {
  if (ev.key === 'Escape' && ui.modal) { ui.modal = null; renderModal(); }
  if (ev.key === 'Enter' && ev.target.matches('input[type=number]')) ev.target.blur();
});

// ---------------------------------------------------------------- startup

function applyPalette() {
  for (const [name, value] of Palette.cssVariables()) document.documentElement.style.setProperty(name, value);
}

let lastUsageSave = 0;

function onTick() {
  const reason = S.tick();
  if (S.state.usage.session && Date.now() - lastUsageSave > 5000) {
    lastUsageSave = Date.now();
    S.saveUsage();
  }
  if (reason) { showBlock(reason); render(); return; }
  const active = document.activeElement;
  const editing = active && /INPUT|TEXTAREA/.test(active.tagName);
  if (S.state.usage.session || !editing) updateLive();
}

async function start() {
  applyPalette();
  document.title = Defaults.APP_NAME;
  try {
    await S.load();
  } catch (err) {
    $main.innerHTML = `<div class="screen"><h1>Storage unavailable</h1><p>${e(err.message)}</p>
      <p class="muted">Private browsing can block storage. Open the app in a normal browser window.</p></div>`;
    return;
  }
  requestPersistence();
  S.subscribe(() => { if (ui.block) renderBlock(); });
  render();
  const reason = S.tick();
  if (reason) showBlock(reason);
  setInterval(onTick, 1000);
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') { onTick(); render(); } else { S.saveUsage(); }
  });
  window.addEventListener('pagehide', () => S.saveUsage());
  if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});
}

start();
