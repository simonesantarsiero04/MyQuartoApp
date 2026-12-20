package com.example.myquarto.game;

/**
 * Una mossa della partita. Le mosse sono la "verità" della partita: rigiocandole da capo si
 * ottiene sempre lo stesso stato (usato per annulla e per la sincronizzazione online).
 * Codifica testuale: {@code <tipo><giocatore>[:<valore>]}, es. "G1:5", "P2:10", "Q1", "D0".
 */
public final class Move {
    public enum Type {
        /** Il giocatore sceglie il pezzo (valore) da dare all'avversario. */
        GIVE('G'),
        /** Il giocatore piazza il pezzo che ha in mano nella casella (valore). */
        PLACE('P'),
        /** Il giocatore chiama "Quarto!" e c'è almeno una vittoria. */
        QUARTO('Q'),
        /** Scacchiera piena senza chiamata valida: patta. */
        DRAW('D'),
        /** Il giocatore ha finito il tempo. */
        TIMEOUT('T'),
        /** Il giocatore abbandona. */
        RESIGN('R');

        final char code;

        Type(char code) {
            this.code = code;
        }

        static Type fromCode(char c) {
            for (Type t : values()) if (t.code == c) return t;
            throw new IllegalArgumentException("Tipo di mossa sconosciuto: " + c);
        }
    }

    public final Type type;
    public final int player;
    public final int value;

    public Move(Type type, int player, int value) {
        this.type = type;
        this.player = player;
        this.value = value;
    }

    public String encode() {
        return type == Type.GIVE || type == Type.PLACE
                ? "" + type.code + player + ":" + value
                : "" + type.code + player;
    }

    public static Move decode(String s) {
        if (s == null || s.length() < 2) throw new IllegalArgumentException("Mossa non valida: " + s);
        Type t = Type.fromCode(s.charAt(0));
        int player = s.charAt(1) - '0';
        int value = -1;
        int colon = s.indexOf(':');
        if (colon > 0) value = Integer.parseInt(s.substring(colon + 1));
        return new Move(t, player, value);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Move)) return false;
        Move m = (Move) o;
        return m.type == type && m.player == player && m.value == value;
    }

    @Override
    public int hashCode() {
        return type.hashCode() * 31 * 31 + player * 31 + value;
    }

    @Override
    public String toString() {
        return encode();
    }
}
