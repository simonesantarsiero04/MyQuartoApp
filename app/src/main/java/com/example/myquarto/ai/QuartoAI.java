package com.example.myquarto.ai;

import com.example.myquarto.game.QuartoGame;
import com.example.myquarto.game.VictoryCheck;
import com.example.myquarto.game.WinLine;

import java.util.List;
import java.util.Random;

/**
 * Giocatore artificiale per Quarto!.
 *
 * <p>Un turno di Quarto è fatto di due scelte: dove piazzare il pezzo ricevuto e quale pezzo dare
 * all'avversario. L'AI le valuta insieme con una ricerca negamax con potatura alfa-beta,
 * approfondimento iterativo a tempo e tabella di trasposizione (hash di Zobrist). Le vittorie sono
 * valutate in modo da preferire quelle più rapide e, se si perde, le sconfitte più lontane.</p>
 *
 * <p>Livelli 0..6: i primi due giocano quasi a caso, dal 2 in poi l'AI non regala mai una vittoria
 * se può evitarlo e guarda sempre più avanti.</p>
 */
public final class QuartoAI {
    public static final int MIN_LEVEL = 0;
    public static final int MAX_LEVEL = 6;

    private static final int WIN = 1000;
    private static final int INF = 100_000;

    /** Cosa fare in questo turno. */
    public static final class Decision {
        /** Chiamare subito "Quarto!" (c'è già una vittoria sulla scacchiera). */
        public final boolean callQuartoNow;
        /** Casella dove piazzare il pezzo in mano, -1 se non si piazza. */
        public final int cell;
        /** Chiamare "Quarto!" dopo aver piazzato. */
        public final boolean callQuartoAfterPlace;
        /** Pezzo da dare all'avversario, -1 se nessuno (partita finita o scacchiera piena). */
        public final int give;

        Decision(boolean callNow, int cell, boolean callAfter, int give) {
            this.callQuartoNow = callNow;
            this.cell = cell;
            this.callQuartoAfterPlace = callAfter;
            this.give = give;
        }

        @Override
        public String toString() {
            return "Decision{callNow=" + callQuartoNow + ", cell=" + cell + ", callAfter=" + callQuartoAfterPlace + ", give=" + give + "}";
        }
    }

    private final int level;
    private final Random random;

    // stato di ricerca
    private final int[] board = new int[16];
    private int avail;
    private int[][] lines;          // linee attive come quadruple di caselle
    private int[][] linesByCell;    // per ogni casella, gli indici delle linee che la contengono
    private long hash;
    private long deadline;
    private long nodes;

    // tabella di trasposizione
    private static final int TT_BITS = 19;
    private static final int TT_SIZE = 1 << TT_BITS;
    private final long[] ttKey = new long[TT_SIZE];
    private final int[] ttValue = new int[TT_SIZE];
    private final byte[] ttDepth = new byte[TT_SIZE];
    private final byte[] ttFlag = new byte[TT_SIZE];
    private static final byte EXACT = 1, LOWER = 2, UPPER = 3;
    private static final long[][] Z_CELL = new long[16][16];
    private static final long[] Z_HAND = new long[16];

    static {
        Random r = new Random(0x5175_4172_746fL);
        for (int c = 0; c < 16; c++) for (int p = 0; p < 16; p++) Z_CELL[c][p] = r.nextLong();
        for (int p = 0; p < 16; p++) Z_HAND[p] = r.nextLong();
    }

    private static final class TimeUp extends RuntimeException {
        TimeUp() {
            super(null, null, false, false);
        }
    }

    public QuartoAI(int level) {
        this(level, new Random());
    }

    public QuartoAI(int level, Random random) {
        this.level = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        this.random = random;
    }

    public int getLevel() {
        return level;
    }

    /** Probabilità di accorgersi di una vittoria già presente sulla scacchiera. */
    private double noticeProbability() {
        switch (level) {
            case 0: return 0.5;
            case 1: return 0.85;
            default: return 1.0;
        }
    }

    private int maxDepth() {
        switch (level) {
            case 2: return 0;
            case 3: return 1;
            case 4: return 2;
            case 5: return 3;
            default: return 16;
        }
    }

    private long timeBudgetMs() {
        // a inizio partita la ricerca non arriva comunque in fondo: inutile far aspettare
        if (emptyCount() >= 13) return level >= 5 ? 1200 : 600;
        switch (level) {
            case 3: return 800;
            case 4: return 1500;
            case 5: return 2500;
            default: return 4000;
        }
    }

    /**
     * Decide la mossa per il giocatore {@code me}, che deve essere il giocatore di turno.
     * Restituisce null se non c'è nulla da fare (partita finita o non è il suo turno).
     */
    public Decision decide(QuartoGame game, int me) {
        if (game.isOver() || game.getCurrentPlayer() != me) return null;
        load(game);

        boolean winOnBoard = VictoryCheck.hasWin(game.getBoard(), game.getConditions());
        if (winOnBoard && random.nextDouble() < noticeProbability()) {
            return new Decision(true, -1, false, -1);
        }

        switch (game.getPhase()) {
            case FINAL_CALL:
                // nessuna vittoria (o non vista): si lascia che la partita finisca in patta
                return new Decision(false, -1, false, -1);
            case GIVE:
                return new Decision(false, -1, false, chooseGiveOnly());
            case PLACE:
                return choosePlaceAndGive(game.getPieceInHand());
            default:
                return null;
        }
    }

    // ------------------------------------------------------------------ setup

    private void load(QuartoGame game) {
        int[] b = game.getBoard();
        System.arraycopy(b, 0, board, 0, 16);
        avail = game.getAvailableMask();
        List<WinLine> l = game.getConditions().lines();
        lines = new int[l.size()][];
        int[] counts = new int[16];
        for (int i = 0; i < l.size(); i++) {
            lines[i] = l.get(i).cells();
            for (int c : lines[i]) counts[c]++;
        }
        linesByCell = new int[16][];
        for (int c = 0; c < 16; c++) linesByCell[c] = new int[counts[c]];
        int[] fill = new int[16];
        for (int i = 0; i < lines.length; i++) for (int c : lines[i]) linesByCell[c][fill[c]++] = i;
        hash = 0;
        for (int c = 0; c < 16; c++) if (board[c] >= 0) hash ^= Z_CELL[c][board[c]];
    }

    // ------------------------------------------------------------------ primitive

    private void put(int cell, int piece) {
        board[cell] = piece;
        hash ^= Z_CELL[cell][piece];
    }

    private void remove(int cell) {
        hash ^= Z_CELL[cell][board[cell]];
        board[cell] = VictoryCheck.EMPTY;
    }

    /** true se mettere {@code piece} in {@code cell} (vuota) completa una linea vincente. */
    private boolean winsAt(int cell, int piece) {
        for (int li : linesByCell[cell]) {
            int[] ln = lines[li];
            int and = piece, nand = ~piece & 0xF;
            boolean full = true;
            for (int c : ln) {
                if (c == cell) continue;
                int p = board[c];
                if (p < 0) { full = false; break; }
                and &= p;
                nand &= ~p;
            }
            if (full && (and != 0 || nand != 0)) return true;
        }
        return false;
    }

    /** Pezzi disponibili che permetterebbero a chi li riceve di vincere subito. */
    private int dangerMask() {
        int danger = 0;
        for (int[] ln : lines) {
            int empty = -1, filled = 0, and = 0xF, nand = 0xF;
            for (int c : ln) {
                int p = board[c];
                if (p < 0) {
                    if (empty >= 0) { filled = -1; break; }
                    empty = c;
                } else {
                    filled++;
                    and &= p;
                    nand &= ~p;
                }
            }
            if (filled != 3 || (and == 0 && nand == 0)) continue;
            for (int p = 0; p < 16; p++) {
                if ((avail & (1 << p)) == 0 || (danger & (1 << p)) != 0) continue;
                if ((p & and) != 0 || (~p & nand & 0xF) != 0) danger |= 1 << p;
            }
        }
        return danger;
    }

    private int emptyCount() {
        int n = 0;
        for (int v : board) if (v < 0) n++;
        return n;
    }

    private int[] emptyCellsShuffled() {
        int n = emptyCount();
        int[] cells = new int[n];
        int k = 0;
        for (int c = 0; c < 16; c++) if (board[c] < 0) cells[k++] = c;
        shuffle(cells);
        return cells;
    }

    private int[] bitsShuffled(int mask) {
        int[] out = new int[Integer.bitCount(mask)];
        int k = 0;
        for (int p = 0; p < 16; p++) if ((mask & (1 << p)) != 0) out[k++] = p;
        shuffle(out);
        return out;
    }

    private void shuffle(int[] a) {
        for (int i = a.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int t = a[i]; a[i] = a[j]; a[j] = t;
        }
    }

    private int randomBit(int mask) {
        int[] b = bitsShuffled(mask);
        return b.length == 0 ? -1 : b[0];
    }

    // ------------------------------------------------------------------ livelli facili

    private int weakGive() {
        if (avail == 0) return -1;
        int danger = dangerMask();
        int safe = avail & ~danger;
        if (safe != 0 && level >= 1 && random.nextBoolean()) return randomBit(safe);
        return randomBit(avail);
    }

    private boolean anyWinOnBoard() {
        for (int[] ln : lines) {
            if (VictoryCheck.sharedMask(board[ln[0]], board[ln[1]], board[ln[2]], board[ln[3]]) != 0) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ ricerca

    private Decision choosePlaceAndGive(int piece) {
        if (level <= 1) return weakPlaceAndGiveSafe(piece);

        // vittoria immediata
        int[] cells = emptyCellsShuffled();
        for (int c : cells) if (winsAt(c, piece)) return new Decision(false, c, true, -1);
        if (cells.length == 1) return new Decision(false, cells[0], false, -1);

        deadline = System.currentTimeMillis() + timeBudgetMs();
        nodes = 0;
        int[] best = rootPlace(piece, 0); // profondità 0 è sempre completata
        int max = Math.min(maxDepth(), cells.length);
        for (int d = 1; d <= max; d++) {
            try {
                int[] r = rootPlace(piece, d);
                best = r;
                if (Math.abs(r[2]) >= WIN) break; // risultato già certo
            } catch (TimeUp t) {
                break;
            }
        }
        return new Decision(false, best[0], false, best[1]);
    }

    private Decision weakPlaceAndGiveSafe(int piece) {
        int[] cells = emptyCellsShuffled();
        boolean takeWins = level >= 1 || random.nextBoolean();
        if (takeWins) {
            for (int c : cells) if (winsAt(c, piece)) return new Decision(false, c, true, -1);
        }
        int cell = cells[0];
        put(cell, piece);
        boolean won = anyWinOnBoard();
        boolean full = emptyCount() == 0;
        int give = (won || full) ? -1 : weakGive();
        remove(cell);
        if (won) {
            boolean notice = random.nextDouble() < noticeProbability();
            if (!notice) {
                // non se ne accorge: deve comunque dare un pezzo
                put(cell, piece);
                give = full ? -1 : weakGive();
                remove(cell);
            }
            return new Decision(false, cell, notice, notice ? -1 : give);
        }
        return new Decision(false, cell, false, give);
    }

    /** @return {cella, pezzo da dare, punteggio} */
    private int[] rootPlace(int piece, int depth) {
        int empties = emptyCount();
        int[] cells = emptyCellsShuffled();
        int bestScore = -INF, bestCell = cells[0], bestGive = -1;
        int alpha = -INF;
        for (int cell : cells) {
            put(cell, piece);
            int score, give;
            int danger = dangerMask();
            int safe = avail & ~danger;
            if (safe == 0) {
                score = -(WIN + empties - 1);
                give = randomBit(avail);
            } else {
                score = -INF;
                give = -1;
                for (int p : bitsShuffled(safe)) {
                    avail &= ~(1 << p);
                    int v;
                    try {
                        v = -negamax(p, depth, -INF, -Math.max(alpha, score));
                    } finally {
                        avail |= 1 << p;
                    }
                    if (v > score) {
                        score = v;
                        give = p;
                    }
                }
            }
            remove(cell);
            if (score > bestScore) {
                bestScore = score;
                bestCell = cell;
                bestGive = give;
            }
            if (bestScore > alpha) alpha = bestScore;
        }
        return new int[]{bestCell, bestGive, bestScore};
    }

    private int chooseGiveOnly() {
        if (level <= 1) return weakGive();
        int danger = dangerMask();
        int safe = avail & ~danger;
        if (safe == 0) return randomBit(avail);
        if (emptyCount() == 16) return randomBit(avail); // primo pezzo: tutti equivalenti
        deadline = System.currentTimeMillis() + timeBudgetMs();
        int bestGive = randomBit(safe);
        int max = Math.min(maxDepth(), emptyCount());
        for (int d = 0; d <= max; d++) {
            try {
                int score = -INF, give = -1;
                for (int p : bitsShuffled(safe)) {
                    avail &= ~(1 << p);
                    int v;
                    try {
                        v = -negamax(p, d, -INF, -score);
                    } finally {
                        avail |= 1 << p;
                    }
                    if (v > score) {
                        score = v;
                        give = p;
                    }
                }
                bestGive = give;
                if (Math.abs(score) >= WIN) break;
            } catch (TimeUp t) {
                break;
            }
        }
        return bestGive;
    }

    /**
     * Punteggio dal punto di vista di chi deve piazzare {@code piece} (già tolto da avail).
     * Vittorie: WIN + caselle vuote prima della mossa (più presto = meglio).
     */
    private int negamax(int piece, int depth, int alpha, int beta) {
        if ((++nodes & 1023) == 0 && System.currentTimeMillis() > deadline) throw new TimeUp();
        int empties = emptyCount();
        for (int c = 0; c < 16; c++) {
            if (board[c] < 0 && winsAt(c, piece)) return WIN + empties;
        }
        if (empties == 1) return 0; // ultimo pezzo, nessuna vittoria: patta

        long key = hash ^ Z_HAND[piece];
        int slot = (int) (key & (TT_SIZE - 1));
        int alphaOrig = alpha;
        if (ttKey[slot] == key && ttDepth[slot] >= depth) {
            int v = ttValue[slot];
            byte f = ttFlag[slot];
            if (f == EXACT) return v;
            if (f == LOWER && v > alpha) alpha = v;
            else if (f == UPPER && v < beta) beta = v;
            if (alpha >= beta) return v;
        }

        int lose = -(WIN + empties - 1);
        int best = -INF;
        if (depth == 0) {
            // basta trovare una casella dopo la quale resta almeno un pezzo "sicuro"
            best = lose;
            for (int c = 0; c < 16 && best < 0; c++) {
                if (board[c] >= 0) continue;
                put(c, piece);
                if ((avail & ~dangerMask()) != 0) best = 0;
                remove(c);
            }
        } else {
            outer:
            for (int c = 0; c < 16; c++) {
                if (board[c] >= 0) continue;
                put(c, piece);
                int safe = avail & ~dangerMask();
                if (safe == 0) {
                    if (lose > best) best = lose;
                } else {
                    for (int p = 0; p < 16; p++) {
                        if ((safe & (1 << p)) == 0) continue;
                        avail &= ~(1 << p);
                        int v;
                        try {
                            v = -negamax(p, depth - 1, -beta, -Math.max(alpha, best));
                        } finally {
                            avail |= 1 << p;
                        }
                        if (v > best) best = v;
                        if (best >= beta) {
                            remove(c);
                            break outer;
                        }
                    }
                }
                remove(c);
                if (best > alpha) alpha = best;
            }
        }

        ttKey[slot] = key;
        ttValue[slot] = best;
        ttDepth[slot] = (byte) depth;
        ttFlag[slot] = best <= alphaOrig ? UPPER : (best >= beta ? LOWER : EXACT);
        return best;
    }
}
