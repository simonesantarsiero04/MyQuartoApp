package com.example.myquarto.game;

/**
 * Una pedina del gioco Quarto!
 * Ogni pedina ha 4 attributi binari; l'insieme dei 16 pezzi è rappresentato da un id a 4 bit:
 * <ul>
 *   <li>bit 0 – larghezza: 0 = LARGO, 1 = STRETTO</li>
 *   <li>bit 1 – forma: 0 = QUADRATO, 1 = ROTONDO</li>
 *   <li>bit 2 – colore: 0 = CHIARO (set A), 1 = SCURO (set B)</li>
 *   <li>bit 3 – tipo: 0 = PIENO, 1 = VUOTO</li>
 * </ul>
 * Le 16 istanze sono uniche e immutabili: si ottengono con {@link #of(int)}.
 */
public final class Piece {
    public enum Larghezza { LARGO, STRETTO }
    public enum Forma { QUADRATO, ROTONDO }
    public enum Colore { CHIARO, SCURO }
    public enum Tipo { PIENO, VUOTO }

    public static final int COUNT = 16;
    private static final Piece[] ALL = new Piece[COUNT];

    static {
        for (int i = 0; i < COUNT; i++) ALL[i] = new Piece(i);
    }

    private final int id;

    private Piece(int id) {
        this.id = id;
    }

    public static Piece of(int id) {
        return ALL[id];
    }

    public static Piece of(Larghezza l, Forma f, Colore c, Tipo t) {
        return ALL[l.ordinal() | (f.ordinal() << 1) | (c.ordinal() << 2) | (t.ordinal() << 3)];
    }

    public int getId() { return id; }

    public Larghezza getLarghezza() { return Larghezza.values()[id & 1]; }

    public Forma getForma() { return Forma.values()[(id >> 1) & 1]; }

    public Colore getColore() { return Colore.values()[(id >> 2) & 1]; }

    public Tipo getTipo() { return Tipo.values()[(id >> 3) & 1]; }

    public boolean isSmall() { return (id & 1) != 0; }

    public boolean isRound() { return (id & 2) != 0; }

    public boolean isDarkSet() { return (id & 4) != 0; }

    public boolean isHollow() { return (id & 8) != 0; }

    /** Codice compatto, es. "LQCP" = Largo Quadrato Chiaro Pieno. */
    public String toShortString() {
        return "" + getLarghezza().name().charAt(0) + getForma().name().charAt(0)
                + getColore().name().charAt(0) + getTipo().name().charAt(0);
    }

    @Override
    public String toString() {
        return toShortString();
    }
}
