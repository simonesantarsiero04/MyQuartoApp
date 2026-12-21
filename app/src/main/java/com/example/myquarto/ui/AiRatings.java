package com.example.myquarto.ui;

/**
 * I cinque livelli del computer mostrati al giocatore e il punteggio ELO stimato di ciascuno.
 * Ogni livello usa uno dei motori di QuartoAI (0, 1, 2, 4, 6); gli ELO vengono dal torneo
 * simulato tra i motori (AiEloSimulation nei test: distanze 0, 263, 675, 840, 900, 969, 1133,
 * con il motore 3 a 1200, il punteggio con cui parte ogni giocatore online).
 */
public final class AiRatings {
    /** Numero di livelli proposti: Principiante, Facile, Intermedio, Esperto, Maestro. */
    public static final int LEVELS = 5;
    private static final int[] ENGINE = {0, 1, 2, 4, 6};
    private static final int[] ELO = {360, 620, 1040, 1260, 1490};

    private AiRatings() {
    }

    static int clamp(int level) {
        return Math.max(0, Math.min(LEVELS - 1, level));
    }

    /** Livello del motore QuartoAI usato per il livello proposto. */
    public static int engine(int level) {
        return ENGINE[clamp(level)];
    }

    public static int elo(int level) {
        return ELO[clamp(level)];
    }
}
