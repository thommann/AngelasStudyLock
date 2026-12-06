// Run with: ./gradlew :shared:buildWeb && node --test web/tests/*.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { dayStart, dayKey, hourStart, isoDay, usedMs, pruneSegments, formatDuration } from '../js/time.js';
import * as S from '../js/store.js';

const at = (y, mo, d, h, mi = 0) => new Date(y, mo - 1, d, h, mi).getTime();

test('study day starts at the reset hour', () => {
  assert.equal(dayStart(at(2026, 12, 6, 2, 59), 3), at(2026, 12, 5, 3));
  assert.equal(dayStart(at(2026, 12, 6, 3, 0), 3), at(2026, 12, 6, 3));
  assert.equal(dayKey(at(2026, 12, 6, 1), 3), '2026-12-05');
  assert.equal(dayKey(at(2026, 12, 6, 10), 3), '2026-12-06');
});

test('hour start and ISO day', () => {
  assert.equal(hourStart(at(2026, 12, 6, 10, 42)), at(2026, 12, 6, 10));
  assert.equal(isoDay(new Date(2026, 11, 7)), 1); // Monday
  assert.equal(isoDay(new Date(2026, 11, 6)), 7); // Sunday
});

test('usage is clipped to the window and includes the running session', () => {
  const min = 60_000;
  const segments = [[0, 10 * min], [20 * min, 30 * min]];
  assert.equal(usedMs(segments, null, 5 * min, 60 * min), 15 * min);
  assert.equal(usedMs(segments, 50 * min, 25 * min, 60 * min), 15 * min);
  assert.deepEqual(pruneSegments([[0, 1], [0, 49 * 3_600_000]], 50 * 3_600_000), [[0, 49 * 3_600_000]]);
});

test('duration format', () => {
  assert.equal(formatDuration(65_000), '1:05');
  assert.equal(formatDuration(3_725_000), '1:02:05');
});

const q = (id, studyStatus, extra = {}) => ({
  id, questionText: `Q${id}`, answerText: 'A', albumId: 1, studyStatus, correctCount: 0,
  isFlagged: false, flagReason: null, previousStatus: null, lastAnsweredAt: null, createdAt: 0, ...extra,
});

test('next question follows the shared priority and cooldown rules', () => {
  const now = Date.now();
  S.state.questions = new Map([
    [1, q(1, 'MASTERED')],
    [2, q(2, 'WRONG', { lastAnsweredAt: now - 60_000 })], // on 5-minute cooldown
    [3, q(3, 'CORRECT_ONCE', { albumId: 2 })],
    [4, q(4, 'NEVER_ASKED', { isFlagged: true, studyStatus: 'FLAGGED' })],
  ]);
  assert.equal(S.getNextQuestion(new Set(), now).id, 3);
  assert.equal(S.getNextQuestion(new Set([1]), now).id, 1);
  S.state.questions.get(2).lastAnsweredAt = now - 6 * 60_000;
  assert.equal(S.getNextQuestion(new Set(), now).id, 2);
  assert.equal(S.getStudyableCount(), 3);
  assert.deepEqual(S.getStatusCounts(), { MASTERED: 1, WRONG: 1, CORRECT_ONCE: 1 });
});

test('limits and schedule produce block reasons', () => {
  const now = at(2026, 12, 7, 12, 30); // Monday 12:30
  S.state.prefs.serviceEnabled = true;
  S.state.prefs.earnedMinutes = 0;
  S.state.limits.daily[1] = 30;
  S.state.limits.hourly[1] = 15;
  S.state.usage = { segments: [[now - 20 * 60_000, now]], session: null };
  assert.equal(S.blockReasonNow(now), 'Hourly limit reached: 20m / 15m');
  S.state.prefs.earnedMinutes = 5;
  assert.equal(S.blockReasonNow(now), null); // earned minutes can be spent
  S.state.schedule = [{ id: 1, dayOfWeek: 1, startHour: 11, startMinute: 0, endHour: 13, endMinute: 0 }];
  assert.equal(S.blockReasonNow(now), 'Blocked by schedule');
  S.state.prefs.serviceEnabled = false;
  assert.equal(S.blockReasonNow(now), null);
  S.state.schedule = [];
});
