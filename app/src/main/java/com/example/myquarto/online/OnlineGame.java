package com.example.myquarto.online;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.myquarto.game.Move;
import com.example.myquarto.game.WinConditions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Partita online tra due telefoni tramite Firebase Realtime Database.
 *
 * <p>Struttura del nodo {@code games/<CODICE>}:</p>
 * <pre>
 * host, guest      uid anonimi dei due giocatori (host = giocatore 1, ospite = giocatore 2)
 * conditions       bitmask delle condizioni di vittoria (scelte dall'host)
 * starter          chi inizia il round corrente (1 o 2)
 * round            numero del round (cambia a ogni rivincita)
 * moves/{i}        mosse codificate (vedi {@link Move#encode()}), indice 0,1,2…
 * presence/{p}     true se il giocatore p è connesso (false alla disconnessione)
 * rematch/{p}      true se il giocatore p chiede la rivincita
 * left             giocatore che ha lasciato definitivamente la partita
 * created          timestamp del server
 * </pre>
 * Ogni giocatore scrive solo le proprie mosse e solo nel proprio turno, quindi non ci sono
 * conflitti: entrambi i telefoni ricostruiscono la partita rigiocando la lista delle mosse.
 */
public final class OnlineGame {
    private static final String TAG = "OnlineGame";
    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final int CODE_LENGTH = 6;

    public enum Error { NOT_FOUND, FULL, GENERIC }

    public interface Listener {
        /** L'host ha creato la partita: mostrare il codice all'utente. */
        void onCreated(String code);

        /** Entrambi i giocatori sono presenti e inizia un (nuovo) round. */
        void onRoundStarted(int myPlayer, int starter, WinConditions conditions, int round);

        /** La lista completa delle mosse del round corrente è cambiata. */
        void onMoves(List<Move> moves);

        void onOpponentPresence(boolean online);

        void onOpponentLeft();

        void onRematch(boolean mine, boolean opponent);

        void onError(Error error, @Nullable String detail);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final boolean isHost;
    private String code;
    private DatabaseReference ref;
    private ValueEventListener valueListener;
    private int myPlayer;
    private int lastRound = -1;
    private int lastMoveCount = -1;
    private Boolean lastPresence;
    private boolean leftNotified;
    private boolean closed;
    private String hostUid, guestUid;
    @Nullable
    private Options options;
    private boolean rated;
    private int minutes;
    private boolean lobbyRemoved;

    private OnlineGame(Listener listener, boolean isHost) {
        this.listener = listener;
        this.isHost = isHost;
        this.myPlayer = isHost ? 1 : 2;
    }

    // ------------------------------------------------------------ disponibilità

    /** true se l'app è stata compilata con una configurazione Firebase (google-services.json). */
    public static boolean isAvailable(Context context) {
        try {
            if (!FirebaseApp.getApps(context).isEmpty()) return true;
            return FirebaseApp.initializeApp(context) != null;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isValidCode(String code) {
        if (code == null || code.length() != CODE_LENGTH) return false;
        for (int i = 0; i < code.length(); i++) if (ALPHABET.indexOf(code.charAt(i)) < 0) return false;
        return true;
    }

    public static String randomCode(java.util.Random r) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) sb.append(ALPHABET.charAt(r.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    private static DatabaseReference games() {
        return FirebaseDatabase.getInstance().getReference("games");
    }

    // ------------------------------------------------------------ creazione / ingresso

    /** Opzioni di una nuova partita online. */
    public static final class Options {
        public final WinConditions conditions;
        /** Classificata: conta per il punteggio ELO. Altrimenti amichevole. */
        public final boolean rated;
        /** Pubblica: compare nella lista delle partite disponibili. Altrimenti solo con il codice. */
        public final boolean isPublic;
        /** Amico da invitare (uid), oppure null. */
        @Nullable
        public final String inviteUid;
        /** Minuti a disposizione di ciascun giocatore; 0 = senza limite. */
        public final int minutes;

        public Options(WinConditions conditions, boolean rated, boolean isPublic, @Nullable String inviteUid, int minutes) {
            this.conditions = conditions;
            this.rated = rated;
            this.isPublic = isPublic;
            this.inviteUid = inviteUid;
            this.minutes = minutes;
        }
    }

    /** Crea una partita; chi inizia è sorteggiato. */
    public static OnlineGame host(Context context, Options options, Listener listener) {
        OnlineGame g = new OnlineGame(listener, true);
        g.options = options;
        g.rated = options.rated;
        int starter = new SecureRandom().nextBoolean() ? 1 : 2;
        g.withUser(uid -> g.createWithFreshCode(uid, starter, options.conditions, 0));
        return g;
    }

    public static OnlineGame join(Context context, String code, Listener listener) {
        OnlineGame g = new OnlineGame(listener, false);
        g.code = code;
        g.withUser(g::joinAs);
        return g;
    }

    private interface UidAction {
        void run(String uid);
    }

    private void withUser(UidAction action) {
        try {
            // L'online richiede l'accesso con un account (vedi Account): niente accesso anonimo.
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user != null && !user.isAnonymous()) action.run(user.getUid());
            else fail(Error.GENERIC, "login");
        } catch (Exception e) {
            fail(Error.GENERIC, e.getMessage());
        }
    }

    private void createWithFreshCode(String uid, int starter, WinConditions conditions, int attempt) {
        if (closed) return;
        if (attempt > 5) {
            fail(Error.GENERIC, "code");
            return;
        }
        String candidate = randomCode(new SecureRandom());
        DatabaseReference node;
        try {
            node = games().child(candidate);
        } catch (Exception e) {
            fail(Error.GENERIC, e.getMessage());
            return;
        }
        node.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData current) {
                if (current.getValue() != null) return Transaction.abort();
                Map<String, Object> game = new HashMap<>();
                game.put("host", uid);
                game.put("conditions", conditions.toMask());
                game.put("starter", starter);
                game.put("round", 0);
                game.put("rated", options != null && options.rated);
                game.put("public", options != null && options.isPublic);
                game.put("minutes", options == null ? 0 : options.minutes);
                game.put("created", ServerValue.TIMESTAMP);
                current.setValue(game);
                return Transaction.success(current);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot snapshot) {
                if (error != null) {
                    fail(Error.GENERIC, error.getMessage());
                } else if (!committed) {
                    createWithFreshCode(uid, starter, conditions, attempt + 1);
                } else {
                    code = candidate;
                    ref = node;
                    main.post(() -> {
                        if (!closed) listener.onCreated(candidate);
                    });
                    attach();
                    if (options != null && options.isPublic) Lobby.publish(candidate, uid, options);
                    if (options != null && options.inviteUid != null) Friends.invite(options.inviteUid, candidate, options);
                }
            }
        });
    }

    private void joinAs(String uid) {
        if (closed) return;
        DatabaseReference node;
        try {
            node = games().child(code);
        } catch (Exception e) {
            fail(Error.GENERIC, e.getMessage());
            return;
        }
        node.get().addOnSuccessListener(snap -> {
            if (!snap.exists() || snap.child("host").getValue() == null) {
                fail(Error.NOT_FOUND, code);
                return;
            }
            if (snap.child("left").getValue() != null) {
                fail(Error.NOT_FOUND, code);
                return;
            }
            if (uid.equals(snap.child("host").getValue(String.class))) {
                // stesso dispositivo che rientra nella propria partita
                myPlayer = 1;
                ref = node;
                attach();
                return;
            }
            node.child("guest").runTransaction(new Transaction.Handler() {
                @NonNull
                @Override
                public Transaction.Result doTransaction(@NonNull MutableData current) {
                    Object v = current.getValue();
                    if (v == null || uid.equals(v)) {
                        current.setValue(uid);
                        return Transaction.success(current);
                    }
                    return Transaction.abort();
                }

                @Override
                public void onComplete(@Nullable DatabaseError error, boolean committed, @Nullable DataSnapshot s) {
                    if (error != null) fail(Error.GENERIC, error.getMessage());
                    else if (!committed) fail(Error.FULL, code);
                    else {
                        ref = node;
                        attach();
                    }
                }
            });
        }).addOnFailureListener(e -> fail(Error.GENERIC, e.getMessage()));
    }

    // ------------------------------------------------------------ sincronizzazione

    private void attach() {
        if (closed || ref == null) return;
        DatabaseReference presence = ref.child("presence").child(String.valueOf(myPlayer));
        presence.onDisconnect().setValue(false);
        presence.setValue(true);

        valueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                if (!closed) onSnapshot(snap);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                fail(Error.GENERIC, error.getMessage());
            }
        };
        ref.addValueEventListener(valueListener);
    }

    private void onSnapshot(DataSnapshot snap) {
        if (!snap.exists()) {
            if (!leftNotified) {
                leftNotified = true;
                listener.onOpponentLeft();
            }
            return;
        }
        int opponent = myPlayer == 1 ? 2 : 1;

        Long left = snap.child("left").getValue(Long.class);
        if (left != null && left.intValue() == opponent && !leftNotified) {
            leftNotified = true;
            listener.onOpponentLeft();
        }

        hostUid = snap.child("host").getValue(String.class);
        guestUid = snap.child("guest").getValue(String.class);
        Boolean r = snap.child("rated").getValue(Boolean.class);
        rated = r != null && r;
        Long min = snap.child("minutes").getValue(Long.class);
        minutes = min == null ? 0 : min.intValue();
        boolean bothPresent = hostUid != null && guestUid != null;
        if (!bothPresent) return;
        if (isHost && !lobbyRemoved) {
            // l'avversario è arrivato: la partita sparisce dalla lista e l'invito non serve più
            lobbyRemoved = true;
            removeLobbyAndInvite();
        }

        Boolean opp = snap.child("presence").child(String.valueOf(opponent)).getValue(Boolean.class);
        boolean oppOnline = opp != null && opp;
        if (lastPresence == null || lastPresence != oppOnline) {
            lastPresence = oppOnline;
            listener.onOpponentPresence(oppOnline);
        }

        Long roundL = snap.child("round").getValue(Long.class);
        int round = roundL == null ? 0 : roundL.intValue();
        if (round != lastRound) {
            lastRound = round;
            lastMoveCount = -1;
            Long starter = snap.child("starter").getValue(Long.class);
            Long cond = snap.child("conditions").getValue(Long.class);
            listener.onRoundStarted(myPlayer, starter == null ? 1 : starter.intValue(),
                    WinConditions.fromMask(cond == null ? WinConditions.DEFAULT.toMask() : cond.intValue()), round);
        }

        TreeMap<Integer, String> ordered = new TreeMap<>();
        for (DataSnapshot m : snap.child("moves").getChildren()) {
            try {
                ordered.put(Integer.parseInt(m.getKey()), m.getValue(String.class));
            } catch (Exception e) {
                Log.w(TAG, "mossa ignorata: " + m);
            }
        }
        List<Move> moves = new ArrayList<>();
        int expected = 0;
        for (Map.Entry<Integer, String> e : ordered.entrySet()) {
            if (e.getKey() != expected++ || e.getValue() == null) break; // buco: aspetta il resto
            try {
                moves.add(Move.decode(e.getValue()));
            } catch (Exception ex) {
                break;
            }
        }
        if (moves.size() != lastMoveCount) {
            lastMoveCount = moves.size();
            listener.onMoves(moves);
        }

        Boolean mine = snap.child("rematch").child(String.valueOf(myPlayer)).getValue(Boolean.class);
        Boolean theirs = snap.child("rematch").child(String.valueOf(opponent)).getValue(Boolean.class);
        boolean m = mine != null && mine, t = theirs != null && theirs;
        listener.onRematch(m, t);
        if (isHost && m && t) startNextRound(snap);
    }

    private void startNextRound(DataSnapshot snap) {
        Long starter = snap.child("starter").getValue(Long.class);
        Long round = snap.child("round").getValue(Long.class);
        Map<String, Object> update = new HashMap<>();
        update.put("moves", null);
        update.put("rematch", null);
        update.put("starter", (starter != null && starter == 1) ? 2 : 1); // si alterna chi inizia
        update.put("round", (round == null ? 0 : round) + 1);
        ref.updateChildren(update);
    }

    // ------------------------------------------------------------ azioni

    /** Pubblica la mossa con indice {@code index} (= numero di mosse già giocate nel round). */
    public void sendMove(int index, Move move) {
        if (ref == null || closed) return;
        ref.child("moves").child(String.valueOf(index)).setValue(move.encode())
                .addOnFailureListener(e -> fail(Error.GENERIC, e.getMessage()));
    }

    public void requestRematch() {
        if (ref == null || closed) return;
        ref.child("rematch").child(String.valueOf(myPlayer)).setValue(true);
    }

    /** Lascia la partita definitivamente. */
    public void leave() {
        if (closed) return;
        closed = true;
        main.removeCallbacksAndMessages(null);
        if (ref == null) return;
        if (valueListener != null) ref.removeEventListener(valueListener);
        DatabaseReference presence = ref.child("presence").child(String.valueOf(myPlayer));
        presence.onDisconnect().cancel();
        presence.setValue(false);
        ref.child("left").setValue(myPlayer);
        if (isHost && !lobbyRemoved) {
            lobbyRemoved = true;
            removeLobbyAndInvite();
        }
    }

    private void removeLobbyAndInvite() {
        if (code == null || options == null) return;
        if (options.isPublic) Lobby.remove(code);
        if (options.inviteUid != null) Friends.cancelInvite(options.inviteUid);
    }

    /** Minuti a disposizione di ciascun giocatore (0 = senza limite). */
    public int getMinutes() {
        return minutes;
    }

    /** true se la partita è classificata (conta per il punteggio ELO). */
    public boolean isRated() {
        return rated;
    }

    public String getCode() {
        return code;
    }

    /** uid dell'avversario (null finché non è entrato). */
    @Nullable
    public String getOpponentUid() {
        return myPlayer == 1 ? guestUid : hostUid;
    }

    public int getRound() {
        return lastRound;
    }

    public int getMyPlayer() {
        return myPlayer;
    }

    public boolean isHost() {
        return isHost;
    }

    private void fail(Error error, @Nullable String detail) {
        Log.w(TAG, "errore online: " + error + " " + detail);
        main.post(() -> {
            if (!closed) listener.onError(error, detail);
        });
    }
}
