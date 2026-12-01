// Distribution and summary math of the game worker's capture, loaded by the worker with importScripts and by
// web/tests/metrics.test.mjs. Nothing here spreads a growing array into function arguments: soak runs collect tens of
// thousands of samples, and Math.max(...samples) overflowed the stack at about 100 000 samples in a worker.
function mean(samples) {
  if (!samples.length) return null;
  let sum = 0;
  for (let i = 0; i < samples.length; i++) sum += samples[i];
  return sum / samples.length;
}
function distribution(samples) {
  if (!samples.length) return { n: 0, mean: null, p50: null, p95: null, p99: null, max: null };
  const sorted = Float64Array.from(samples).sort();
  const at = p => sorted[Math.min(sorted.length - 1, Math.ceil(sorted.length * p) - 1)];
  return { n: sorted.length, mean: mean(samples), p50: at(.5), p95: at(.95), p99: at(.99), max: sorted[sorted.length - 1] };
}
function collect(sessions, key) {
  const out = [];
  for (const s of sessions) for (let i = 0; i < s[key].length; i++) out.push(s[key][i]);
  return out;
}
function captureSummary(sessions, counters) {
  const secs = sessions.reduce((t, x) => t + Math.max(0, x.end - x.warmEnd), 0) / 1000;
  const sum = k => sessions.reduce((t, x) => t + x[k], 0);
  // One simulation tick is 1/60 s of game time; ticks per second of RUNNING time measure the engine's pace.
  const simSeconds = sessions.reduce((t, x) => t + (x.simStart === null || x.simStart === undefined ? 0 : x.simEnd - x.simStart), 0);
  return { runningSeconds: +secs.toFixed(1), sessions: sessions.length, simTicksPerS: secs ? simSeconds * 60 / secs : null,
    displayRafPerS: secs ? sum('raf') / secs : null, framesDrawnPerS: secs ? sum('drawn') / secs : null,
    newSimStatesPerS: secs ? sum('newStates') / secs : null, repeatedRafPerS: secs ? sum('repeated') / secs : null,
    frameIntervalMs: distribution(collect(sessions, 'intervals')), newStateIntervalMs: distribution(collect(sessions, 'stateIntervals')),
    keyToPixelsMs: distribution(collect(sessions, 'key')), clickToPixelsMs: distribution(collect(sessions, 'mouse')), ...counters };
}
if (typeof module !== 'undefined') module.exports = { mean, distribution, captureSummary };
