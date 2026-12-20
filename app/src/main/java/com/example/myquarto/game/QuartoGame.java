package com.example.myquarto.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Stato e regole di una partita di Quarto!, senza alcuna dipendenza da Android.
 *
 * <p>Turno: il giocatore di turno sceglie un pezzo e lo dà all'avversario ({@link Phase#GIVE});
 * l'avversario diventa il giocatore di turno e lo piazza ({@link Phase#PLACE}); poi è lui a dover
 * scegliere un pezzo, e così via.</p>
 *
 * <p>Il giocatore di turno può chiamare "Quarto!" in qualsiasi momento del proprio turno: se sulla
 * scacchiera c'è almeno una linea vincente vince (anche se l'ha completata l'avversario senza
 * accorgersene). Una chiamata sbagliata non ha conseguenze. Dopo il 16° pezzo la partita entra in
 * {@link Phase#FINAL_CALL}: chi ha piazzato l'ultimo pezzo può ancora chiamare Quarto!, altrimenti
 * è patta.</p>
 */
public final class QuartoGame {

    public enum Phase { GIVE, PLACE, FINAL_CALL, OVER }

    public enum EndReason { QUARTO, DRAW, TIMEOUT, RESIGN }

    public enum CallResult {
        /** Chiamata valida: il chiamante vince. */
        WIN,
        /** Nessuna linea vincente: la partita continua. */
        NO_QUARTO,
        /** Scacchiera piena e nessuna linea vincente: patta. */
        DRAW,
        /** Chiamata non consentita (non è il turno del giocatore o partita finita). */
        REJECTED
    }

    private final WinConditions conditions;
    private final int starter;
    private final int[] board = new int[16];
    private int availableMask;
    private int pieceInHand;
    private int currentPlayer;
    private Phase phase;
    private int lastPlacedCell;

    private int winner;
    private EndReason endReason;
    private List<Win> wins = Collections.emptyList();

    private final List<Move> history = new ArrayList<>();

    /**
     * @param starter il giocatore (1 o 2) che inizia scegliendo il primo pezzo per l'avversario.
     */
    public QuartoGame(WinConditions conditions, int starter) {
        if (starter != 1 && starter != 2) throw new IllegalArgumentException("starter deve essere 1 o 2");
        this.conditions = conditions;
        this.starter = starter;
        reset();
    }

    private void reset() {
        Arrays.fill(board, VictoryCheck.EMPTY);
        availableMask = 0xFFFF;
        pieceInHand = -1;
        currentPlayer = starter;
        phase = Phase.GIVE;
        lastPlacedCell = -1;
        winner = 0;
        endReason = null;
        wins = Collections.emptyList();
        history.clear();
    }

    /** Crea una partita rigiocando le mosse date; lancia eccezione se una mossa non è valida. */
    public static QuartoGame replay(WinConditions conditions, int starter, List<Move> moves) {
        QuartoGame g = new QuartoGame(conditions, starter);
        for (Move m : moves) {
            if (!g.apply(m)) throw new IllegalStateException("Mossa non valida durante il replay: " + m);
        }
        return g;
    }

    // ------------------------------------------------------------------ azioni

    /** Il giocatore di turno dà un pezzo all'avversario. */
    public boolean give(int player, int pieceId) {
        if (phase != Phase.GIVE || player != currentPlayer) return false;
        if (pieceId < 0 || pieceId >= Piece.COUNT || (availableMask & (1 << pieceId)) == 0) return false;
        availableMask &= ~(1 << pieceId);
        pieceInHand = pieceId;
        currentPlayer = other(player);
        phase = Phase.PLACE;
        history.add(new Move(Move.Type.GIVE, player, pieceId));
        return true;
    }

    /** Il giocatore di turno piazza il pezzo che ha in mano. */
    public boolean place(int player, int cell) {
        if (phase != Phase.PLACE || player != currentPlayer) return false;
        if (cell < 0 || cell >= 16 || board[cell] != VictoryCheck.EMPTY) return false;
        board[cell] = pieceInHand;
        pieceInHand = -1;
        lastPlacedCell = cell;
        phase = isBoardFull() ? Phase.FINAL_CALL : Phase.GIVE;
        history.add(new Move(Move.Type.PLACE, player, cell));
        return true;
    }

    /** Il giocatore chiama "Quarto!". */
    public CallResult callQuarto(int player) {
        if (phase == Phase.OVER || player != currentPlayer) return CallResult.REJECTED;
        List<Win> found = VictoryCheck.findAll(board, conditions);
        if (!found.isEmpty()) {
            finish(player, EndReason.QUARTO, found);
            history.add(new Move(Move.Type.QUARTO, player, -1));
            return CallResult.WIN;
        }
        if (phase == Phase.FINAL_CALL) {
            declareDraw();
            return CallResult.DRAW;
        }
        return CallResult.NO_QUARTO;
    }

    /** Scacchiera piena e nessuno ha chiamato Quarto! in tempo. */
    public boolean declareDraw() {
        if (phase != Phase.FINAL_CALL) return false;
        finish(0, EndReason.DRAW, Collections.emptyList());
        history.add(new Move(Move.Type.DRAW, 0, -1));
        return true;
    }

    /** Il giocatore ha esaurito il tempo: vince l'avversario. */
    public boolean timeout(int player) {
        if (phase == Phase.OVER) return false;
        finish(other(player), EndReason.TIMEOUT, Collections.emptyList());
        history.add(new Move(Move.Type.TIMEOUT, player, -1));
        return true;
    }

    /** Il giocatore abbandona: vince l'avversario. */
    public boolean resign(int player) {
        if (phase == Phase.OVER) return false;
        finish(other(player), EndReason.RESIGN, Collections.emptyList());
        history.add(new Move(Move.Type.RESIGN, player, -1));
        return true;
    }

    /** Applica una mossa (per replay e online). */
    public boolean apply(Move m) {
        switch (m.type) {
            case GIVE: return give(m.player, m.value);
            case PLACE: return place(m.player, m.value);
            case QUARTO: return callQuarto(m.player) == CallResult.WIN;
            case DRAW: return declareDraw();
            case TIMEOUT: return timeout(m.player);
            case RESIGN: return resign(m.player);
            default: return false;
        }
    }

    private void finish(int winner, EndReason reason, List<Win> wins) {
        this.winner = winner;
        this.endReason = reason;
        this.wins = Collections.unmodifiableList(new ArrayList<>(wins));
        this.phase = Phase.OVER;
    }

    // ------------------------------------------------------------------ stato

    public static int other(int player) {
        return player == 1 ? 2 : 1;
    }

    public WinConditions getConditions() { return conditions; }

    public int getStarter() { return starter; }

    public Phase getPhase() { return phase; }

    public boolean isOver() { return phase == Phase.OVER; }

    public int getCurrentPlayer() { return currentPlayer; }

    /** Il pezzo che il giocatore di turno deve piazzare, -1 se nessuno. */
    public int getPieceInHand() { return pieceInHand; }

    public int getPieceAt(int cell) { return board[cell]; }

    public int[] getBoard() { return board.clone(); }

    public int getAvailableMask() { return availableMask; }

    public boolean isAvailable(int pieceId) { return (availableMask & (1 << pieceId)) != 0; }

    public int getLastPlacedCell() { return lastPlacedCell; }

    public boolean isBoardFull() {
        for (int v : board) if (v == VictoryCheck.EMPTY) return false;
        return true;
    }

    public int emptyCells() {
        int n = 0;
        for (int v : board) if (v == VictoryCheck.EMPTY) n++;
        return n;
    }

    /** 0 = patta (o partita in corso), altrimenti il giocatore vincitore. */
    public int getWinner() { return winner; }

    public EndReason getEndReason() { return endReason; }

    /** Le linee vincenti che hanno deciso la partita (tutte quelle presenti al momento della chiamata). */
    public List<Win> getWins() { return wins; }

    /** Vittorie presenti ora sulla scacchiera (anche se nessuno le ha ancora chiamate). */
    public List<Win> findWinsNow() {
        return VictoryCheck.findAll(board, conditions);
    }

    public List<Move> getHistory() {
        return Collections.unmodifiableList(new ArrayList<>(history));
    }

    public int getMoveCount() { return history.size(); }
}
