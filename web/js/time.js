// Pure time helpers for the screen-time bank (unit tested in web/tests).

const HOUR = 3_600_000;

/** ISO day of week for a date: 1 = Monday .. 7 = Sunday. */
export function isoDay(date) {
  return ((date.getDay() + 6) % 7) + 1;
}

/** Start (ms) of the "study day" containing `now`, which begins at `resetHour`:00 local time. */
export function dayStart(now, resetHour) {
  const d = new Date(now);
  const start = new Date(d.getFullYear(), d.getMonth(), d.getDate(), resetHour, 0, 0, 0);
  if (d < start) start.setDate(start.getDate() - 1);
  return start.getTime();
}

/** Identifier of the study day containing `now`, e.g. "2026-12-06". */
export function dayKey(now, resetHour) {
  const d = new Date(dayStart(now, resetHour));
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** Start (ms) of the clock hour containing `now`. */
export function hourStart(now) {
  const d = new Date(now);
  d.setMinutes(0, 0, 0);
  return d.getTime();
}

/** Seconds since local midnight. */
export function secondOfDay(now) {
  const d = new Date(now);
  return d.getHours() * 3600 + d.getMinutes() * 60 + d.getSeconds();
}

/**
 * Milliseconds of usage inside [windowStart, now]: recorded `segments` ([start, end] pairs)
 * plus the running session that started at `sessionStart` (or null).
 */
export function usedMs(segments, sessionStart, windowStart, now) {
  let total = 0;
  const add = (start, end) => {
    const s = Math.max(start, windowStart);
    const e = Math.min(end, now);
    if (e > s) total += e - s;
  };
  for (const [start, end] of segments) add(start, end);
  if (sessionStart != null) add(sessionStart, now);
  return total;
}

/** Drops segments that ended more than two days ago. */
export function pruneSegments(segments, now) {
  return segments.filter(([, end]) => end > now - 48 * HOUR);
}

/** "m:ss" or "h:mm:ss" for a duration in ms. */
export function formatDuration(ms) {
  const totalSeconds = Math.max(0, Math.floor(ms / 1000));
  const h = Math.floor(totalSeconds / 3600);
  const m = Math.floor((totalSeconds % 3600) / 60);
  const s = totalSeconds % 60;
  const mmss = `${String(m).padStart(h ? 2 : 1, '0')}:${String(s).padStart(2, '0')}`;
  return h ? `${h}:${mmss}` : mmss;
}
