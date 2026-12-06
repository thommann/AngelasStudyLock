// App state backed by IndexedDB. Mirrors the Android repositories (QuestionRepository,
// AlbumRepository, BlockConfigRepository, UsageRepository); rules come from the shared Kotlin module.

import * as db from './db.js';
import {
  StudyStatus, Defaults, StudyRules, Rewards, LockRules, AlbumPaths, SeedData, status,
} from './kotlin.js';
import { dayKey, dayStart, hourStart, isoDay, secondOfDay, usedMs, pruneSegments } from './time.js';

/** Where the sample questions' images are served from (web/img/). */
export const SEED_MEDIA_PREFIX = 'img/';
/** Prefix for images imported from Anki decks; resolved from the media store. */
export const MEDIA_PREFIX = 'media:';

const defaultPrefs = () => ({
  earnedMinutes: 0,
  currentStreak: 0,
  totalAnsweredToday: 0,
  lastResetDay: null,
  serviceEnabled: false,
  minutesPerCorrect: Defaults.MINUTES_PER_CORRECT,
  streakLength: Defaults.STREAK_LENGTH,
  streakBonus: Defaults.STREAK_BONUS,
  wrongCooldownMinutes: Defaults.WRONG_COOLDOWN_MINUTES,
  correctCooldownMinutes: Defaults.CORRECT_COOLDOWN_MINUTES,
});

const defaultLimits = () => {
  const daily = {};
  const hourly = {};
  for (let d = 1; d <= 7; d++) {
    daily[d] = Defaults.DAILY_LIMIT_MINUTES;
    hourly[d] = Defaults.HOURLY_LIMIT_MINUTES;
  }
  return { daily, hourly };
};

const defaultUsage = () => ({ segments: [], session: null });

export const state = {
  questions: new Map(),
  albums: new Map(),
  styles: new Map(), // id -> { id, css }
  quotes: [],
  schedule: [],
  prefs: defaultPrefs(),
  limits: defaultLimits(),
  blockedApps: [],
  usage: defaultUsage(),
};

// ---- change notification -------------------------------------------------

const listeners = new Set();
export function subscribe(fn) { listeners.add(fn); return () => listeners.delete(fn); }
function emit() { for (const fn of listeners) fn(); }

// ---- ids & persistence ---------------------------------------------------

function nextId(collection) {
  let max = 0;
  for (const item of (collection instanceof Map ? collection.values() : collection)) {
    if (item.id > max) max = item.id;
  }
  return max + 1;
}

const saveKv = (key, value) => db.put('kv', { key, value });
const savePrefs = () => saveKv('prefs', state.prefs);
const saveLimits = () => saveKv('limits', state.limits);
const saveBlockedApps = () => saveKv('blockedApps', state.blockedApps);
export const saveUsage = () => saveKv('usage', state.usage);

// ---- loading & seeding ---------------------------------------------------

export async function load() {
  const [questions, albums, quotes, schedule, kv, styles] = await Promise.all([
    db.getAll('questions'), db.getAll('albums'), db.getAll('quotes'), db.getAll('schedule'), db.getAll('kv'),
    db.getAll('styles'),
  ]);
  const kvMap = Object.fromEntries(kv.map((e) => [e.key, e.value]));
  state.questions = new Map(questions.map((q) => [q.id, q]));
  state.albums = new Map(albums.map((a) => [a.id, a]));
  state.styles = new Map(styles.map((st) => [st.id, st]));
  state.quotes = quotes.sort((a, b) => a.id - b.id);
  state.schedule = schedule.sort((a, b) => a.id - b.id);
  state.prefs = { ...defaultPrefs(), ...(kvMap.prefs || {}) };
  state.limits = { ...defaultLimits(), ...(kvMap.limits || {}) };
  state.blockedApps = kvMap.blockedApps || [];
  state.usage = { ...defaultUsage(), ...(kvMap.usage || {}) };

  if (!kvMap.seeded) {
    await seedQuestions();
    await seedQuotes();
    await saveKv('seeded', true);
  }
  checkAndResetIfNewDay();
}

async function seedQuestions() {
  const samples = SeedData.sampleQuestions(SEED_MEDIA_PREFIX);
  const now = Date.now();
  const albumIds = new Map();
  let albumId = nextId(state.albums);
  const albums = [];
  for (const name of AlbumPaths.withParents(samples.map((s) => s.album))) {
    const album = { id: albumId++, name, createdAt: now };
    albums.push(album);
    albumIds.set(name, album.id);
    state.albums.set(album.id, album);
  }
  let id = nextId(state.questions);
  const questions = samples.map((s) => newQuestion(id++, s.question, s.answer, albumIds.get(s.album), now));
  for (const q of questions) state.questions.set(q.id, q);
  await db.putMany('albums', albums);
  await db.putMany('questions', questions);
}

async function seedQuotes() {
  state.quotes = SeedData.quotes.map((text, i) => ({ id: i + 1, text }));
  await db.clear('quotes');
  await db.putMany('quotes', state.quotes);
}

function newQuestion(id, questionText, answerText, albumId = null, now = Date.now()) {
  return {
    id,
    questionText,
    answerText,
    albumId: albumId ?? null,
    studyStatus: StudyStatus.NEVER_ASKED.name,
    correctCount: 0,
    isFlagged: false,
    flagReason: null,
    previousStatus: null,
    lastAnsweredAt: null,
    createdAt: now,
    styleId: null,  // imported note type's CSS (state.styles)
    sourceId: null, // imported card's id, see AnkiNotes.sourceId
  };
}

// ---- daily reset (UsagePreferences.checkAndResetIfNewDay) ----------------

export function checkAndResetIfNewDay(now = Date.now()) {
  const today = dayKey(now, Defaults.DAY_RESET_HOUR);
  if (state.prefs.lastResetDay === today) return false;
  Object.assign(state.prefs, { earnedMinutes: 0, currentStreak: 0, totalAnsweredToday: 0, lastResetDay: today });
  savePrefs();
  return true;
}

// ---- questions & studying (QuestionRepository) ---------------------------

/** Next question to ask: highest-priority status first, skipping questions on cooldown. */
export function getNextQuestion(albumIds = new Set(), now = Date.now()) {
  const { wrongCooldownMinutes, correctCooldownMinutes } = state.prefs;
  const all = [...state.questions.values()];
  for (const st of StudyRules.priorityStatuses) {
    const candidates = all.filter((q) =>
      !q.isFlagged &&
      q.studyStatus === st.name &&
      (albumIds.size === 0 || albumIds.has(q.albumId)) &&
      StudyRules.isOffCooldown(st, q.lastAnsweredAt ?? null, now, wrongCooldownMinutes, correctCooldownMinutes));
    if (candidates.length) return candidates[Math.floor(Math.random() * candidates.length)];
  }
  return null;
}

export function getStudyableCount(albumIds = new Set()) {
  let n = 0;
  for (const q of state.questions.values()) {
    if (StudyRules.isStudyable(status(q.studyStatus), q.isFlagged) &&
        (albumIds.size === 0 || albumIds.has(q.albumId))) n++;
  }
  return n;
}

/** Counts of unflagged questions per status name, optionally limited to some albums. */
export function getStatusCounts(albumIds = null) {
  const counts = {};
  for (const q of state.questions.values()) {
    if (q.isFlagged) continue;
    if (albumIds && albumIds.size && !albumIds.has(q.albumId)) continue;
    counts[q.studyStatus] = (counts[q.studyStatus] || 0) + 1;
  }
  return counts;
}

/** Map of albumId (null = uncategorized) to status counts. */
export function getAlbumStatusCounts() {
  const result = new Map();
  for (const q of state.questions.values()) {
    if (q.isFlagged) continue;
    const counts = result.get(q.albumId) || {};
    counts[q.studyStatus] = (counts[q.studyStatus] || 0) + 1;
    result.set(q.albumId, counts);
  }
  return result;
}

async function updateQuestionRecord(q) {
  state.questions.set(q.id, q);
  await db.put('questions', q);
  emit();
}

/** Records a correct answer; returns the minutes earned. */
export async function markCorrect(question) {
  const now = Date.now();
  await updateQuestionRecord({
    ...question,
    studyStatus: status(question.studyStatus).nextOnCorrect().name,
    correctCount: question.correctCount + 1,
    lastAnsweredAt: now,
  });
  checkAndResetIfNewDay(now);
  const p = state.prefs;
  const earned = Rewards.minutesForCorrect(p.currentStreak, p.minutesPerCorrect, p.streakLength, p.streakBonus);
  p.earnedMinutes += earned;
  p.currentStreak += 1;
  p.totalAnsweredToday += 1;
  await savePrefs();
  emit();
  return earned;
}

export async function markWrong(question) {
  const now = Date.now();
  await updateQuestionRecord({
    ...question,
    studyStatus: StudyStatus.Companion.onWrong().name,
    correctCount: 0,
    lastAnsweredAt: now,
  });
  checkAndResetIfNewDay(now);
  state.prefs.currentStreak = 0;
  state.prefs.totalAnsweredToday += 1;
  await savePrefs();
  emit();
}

export async function flagQuestion(question, reason) {
  await updateQuestionRecord({
    ...question,
    isFlagged: true,
    flagReason: reason,
    previousStatus: question.studyStatus,
    studyStatus: StudyStatus.FLAGGED.name,
  });
}

export async function unflagQuestion(question) {
  await updateQuestionRecord({
    ...question,
    isFlagged: false,
    flagReason: null,
    studyStatus: question.previousStatus || StudyStatus.NEVER_ASKED.name,
    previousStatus: null,
  });
}

export async function updateQuestionText(question, questionText, answerText) {
  await updateQuestionRecord({ ...question, questionText, answerText });
}

export async function addQuestion(questionText, answerText, albumId = null) {
  const q = newQuestion(nextId(state.questions), questionText, answerText, albumId);
  await updateQuestionRecord(q);
}

export async function deleteQuestion(id) {
  state.questions.delete(id);
  await db.remove('questions', id);
  emit();
}

export async function deleteQuestionsWhere(predicate) {
  const ids = [...state.questions.values()].filter(predicate).map((q) => q.id);
  for (const id of ids) state.questions.delete(id);
  await db.removeMany('questions', ids);
  emit();
}

export const deleteAllQuestions = () => deleteQuestionsWhere(() => true);

// ---- albums (AlbumRepository) -------------------------------------------

export async function getOrCreateAlbum(name) {
  for (const a of state.albums.values()) if (a.name === name) return a.id;
  const album = { id: nextId(state.albums), name, createdAt: Date.now() };
  state.albums.set(album.id, album);
  await db.put('albums', album);
  emit();
  return album.id;
}

export async function renameAlbum(id, name) {
  const album = { ...state.albums.get(id), name };
  state.albums.set(id, album);
  await db.put('albums', album);
  emit();
}

export async function deleteAlbum(id, deleteQuestions) {
  const affected = [...state.questions.values()].filter((q) => q.albumId === id);
  if (deleteQuestions) {
    for (const q of affected) state.questions.delete(q.id);
    await db.removeMany('questions', affected.map((q) => q.id));
  } else {
    const updated = affected.map((q) => ({ ...q, albumId: null }));
    for (const q of updated) state.questions.set(q.id, q);
    await db.putMany('questions', updated);
  }
  state.albums.delete(id);
  await db.remove('albums', id);
  emit();
}

/** CSS of a question's note type ('' for questions not imported with one). */
export function styleCss(question) {
  return (question.styleId != null && state.styles.get(question.styleId)?.css) || '';
}

/** Id of the stored style with this CSS, adding it if new. */
async function styleIdFor(css) {
  if (!css) return null;
  for (const st of state.styles.values()) if (st.css === css) return st.id;
  const style = { id: nextId(state.styles), css };
  state.styles.set(style.id, style);
  await db.put('styles', style);
  return style.id;
}

/**
 * Adds imported questions ({question, answer, sourceId, css} by deck name) and media. A question
 * imported before (same sourceId, or from before sourceIds with the same question text) is
 * updated in place, keeping its album and study progress. Returns { added, updated }.
 */
export async function importQuestions(questionsByDeck, media) {
  if (media.length) await db.putMany('media', media);
  const bySource = new Map();
  const legacyByText = new Map();
  for (const q of state.questions.values()) {
    if (q.sourceId) bySource.set(q.sourceId, q);
    else legacyByText.set(q.questionText, [...(legacyByText.get(q.questionText) || []), q]);
  }
  let id = nextId(state.questions);
  let added = 0;
  let updated = 0;
  for (const [deck, items] of questionsByDeck) {
    const albumId = await getOrCreateAlbum(deck);
    const now = Date.now();
    const changed = [];
    for (const it of items) {
      const styleId = await styleIdFor(it.css || '');
      const existing = (it.sourceId && bySource.get(it.sourceId)) || legacyByText.get(it.question)?.shift();
      if (existing) {
        const q = { ...existing, questionText: it.question, answerText: it.answer, styleId, sourceId: it.sourceId ?? null };
        bySource.set(q.sourceId, q);
        changed.push(q);
        updated++;
      } else {
        const q = { ...newQuestion(id++, it.question, it.answer, albumId, now), styleId, sourceId: it.sourceId ?? null };
        if (q.sourceId) bySource.set(q.sourceId, q);
        changed.push(q);
        added++;
      }
    }
    for (const q of changed) state.questions.set(q.id, q);
    await db.putMany('questions', changed);
  }
  emit();
  return { added, updated };
}

/** "Reset Questions & Albums": wipes questions, albums, media and reward settings, then reseeds. */
export async function resetQuestions() {
  await Promise.all([db.clear('questions'), db.clear('albums'), db.clear('media'), db.clear('styles')]);
  state.questions.clear();
  state.albums.clear();
  state.styles.clear();
  Object.assign(state.prefs, {
    minutesPerCorrect: Defaults.MINUTES_PER_CORRECT,
    streakLength: Defaults.STREAK_LENGTH,
    streakBonus: Defaults.STREAK_BONUS,
  });
  await savePrefs();
  await seedQuestions();
  emit();
}

// ---- rewards (UsageRepository) -------------------------------------------

const rewardClamps = {
  minutesPerCorrect: (v) => Rewards.clampMinutesPerCorrect(v),
  streakLength: (v) => Rewards.clampStreakLength(v),
  streakBonus: (v) => Rewards.clampStreakBonus(v),
  wrongCooldownMinutes: (v) => Rewards.clampCooldown(v),
  correctCooldownMinutes: (v) => Rewards.clampCooldown(v),
};

export async function setReward(key, value) {
  state.prefs[key] = rewardClamps[key](value);
  await savePrefs();
  emit();
}

// ---- lock configuration (BlockConfigRepository) --------------------------

export function dailyLimitToday(now = Date.now()) { return state.limits.daily[isoDay(new Date(now))]; }
export function hourlyLimitNow(now = Date.now()) { return state.limits.hourly[isoDay(new Date(now))]; }

export async function setLimit(kind, day, minutes) {
  state.limits[kind][day] = Rewards.clampLimit(minutes);
  await saveLimits();
  emit();
}

export function isInBlockWindow(now = Date.now()) {
  const day = isoDay(new Date(now));
  const sec = secondOfDay(now);
  return state.schedule.some((e) => e.dayOfWeek === day && e.enabled !== false &&
    LockRules.isInWindow(e.startHour, e.startMinute, e.endHour, e.endMinute, sec));
}

export async function addScheduleEntry(entry) {
  const e = { id: nextId(state.schedule), enabled: true, ...entry };
  state.schedule.push(e);
  await db.put('schedule', e);
  emit();
}

export async function deleteScheduleEntry(id) {
  state.schedule = state.schedule.filter((e) => e.id !== id);
  await db.remove('schedule', id);
  emit();
}

export async function addQuote(text) {
  const q = { id: nextId(state.quotes), text };
  state.quotes.push(q);
  await db.put('quotes', q);
  emit();
}

export async function deleteQuote(id) {
  state.quotes = state.quotes.filter((q) => q.id !== id);
  await db.remove('quotes', id);
  emit();
}

export function randomQuote() {
  if (!state.quotes.length) return '';
  return state.quotes[Math.floor(Math.random() * state.quotes.length)].text;
}

export async function setBlockedApps(apps) {
  state.blockedApps = apps;
  await saveBlockedApps();
  emit();
}

export async function setServiceEnabled(enabled) {
  state.prefs.serviceEnabled = enabled;
  await savePrefs();
  emit();
}

/** "Reset Lock Settings": limits, schedule, apps, quotes and preferences back to defaults. */
export async function resetLockSettings() {
  endSession();
  state.prefs = { ...defaultPrefs(), lastResetDay: state.prefs.lastResetDay };
  state.limits = defaultLimits();
  state.blockedApps = [];
  state.schedule = [];
  await Promise.all([savePrefs(), saveLimits(), saveBlockedApps(), db.clear('schedule'), seedQuotes()]);
  emit();
}

// ---- screen-time bank ----------------------------------------------------
// A browser cannot see or block other apps, so usage is a session the user starts before using
// their apps. It counts against the daily and hourly limits; once a limit is reached, earned
// minutes are spent, and when none are left the block screen is shown (as AppMonitorService does).

export function usageStats(now = Date.now()) {
  const { segments, session } = state.usage;
  const start = session ? session.start : null;
  const usedTodayMinutes = Math.floor(usedMs(segments, start, dayStart(now, Defaults.DAY_RESET_HOUR), now) / 60_000);
  const usedThisHourMinutes = Math.floor(usedMs(segments, start, hourStart(now), now) / 60_000);
  const dailyLimit = dailyLimitToday(now);
  const hourlyLimit = hourlyLimitNow(now);
  const inBlockWindow = isInBlockWindow(now);
  const limitReason = LockRules.blockReason(usedTodayMinutes, dailyLimit, usedThisHourMinutes, hourlyLimit);
  return {
    usedTodayMinutes, usedThisHourMinutes, dailyLimit, hourlyLimit, inBlockWindow, limitReason,
    earnedMinutes: state.prefs.earnedMinutes,
    sessionMs: session ? now - session.start : 0,
    running: !!session,
  };
}

/** Whether settings are locked because blocking is on and a limit or schedule applies. */
export function anyLimitReached(now = Date.now()) {
  if (!state.prefs.serviceEnabled) return false;
  const s = usageStats(now);
  return s.inBlockWindow || s.limitReason != null;
}

/** Why a session may not run right now, or null when it may. */
export function blockReasonNow(now = Date.now()) {
  if (!state.prefs.serviceEnabled) return null;
  const s = usageStats(now);
  if (s.inBlockWindow) return LockRules.SCHEDULE_BLOCK_REASON;
  if (s.limitReason && state.prefs.earnedMinutes <= 0) return s.limitReason;
  return null;
}

/** Starts a session; returns the block reason instead when it is not allowed. */
export function startSession(now = Date.now()) {
  if (state.usage.session) return null;
  const reason = blockReasonNow(now);
  if (reason) return reason;
  state.usage.session = { start: now, lastTick: now, consumedMs: 0 };
  saveUsage();
  emit();
  return null;
}

export function endSession(now = Date.now()) {
  const session = state.usage.session;
  if (!session) return;
  if (now > session.start) state.usage.segments.push([session.start, now]);
  state.usage.segments = pruneSegments(state.usage.segments, now);
  state.usage.session = null;
  saveUsage();
  emit();
}

/**
 * Advances the running session to `now`. Spends earned minutes while over a limit and ends
 * the session when it must be blocked. Returns the block reason when it ended the session.
 */
export function tick(now = Date.now()) {
  if (checkAndResetIfNewDay(now)) emit();
  const session = state.usage.session;
  if (!session) return null;
  const dt = Math.max(0, now - session.lastTick);
  session.lastTick = now;
  let reason = null;
  if (state.prefs.serviceEnabled) {
    const s = usageStats(now);
    if (s.inBlockWindow) {
      reason = LockRules.SCHEDULE_BLOCK_REASON;
    } else if (s.limitReason) {
      if (state.prefs.earnedMinutes > 0) {
        session.consumedMs += dt;
        let spent = false;
        while (session.consumedMs >= 60_000 && state.prefs.earnedMinutes > 0) {
          session.consumedMs -= 60_000;
          state.prefs.earnedMinutes -= 1;
          spent = true;
        }
        if (spent) { savePrefs(); emit(); }
      }
      if (state.prefs.earnedMinutes <= 0) reason = s.limitReason;
    }
  }
  if (reason) endSession(now);
  return reason;
}

// ---- backup --------------------------------------------------------------

const blobToDataUrl = (blob) => new Promise((resolve, reject) => {
  const r = new FileReader();
  r.onload = () => resolve(r.result);
  r.onerror = () => reject(r.error);
  r.readAsDataURL(blob);
});

export async function exportBackup() {
  const media = await db.getAll('media');
  return {
    app: 'angelas-study-lock',
    version: 1,
    exportedAt: new Date().toISOString(),
    questions: [...state.questions.values()],
    albums: [...state.albums.values()],
    styles: [...state.styles.values()],
    quotes: state.quotes,
    schedule: state.schedule,
    prefs: state.prefs,
    limits: state.limits,
    blockedApps: state.blockedApps,
    usage: state.usage,
    media: await Promise.all(media.map(async (m) => ({ name: m.name, dataUrl: await blobToDataUrl(m.blob) }))),
  };
}

export async function importBackup(data) {
  if (!data || data.app !== 'angelas-study-lock') throw new Error('Not a Study Lock backup file');
  const media = await Promise.all((data.media || []).map(async (m) => ({
    name: m.name, blob: await (await fetch(m.dataUrl)).blob(),
  })));
  for (const store of ['questions', 'albums', 'styles', 'quotes', 'schedule', 'media']) await db.clear(store);
  await db.putMany('questions', data.questions || []);
  await db.putMany('albums', data.albums || []);
  await db.putMany('styles', data.styles || []);
  await db.putMany('quotes', data.quotes || []);
  await db.putMany('schedule', data.schedule || []);
  await db.putMany('media', media);
  await saveKv('prefs', data.prefs || defaultPrefs());
  await saveKv('limits', data.limits || defaultLimits());
  await saveKv('blockedApps', data.blockedApps || []);
  await saveKv('usage', data.usage || defaultUsage());
  await saveKv('seeded', true);
  await load();
  emit();
}
