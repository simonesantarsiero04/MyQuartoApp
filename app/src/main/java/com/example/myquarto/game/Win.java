package com.example.myquarto.game;

/**
 * Una linea vincente trovata sulla scacchiera. Una stessa linea può avere più attributi in comune
 * (es. tutti scuri E tutti rotondi): {@code sharedMask} ha un bit per ogni attributo condiviso
 * (stessa codifica dei bit di {@link Piece}), {@code sharedValues} il valore comune di quei bit.
 */
public final class Win {
    public final WinLine line;
    public final int sharedMask;
    public final int sharedValues;

    public Win(WinLine line, int sharedMask, int sharedValues) {
        this.line = line;
        this.sharedMask = sharedMask;
        this.sharedValues = sharedValues;
    }

    /** true se l'attributo (0 larghezza, 1 forma, 2 colore, 3 tipo) è condiviso. */
    public boolean shares(int attribute) {
        return (sharedMask & (1 << attribute)) != 0;
    }

    /** Valore condiviso (0 o 1) dell'attributo, valido solo se {@link #shares(int)}. */
    public int sharedValue(int attribute) {
        return (sharedValues >> attribute) & 1;
    }

    @Override
    public String toString() {
        return line + " mask=" + Integer.toBinaryString(sharedMask) + " values=" + Integer.toBinaryString(sharedValues);
    }
}
