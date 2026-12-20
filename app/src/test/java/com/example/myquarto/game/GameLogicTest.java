package com.example.myquarto.game;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class GameLogicTest {

    /** Cella dalla notazione dell'utente: colonne 1..4 da sinistra, righe a..d dal basso. */
    static int sq(String name) {
        int col = name.charAt(1) - '1';
        int rowFromBottom = name.charAt(0) - 'a';
        return (3 - rowFromBottom) * 4 + col;
    }

    static int[] emptyBoard() {
        int[] b = new int[16];
        Arrays.fill(b, VictoryCheck.EMPTY);
        return b;
    }

    @Test
    public void lineCounts() {
        assertEquals(4, WinPattern.ROW.lines().size());
        assertEquals(4, WinPattern.COLUMN.lines().size());
        assertEquals(2, WinPattern.DIAGONAL.lines().size());
        assertEquals(9, WinPattern.SQUARE_2x2.lines().size());
        assertEquals(4, WinPattern.SQUARE_3x3.lines().size());
        assertEquals(1, WinPattern.SQUARE_4x4.lines().size());
        assertEquals(4, WinPattern.RHOMBUS.lines().size());
        assertEquals(28, WinConditions.ALL.lines().size());
    }

    @Test
    public void rhombusExampleFromUser() {
        // a2, b1, c2, b3 è un rombo valido (centro b2)
        int[] expected = {sq("a2"), sq("b1"), sq("c2"), sq("b3")};
        Arrays.sort(expected);
        boolean found = false;
        for (WinLine l : WinPattern.RHOMBUS.lines()) {
            int[] c = l.cells();
            Arrays.sort(c);
            if (Arrays.equals(c, expected)) found = true;
        }
        assertTrue(found);
        // tutti e 4 i rombi hanno celle distinte e il centro vuoto
        for (WinLine l : WinPattern.RHOMBUS.lines()) {
            assertFalse(l.contains(l.index));
            assertEquals(4, Arrays.stream(l.cells()).distinct().count());
        }
    }

    @Test
    public void rhombusWinOnlyWhenEnabled() {
        int[] b = emptyBoard();
        // quattro pezzi scuri (bit 2) ma per il resto diversi
        b[sq("a2")] = 4;          // LQSP
        b[sq("b1")] = 4 | 1 | 2;  // SRSP
        b[sq("c2")] = 4 | 8 | 1;  // SQSV
        b[sq("b3")] = 4 | 2 | 8;  // LRSV
        assertTrue(VictoryCheck.findAll(b, WinConditions.DEFAULT).isEmpty());
        List<Win> wins = VictoryCheck.findAll(b, WinConditions.of(WinPattern.RHOMBUS));
        assertEquals(1, wins.size());
        Win w = wins.get(0);
        assertEquals(WinPattern.RHOMBUS, w.line.pattern);
        assertTrue(w.shares(2));
        assertEquals(1, w.sharedValue(2));
        assertFalse(w.shares(0));
    }

    @Test
    public void allWinsAreReported() {
        int[] b = emptyBoard();
        // riga in alto: tutti PIENI e QUADRATI (bit 1 e 3 a zero)
        b[0] = 0; b[1] = 1; b[2] = 4; b[3] = 5;
        // colonna 0: aggiunge pezzi con bit3=0 → colonna tutta PIENA
        b[4] = 2; b[8] = 6; b[12] = 3;
        // angoli: 0, 5, 3, b[15]
        b[15] = 7;
        List<Win> wins = VictoryCheck.findAll(b, WinConditions.DEFAULT);
        assertEquals(3, wins.size()); // riga 0, colonna 0, angoli
        Win row = wins.get(0);
        assertEquals(WinPattern.ROW, row.line.pattern);
        assertTrue(row.shares(1) && row.shares(3));
    }

    @Test
    public void fullTurnFlowAndQuarto() {
        QuartoGame g = new QuartoGame(WinConditions.DEFAULT, 1);
        assertEquals(QuartoGame.Phase.GIVE, g.getPhase());
        assertFalse(g.place(1, 0));
        assertFalse(g.give(2, 0));
        assertTrue(g.give(1, 0));
        assertFalse(g.give(1, 1));
        assertEquals(2, g.getCurrentPlayer());
        assertEquals(0, g.getPieceInHand());
        assertTrue(g.place(2, 0));
        assertFalse(g.place(2, 1));
        assertEquals(QuartoGame.CallResult.NO_QUARTO, g.callQuarto(2));
        assertEquals(QuartoGame.CallResult.REJECTED, g.callQuarto(1));
        assertTrue(g.give(2, 1)); assertTrue(g.place(1, 1));
        assertTrue(g.give(1, 2)); assertTrue(g.place(2, 2));
        assertTrue(g.give(2, 3)); assertTrue(g.place(1, 3));
        // riga 0 = pezzi 0..3 → tutti CHIARI e PIENI
        assertEquals(QuartoGame.CallResult.WIN, g.callQuarto(1));
        assertTrue(g.isOver());
        assertEquals(1, g.getWinner());
        assertEquals(QuartoGame.EndReason.QUARTO, g.getEndReason());
        assertFalse(g.getWins().isEmpty());
    }

    @Test
    public void receiverCanClaimMissedQuarto() {
        QuartoGame g = new QuartoGame(WinConditions.DEFAULT, 1);
        g.give(1, 0); g.place(2, 0);
        g.give(2, 1); g.place(1, 1);
        g.give(1, 2); g.place(2, 2);
        g.give(2, 3); g.place(1, 3);
        // G1 completa la riga ma non chiama: dà un pezzo
        assertTrue(g.give(1, 4));
        // G2 ora è di turno e può reclamare la vittoria
        assertEquals(QuartoGame.CallResult.WIN, g.callQuarto(2));
        assertEquals(2, g.getWinner());
    }

    @Test
    public void drawWhenBoardFullWithoutWin() {
        QuartoGame g = new QuartoGame(WinConditions.of(WinPattern.SQUARE_4x4), 2);
        // angoli: 0, 15 opposti in tutti gli attributi → nessuna vittoria
        int[] order = {0, 15, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
        int[] cells = {0, 3, 1, 2, 4, 5, 6, 7, 8, 9, 10, 11, 13, 14, 15, 12};
        // celle angolo: 0 ← pezzo 0, 3 ← 15, 12 ← 14, 15 ← 13 : 0&15 non condividono nulla
        for (int i = 0; i < 16; i++) {
            int p = g.getCurrentPlayer();
            assertTrue(g.give(p, order[i]));
            assertTrue(g.place(g.getCurrentPlayer(), cells[i]));
        }
        assertEquals(QuartoGame.Phase.FINAL_CALL, g.getPhase());
        assertEquals(QuartoGame.CallResult.DRAW, g.callQuarto(g.getCurrentPlayer()));
        assertEquals(0, g.getWinner());
        assertEquals(QuartoGame.EndReason.DRAW, g.getEndReason());
    }

    @Test
    public void replayAndEncoding() {
        QuartoGame g = new QuartoGame(WinConditions.ALL, 2);
        g.give(2, 7); g.place(1, 5); g.give(1, 9); g.place(2, 10);
        g.resign(1);
        List<Move> h = g.getHistory();
        for (Move m : h) assertEquals(m, Move.decode(m.encode()));
        QuartoGame r = QuartoGame.replay(WinConditions.ALL, 2, h);
        assertArrayEquals(g.getBoard(), r.getBoard());
        assertEquals(2, r.getWinner());
        assertEquals(QuartoGame.EndReason.RESIGN, r.getEndReason());
        // undo = replay senza l'ultima mossa
        QuartoGame u = QuartoGame.replay(WinConditions.ALL, 2, h.subList(0, 3));
        assertEquals(QuartoGame.Phase.PLACE, u.getPhase());
        assertEquals(9, u.getPieceInHand());
    }

    @Test
    public void conditionsMaskRoundTrip() {
        for (int m = 0; m < 128; m++) assertEquals(m, WinConditions.fromMask(m).toMask());
        assertEquals(WinConditions.DEFAULT, WinConditions.fromMask(WinConditions.DEFAULT.toMask()));
    }

    @Test
    public void pieceIds() {
        for (int i = 0; i < 16; i++) {
            Piece p = Piece.of(i);
            assertSame(p, Piece.of(p.getLarghezza(), p.getForma(), p.getColore(), p.getTipo()));
        }
        assertEquals("LQCP", Piece.of(0).toShortString());
        assertEquals("SRSV", Piece.of(15).toShortString());
    }
}
