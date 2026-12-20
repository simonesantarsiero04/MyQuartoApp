package com.example.myquarto.ai;

import static org.junit.Assume.assumeTrue;

import com.example.myquarto.game.WinConditions;
import com.example.myquarto.game.WinPattern;

import java.util.Random;

import org.junit.Test;

/**
 * Torneo tra i livelli del computer per stimare il punteggio ELO di ciascuno.
 * Non fa parte dei test normali: si avvia con -PaiElo=N (N partite per coppia di livelli).
 */
public class AiEloSimulation {
    static final WinConditions CLASSIC = WinConditions.of(WinPattern.ROW, WinPattern.COLUMN, WinPattern.DIAGONAL, WinPattern.SQUARE_4x4);

    @Test
    public void tournament() {
        String n = System.getProperty("aiElo");
        assumeTrue(n != null);
        int games = Integer.parseInt(n);
        int L = QuartoAI.MAX_LEVEL + 1;
        double[][] score = new double[L][L]; // punti di i contro j
        int[][] played = new int[L][L];
        Random seed = new Random(2026);
        for (int i = 0; i < L; i++) {
            for (int j = i + 1; j < L; j++) {
                long t = System.currentTimeMillis();
                for (int g = 0; g < games; g++) {
                    QuartoAI a = new QuartoAI(i, new Random(seed.nextLong()));
                    QuartoAI b = new QuartoAI(j, new Random(seed.nextLong()));
                    boolean aFirst = g % 2 == 0;
                    int w = aFirst ? QuartoAITest.match(a, b, 1, CLASSIC) : QuartoAITest.match(b, a, 1, CLASSIC);
                    int aPlayer = aFirst ? 1 : 2;
                    double s = w == 0 ? 0.5 : (w == aPlayer ? 1 : 0);
                    score[i][j] += s;
                    score[j][i] += 1 - s;
                    played[i][j]++;
                    played[j][i]++;
                }
                System.out.printf("livello %d contro %d: %.1f-%.1f (%d ms)%n", i + 1, j + 1, score[i][j], score[j][i], System.currentTimeMillis() - t);
            }
        }
        // stima dei punteggi: massima verosimiglianza (gradiente), media fissata dopo
        double[] r = new double[L];
        for (int it = 0; it < 20000; it++) {
            double[] grad = new double[L];
            for (int i = 0; i < L; i++)
                for (int j = 0; j < L; j++) {
                    if (i == j || played[i][j] == 0) continue;
                    double e = 1 / (1 + Math.pow(10, (r[j] - r[i]) / 400));
                    // mezzo punto di "patta virtuale" per coppia: evita punteggi infiniti con 100% di vittorie
                    grad[i] += score[i][j] + 0.5 - (played[i][j] + 1) * e;
                }
            for (int i = 0; i < L; i++) r[i] += 20.0 * grad[i] / games;
        }
        StringBuilder sb = new StringBuilder("ELO relativo (livello 1 = 0): ");
        for (int i = 0; i < L; i++) sb.append(String.format("L%d=%.0f ", i + 1, r[i] - r[0]));
        System.out.println(sb);
    }
}
