
const SCENE_FONT_FAMILY = '"Ancient Seas Sans", sans-serif';
const SCENE_FONT_BASE = 'https://cjrtnc.leaningtech.com/5.0/fc/ttf/';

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
