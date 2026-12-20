package com.example.myquarto.online;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.myquarto.game.WinConditions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Amici e inviti a giocare.
 * <pre>
 * friends/&lt;mio uid&gt;/&lt;uid amico&gt;   {name}   la mia lista (la vedo solo io)
 * invites/&lt;uid invitato&gt;/&lt;mio uid&gt;  {code, name, elo, conditions, rated, time}
 * h2h/&lt;uidA_uidB&gt;/&lt;codice&gt;/&lt;round&gt;   uid del vincitore oppure "draw"
 * </pre>
 * {@code h2h} raccoglie i risultati delle partite online tra due giocatori (uid in ordine
 * alfabetico): lo scrive il primo dei due telefoni che vede la fine della partita, una volta sola.
 * L'invito arriva all'amico mentre l'app è aperta (o in sottofondo): Firebase gratuito non
 * permette di inviare vere notifiche push da un telefono all'altro senza un server.
 */
public final class Friends {
    /** Un invito più vecchio di così viene ignorato. */
    static final long INVITE_MAX_AGE_MS = 15 * 60 * 1000L;

    private Friends() {
    }

    public static final class Friend {
        public final String uid;
        public final String name;
        public final int elo;

        public Friend(String uid, String name, int elo) {
            this.uid = uid;
            this.name = name;
            this.elo = elo;
        }
    }

    public static final class Invite {
        public final String fromUid, code, name;
        public final int elo;
        public final WinConditions conditions;
        public final boolean rated;
        /** Minuti per giocatore, 0 = senza limite. */
        public final int minutes;
        public final long time;

        Invite(DataSnapshot s) {
            fromUid = s.getKey();
            code = s.child("code").getValue(String.class);
            String n = s.child("name").getValue(String.class);
            name = n == null ? "?" : n;
            elo = Rating.intOf(s.child("elo"), Rating.START);
            conditions = WinConditions.fromMask(Rating.intOf(s.child("conditions"), 0));
            Boolean r = s.child("rated").getValue(Boolean.class);
            rated = r != null && r;
            minutes = Rating.intOf(s.child("minutes"), 0);
            Long t = s.child("time").getValue(Long.class);
            time = t == null ? 0 : t;
        }
    }

    public interface ListCallback {
        void onFriends(@Nullable List<Friend> friends);
    }

    public interface BoolCallback {
        void onResult(boolean value);
    }

    public interface InviteListener {
        void onInvite(Invite invite);

        void onInviteGone(String fromUid);
    }

    @Nullable
    static String myUid() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return u == null || u.isAnonymous() ? null : u.getUid();
    }

    static DatabaseReference root() {
        return FirebaseDatabase.getInstance().getReference();
    }

    // ------------------------------------------------------------ scontri diretti

    public static final String DRAW = "draw";

    /** Vittorie, sconfitte e patte mie contro un altro giocatore. */
    public static final class Record {
        public int wins, losses, draws;

        public int total() {
            return wins + losses + draws;
        }
    }

    public interface RecordCallback {
        void onRecord(@Nullable Record record);
    }

    /** Chiave della coppia: i due uid in ordine alfabetico, uniti da "_". */
    static String pairKey(String a, String b) {
        return a.compareTo(b) < 0 ? a + "_" + b : b + "_" + a;
    }

    /** Registra il risultato di una partita online (vincitore: uid oppure {@link #DRAW}). */
    public interface ErrorCallback {
        void onError(String message);
    }

    public static void recordResult(String code, int round, String opponentUid, String winner, ErrorCallback onError) {
        String me = myUid();
        if (me == null || opponentUid == null || opponentUid.equals(me)) {
            onError.onError(me == null ? "login" : "opponent");
            return;
        }
        DatabaseReference ref = root().child("h2h").child(pairKey(me, opponentUid)).child(code).child(String.valueOf(round));
        // se l'altro telefono l'ha già scritto la regola rifiuta la seconda scrittura: si controlla che ci sia
        ref.setValue(winner, (error, r) -> {
            if (error == null) return;
            ref.get().addOnCompleteListener(t -> {
                if (t.isSuccessful() && t.getResult() != null && t.getResult().exists()) return;
                onError.onError(error.getMessage());
            });
        });
    }

    /** Conta le partite giocate contro {@code otherUid}, dal mio punto di vista. */
    public static void record(String otherUid, RecordCallback callback) {
        String me = myUid();
        if (me == null) {
            callback.onRecord(null);
            return;
        }
        root().child("h2h").child(pairKey(me, otherUid)).get().addOnCompleteListener(t -> {
            if (!t.isSuccessful() || t.getResult() == null) {
                callback.onRecord(null);
                return;
            }
            Record r = new Record();
            for (DataSnapshot game : t.getResult().getChildren()) {
                for (DataSnapshot round : game.getChildren()) {
                    String w = round.getValue(String.class);
                    if (w == null) continue;
                    if (w.equals(DRAW)) r.draws++;
                    else if (w.equals(me)) r.wins++;
                    else r.losses++;
                }
            }
            callback.onRecord(r);
        });
    }

    // ------------------------------------------------------------ lista amici

    public static void add(String uid, String name) {
        String me = myUid();
        if (me == null || uid.equals(me)) return;
        Map<String, Object> v = new HashMap<>();
        v.put("name", name.length() > 40 ? name.substring(0, 40) : name);
        root().child("friends").child(me).child(uid).setValue(v);
    }

    public static void remove(String uid) {
        String me = myUid();
        if (me != null) root().child("friends").child(me).child(uid).removeValue();
    }

    public static void isFriend(String uid, BoolCallback callback) {
        String me = myUid();
        if (me == null) {
            callback.onResult(false);
            return;
        }
        root().child("friends").child(me).child(uid).get()
                .addOnSuccessListener(s -> callback.onResult(s.exists()))
                .addOnFailureListener(e -> callback.onResult(false));
    }

    /** Gli amici in ordine alfabetico, con nome e punteggio aggiornati dal loro profilo. */
    public static void list(ListCallback callback) {
        String me = myUid();
        if (me == null) {
            callback.onFriends(null);
            return;
        }
        root().child("friends").child(me).get().addOnSuccessListener(s -> {
            List<Friend> out = Collections.synchronizedList(new ArrayList<>());
            int n = (int) s.getChildrenCount();
            if (n == 0) {
                callback.onFriends(new ArrayList<>());
                return;
            }
            AtomicInteger left = new AtomicInteger(n);
            for (DataSnapshot c : s.getChildren()) {
                String uid = c.getKey();
                String saved = c.child("name").getValue(String.class);
                Rating.load(uid, p -> {
                    out.add(new Friend(uid, p != null ? p.name : (saved == null ? "?" : saved),
                            p != null ? p.elo : Rating.START));
                    if (left.decrementAndGet() == 0) {
                        List<Friend> sorted = new ArrayList<>(out);
                        Collections.sort(sorted, (a, b) -> a.name.compareToIgnoreCase(b.name));
                        callback.onFriends(sorted);
                    }
                });
            }
        }).addOnFailureListener(e -> callback.onFriends(null));
    }

    // ------------------------------------------------------------ inviti

    static void invite(String toUid, String code, OnlineGame.Options options) {
        String me = myUid();
        if (me == null) return;
        Rating.load(me, p -> {
            Map<String, Object> v = new HashMap<>();
            v.put("code", code);
            v.put("name", p == null ? "?" : p.name);
            v.put("elo", p == null ? Rating.START : p.elo);
            v.put("conditions", options.conditions.toMask());
            v.put("rated", options.rated);
            v.put("minutes", options.minutes);
            v.put("time", ServerValue.TIMESTAMP);
            DatabaseReference ref = root().child("invites").child(toUid).child(me);
            ref.onDisconnect().removeValue();
            ref.setValue(v);
        });
    }

    static void cancelInvite(String toUid) {
        String me = myUid();
        if (me == null) return;
        DatabaseReference ref = root().child("invites").child(toUid).child(me);
        ref.onDisconnect().cancel();
        ref.removeValue();
    }

    /** Rifiuta (o consuma) un invito ricevuto. */
    public static void dismiss(String fromUid) {
        String me = myUid();
        if (me != null) root().child("invites").child(me).child(fromUid).removeValue();
    }

    /** Ascolta gli inviti in arrivo; restituisce la funzione per smettere di ascoltare. */
    @Nullable
    public static Runnable watchInvites(InviteListener listener) {
        String me = myUid();
        if (me == null) return null;
        DatabaseReference ref = root().child("invites").child(me);
        ChildEventListener l = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot s, @Nullable String prev) {
                Invite i = new Invite(s);
                if (i.code == null) return;
                if (System.currentTimeMillis() - i.time > INVITE_MAX_AGE_MS) {
                    s.getRef().removeValue();
                    return;
                }
                listener.onInvite(i);
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot s, @Nullable String prev) {
                onChildAdded(s, prev);
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot s) {
                listener.onInviteGone(s.getKey());
            }

            @Override
            public void onChildMoved(@NonNull DataSnapshot s, @Nullable String prev) {
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        ref.addChildEventListener(l);
        return () -> ref.removeEventListener(l);
    }
}
