// Disegno su canvas di pezzi, scacchiera, linee vincenti e riserva: come le viste dell'app Android.
import { EMPTY } from "./game.js";

export const WIN_COLORS = ["#FFD54F", "#4DD0E1", "#F06292", "#AED581", "#BA68C8", "#FF8A65", "#90CAF9", "#E6EE9C"];
export const DEFAULT_HUE_A = 28, DEFAULT_HUE_B = 155;
const LARGE = 0.86, SMALL = 0.46;

// ------------------------------------------------------------------ colori

export function hsv(h, s, v) {
  const f = (n) => {
    const k = (n + h / 60) % 6;
    return v - v * s * Math.max(0, Math.min(k, 4 - k, 1));
  };
  return [Math.round(f(5) * 255), Math.round(f(3) * 255), Math.round(f(1) * 255)];
}
const css = (rgb) => `rgb(${rgb[0]},${rgb[1]},${rgb[2]})`;

export class PieceColors {
  constructor(hueA = DEFAULT_HUE_A, hueB = DEFAULT_HUE_B) {
    this.hueA = hueA;
    this.hueB = hueB;
    this.sets = [hueA, hueB].map((h) => ({
      base: css(hsv(h, 0.72, 0.9)),
      light: css(hsv(h, 0.38, 1)),
      dark: css(hsv(h, 0.85, 0.55)),
      hole: css(hsv(h, 0.9, 0.28)),
    }));
  }

  static tooSimilar(hueA, hueB) {
    return deltaE(hsv(hueA, 0.72, 0.9), hsv(hueB, 0.72, 0.9)) < 32;
  }
}

function toLab([r8, g8, b8]) {
  const lin = (c) => (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
  const r = lin(r8 / 255), g = lin(g8 / 255), b = lin(b8 / 255);
  const x = (r * 0.4124 + g * 0.3576 + b * 0.1805) / 0.95047;
  const y = r * 0.2126 + g * 0.7152 + b * 0.0722;
  const z = (r * 0.0193 + g * 0.1192 + b * 0.9505) / 1.08883;
  const f = (t) => (t > 0.008856 ? Math.cbrt(t) : 7.787 * t + 16 / 116);
  return [116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z))];
}
function deltaE(c1, c2) {
  const a = toLab(c1), b = toLab(c2);
  return Math.hypot(a[0] - b[0], a[1] - b[1], a[2] - b[2]);
}

// ------------------------------------------------------------------ pezzi

function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath();
  ctx.roundRect(x, y, w, h, Math.max(0, r));
}

function shape(ctx, round, x, y, s, corner) {
  if (round) {
    ctx.beginPath();
    ctx.ellipse(x + s / 2, y + s / 2, s / 2, s / 2, 0, 0, Math.PI * 2);
  } else roundRect(ctx, x, y, s, s, corner);
}

/** Pezzo visto dall'alto, inscritto in una casella di lato `cellSize` centrata in (cx, cy). */
export function drawPiece(ctx, id, cx, cy, cellSize, colors, scale = 1, alpha = 1) {
  if (!(cellSize > 4)) return;
  const set = colors.sets[(id >> 2) & 1];
  const small = (id & 1) !== 0, round = (id & 2) !== 0, hollow = (id & 8) !== 0;
  const s = cellSize * (small ? SMALL : LARGE) * scale;
  const half = s / 2;
  const corner = s * 0.18;
  ctx.save();
  ctx.globalAlpha = Math.max(0, Math.min(1, alpha));
  const g = ctx.createLinearGradient(cx - half, cy - half, cx + half, cy + half);
  g.addColorStop(0, set.light);
  g.addColorStop(0.45, set.base);
  g.addColorStop(1, set.dark);
  ctx.fillStyle = g;
  shape(ctx, round, cx - half, cy - half, s, corner);
  ctx.fill();
  const sw = Math.max(1, s * 0.035);
  ctx.lineWidth = sw;
  ctx.strokeStyle = set.dark;
  shape(ctx, round, cx - half + sw / 2, cy - half + sw / 2, s - sw, corner - sw / 2);
  ctx.stroke();
  if (hollow) {
    const hr = s * 0.24;
    const rg = ctx.createRadialGradient(cx - hr * 0.25, cy - hr * 0.25, 0, cx - hr * 0.25, cy - hr * 0.25, hr * 1.2);
    rg.addColorStop(0, set.hole);
    rg.addColorStop(1, set.dark);
    ctx.fillStyle = rg;
    ctx.beginPath();
    ctx.arc(cx, cy, hr, 0, Math.PI * 2);
    ctx.fill();
    ctx.globalAlpha *= 0.8;
    ctx.strokeStyle = set.light;
    ctx.lineWidth = Math.max(1, s * 0.03);
    ctx.stroke();
  }
  ctx.restore();
}

/** Prepara un canvas nitido sugli schermi ad alta densità; restituisce il contesto in pixel CSS. */
export function setupCanvas(canvas) {
  const dpr = window.devicePixelRatio || 1;
  const w = canvas.clientWidth, h = canvas.clientHeight;
  if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
    canvas.width = Math.round(w * dpr);
    canvas.height = Math.round(h * dpr);
  }
  const ctx = canvas.getContext("2d");
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  ctx.clearRect(0, 0, w, h);
  return { ctx, w, h };
}

/** Un pezzo singolo in un canvas (pannelli, tutorial). id < 0 = vuoto. */
export function drawPieceCanvas(canvas, id, colors) {
  const { ctx, w, h } = setupCanvas(canvas);
  if (id >= 0) drawPiece(ctx, id, w / 2, h / 2, Math.min(w, h), colors);
}

// ------------------------------------------------------------------ scacchiera

export class BoardView {
  constructor(canvas, colors) {
    this.canvas = canvas;
    this.colors = colors;
    this.board = new Array(16).fill(EMPTY);
    this.lastCell = -1;
    this.wins = [];
    this.focusedWin = -1;
    this.demoLines = [];
    this.interactive = false;
    this.placeAnim = 1;
    this.pulse = 0;
    this.onCellTap = null;
    canvas.addEventListener("click", (e) => {
      const r = canvas.getBoundingClientRect();
      const c = this.cellAt(e.clientX - r.left, e.clientY - r.top);
      if (c >= 0 && this.onCellTap) this.onCellTap(c);
    });
    this.draw = this.draw.bind(this);
  }

  geometry() {
    const w = this.canvas.clientWidth, h = this.canvas.clientHeight;
    const size = Math.min(w, h);
    const margin = size * 0.02;
    const bs = size - 2 * margin;
    const left = (w - size) / 2 + margin, top = (h - size) / 2 + margin;
    const pad = bs * 0.035;
    return { left, top, bs, pad, cell: (bs - 2 * pad) / 4 };
  }

  cellAt(x, y) {
    const g = this.geometry();
    const col = Math.floor((x - g.left - g.pad) / g.cell), row = Math.floor((y - g.top - g.pad) / g.cell);
    return col >= 0 && col < 4 && row >= 0 && row < 4 ? row * 4 + col : -1;
  }

  setBoard(board, lastPlaced) {
    const animate = lastPlaced >= 0 && lastPlaced !== this.lastCell && this.board[lastPlaced] === EMPTY && board[lastPlaced] !== EMPTY;
    this.board = board.slice();
    this.lastCell = lastPlaced;
    if (animate) this.animatePlace();
    else this.placeAnim = 1;
    this.draw();
  }

  animatePlace() {
    const t0 = performance.now();
    const step = (t) => {
      const x = Math.min(1, (t - t0) / 260);
      // rimbalzo leggero (come OvershootInterpolator)
      const k = 1.6, u = x - 1;
      this.placeAnim = u * u * ((k + 1) * u + k) + 1;
      this.draw();
      if (x < 1) requestAnimationFrame(step);
      else { this.placeAnim = 1; this.draw(); }
    };
    requestAnimationFrame(step);
  }

  setWins(wins) {
    this.wins = wins || [];
    this.focusedWin = -1;
    cancelAnimationFrame(this.pulseFrame);
    if (this.wins.length) {
      const t0 = performance.now();
      const loop = (t) => {
        const p = ((t - t0) / 900) % 2;
        this.pulse = p < 1 ? p : 2 - p;
        this.draw();
        if (this.wins.length) this.pulseFrame = requestAnimationFrame(loop);
      };
      this.pulseFrame = requestAnimationFrame(loop);
    } else this.draw();
  }

  setFocusedWin(i) { this.focusedWin = i; this.draw(); }
  setDemoLines(lines) { this.demoLines = lines || []; this.draw(); }
  setInteractive(v) { this.interactive = v; this.canvas.classList.toggle("interactive", v); this.draw(); }
  setColors(c) { this.colors = c; this.draw(); }

  draw() {
    const { ctx } = setupCanvas(this.canvas);
    const g = this.geometry();
    if (g.cell <= 0) return;
    this.ctx = ctx;
    this.g = g;
    const bg = ctx.createLinearGradient(g.left, g.top, g.left + g.bs, g.top + g.bs);
    bg.addColorStop(0, "#455A64");
    bg.addColorStop(1, "#263238");
    ctx.fillStyle = bg;
    roundRect(ctx, g.left, g.top, g.bs, g.bs, g.bs * 0.05);
    ctx.fill();

    for (let c = 0; c < 16; c++) {
      const inset = g.cell * 0.06;
      const [x, y] = [this.cellLeft(c % 4) + inset, this.cellTop(c >> 2) + inset];
      const s = g.cell - 2 * inset;
      const empty = this.board[c] === EMPTY;
      ctx.fillStyle = empty && this.interactive ? "#607D8B" : "#37474F";
      roundRect(ctx, x, y, s, s, g.cell * 0.16);
      ctx.fill();
      ctx.lineWidth = g.cell * 0.025;
      ctx.strokeStyle = empty && this.interactive ? "#90A4AE" : "#1E282D";
      ctx.stroke();
    }

    if (this.demoLines.length) this.drawDemoLines();

    const ringCount = new Array(16).fill(0);
    this.wins.forEach((w, i) => {
      if (this.focusedWin >= 0 && this.focusedWin !== i) return;
      let level = 0;
      for (const c of w.line.cells) level = Math.max(level, ringCount[c]);
      this.drawLineHighlight(w.line, WIN_COLORS[i % WIN_COLORS.length], level, 0.75 + 0.25 * this.pulse);
      for (const c of w.line.cells) ringCount[c]++;
    });

    for (let c = 0; c < 16; c++) {
      if (this.board[c] === EMPTY) continue;
      let scale = 1, alpha = 1;
      if (c === this.lastCell && this.placeAnim < 1) {
        scale = 0.4 + 0.6 * this.placeAnim;
        alpha = Math.min(1, 0.3 + this.placeAnim);
      }
      drawPiece(ctx, this.board[c], this.cx(c), this.cy(c), g.cell, this.colors, scale, alpha);
    }

    if (this.lastCell >= 0 && this.board[this.lastCell] !== EMPTY && !this.wins.length) {
      ctx.fillStyle = "rgba(255,255,255,0.8)";
      ctx.beginPath();
      ctx.arc(this.cellLeft(this.lastCell % 4) + g.cell * 0.86, this.cellTop(this.lastCell >> 2) + g.cell * 0.14, g.cell * 0.045, 0, Math.PI * 2);
      ctx.fill();
    }
  }

  cellLeft(col) { return this.g.left + this.g.pad + col * this.g.cell; }
  cellTop(row) { return this.g.top + this.g.pad + row * this.g.cell; }
  cx(c) { return this.cellLeft(c % 4) + this.g.cell / 2; }
  cy(c) { return this.cellTop(c >> 2) + this.g.cell / 2; }

  ringRect(c, inset) {
    const cell = this.g.cell;
    roundRect(this.ctx, this.cellLeft(c % 4) + inset, this.cellTop(c >> 2) + inset, cell - 2 * inset, cell - 2 * inset, cell * 0.16);
  }

  drawLinePolygon(line, color, intensity) {
    const ctx = this.ctx;
    const pts = line.cells.map((c) => [this.cx(c), this.cy(c)]);
    const mx = pts.reduce((s, p) => s + p[0], 0) / 4, my = pts.reduce((s, p) => s + p[1], 0) / 4;
    pts.sort((a, b) => Math.atan2(a[1] - my, a[0] - mx) - Math.atan2(b[1] - my, b[0] - mx));
    ctx.save();
    ctx.beginPath();
    pts.forEach((p, i) => (i ? ctx.lineTo(p[0], p[1]) : ctx.moveTo(p[0], p[1])));
    ctx.closePath();
    ctx.fillStyle = color;
    ctx.globalAlpha = (55 / 255) * intensity;
    ctx.fill();
    ctx.globalAlpha = (170 / 255) * intensity;
    ctx.strokeStyle = color;
    ctx.lineWidth = this.g.cell * 0.06;
    ctx.lineJoin = "round";
    ctx.lineCap = "round";
    ctx.stroke();
    ctx.restore();
  }

  drawLineHighlight(line, color, level, intensity) {
    this.drawLinePolygon(line, color, intensity);
    const ctx = this.ctx;
    ctx.save();
    ctx.strokeStyle = color;
    ctx.globalAlpha = intensity;
    ctx.lineWidth = this.g.cell * 0.07;
    for (const c of line.cells) {
      this.ringRect(c, this.g.cell * (0.06 + 0.085 * level));
      ctx.stroke();
    }
    ctx.restore();
  }

  /** Linee d'esempio: anello pieno se la casella è in una sola linea, tratteggiato a colori alterni se è condivisa. */
  drawDemoLines() {
    const ctx = this.ctx, n = this.demoLines.length;
    const count = new Array(16).fill(0);
    this.demoLines.forEach((l) => l.cells.forEach((c) => count[c]++));
    this.demoLines.forEach((l, i) => this.drawLinePolygon(l, WIN_COLORS[i % WIN_COLORS.length], 1));
    const dash = this.g.cell * 0.11;
    ctx.save();
    ctx.lineWidth = this.g.cell * 0.07;
    for (let c = 0; c < 16; c++) {
      if (!count[c]) continue;
      let seen = 0;
      for (let i = 0; i < n; i++) {
        if (!this.demoLines[i].cells.includes(c)) continue;
        ctx.strokeStyle = WIN_COLORS[i % WIN_COLORS.length];
        if (count[c] === 1) ctx.setLineDash([]);
        else {
          ctx.setLineDash([dash, dash * (count[c] - 1)]);
          ctx.lineDashOffset = dash * seen;
        }
        this.ringRect(c, this.g.cell * 0.06);
        ctx.stroke();
        seen++;
      }
    }
    ctx.restore();
  }
}

// ------------------------------------------------------------------ riserva

/** I 16 pezzi in una griglia 4×4 (ordine mescolato a ogni partita); i pezzi usati lasciano un segno. */
export class TrayView {
  constructor(canvas, colors) {
    this.canvas = canvas;
    this.colors = colors;
    this.order = [...Array(16).keys()];
    this.available = 0xffff;
    this.selectable = false;
    this.onPieceTap = null;
    canvas.addEventListener("click", (e) => {
      const r = canvas.getBoundingClientRect();
      const slot = this.slotAt(e.clientX - r.left, e.clientY - r.top);
      if (slot < 0) return;
      const id = this.order[slot];
      if ((this.available & (1 << id)) && this.onPieceTap) this.onPieceTap(id);
    });
  }

  shuffle() {
    for (let i = 15; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [this.order[i], this.order[j]] = [this.order[j], this.order[i]];
    }
    this.draw();
  }

  geometry() {
    const w = this.canvas.clientWidth, h = this.canvas.clientHeight;
    const size = Math.min(w, h);
    return { left: (w - size) / 2, top: (h - size) / 2, cell: size / 4 };
  }

  slotAt(x, y) {
    const g = this.geometry();
    const col = Math.floor((x - g.left) / g.cell), row = Math.floor((y - g.top) / g.cell);
    return col >= 0 && col < 4 && row >= 0 && row < 4 ? row * 4 + col : -1;
  }

  setState(available, selectable) {
    this.available = available;
    this.selectable = selectable;
    this.canvas.classList.toggle("interactive", selectable);
    this.draw();
  }

  setColors(c) { this.colors = c; this.draw(); }

  draw() {
    const { ctx } = setupCanvas(this.canvas);
    const g = this.geometry();
    for (let s = 0; s < 16; s++) {
      const id = this.order[s];
      const cx = g.left + (s % 4) * g.cell + g.cell / 2, cy = g.top + (s >> 2) * g.cell + g.cell / 2;
      if (this.available & (1 << id)) {
        if (this.selectable) {
          ctx.fillStyle = "rgba(57,73,171,0.08)";
          roundRect(ctx, cx - g.cell * 0.46, cy - g.cell * 0.46, g.cell * 0.92, g.cell * 0.92, g.cell * 0.2);
          ctx.fill();
        }
        drawPiece(ctx, id, cx, cy, g.cell * 0.9, this.colors);
      } else {
        ctx.save();
        ctx.strokeStyle = "rgba(120,124,140,0.55)";
        ctx.lineWidth = Math.max(1, g.cell * 0.03);
        ctx.setLineDash([g.cell * 0.06, g.cell * 0.06]);
        ctx.beginPath();
        ctx.arc(cx, cy, g.cell * 0.18, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
      }
    }
  }
}
