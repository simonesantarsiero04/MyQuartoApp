package com.example.myquarto.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Le famiglie di "linee" vincenti. Ogni famiglia genera un elenco di gruppi da 4 caselle.
 * Le caselle sono indicizzate 0..15 come {@code riga * 4 + colonna}, con la riga 0 in alto.
 */
public enum WinPattern {
    /** 4 righe. */
    ROW,
    /** 4 colonne. */
    COLUMN,
    /** Le 2 diagonali. */
    DIAGONAL,
    /** I vertici dei 9 quadrati 2x2. */
    SQUARE_2x2,
    /** I vertici dei 4 quadrati 3x3. */
    SQUARE_3x3,
    /** I 4 angoli della scacchiera. */
    SQUARE_4x4,
    /** I 4 rombi: i punti medi dei lati di un quadrato 3x3 (es. a2, b1, c2, b3). */
    RHOMBUS;

    private List<WinLine> lines;

    /** Le linee di questa famiglia (calcolate una volta sola). */
    public synchronized List<WinLine> lines() {
        if (lines == null) lines = Collections.unmodifiableList(build());
        return lines;
    }

    private List<WinLine> build() {
        List<WinLine> out = new ArrayList<>();
        switch (this) {
            case ROW:
                for (int r = 0; r < 4; r++) out.add(line(r, cell(r, 0), cell(r, 1), cell(r, 2), cell(r, 3)));
                break;
            case COLUMN:
                for (int c = 0; c < 4; c++) out.add(line(c, cell(0, c), cell(1, c), cell(2, c), cell(3, c)));
                break;
            case DIAGONAL:
                out.add(line(0, cell(0, 0), cell(1, 1), cell(2, 2), cell(3, 3)));
                out.add(line(1, cell(0, 3), cell(1, 2), cell(2, 1), cell(3, 0)));
                break;
            case SQUARE_2x2:
                for (int r = 0; r < 3; r++)
                    for (int c = 0; c < 3; c++)
                        out.add(line(r * 4 + c, cell(r, c), cell(r, c + 1), cell(r + 1, c), cell(r + 1, c + 1)));
                break;
            case SQUARE_3x3:
                for (int r = 0; r < 2; r++)
                    for (int c = 0; c < 2; c++)
                        out.add(line(r * 4 + c, cell(r, c), cell(r, c + 2), cell(r + 2, c), cell(r + 2, c + 2)));
                break;
            case SQUARE_4x4:
                out.add(line(0, cell(0, 0), cell(0, 3), cell(3, 0), cell(3, 3)));
                break;
            case RHOMBUS:
                // centro del rombo in una delle 4 caselle interne
                for (int r = 1; r <= 2; r++)
                    for (int c = 1; c <= 2; c++)
                        out.add(line(r * 4 + c, cell(r - 1, c), cell(r, c - 1), cell(r + 1, c), cell(r, c + 1)));
                break;
        }
        return out;
    }

    private WinLine line(int index, int... cells) {
        return new WinLine(this, index, cells);
    }

    static int cell(int row, int col) {
        return row * 4 + col;
    }
}
