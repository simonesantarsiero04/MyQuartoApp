package com.example.myquarto.ui;

/**
 * Punteggio ELO stimato di ciascun livello del computer, ricavato da un torneo simulato tra i
 * livelli (AiEloSimulation nei test: 40 partite per coppia, condizioni Classica, chi inizia
 * alternato). Distanze relative trovate: 0, 263, 675, 840, 900, 969, 1133; la scala è fissata
 * mettendo il livello 4 (Medio) a 1200, il punteggio con cui parte ogni giocatore online.
 */
public final class AiRatings {
    private static final int[] ELO = {360, 620, 1040, 1200, 1260, 1330, 1490};

    private AiRatings() {
    }

    public static int elo(int level) {
        return ELO[Math.max(0, Math.min(ELO.length - 1, level))];
    }
}
