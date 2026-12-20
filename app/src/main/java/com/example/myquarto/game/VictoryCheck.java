package com.example.myquarto.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Ricerca delle linee vincenti. La scacchiera è un array di 16 caselle: -1 se vuota, altrimenti
 * l'id del pezzo (0..15). A differenza della versione precedente restituisce TUTTE le vittorie
 * presenti, non solo la prima.
 */
public final class VictoryCheck {
    public static final int EMPTY = -1;

    private VictoryCheck() {
    }

    /** Bit degli attributi condivisi dai 4 pezzi (0 se la linea non è completa o non vince). */
    public static int sharedMask(int p0, int p1, int p2, int p3) {
        if (p0 < 0 || p1 < 0 || p2 < 0 || p3 < 0) return 0;
        int ones = p0 & p1 & p2 & p3;           // attributi con valore 1 in comune
        int zeros = ~p0 & ~p1 & ~p2 & ~p3 & 0xF; // attributi con valore 0 in comune
        return ones | zeros;
    }

    public static Win checkLine(int[] board, WinLine line) {
        int p0 = board[line.cell(0)], p1 = board[line.cell(1)], p2 = board[line.cell(2)], p3 = board[line.cell(3)];
        int mask = sharedMask(p0, p1, p2, p3);
        if (mask == 0) return null;
        return new Win(line, mask, p0 & p1 & p2 & p3 & mask);
    }

    /** Tutte le vittorie presenti sulla scacchiera per le condizioni date. */
    public static List<Win> findAll(int[] board, WinConditions conditions) {
        List<Win> wins = new ArrayList<>();
        for (WinLine line : conditions.lines()) {
            Win w = checkLine(board, line);
            if (w != null) wins.add(w);
        }
        return wins;
    }

    public static boolean hasWin(int[] board, WinConditions conditions) {
        for (WinLine line : conditions.lines()) {
            if (sharedMask(board[line.cell(0)], board[line.cell(1)], board[line.cell(2)], board[line.cell(3)]) != 0)
                return true;
        }
        return false;
    }
}
