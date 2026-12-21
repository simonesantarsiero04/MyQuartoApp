// Regole di Quarto!: stessa logica (e stessa codifica delle mosse) dell'app Android, così le due
// versioni possono giocare tra loro online. Caselle 0..15 = riga*4 + colonna, riga 0 in alto.
// Pezzo = id a 4 bit: bit0 piccolo, bit1 rotondo, bit2 colore B, bit3 forato.

export const EMPTY = -1;

/** Le famiglie di linee vincenti, nello stesso ordine (= bit della maschera) dell'app Android. */
export const PATTERNS = ["ROW", "COLUMN", "DIAGONAL", "SQUARE_2x2", "SQUARE_3x3", "SQUARE_4x4", "RHOMBUS"];

const cell = (r, c) => r * 4 + c;

function buildLines(p) {
  const out = [];
  const line = (index, ...cells) => out.push({ pattern: p, index, cells });
  switch (p) {
    case "ROW":
      for (let r = 0; r < 4; r++) line(r, cell(r, 0), cell(r, 1), cell(r, 2), cell(r, 3));
      break;
    case "COLUMN":
      for (let c = 0; c < 4; c++) line(c, cell(0, c), cell(1, c), cell(2, c), cell(3, c));
      break;
    case "DIAGONAL":
      line(0, cell(0, 0), cell(1, 1), cell(2, 2), cell(3, 3));
      line(1, cell(0, 3), cell(1, 2), cell(2, 1), cell(3, 0));
      break;
    case "SQUARE_2x2":
      for (let r = 0; r < 3; r++)
        for (let c = 0; c < 3; c++) line(r * 4 + c, cell(r, c), cell(r, c + 1), cell(r + 1, c), cell(r + 1, c + 1));
      break;
    case "SQUARE_3x3":
      for (let r = 0; r < 2; r++)
        for (let c = 0; c < 2; c++) line(r * 4 + c, cell(r, c), cell(r, c + 2), cell(r + 2, c), cell(r + 2, c + 2));
      break;
    case "SQUARE_4x4":
      line(0, cell(0, 0), cell(0, 3), cell(3, 0), cell(3, 3));
      break;
    case "RHOMBUS":
      for (let r = 1; r <= 2; r++)
        for (let c = 1; c <= 2; c++) line(r * 4 + c, cell(r - 1, c), cell(r, c - 1), cell(r + 1, c), cell(r, c + 1));
      break;
  }
  return out;
}

export const LINES = Object.fromEntries(PATTERNS.map((p) => [p, buildLines(p)]));

/** Una linea d'esempio per le illustrazioni di ciascuna famiglia. */
export function exampleLine(p) {
  const l = LINES[p];
  switch (p) {
    case "ROW": return l[1];
    case "COLUMN": return l[2];
    case "SQUARE_2x2": return l[4];
    case "RHOMBUS": return l[2];
    default: return l[0];
  }
}

// ------------------------------------------------------------------ condizioni

export const maskOf = (patterns) => patterns.reduce((m, p) => m | (1 << PATTERNS.indexOf(p)), 0);
export const patternsOf = (mask) => PATTERNS.filter((p, i) => (mask & (1 << i)) !== 0);
export const linesOf = (mask) => patternsOf(mask).flatMap((p) => LINES[p]);
export const isEnabled = (mask, p) => (mask & (1 << PATTERNS.indexOf(p))) !== 0;

export const PRESETS = [
  { id: "CLASSIC", mask: maskOf(["ROW", "COLUMN", "DIAGONAL", "SQUARE_4x4"]) },
  { id: "SQUARES_2x2", mask: maskOf(["ROW", "COLUMN", "DIAGONAL", "SQUARE_4x4", "SQUARE_2x2"]) },
  { id: "SQUARES_3x3", mask: maskOf(["ROW", "COLUMN", "DIAGONAL", "SQUARE_4x4", "SQUARE_2x2", "SQUARE_3x3"]) },
  { id: "TOTAL", mask: maskOf(PATTERNS) },
];
export const DEFAULT_MASK = PRESETS[0].mask;
/** Il preset con esattamente queste condizioni, oppure null (personalizzato). */
export const presetOf = (mask) => PRESETS.find((p) => p.mask === mask) || null;

// ------------------------------------------------------------------ vittorie

/** Bit degli attributi condivisi dai 4 pezzi (0 se la linea non è completa o non vince). */
export function sharedMask(p0, p1, p2, p3) {
  if (p0 < 0 || p1 < 0 || p2 < 0 || p3 < 0) return 0;
  const ones = p0 & p1 & p2 & p3;
  const zeros = ~p0 & ~p1 & ~p2 & ~p3 & 0xf;
  return ones | zeros;
}

export function findAll(board, mask) {
  const wins = [];
  for (const line of linesOf(mask)) {
    const [a, b, c, d] = line.cells.map((x) => board[x]);
    const m = sharedMask(a, b, c, d);
    if (m) wins.push({ line, sharedMask: m, sharedValues: a & b & c & d & m });
  }
  return wins;
}

export const hasWin = (board, mask) => findAll(board, mask).length > 0;

// ------------------------------------------------------------------ mosse

/** Mossa: {type: G|P|Q|D|T|R, player, value}. Codifica "G1:5", "P2:10", "Q1", "D0". */
export function encodeMove(m) {
  return m.type === "G" || m.type === "P" ? `${m.type}${m.player}:${m.value}` : `${m.type}${m.player}`;
}

export function decodeMove(s) {
  if (typeof s !== "string" || s.length < 2 || !"GPQDTR".includes(s[0])) throw new Error("Mossa non valida: " + s);
  const colon = s.indexOf(":");
  return { type: s[0], player: s.charCodeAt(1) - 48, value: colon > 0 ? parseInt(s.slice(colon + 1), 10) : -1 };
}

export const other = (p) => (p === 1 ? 2 : 1);

// ------------------------------------------------------------------ partita

/**
 * Turno: il giocatore di turno dà un pezzo all'avversario (GIVE), che lo piazza (PLACE) e poi
 * sceglie il pezzo per l'altro. "Quarto!" si chiama nel proprio turno; dopo il 16° pezzo chi l'ha
 * piazzato può ancora chiamarlo (FINAL_CALL), altrimenti è patta.
 */
export class QuartoGame {
  constructor(mask, starter) {
    if (starter !== 1 && starter !== 2) throw new Error("starter deve essere 1 o 2");
    this.mask = mask;
    this.starter = starter;
    this.board = new Array(16).fill(EMPTY);
    this.available = 0xffff;
    this.pieceInHand = -1;
    this.current = starter;
    this.phase = "GIVE";
    this.lastPlaced = -1;
    this.winner = 0;
    this.endReason = null;
    this.wins = [];
    this.history = [];
  }

  static replay(mask, starter, moves) {
    const g = new QuartoGame(mask, starter);
    for (const m of moves) if (!g.apply(m)) throw new Error("Mossa non valida durante il replay: " + encodeMove(m));
    return g;
  }

  get isOver() { return this.phase === "OVER"; }
  isAvailable(p) { return (this.available & (1 << p)) !== 0; }
  isBoardFull() { return this.board.every((v) => v !== EMPTY); }
  emptyCells() { return this.board.filter((v) => v === EMPTY).length; }
  findWinsNow() { return findAll(this.board, this.mask); }

  give(player, piece) {
    if (this.phase !== "GIVE" || player !== this.current) return false;
    if (!(piece >= 0 && piece < 16) || !this.isAvailable(piece)) return false;
    this.available &= ~(1 << piece);
    this.pieceInHand = piece;
    this.current = other(player);
    this.phase = "PLACE";
    this.history.push({ type: "G", player, value: piece });
    return true;
  }

  place(player, c) {
    if (this.phase !== "PLACE" || player !== this.current) return false;
    if (!(c >= 0 && c < 16) || this.board[c] !== EMPTY) return false;
    this.board[c] = this.pieceInHand;
    this.pieceInHand = -1;
    this.lastPlaced = c;
    this.phase = this.isBoardFull() ? "FINAL_CALL" : "GIVE";
    this.history.push({ type: "P", player, value: c });
    return true;
  }

  /** @returns "WIN" | "NO_QUARTO" | "DRAW" | "REJECTED" */
  callQuarto(player) {
    if (this.phase === "OVER" || player !== this.current) return "REJECTED";
    const found = this.findWinsNow();
    if (found.length) {
      this.finish(player, "QUARTO", found);
      this.history.push({ type: "Q", player, value: -1 });
      return "WIN";
    }
    if (this.phase === "FINAL_CALL") {
      this.declareDraw();
      return "DRAW";
    }
    return "NO_QUARTO";
  }

  declareDraw() {
    if (this.phase !== "FINAL_CALL") return false;
    this.finish(0, "DRAW", []);
    this.history.push({ type: "D", player: 0, value: -1 });
    return true;
  }

  timeout(player) {
    if (this.phase === "OVER") return false;
    this.finish(other(player), "TIMEOUT", []);
    this.history.push({ type: "T", player, value: -1 });
    return true;
  }

  resign(player) {
    if (this.phase === "OVER") return false;
    this.finish(other(player), "RESIGN", []);
    this.history.push({ type: "R", player, value: -1 });
    return true;
  }

  apply(m) {
    switch (m.type) {
      case "G": return this.give(m.player, m.value);
      case "P": return this.place(m.player, m.value);
      case "Q": return this.callQuarto(m.player) === "WIN";
      case "D": return this.declareDraw();
      case "T": return this.timeout(m.player);
      case "R": return this.resign(m.player);
      default: return false;
    }
  }

  finish(winner, reason, wins) {
    this.winner = winner;
    this.endReason = reason;
    this.wins = wins;
    this.phase = "OVER";
  }
}

// ------------------------------------------------------------------ ELO

export const ELO_START = 1200;
export const ELO_K = 20;
export const expected = (me, opp) => 1 / (1 + Math.pow(10, (opp - me) / 400));
/** Come Math.round di Java (arrotonda .5 verso +infinito). */
export const javaRound = (x) => Math.floor(x + 0.5);
export const eloDelta = (me, opp, score) => javaRound(ELO_K * score - ELO_K * expected(me, opp));

/** ELO stimato dei 7 livelli del computer (stessa tabella dell'app Android). */
/** I cinque livelli proposti: motore di QuartoAI usato ed ELO stimato (come AiRatings su Android). */
export const AI_ENGINE = [0, 1, 2, 4, 6];
export const AI_ELO = [360, 620, 1040, 1260, 1490];
export const AI_LEVELS = AI_ELO.length;
