package com.example.myquarto.online;

import androidx.annotation.Nullable;

import com.example.myquarto.game.WinConditions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La lista globale delle partite pubbliche in attesa di un avversario: nodo {@code lobby/<CODICE>}
 * con host, name, elo, conditions, rated, created. Sparisce quando entra l'avversario, quando
 * l'host esce o quando perde la connessione.
 */
public final class Lobby {
    /** Le partite più vecchie di così sono considerate abbandonate. */
    static final long MAX_AGE_MS = 2 * 60 * 60 * 1000L;

    private Lobby() {
    }

    public static final class Entry {
        public final String code, host, name;
        public final int elo;
        public final WinConditions conditions;
        public final boolean rated;
        /** Minuti per giocatore, 0 = senza limite. */
        public final int minutes;
        public final long created;

        Entry(DataSnapshot s) {
            code = s.getKey();
            host = s.child("host").getValue(String.class);
            String n = s.child("name").getValue(String.class);
            name = n == null ? "?" : n;
            elo = Rating.intOf(s.child("elo"), Rating.START);
            conditions = WinConditions.fromMask(Rating.intOf(s.child("conditions"), 0));
            Boolean r = s.child("rated").getValue(Boolean.class);
            rated = r != null && r;
            minutes = Rating.intOf(s.child("minutes"), 0);
            Long c = s.child("created").getValue(Long.class);
            created = c == null ? 0 : c;
        }
    }

    public interface Callback {
        void onLobby(@Nullable List<Entry> games);
    }

    static DatabaseReference lobby() {
        return FirebaseDatabase.getInstance().getReference("lobby");
    }

    static void publish(String code, String uid, OnlineGame.Options options) {
        Rating.load(uid, me -> {
            Map<String, Object> e = new HashMap<>();
            e.put("host", uid);
            e.put("name", me == null ? "?" : me.name);
            e.put("elo", me == null ? Rating.START : me.elo);
            e.put("conditions", options.conditions.toMask());
            e.put("rated", options.rated);
            e.put("minutes", options.minutes);
            e.put("created", ServerValue.TIMESTAMP);
            DatabaseReference ref = lobby().child(code);
            ref.onDisconnect().removeValue();
            ref.setValue(e);
        });
    }

    static void remove(String code) {
        DatabaseReference ref = lobby().child(code);
        ref.onDisconnect().cancel();
        ref.removeValue();
    }

    /** Le partite disponibili, dalla più recente; escluse le proprie e quelle troppo vecchie. */
    public static void list(Callback callback) {
        FirebaseUser me = FirebaseAuth.getInstance().getCurrentUser();
        String myUid = me == null ? "" : me.getUid();
        lobby().orderByChild("created").limitToLast(50).get().addOnSuccessListener(s -> {
            List<Entry> out = new ArrayList<>();
            long now = System.currentTimeMillis();
            for (DataSnapshot c : s.getChildren()) {
                Entry e = new Entry(c);
                if (e.host == null || e.host.equals(myUid) || now - e.created > MAX_AGE_MS) continue;
                out.add(0, e);
            }
            callback.onLobby(out);
        }).addOnFailureListener(e -> callback.onLobby(null));
    }
}
