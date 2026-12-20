// Giocatore artificiale: stessa ricerca dell'app Android (negamax con alfa-beta, approfondimento
// iterativo a tempo, tabella di trasposizione con hash di Zobrist a 2×32 bit). Livelli 0..6.
import { EMPTY, linesOf, sharedMask, hasWin } from "./game.js";

const WIN = 1000;
const INF = 100000;
const TT_BITS = 19, TT_SIZE = 1 << TT_BITS, TT_MASK = TT_SIZE - 1;
const EXACT = 1, LOWER = 2, UPPER = 3;

// numeri casuali fissi per lo Zobrist (generatore deterministico)
let seed = 0x5175417;
const rnd32 = () => {
  seed ^= seed << 13; seed ^= seed >>> 17; seed ^= seed << 5;
  return seed | 0;
};
const Z_LO = new Int32Array(256), Z_HI = new Int32Array(256), ZH_LO = new Int32Array(16), ZH_HI = new Int32Array(16);
for (let i = 0; i < 256; i++) { Z_LO[i] = rnd32(); Z_HI[i] = rnd32(); }
for (let i = 0; i < 16; i++) { ZH_LO[i] = rnd32(); ZH_HI[i] = rnd32(); }

const popcount = (m) => { let n = 0; while (m) { m &= m - 1; n++; } return n; };

class TimeUp extends Error {}
const TIME_UP = new TimeUp();

export class QuartoAI {
  constructor(level, random = Math.random) {
    this.level = Math.max(0, Math.min(6, level));
    this.random = random;
    this.board = new Int8Array(16);
    this.ttLo = new Int32Array(TT_SIZE);
    this.ttHi = new Int32Array(TT_SIZE);
    this.ttValue = new Int32Array(TT_SIZE);
    this.ttDepth = new Int8Array(TT_SIZE).fill(-1);
    this.ttFlag = new Int8Array(TT_SIZE);
  }

  noticeProbability() { return this.level === 0 ? 0.5 : this.level === 1 ? 0.85 : 1; }

  maxDepth() {
    switch (this.level) {
      case 2: return 0;
      case 3: return 1;
      case 4: return 2;
      case 5: return 3;
      default: return 16;
    }
  }

  timeBudgetMs() {
    if (this.emptyCount() >= 13) return this.level >= 5 ? 1200 : 600;
    switch (this.level) {
      case 3: return 800;
      case 4: return 1500;
      case 5: return 2500;
      default: return 4000;
    }
  }

  /**
   * Decisione per il giocatore `me` (che deve essere di turno):
   * {callQuartoNow, cell, callQuartoAfterPlace, give} oppure null.
   */
  decide(game, me) {
    if (game.isOver || game.current !== me) return null;
    this.load(game);
    if (hasWin(game.board, game.mask) && this.random() < this.noticeProbability()) {
      return { callQuartoNow: true, cell: -1, callQuartoAfterPlace: false, give: -1 };
    }
    switch (game.phase) {
      case "FINAL_CALL": return { callQuartoNow: false, cell: -1, callQuartoAfterPlace: false, give: -1 };
      case "GIVE": return { callQuartoNow: false, cell: -1, callQuartoAfterPlace: false, give: this.chooseGiveOnly() };
      case "PLACE": return this.choosePlaceAndGive(game.pieceInHand);
      default: return null;
    }
  }

  // ------------------------------------------------------------------ setup

  load(game) {
    for (let c = 0; c < 16; c++) this.board[c] = game.board[c];
    this.avail = game.available;
    this.lines = linesOf(game.mask).map((l) => l.cells.slice());
    this.linesByCell = Array.from({ length: 16 }, () => []);
    this.lines.forEach((ln, i) => ln.forEach((c) => this.linesByCell[c].push(i)));
    this.hLo = 0; this.hHi = 0;
    for (let c = 0; c < 16; c++) if (this.board[c] >= 0) { this.hLo ^= Z_LO[c * 16 + this.board[c]]; this.hHi ^= Z_HI[c * 16 + this.board[c]]; }
  }

  put(c, p) { this.board[c] = p; this.hLo ^= Z_LO[c * 16 + p]; this.hHi ^= Z_HI[c * 16 + p]; }
  remove(c) { const p = this.board[c]; this.hLo ^= Z_LO[c * 16 + p]; this.hHi ^= Z_HI[c * 16 + p]; this.board[c] = EMPTY; }

  winsAt(cell, piece) {
    const b = this.board;
    for (const li of this.linesByCell[cell]) {
      let and = piece, nand = ~piece & 0xf, full = true;
      for (const c of this.lines[li]) {
        if (c === cell) continue;
        const p = b[c];
        if (p < 0) { full = false; break; }
        and &= p;
        nand &= ~p;
      }
      if (full && (and !== 0 || nand !== 0)) return true;
    }
    return false;
  }

  dangerMask() {
    let danger = 0;
    const b = this.board;
    for (const ln of this.lines) {
      let empty = -1, filled = 0, and = 0xf, nand = 0xf;
      for (const c of ln) {
        const p = b[c];
        if (p < 0) {
          if (empty >= 0) { filled = -1; break; }
          empty = c;
        } else {
          filled++;
          and &= p;
          nand &= ~p;
        }
      }
      if (filled !== 3 || (and === 0 && nand === 0)) continue;
      for (let p = 0; p < 16; p++) {
        if ((this.avail & (1 << p)) === 0 || (danger & (1 << p)) !== 0) continue;
        if ((p & and) !== 0 || (~p & nand & 0xf) !== 0) danger |= 1 << p;
      }
    }
    return danger;
  }

  emptyCount() { let n = 0; for (let c = 0; c < 16; c++) if (this.board[c] < 0) n++; return n; }

  shuffle(a) {
    for (let i = a.length - 1; i > 0; i--) {
      const j = Math.floor(this.random() * (i + 1));
      const t = a[i]; a[i] = a[j]; a[j] = t;
    }
    return a;
  }

  emptyCellsShuffled() { const out = []; for (let c = 0; c < 16; c++) if (this.board[c] < 0) out.push(c); return this.shuffle(out); }
  bitsShuffled(mask) { const out = []; for (let p = 0; p < 16; p++) if (mask & (1 << p)) out.push(p); return this.shuffle(out); }
  randomBit(mask) { const b = this.bitsShuffled(mask); return b.length ? b[0] : -1; }

  // ------------------------------------------------------------------ livelli facili

  weakGive() {
    if (this.avail === 0) return -1;
    const safe = this.avail & ~this.dangerMask();
    if (safe !== 0 && this.level >= 1 && this.random() < 0.5) return this.randomBit(safe);
    return this.randomBit(this.avail);
  }

  anyWinOnBoard() {
    const b = this.board;
    return this.lines.some((ln) => sharedMask(b[ln[0]], b[ln[1]], b[ln[2]], b[ln[3]]) !== 0);
  }

  weakPlaceAndGiveSafe(piece) {
    const cells = this.emptyCellsShuffled();
    const takeWins = this.level >= 1 || this.random() < 0.5;
    if (takeWins) for (const c of cells) if (this.winsAt(c, piece)) return { callQuartoNow: false, cell: c, callQuartoAfterPlace: true, give: -1 };
    const cell = cells[0];
    this.put(cell, piece);
    const won = this.anyWinOnBoard();
    const full = this.emptyCount() === 0;
    let give = won || full ? -1 : this.weakGive();
    this.remove(cell);
    if (won) {
      const notice = this.random() < this.noticeProbability();
      if (!notice) {
        this.put(cell, piece);
        give = full ? -1 : this.weakGive();
        this.remove(cell);
      }
      return { callQuartoNow: false, cell, callQuartoAfterPlace: notice, give: notice ? -1 : give };
    }
    return { callQuartoNow: false, cell, callQuartoAfterPlace: false, give };
  }

  // ------------------------------------------------------------------ ricerca

  choosePlaceAndGive(piece) {
    if (this.level <= 1) return this.weakPlaceAndGiveSafe(piece);
    const cells = this.emptyCellsShuffled();
    for (const c of cells) if (this.winsAt(c, piece)) return { callQuartoNow: false, cell: c, callQuartoAfterPlace: true, give: -1 };
    if (cells.length === 1) return { callQuartoNow: false, cell: cells[0], callQuartoAfterPlace: false, give: -1 };

    this.deadline = performance.now() + this.timeBudgetMs();
    this.nodes = 0;
    this.noTimeLimit = true; // la profondità 0 si completa sempre
    let best = this.rootPlace(piece, 0);
    this.noTimeLimit = false;
    const max = Math.min(this.maxDepth(), cells.length);
    for (let d = 1; d <= max; d++) {
      try {
        const r = this.rootPlace(piece, d);
        best = r;
        if (Math.abs(r[2]) >= WIN) break;
      } catch (e) {
        if (e === TIME_UP) break;
        throw e;
      }
    }
    return { callQuartoNow: false, cell: best[0], callQuartoAfterPlace: false, give: best[1] };
  }

  /** @returns [cella, pezzo da dare, punteggio] */
  rootPlace(piece, depth) {
    const empties = this.emptyCount();
    const cells = this.emptyCellsShuffled();
    let bestScore = -INF, bestCell = cells[0], bestGive = -1, alpha = -INF;
    for (const cell of cells) {
      this.put(cell, piece);
      let score, give;
      const safe = this.avail & ~this.dangerMask();
      try {
        if (safe === 0) {
          score = -(WIN + empties - 1);
          give = this.randomBit(this.avail);
        } else {
          score = -INF;
          give = -1;
          for (const p of this.bitsShuffled(safe)) {
            this.avail &= ~(1 << p);
            let v;
            try {
              v = -this.negamax(p, depth, -INF, -Math.max(alpha, score));
            } finally {
              this.avail |= 1 << p;
            }
            if (v > score) { score = v; give = p; }
          }
        }
      } finally {
        this.remove(cell);
      }
      if (score > bestScore) { bestScore = score; bestCell = cell; bestGive = give; }
      if (bestScore > alpha) alpha = bestScore;
    }
    return [bestCell, bestGive, bestScore];
  }

  chooseGiveOnly() {
    if (this.level <= 1) return this.weakGive();
    const safe = this.avail & ~this.dangerMask();
    if (safe === 0) return this.randomBit(this.avail);
    if (this.emptyCount() === 16) return this.randomBit(this.avail);
    this.deadline = performance.now() + this.timeBudgetMs();
    this.nodes = 0;
    let bestGive = this.randomBit(safe);
    const max = Math.min(this.maxDepth(), this.emptyCount());
    for (let d = 0; d <= max; d++) {
      this.noTimeLimit = d === 0;
      try {
        let score = -INF, give = -1;
        for (const p of this.bitsShuffled(safe)) {
          this.avail &= ~(1 << p);
          let v;
          try {
            v = -this.negamax(p, d, -INF, -score);
          } finally {
            this.avail |= 1 << p;
          }
          if (v > score) { score = v; give = p; }
        }
        bestGive = give;
        if (Math.abs(score) >= WIN) break;
      } catch (e) {
        if (e === TIME_UP) break;
        throw e;
      }
    }
    this.noTimeLimit = false;
    return bestGive;
  }

  /** Punteggio dal punto di vista di chi deve piazzare `piece` (già tolto da avail). */
  negamax(piece, depth, alpha, beta) {
    if ((++this.nodes & 1023) === 0 && !this.noTimeLimit && performance.now() > this.deadline) throw TIME_UP;
    const b = this.board;
    const empties = this.emptyCount();
    for (let c = 0; c < 16; c++) if (b[c] < 0 && this.winsAt(c, piece)) return WIN + empties;
    if (empties === 1) return 0;

    const kLo = this.hLo ^ ZH_LO[piece], kHi = this.hHi ^ ZH_HI[piece];
    const slot = kLo & TT_MASK;
    const alphaOrig = alpha;
    if (this.ttLo[slot] === kLo && this.ttHi[slot] === kHi && this.ttDepth[slot] >= depth) {
      const v = this.ttValue[slot], f = this.ttFlag[slot];
      if (f === EXACT) return v;
      if (f === LOWER && v > alpha) alpha = v;
      else if (f === UPPER && v < beta) beta = v;
      if (alpha >= beta) return v;
    }

    const lose = -(WIN + empties - 1);
    let best = -INF;
    if (depth === 0) {
      best = lose;
      for (let c = 0; c < 16 && best < 0; c++) {
        if (b[c] >= 0) continue;
        this.put(c, piece);
        if ((this.avail & ~this.dangerMask()) !== 0) best = 0;
        this.remove(c);
      }
    } else {
      outer:
      for (let c = 0; c < 16; c++) {
        if (b[c] >= 0) continue;
        this.put(c, piece);
        try {
          const safe = this.avail & ~this.dangerMask();
          if (safe === 0) {
            if (lose > best) best = lose;
          } else {
            for (let p = 0; p < 16; p++) {
              if ((safe & (1 << p)) === 0) continue;
              this.avail &= ~(1 << p);
              let v;
              try {
                v = -this.negamax(p, depth - 1, -beta, -Math.max(alpha, best));
              } finally {
                this.avail |= 1 << p;
              }
              if (v > best) best = v;
              if (best >= beta) break outer;
            }
          }
        } finally {
          this.remove(c);
        }
        if (best > alpha) alpha = best;
      }
    }

    this.ttLo[slot] = kLo;
    this.ttHi[slot] = kHi;
    this.ttValue[slot] = best;
    this.ttDepth[slot] = depth;
    this.ttFlag[slot] = best <= alphaOrig ? UPPER : best >= beta ? LOWER : EXACT;
    return best;
  }
}

export { popcount };
