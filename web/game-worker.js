// Game worker: runs WorkerGameHost (the game and its renderer) in its own CheerpJ, headless, and replays each
// recorded frame on the OffscreenCanvas transferred by the page. In the page's lab mode it also measures what
// reaches the screen; otherwise it keeps no measurements.
importScripts('https://cjrtnc.leaningtech.com/5.0/loader.js', 'replay.js', 'metrics.js');
const abs = () => performance.timeOrigin + performance.now();
let lab = false, badFrameReported = false, cv = null, g = null, dpr = 1, viewW = 0, viewH = 0, pending = null, wantFrame = true, lastDraw = 0;
const images = [], inbox = [];
const report = text => postMessage({ type: 'line', line: 'LOG 0 ' + btoa(unescape(encodeURIComponent(text))) });

// Metrics. A drawn frame is a recorded frame replayed on the canvas inside a rAF callback, which is the last
// point JavaScript can observe; the compositor presents it at the next vsync, which no web API exposes.
// A new simulation state is a drawn frame whose snapshot has a different simulated time than the previous one.
const RUNNING = 1, WARM_UP_MS = 2000, STAMP_TIMEOUT_MS = 2000;
const stamps = new Map(), sessions = [];
let lastDrawSim = -1, cur = null, stampsSent = 0, stampsResolved = 0, stampsLost = 0;
let lastSim = null, lastProducedAt = 0, lastDrawnAt = 0, errors = 0, sceneInfo = null;
const second = () => ({ raf: 0, produced: 0, drawn: 0, newStates: 0, repeated: 0, recordMs: [], replayMs: [], gaps: [],
  key: [], mouse: [], status: -1, simFirst: null, simLast: null, simFirstAt: 0, simLastAt: 0 });
let s1 = second();
const reportError = what => { errors++; report('worker ' + what); };
self.addEventListener('error', e => reportError('error: ' + e.message));
self.addEventListener('unhandledrejection', e => reportError('unhandled rejection: ' + (e.reason && e.reason.stack || e.reason)));

function captureOpen(now) {
  cur = { startedAt: new Date().toISOString(), start: now, warmEnd: now + WARM_UP_MS, end: now, raf: 0, drawn: 0, newStates: 0, repeated: 0,
    intervals: [], stateIntervals: [], key: [], mouse: [], dpr, canvas: `${cv.width}x${cv.height}`, simStart: null, simEnd: null, lastDraw: 0, lastState: 0 };
  sessions.push(cur);
}

function draw(f, now) {
  if (!replayFrame(g, images, f.b, f.len, f.strs) && !badFrameReported) {
    badFrameReported = true;
    reportError('unknown drawing operation in a recorded frame');
  }
  const t1 = performance.now(), at = abs();
  if (lab) s1.replayMs.push(t1 - now);
  s1.drawn++; s1.status = f.status;
  if (lab && lastDraw) s1.gaps.push(t1 - lastDraw);
  lastDraw = t1;
  const isNew = f.sim !== lastDrawSim; lastDrawSim = f.sim; if (isNew) s1.newStates++;
  lastSim = f.sim; lastDrawnAt = t1;
  // Simulation ticks are counted from simulated time (one tick is 1/60 s of game time), so they measure the
  // engine's real pace independently of how many frames reach the screen.
  if (f.status === RUNNING) { if (s1.simFirst === null) { s1.simFirst = f.sim; s1.simFirstAt = t1; } s1.simLast = f.sim; s1.simLastAt = t1; }
  if (lab && f.status === RUNNING && !cur) captureOpen(t1);
  if (f.status !== RUNNING && cur) { cur.end = t1; cur = null; }
  const measured = cur && t1 >= cur.warmEnd;
  if (measured) {
    cur.drawn++; cur.end = t1; if (cur.simStart === null) cur.simStart = f.sim; cur.simEnd = f.sim;
    if (cur.lastDraw) cur.intervals.push(+(t1 - cur.lastDraw).toFixed(2)); cur.lastDraw = t1;
    if (isNew) { cur.newStates++; if (cur.lastState) cur.stateIntervals.push(+(t1 - cur.lastState).toFixed(2)); cur.lastState = t1; }
  }
  for (const seq of f.applied) {
    const st = stamps.get(seq); if (!st) continue; stamps.delete(seq); stampsResolved++;
    const ms = at - st.at; s1[st.kind].push(ms); if (measured) cur[st.kind].push(+ms.toFixed(2));
  }
}

function loop() {
  const now = performance.now();
  s1.raf++;
  const measuring = cur && now >= cur.warmEnd;
  if (measuring) cur.raf++;
  if (pending && g) { const f = pending; pending = null; wantFrame = true; draw(f, now); }
  else { s1.repeated++; if (measuring) cur.repeated++; }
  for (const [seq, st] of stamps) if (abs() - st.at > STAMP_TIMEOUT_MS) { stamps.delete(seq); stampsLost++; }
  requestAnimationFrame(loop);
}

function resize() {
  if (!cv || !viewW) return;
  const w = Math.round(viewW * dpr), h = Math.round(viewH * dpr);
  if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; }
}

setInterval(() => {
  if (!lab) { s1 = second(); return; }
  const simSpan = (s1.simLastAt - s1.simFirstAt) / 1000, gaps = distribution(s1.gaps);
  postMessage({ type: 'stats', simTicksPerS: s1.simFirst !== null && simSpan > 0.5 ? Math.round((s1.simLast - s1.simFirst) * 60 / simSpan * 10) / 10 : null,
    scene: sceneInfo, displayRaf: s1.raf, framesProduced: s1.produced, framesDrawn: s1.drawn, newSimStates: s1.newStates,
    repeatedRaf: s1.repeated, running: !!cur, status: s1.status, recordMs: mean(s1.recordMs), replayMs: mean(s1.replayMs),
    frameMsP50: gaps.p50, frameMsP95: gaps.p95, frameMsP99: gaps.p99,
    keyMs: mean(s1.key), mouseMs: mean(s1.mouse), inputSamples: s1.key.length + s1.mouse.length,
    stampsSent, stampsResolved, stampsLost, lastSim, errors,
    msSinceProduced: lastProducedAt ? Math.round(performance.now() - lastProducedAt) : null,
    msSinceDrawn: lastDrawnAt ? Math.round(performance.now() - lastDrawnAt) : null, canvas: cv ? `${cv.width}x${cv.height}` : '', dpr });
  s1 = second();
}, 1000);

onmessage = async (e) => {
  const m = e.data;
  if (m.type === 'line') {
    if (m.line.startsWith('VIEW ')) { const p = atob(m.line.split(' ')[2]).split(' '); viewW = +p[0]; viewH = +p[1]; resize(); }
    if (m.stamp) { stamps.set(+m.line.split(' ')[1], m.stamp); stampsSent++; }
    inbox.push(m.line); return;
  }
  if (m.type === 'dpr') { dpr = m.dpr; resize(); return; }
  if (m.type === 'resetCapture') { sessions.length = 0; cur = null; stamps.clear(); stampsSent = stampsResolved = stampsLost = 0; return; }
  if (m.type === 'export') {
    try { postMessage({ type: 'capture', summary: captureSummary(sessions, { stampsSent, stampsResolved, stampsLost }),
      sessions: m.summaryOnly ? [] : sessions.map(({ lastDraw, lastState, ...x }) => x) }); }
    catch (err) { postMessage({ type: 'capture', error: String(err && err.stack || err), summary: { runningSeconds: 0 } }); }
    return;
  }
  if (m.type !== 'init') return;
  lab = !!m.lab; cv = m.canvas; dpr = m.dpr; g = cv.getContext('2d');
  cv.addEventListener?.('contextlost', () => report('canvas context lost'));
  cv.addEventListener?.('contextrestored', () => report('canvas context restored'));
  loadSceneFonts(self.fonts).catch(err => report('scene fonts unavailable, using sans-serif: ' + err)).then(() => requestAnimationFrame(loop));
  // The worker's JVM gets its own home and temp folders so it never writes the same files as the page's JVM.
  try {
    await cheerpjInit({ version: 17, javaProperties: ['java.awt.headless=true', 'user.home=/files/.game-worker/home', 'java.io.tmpdir=/files/.game-worker/tmp'], natives: {
      Java_co_edu_autonoma_ancientseas_web_BrowserWorkerLink_postLine(lib, line) { postMessage({ type: 'line', line }); },
      Java_co_edu_autonoma_ancientseas_web_BrowserWorkerLink_pollLine(lib) { return inbox.length ? inbox.shift() : null; },
      Java_co_edu_autonoma_ancientseas_web_BrowserWorkerCanvas_nativePixelRatio(lib) { return dpr; },
      Java_co_edu_autonoma_ancientseas_web_BrowserWorkerCanvas_nativeReportScene(lib, json) { sceneInfo = JSON.parse(json); },
      Java_co_edu_autonoma_ancientseas_web_BrowserWorkerCanvas_nativeFrameWanted(lib) { return wantFrame; },
      Java_co_edu_autonoma_ancientseas_web_BrowserWorkerCanvas_nativeCommitFrame(lib, b, len, strs, recordMs, sim, status, applied) {
        pending = { b: b.slice(0, len), len, strs, sim, status, applied: applied ? applied.split(',').map(Number) : [] };
        wantFrame = false; s1.produced++; if (lab) s1.recordMs.push(recordMs); lastProducedAt = performance.now();
      },
      Java_co_edu_autonoma_ancientseas_web_BrowserWorkerCanvas_nativeRelease(lib, id) { delete images[id]; },
      async Java_co_edu_autonoma_ancientseas_web_BrowserWorkerCanvas_nativeUpload(lib, id, argb, w, h) {
        const c = new OffscreenCanvas(w, h); const cx = c.getContext('2d'); const img = cx.createImageData(w, h); const d = img.data;
        for (let p = 0, q = 0; p < w * h; p++, q += 4) { const v = argb[p]; d[q] = (v >>> 16) & 255; d[q + 1] = (v >>> 8) & 255; d[q + 2] = v & 255; d[q + 3] = (v >>> 24) & 255; }
        cx.putImageData(img, 0, 0); images[id] = c;
      }
    }});
    await cheerpjRunMain('co.edu.autonoma.ancientseas.ui.WorkerGameHost', m.jar);
    throw new Error('the game host stopped');
  } catch (err) {
    reportError('fatal: ' + (err && err.stack || err));
    postMessage({ type: 'failed', reason: String(err && err.message || err) });
  }
};
