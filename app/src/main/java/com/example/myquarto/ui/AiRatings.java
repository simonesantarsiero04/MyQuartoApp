package com.example.myquarto.ui;

/**
 * Punteggio ELO stimato di ciascun livello del computer, ricavato da un torneo simulato tra i
 * livelli (vedi AiEloSimulation nei test) con le condizioni Classica. Il livello 1 gioca a caso.
 */
public final class AiRatings {
    private static final int[] ELO = {800, 950, 1000, 1150, 1200, 1250, 1350};

    private AiRatings() {
    }

    public static int elo(int level) {
        return ELO[Math.max(0, Math.min(ELO.length - 1, level))];
    }
}
