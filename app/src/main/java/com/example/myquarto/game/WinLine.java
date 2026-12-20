package com.example.myquarto.game;

import java.util.Arrays;

/**
 * Un gruppo di 4 caselle che, se occupato da 4 pezzi con un attributo in comune, dà la vittoria.
 * {@code index} identifica la linea all'interno della famiglia: riga/colonna (0-3), diagonale
 * (0 principale, 1 secondaria), oppure la casella di riferimento (angolo in alto a sinistra per i
 * quadrati, centro per i rombi).
 */
public final class WinLine {
    public final WinPattern pattern;
    public final int index;
    private final int[] cells;

    WinLine(WinPattern pattern, int index, int[] cells) {
        this.pattern = pattern;
        this.index = index;
        this.cells = cells;
    }

    public int[] cells() {
        return cells.clone();
    }

    public int cell(int i) {
        return cells[i];
    }

    public boolean contains(int cell) {
        for (int c : cells) if (c == cell) return true;
        return false;
    }

    @Override
    public String toString() {
        return pattern + "#" + index + Arrays.toString(cells);
    }
}
