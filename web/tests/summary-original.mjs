// Fixture: the collector's distribution and summary code exactly as game-worker.js had it before metrics.js existed,
// fed with synthetic sessions, to measure where (if anywhere) it fails.
const avg = a => a.length ? a.reduce((x, y) => x + y, 0) / a.length : null;
const pct = (a, p) => { if (!a.length) return null; const s = [...a].sort((x, y) => x - y); return s[Math.min(s.length - 1, Math.ceil(s.length * p) - 1)]; };
const dist = a => ({ n: a.length, mean: avg(a), p50: pct(a, .5), p95: pct(a, .95), p99: pct(a, .99), max: a.length ? Math.max(...a) : null });
export function originalSummary(sessions) {
  const all = k => sessions.flatMap(x => x[k]);
  return { frameIntervalMs: dist(all('intervals')), newStateIntervalMs: dist(all('stateIntervals')), keyToPixelsMs: dist(all('key')), clickToPixelsMs: dist(all('mouse')) };
}
export function syntheticSessions(samples) {
  const intervals = Array.from({ length: samples }, (_, i) => 25 + (i * 7919) % 40 + 0.37);
  return [{ intervals, stateIntervals: intervals.slice(), key: intervals.slice(0, 200), mouse: intervals.slice(0, 60) }];
}
