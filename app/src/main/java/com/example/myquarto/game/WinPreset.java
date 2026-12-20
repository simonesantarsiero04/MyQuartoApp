package com.example.myquarto.game;

/** Le combinazioni di condizioni di vittoria già pronte; tutto il resto è "personalizzato". */
public enum WinPreset {
    /** Righe, colonne, diagonali e i 4 angoli della scacchiera. */
    CLASSIC(WinConditions.of(WinPattern.ROW, WinPattern.COLUMN, WinPattern.DIAGONAL, WinPattern.SQUARE_4x4)),
    /** Classic + quadrati 2x2. */
    SQUARES_2x2(WinConditions.of(WinPattern.ROW, WinPattern.COLUMN, WinPattern.DIAGONAL, WinPattern.SQUARE_4x4,
            WinPattern.SQUARE_2x2)),
    /** Classic + quadrati 2x2 + quadrati 3x3. */
    SQUARES_3x3(WinConditions.of(WinPattern.ROW, WinPattern.COLUMN, WinPattern.DIAGONAL, WinPattern.SQUARE_4x4,
            WinPattern.SQUARE_2x2, WinPattern.SQUARE_3x3)),
    /** Tutte le combinazioni, rombi compresi. */
    TOTAL(WinConditions.ALL);

    public static final WinPreset DEFAULT = CLASSIC;

    public final WinConditions conditions;

    WinPreset(WinConditions conditions) {
        this.conditions = conditions;
    }

    /** Il preset che corrisponde esattamente a queste condizioni, oppure null (personalizzato). */
    public static WinPreset of(WinConditions c) {
        for (WinPreset p : values()) if (p.conditions.equals(c)) return p;
        return null;
    }
}
