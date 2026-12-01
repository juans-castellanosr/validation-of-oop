// Replays a frame recorded by RecordingGraphics2D on a Canvas2D context. Loaded by the game worker with
// importScripts; it has no other dependency, so a page can also load it with a classic <script>.
//
// Format of the command buffer (one number per entry):
//   1 transform a b c d e f · 2 color r g b alpha · 3 linear x1 y1 x2 y2 stops · 4 radial cx cy r fx fy stops
//   5 alpha a · 6 stroke width cap join miter · 7 fill path · 8 draw path · 9 image id · 10 text index size style x y
//   stops = n, then n × (fraction r g b alpha); path = segments, evenOdd, then per segment its type and coordinates.

// The scene's text uses Java's logical SansSerif font, which CheerpJ draws with Liberation Sans; the canvas
// loads the same two files from the CheerpJ runtime so glyphs and widths match what Java measured.
const SCENE_FONT_FAMILY = '"Ancient Seas Sans", sans-serif';
const SCENE_FONT_BASE = 'https://cjrtnc.leaningtech.com/5.0/fc/ttf/';

/** Loads the scene's fonts into the given FontFaceSet (self.fonts in a worker, document.fonts in a page). */
async function loadSceneFonts(fontSet) {
  const faces = [new FontFace('Ancient Seas Sans', `url(${SCENE_FONT_BASE}LiberationSans-Regular.ttf)`, { weight: '400' }),
                 new FontFace('Ancient Seas Sans', `url(${SCENE_FONT_BASE}LiberationSans-Bold.ttf)`, { weight: '700' })];
  for (const face of await Promise.all(faces.map(f => f.load()))) fontSet.add(face);
}

const REPLAY_CAPS = ['butt', 'round', 'square'], REPLAY_JOINS = ['miter', 'round', 'bevel'];

function replayColor(b, i) { return `rgba(${b[i]},${b[i + 1]},${b[i + 2]},${b[i + 3]})`; }

function replayStops(gradient, b, i) {
  const n = b[i++];
  for (let s = 0; s < n; s++) { gradient.addColorStop(b[i], replayColor(b, i + 1)); i += 5; }
  return i;
}

function replayPath(g, b, i) {
  const n = b[i++]; const evenOdd = b[i++] === 1; g.beginPath();
  for (let s = 0; s < n; s++) {
    const t = b[i++];
    if (t === 0) { g.moveTo(b[i], b[i + 1]); i += 2; }
    else if (t === 1) { g.lineTo(b[i], b[i + 1]); i += 2; }
    else if (t === 2) { g.quadraticCurveTo(b[i], b[i + 1], b[i + 2], b[i + 3]); i += 4; }
    else if (t === 3) { g.bezierCurveTo(b[i], b[i + 1], b[i + 2], b[i + 3], b[i + 4], b[i + 5]); i += 6; }
    else { g.closePath(); }
  }
  return [i, evenOdd ? 'evenodd' : 'nonzero'];
}

/**
 * Draws one recorded frame, clearing the canvas first.
 * @param g      the Canvas2D context
 * @param images uploaded images by id
 * @param b      the command buffer
 * @param len    how many entries belong to the frame
 * @param strs   the frame's texts, separated by U+0001
 * @returns false if the buffer holds an unknown operation
 */
function replayFrame(g, images, b, len, strs) {
  const texts = strs ? strs.split('\u0001') : [];
  g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1; g.clearRect(0, 0, g.canvas.width, g.canvas.height);
  let i = 0;
  while (i < len) {
    const op = b[i++];
    if (op === 1) { g.setTransform(b[i], b[i + 1], b[i + 2], b[i + 3], b[i + 4], b[i + 5]); i += 6; }
    else if (op === 2) { g.fillStyle = g.strokeStyle = replayColor(b, i); i += 4; }
    else if (op === 3) { const gr = g.createLinearGradient(b[i], b[i + 1], b[i + 2], b[i + 3]); i = replayStops(gr, b, i + 4); g.fillStyle = g.strokeStyle = gr; }
    else if (op === 4) { const gr = g.createRadialGradient(b[i + 3], b[i + 4], 0, b[i], b[i + 1], b[i + 2]); i = replayStops(gr, b, i + 5); g.fillStyle = g.strokeStyle = gr; }
    else if (op === 5) { g.globalAlpha = b[i++]; }
    else if (op === 6) { g.lineWidth = b[i]; g.lineCap = REPLAY_CAPS[b[i + 1]]; g.lineJoin = REPLAY_JOINS[b[i + 2]]; g.miterLimit = b[i + 3]; i += 4; }
    else if (op === 7) { const r = replayPath(g, b, i); i = r[0]; g.fill(r[1]); }
    else if (op === 8) { const r = replayPath(g, b, i); i = r[0]; g.stroke(); }
    else if (op === 9) { const im = images[b[i++]]; if (im) g.drawImage(im, 0, 0); }
    else if (op === 10) { g.font = `${(b[i + 2] & 1) ? 'bold ' : ''}${b[i + 1]}px ${SCENE_FONT_FAMILY}`; g.fillText(texts[b[i]], b[i + 3], b[i + 4]); i += 5; }
    else { return false; }
  }
  return true;
}
