package com.example.myquarto.online;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Query;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Punteggio ELO e classifica mondiale, calcolati sul telefono (piano gratuito di Firebase, senza
 * server). Nodo {@code users/<uid>}:
 * <pre>
 * name, photo                  nome e foto dell'account Google
 * elo                          punteggio (si parte da {@link #START})
 * games, wins, losses, draws   partite online giocate, vinte, perse, patte
 * pending                      partita in corso: {game, round}
 * </pre>
 * Per evitare che chi sta perdendo chiuda l'app per non perdere punti, alla prima mossa di ogni
 * partita il punteggio viene già aggiornato <b>come se fosse una sconfitta</b>; a fine partita,
 * in caso di vittoria o patta, si aggiungono {@link #K} o K/2 punti (la differenza tra vittoria e
 * sconfitta è sempre K). Le regole del database (database.rules.json) controllano queste regole.
 */
public final class Rating {
    private static final String TAG = "Rating";
    public static final int START = 1200;
    public static final int K = 20;

    public enum Outcome { WIN, DRAW, LOSS }

    /** Profilo pubblico di un giocatore, come appare in classifica. */
    public static final class Player {
        public final String uid;
        public final String name;
        public final int elo, games, wins, losses, draws;

        Player(DataSnapshot s) {
            uid = s.getKey();
            String n = s.child("name").getValue(String.class);
            name = n == null ? "?" : n;
            elo = intOf(s.child("elo"), START);
            games = intOf(s.child("games"), 0);
            wins = intOf(s.child("wins"), 0);
            losses = intOf(s.child("losses"), 0);
            draws = intOf(s.child("draws"), 0);
        }
    }

    public interface PlayerCallback {
        void onPlayer(@Nullable Player player);
    }

    public interface RankingCallback {
        void onRanking(@Nullable List<Player> best);
    }

    private Rating() {
    }

    static int intOf(DataSnapshot s, int def) {
        Object v = s.getValue();
        return v instanceof Number ? ((Number) v).intValue() : def;
    }

    /** Probabilità di vittoria attesa del giocatore con punteggio {@code me} contro {@code opp}. */
    public static double expected(int me, int opp) {
        return 1.0 / (1.0 + Math.pow(10.0, (opp - me) / 400.0));
    }

    /** Variazione di punteggio per un risultato (1 vittoria, 0.5 patta, 0 sconfitta). */
    public static int delta(int me, int opp, double score) {
        return (int) Math.round(K * score - K * expected(me, opp));
    }

    static DatabaseReference users() {
        return FirebaseDatabase.getInstance().getReference("users");
    }

    // ------------------------------------------------------------ profilo

    /** Crea il profilo al primo accesso (punteggio iniziale e nome dell'account Google) e aggiorna la foto. */
    public static void ensureProfile(FirebaseUser user) {
        String name = Account.displayName(user);
        String nm = name == null ? "Player" : (name.length() > 40 ? name.substring(0, 40) : name);
        String photo = user.getPhotoUrl() == null ? null : user.getPhotoUrl().toString();
        users().child(user.getUid()).runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData d) {
                if (d.getValue() == null) {
                    d.child("elo").setValue(START);
                    d.child("games").setValue(0);
                    d.child("wins").setValue(0);
                    d.child("losses").setValue(0);
                    d.child("draws").setValue(0);
                }
                if (d.child("name").getValue() == null) d.child("name").setValue(nm); // poi lo sceglie il giocatore
                Object current = d.child("name").getValue();
                if (current instanceof String) d.child("search").setValue(searchKey((String) current));
                d.child("photo").setValue(photo);
                return Transaction.success(d);
            }

            @Override
            public void onComplete(@Nullable DatabaseError e, boolean committed, @Nullable DataSnapshot s) {
                if (e != null) Log.w(TAG, "profilo: " + e.getMessage());
            }
        });
    }

    /** Cambia il nome con cui il giocatore compare in classifica e nelle partite. */
    public static void rename(String uid, String name, @Nullable Runnable onDone, @Nullable Runnable onError) {
        Map<String, Object> u = new HashMap<>();
        u.put("name", name);
        u.put("search", searchKey(name));
        users().child(uid).updateChildren(u)
                .addOnSuccessListener(v -> { if (onDone != null) onDone.run(); })
                .addOnFailureListener(e -> { if (onError != null) onError.run(); });
    }

    /** Chiave di ricerca del nome: minuscolo (le regole del database controllano che corrisponda). */
    public static String searchKey(String name) {
        return name.toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Tutti i giocatori iscritti (per la ricerca per nome sul telefono: trova il testo in qualsiasi
     * punto del nome e anche i profili creati con versioni vecchie dell'app). Con molte migliaia
     * di iscritti conviene passare a {@link #searchPlayers}, che usa l'indice del database.
     */
    public static void allPlayers(RankingCallback callback) {
        users().get().addOnSuccessListener(s -> {
            List<Player> list = new ArrayList<>();
            for (DataSnapshot c : s.getChildren()) list.add(new Player(c));
            callback.onRanking(list);
        }).addOnFailureListener(e -> callback.onRanking(null));
    }

    /** Giocatori iscritti il cui nome inizia con {@code prefix} (senza distinguere maiuscole). */
    public static void searchPlayers(String prefix, int limit, RankingCallback callback) {
        String q = searchKey(prefix.trim());
        users().orderByChild("search").startAt(q).endAt(q + "\uf8ff").limitToFirst(limit).get()
                .addOnSuccessListener(s -> {
                    List<Player> list = new ArrayList<>();
                    for (DataSnapshot c : s.getChildren()) list.add(new Player(c));
                    callback.onRanking(list);
                })
                .addOnFailureListener(e -> callback.onRanking(null));
    }

    /** Legge una volta il profilo di un giocatore (null se non esiste o in caso di errore). */
    public static void load(String uid, PlayerCallback callback) {
        users().child(uid).get()
                .addOnSuccessListener(s -> callback.onPlayer(s.exists() ? new Player(s) : null))
                .addOnFailureListener(e -> callback.onPlayer(null));
    }

    /** Ascolta il profilo di un giocatore; restituisce la funzione per smettere di ascoltare. */
    public static Runnable watch(String uid, PlayerCallback callback) {
        DatabaseReference ref = users().child(uid);
        ValueEventListener l = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot s) {
                callback.onPlayer(s.exists() ? new Player(s) : null);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onPlayer(null);
            }
        };
        ref.addValueEventListener(l);
        return () -> ref.removeEventListener(l);
    }

    /** I migliori {@code limit} giocatori, dal primo in giù. Conta solo chi ha giocato. */
    public static void ranking(int limit, RankingCallback callback) {
        Query q = users().orderByChild("elo").limitToLast(limit * 2);
        q.get().addOnSuccessListener(s -> {
            List<Player> list = new ArrayList<>();
            for (DataSnapshot c : s.getChildren()) {
                Player p = new Player(c);
                if (p.games > 0) list.add(0, p); // dal più alto
            }
            while (list.size() > limit) list.remove(list.size() - 1);
            callback.onRanking(list);
        }).addOnFailureListener(e -> callback.onRanking(null));
    }

    // ------------------------------------------------------------ partite

    /**
     * Una partita online valida per la classifica (un round di una partita con codice).
     * {@link #begin} alla prima mossa, {@link #finish} alla fine; entrambe si possono chiamare
     * più volte, contano solo la prima.
     */
    public static final class Game {
        private final String code;
        private final int round;
        private boolean beginRequested, begun, finishRequested;
        private Outcome pendingOutcome;

        public Game(String code, int round) {
            this.code = code;
            this.round = round;
        }

        public boolean matches(String code, int round) {
            return this.code.equals(code) && this.round == round;
        }

        public void begin(@Nullable String opponentUid) {
            if (beginRequested || opponentUid == null) return;
            FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
            if (me == null || me.isAnonymous()) return;
            beginRequested = true;
            load(opponentUid, opp -> start(me.getUid(), opp == null ? START : opp.elo));
        }

        private void start(String uid, int oppElo) {
            users().child(uid).runTransaction(new Transaction.Handler() {
                @NonNull
                @Override
                public Transaction.Result doTransaction(@NonNull MutableData d) {
                    if (d.getValue() == null) return Transaction.success(d); // dati locali assenti: riprova col server
                    MutableData pending = d.child("pending");
                    if (code.equals(pending.child("game").getValue()) && round == intOf(pending.child("round")))
                        return Transaction.abort(); // già contata
                    int elo = intOf(d.child("elo"), START);
                    int loss = delta(elo, oppElo, 0);
                    d.child("elo").setValue(elo + loss);
                    d.child("games").setValue(intOf(d.child("games"), 0) + 1);
                    d.child("losses").setValue(intOf(d.child("losses"), 0) + 1);
                    Map<String, Object> p = new HashMap<>();
                    p.put("game", code);
                    p.put("round", round);
                    pending.setValue(p);
                    return Transaction.success(d);
                }

                @Override
                public void onComplete(@Nullable DatabaseError e, boolean committed, @Nullable DataSnapshot s) {
                    if (e != null) Log.w(TAG, "inizio partita: " + e.getMessage());
                    begun = true;
                    if (pendingOutcome != null) settle(pendingOutcome);
                }
            });
        }

        public void finish(Outcome outcome) {
            if (finishRequested || !beginRequested) return;
            finishRequested = true;
            if (begun) settle(outcome);
            else pendingOutcome = outcome;
        }

        private void settle(Outcome outcome) {
            FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
            if (me == null) return;
            users().child(me.getUid()).runTransaction(new Transaction.Handler() {
                @NonNull
                @Override
                public Transaction.Result doTransaction(@NonNull MutableData d) {
                    if (d.getValue() == null) return Transaction.success(d);
                    MutableData pending = d.child("pending");
                    if (!code.equals(pending.child("game").getValue()) || round != intOf(pending.child("round")))
                        return Transaction.abort();
                    if (outcome != Outcome.LOSS) {
                        int gain = outcome == Outcome.WIN ? K : K / 2;
                        d.child("elo").setValue(intOf(d.child("elo"), START) + gain);
                        d.child("losses").setValue(intOf(d.child("losses"), 0) - 1);
                        String key = outcome == Outcome.WIN ? "wins" : "draws";
                        d.child(key).setValue(intOf(d.child(key), 0) + 1);
                    }
                    pending.setValue(null);
                    return Transaction.success(d);
                }

                @Override
                public void onComplete(@Nullable DatabaseError e, boolean committed, @Nullable DataSnapshot s) {
                    if (e != null) Log.w(TAG, "fine partita: " + e.getMessage());
                }
            });
        }
    }

    static int intOf(MutableData d) {
        Object v = d.getValue();
        return v instanceof Number ? ((Number) v).intValue() : 0;
    }

    static int intOf(MutableData d, int def) {
        Object v = d.getValue();
        return v instanceof Number ? ((Number) v).intValue() : def;
    }
}
