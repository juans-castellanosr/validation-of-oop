// Synthetic regression tests of the capture math (web/metrics.js). They feed volumes far beyond a
// 10-minute soak without playing; they are not a stability validation of the game.
import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { originalSummary, syntheticSessions } from "./summary-original.mjs";
const { distribution, captureSummary } = createRequire(import.meta.url)("../metrics.js");

const session = n => ({ ...syntheticSessions(n)[0], raf: n, drawn: n, newStates: n, repeated: 0, warmEnd: 0, end: n * 33 });

test("matches the original percentiles, mean and max on soak-sized data", () => {
  for (const n of [1, 2, 3, 100, 13000]) {
    const before = originalSummary(syntheticSessions(n)).frameIntervalMs;
    const after = distribution(syntheticSessions(n)[0].intervals);
    for (const k of ["n", "p50", "p95", "p99", "max"]) assert.equal(after[k], before[k], `${k} for n=${n}`);
    assert.ok(Math.abs(after.mean - before.mean) < 1e-9);
  }
});

test("the original code overflows the stack at large volumes (documents the defect)", () => {
  assert.throws(() => originalSummary(syntheticSessions(130000)), RangeError);
});

for (const n of [10000, 20000, 50000, 100000, 200000, 500000]) {
  test(`summarizes ${n} samples without failing`, () => {
    const s = captureSummary([session(n)], { stampsSent: 1, stampsResolved: 1, stampsLost: 0 });
    assert.equal(s.frameIntervalMs.n, n);
    assert.ok(s.frameIntervalMs.max >= s.frameIntervalMs.p99 && s.frameIntervalMs.p99 >= s.frameIntervalMs.p50);
  });
}

test("empty capture", () => {
  const s = captureSummary([], { stampsSent: 0, stampsResolved: 0, stampsLost: 0 });
  assert.equal(s.runningSeconds, 0);
  assert.deepEqual(s.keyToPixelsMs, { n: 0, mean: null, p50: null, p95: null, p99: null, max: null });
});
