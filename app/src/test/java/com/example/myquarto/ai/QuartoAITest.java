package com.example.myquarto.ai;

import static org.junit.Assert.*;

import com.example.myquarto.game.QuartoGame;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.game.WinPattern;
import java.util.Random;
import org.junit.Test;

public class QuartoAITest {

    /** Esegue la decisione dell'AI sul gioco; restituisce false se l'AI non ha fatto nulla. */
    static void play(QuartoGame g, QuartoAI ai, int me) {
        QuartoAI.Decision d = ai.decide(g, me);
        assertNotNull(d);
        if (d.callQuartoNow) {
            assertEquals(QuartoGame.CallResult.WIN, g.callQuarto(me));
            return;
        }
        if (g.getPhase() == QuartoGame.Phase.FINAL_CALL) {
            g.declareDraw();
            return;
        }
        if (d.cell >= 0) assertTrue("cella " + d.cell, g.place(me, d.cell));
        if (d.callQuartoAfterPlace) {
            assertEquals(QuartoGame.CallResult.WIN, g.callQuarto(me));
            return;
        }
        if (g.getPhase() == QuartoGame.Phase.FINAL_CALL) {
            g.declareDraw();
            return;
        }
        assertTrue("give " + d.give, g.give(me, d.give));
    }

    /** @return vincitore (0 patta) */
    static int match(QuartoAI a1, QuartoAI a2, int starter, WinConditions wc) {
        QuartoGame g = new QuartoGame(wc, starter);
        int guard = 0;
        while (!g.isOver()) {
            int p = g.getCurrentPlayer();
            play(g, p == 1 ? a1 : a2, p);
            assertTrue(++guard < 200);
        }
        return g.getWinner();
    }

    @Test
    public void takesImmediateWin() {
        for (int level = 2; level <= QuartoAI.MAX_LEVEL; level++) {
            QuartoGame g = new QuartoGame(WinConditions.DEFAULT, 1);
            // riga 0: pezzi 0,1,2 (chiari pieni) in celle 0,1,2; poi G1 riceve il pezzo 3
            g.give(1, 0); g.place(2, 0);
            g.give(2, 1); g.place(1, 1);
            g.give(1, 2); g.place(2, 2);
            g.give(2, 3);
            QuartoAI.Decision d = new QuartoAI(level, new Random(level)).decide(g, 1);
            assertEquals("livello " + level, 3, d.cell);
            assertTrue(d.callQuartoAfterPlace);
        }
    }

    @Test
    public void neverGivesWinningPieceWhenAvoidable() {
        Random r = new Random(7);
        for (int trial = 0; trial < 30; trial++) {
            QuartoGame g = new QuartoGame(WinConditions.DEFAULT, 1);
            QuartoAI rnd = new QuartoAI(0, new Random(trial));
            // qualche mossa casuale
            for (int i = 0; i < 6 && !g.isOver(); i++) play(g, rnd, g.getCurrentPlayer());
            if (g.isOver() || g.getPhase() != QuartoGame.Phase.PLACE) continue;
            int me = g.getCurrentPlayer();
            QuartoAI ai = new QuartoAI(2, r);
            QuartoAI.Decision d = ai.decide(g, me);
            if (d.callQuartoNow || d.callQuartoAfterPlace || d.give < 0) continue;
            g.place(me, d.cell);
            // esiste un pezzo sicuro? allora quello dato deve essere sicuro
            boolean safeExists = false;
            boolean givenSafe = true;
            for (int p = 0; p < 16; p++) {
                if (!g.isAvailable(p)) continue;
                boolean danger = false;
                for (int c = 0; c < 16; c++) {
                    if (g.getPieceAt(c) >= 0) continue;
                    int[] b = g.getBoard();
                    b[c] = p;
                    if (com.example.myquarto.game.VictoryCheck.hasWin(b, g.getConditions())) danger = true;
                }
                if (!danger) safeExists = true;
                if (p == d.give && danger) givenSafe = false;
            }
            if (safeExists) assertTrue(givenSafe);
        }
    }

    @Test
    public void strongerLevelsWin() {
        int games = 20;
        int strong = 0, weak = 0;
        long t0 = System.currentTimeMillis();
        for (int i = 0; i < games; i++) {
            int w = match(new QuartoAI(4, new Random(i)), new QuartoAI(0, new Random(1000 + i)), 1 + (i % 2), WinConditions.DEFAULT);
            if (w == 1) strong++;
            if (w == 2) weak++;
        }
        System.out.println("livello 4 vs 0: " + strong + "-" + weak + " in " + (System.currentTimeMillis() - t0) + "ms");
        assertTrue(strong >= games * 3 / 4);

        strong = 0; weak = 0;
        t0 = System.currentTimeMillis();
        for (int i = 0; i < games; i++) {
            int w = match(new QuartoAI(4, new Random(i)), new QuartoAI(2, new Random(1000 + i)), 1 + (i % 2), WinConditions.DEFAULT);
            if (w == 1) strong++;
            if (w == 2) weak++;
        }
        System.out.println("livello 4 vs 2: " + strong + "-" + weak + " in " + (System.currentTimeMillis() - t0) + "ms");
        assertTrue(strong > weak);
    }

    @Test
    public void worksWithEveryPatternSet() {
        for (WinPattern p : WinPattern.values()) {
            int w = match(new QuartoAI(3, new Random(p.ordinal())), new QuartoAI(3, new Random(99)), 1, WinConditions.of(p));
            assertTrue(w >= 0 && w <= 2);
        }
        // nessuna condizione attiva: sempre patta
        assertEquals(0, match(new QuartoAI(3), new QuartoAI(1), 2, WinConditions.of()));
    }

    @Test
    public void maxLevelRespectsTimeBudget() {
        QuartoGame g = new QuartoGame(WinConditions.ALL, 1);
        g.give(1, 5);
        long t0 = System.currentTimeMillis();
        QuartoAI.Decision d = new QuartoAI(QuartoAI.MAX_LEVEL).decide(g, 2);
        long dt = System.currentTimeMillis() - t0;
        System.out.println("livello max, prima mossa: " + dt + "ms " + d);
        assertTrue(dt < 6000);
        assertTrue(d.cell >= 0 && d.give >= 0);
    }
}
