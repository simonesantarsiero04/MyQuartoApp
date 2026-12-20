package com.example.myquarto.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myquarto.R;
import com.example.myquarto.databinding.ActivityFriendsBinding;
import com.example.myquarto.databinding.ItemFriendBinding;
import com.example.myquarto.online.Account;
import com.example.myquarto.online.Friends;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gli amici: si aggiungono a fine partita online; da qui si filtrano per nome e si sfidano
 * (l'amico riceve l'invito nell'app). Tenere premuto un amico per toglierlo.
 */
public class FriendsActivity extends AppCompatActivity {
    private ActivityFriendsBinding b;
    private final List<Friends.Friend> all = new ArrayList<>();
    private boolean loaded;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Risultati della ricerca tra tutti i giocatori, per il testo {@link #playersQuery}. */
    private List<com.example.myquarto.online.Rating.Player> players;
    private String playersQuery = "";
    private final Runnable searchPlayers = this::searchPlayers;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityFriendsBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationOnClickListener(v -> finish());
        b.search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                show();
                handler.removeCallbacks(searchPlayers);
                handler.postDelayed(searchPlayers, 400);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        records.clear();
        if (!Account.isSignedIn(this)) {
            b.status.setText(R.string.profile_ranking_login);
            b.status.setVisibility(View.VISIBLE);
            return;
        }
        if (!loaded) {
            b.status.setText(R.string.profile_ranking_loading);
            b.status.setVisibility(View.VISIBLE);
        }
        Friends.list(friends -> {
            if (isFinishing()) return;
            if (friends == null) {
                b.status.setText(R.string.lobby_error);
                b.status.setVisibility(View.VISIBLE);
                return;
            }
            loaded = true;
            all.clear();
            all.addAll(friends);
            show();
        });
    }

    private String query() {
        return b.search.getText() == null ? "" : b.search.getText().toString().trim().toLowerCase(Locale.ROOT);
    }

    /** Elenco di tutti i giocatori, scaricato una volta alla prima ricerca. */
    private List<com.example.myquarto.online.Rating.Player> everyone;
    private boolean loadingEveryone;

    /** Cerca tra tutti i giocatori iscritti il testo in qualsiasi punto del nome (almeno 2 lettere). */
    void searchPlayers() {
        String q = query();
        if (q.length() < 2 || !Account.isSignedIn(this)) {
            players = null;
            playersQuery = q;
            show();
            return;
        }
        if (everyone == null) {
            if (loadingEveryone) return;
            loadingEveryone = true;
            com.example.myquarto.online.Rating.allPlayers(list -> {
                loadingEveryone = false;
                if (isFinishing()) return;
                if (list == null) {
                    players = new ArrayList<>();
                    playersQuery = query();
                    show();
                    return;
                }
                everyone = list;
                searchPlayers();
            });
            return;
        }
        List<com.example.myquarto.online.Rating.Player> found = new ArrayList<>();
        for (com.example.myquarto.online.Rating.Player p : everyone) {
            if (p.name.toLowerCase(Locale.ROOT).contains(q)) found.add(p);
        }
        java.util.Collections.sort(found, (x, y) -> {
            // prima chi inizia con il testo cercato, poi in ordine alfabetico
            boolean sx = x.name.toLowerCase(Locale.ROOT).startsWith(q), sy = y.name.toLowerCase(Locale.ROOT).startsWith(q);
            return sx != sy ? (sx ? -1 : 1) : x.name.compareToIgnoreCase(y.name);
        });
        while (found.size() > 30) found.remove(found.size() - 1);
        players = found;
        playersQuery = q;
        show();
    }

    /** Amici il cui nome contiene il testo cercato e, sotto, i giocatori iscritti trovati. */
    void show() {
        if (!loaded) return;
        String q = query();
        b.list.removeAllViews();
        java.util.Set<String> friendIds = new java.util.HashSet<>();
        for (Friends.Friend f : all) friendIds.add(f.uid);

        int shown = 0;
        for (Friends.Friend f : all) {
            if (!q.isEmpty() && !f.name.toLowerCase(Locale.ROOT).contains(q)) continue;
            if (shown++ == 0 && !q.isEmpty()) header(R.string.friends_my);
            ItemFriendBinding row = ItemFriendBinding.inflate(getLayoutInflater(), b.list, true);
            fill(row, f.name, f.elo);
            showRecord(row, f.uid);
            row.friendChallenge.setOnClickListener(v -> NewGameDialogs.showOnlineSetup(this, f.uid, f.name));
            row.getRoot().setOnLongClickListener(v -> {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.friends_remove_title, f.name))
                        .setNegativeButton(R.string.action_cancel, null)
                        .setPositiveButton(R.string.friends_remove, (d, w) -> {
                            Friends.remove(f.uid);
                            all.remove(f);
                            show();
                        })
                        .show();
                return true;
            });
        }
        if (q.isEmpty()) {
            b.status.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
            b.status.setText(R.string.friends_empty);
            if (!all.isEmpty()) note(R.string.players_hint);
            return;
        }
        b.status.setVisibility(View.GONE);
        if (shown == 0) note(getString(R.string.friends_no_match));

        // ---- tutti i giocatori iscritti
        header(R.string.players_title);
        if (q.length() < 2) {
            note(R.string.players_hint);
            return;
        }
        if (players == null || !q.equals(playersQuery)) {
            note(R.string.profile_ranking_loading);
            return;
        }
        com.google.firebase.auth.FirebaseUser me = Account.current(this);
        int found = 0;
        for (com.example.myquarto.online.Rating.Player p : players) {
            if (me != null && p.uid.equals(me.getUid())) continue;
            found++;
            ItemFriendBinding row = ItemFriendBinding.inflate(getLayoutInflater(), b.list, true);
            fill(row, p.name, p.elo);
            boolean friend = friendIds.contains(p.uid);
            row.friendChallenge.setText(friend ? R.string.players_is_friend : R.string.players_add);
            row.friendChallenge.setEnabled(!friend);
            row.friendChallenge.setOnClickListener(v -> {
                Friends.add(p.uid, p.name);
                all.add(new Friends.Friend(p.uid, p.name, p.elo));
                java.util.Collections.sort(all, (x, y) -> x.name.compareToIgnoreCase(y.name));
                android.widget.Toast.makeText(this, getString(R.string.players_added, p.name), android.widget.Toast.LENGTH_SHORT).show();
                show();
            });
        }
        if (found == 0) note(getString(R.string.players_none, q));
    }

    /** Scontri diretti già scaricati, per uid dell'amico (si ricaricano a ogni onResume). */
    private final java.util.Map<String, Friends.Record> records = new java.util.HashMap<>();
    private final java.util.Set<String> loadingRecords = new java.util.HashSet<>();

    /** Vittorie, sconfitte e patte contro l'amico: verde, rosso, grigio (nascoste se non avete mai giocato). */
    private void showRecord(ItemFriendBinding row, String uid) {
        Friends.Record r = records.get(uid);
        if (r == null) {
            if (loadingRecords.add(uid)) {
                Friends.record(uid, rec -> {
                    loadingRecords.remove(uid);
                    if (rec == null || isFinishing()) return;
                    records.put(uid, rec);
                    show();
                });
            }
            return;
        }
        row.friendRecord.setVisibility(View.VISIBLE);
        row.friendWins.setText(String.valueOf(r.wins));
        row.friendLosses.setText(String.valueOf(r.losses));
        row.friendDraws.setText(String.valueOf(r.draws));
        row.friendRecord.setContentDescription(getString(R.string.friends_record, r.wins, r.losses, r.draws));
    }

    @androidx.annotation.VisibleForTesting
    void showForTest(List<Friends.Friend> friends, java.util.Map<String, Friends.Record> recs) {
        records.putAll(recs);
        all.clear();
        all.addAll(friends);
        loaded = true;
        b.status.setVisibility(View.GONE);
        show();
    }

    private void fill(ItemFriendBinding row, String name, int elo) {
        row.friendInitial.setText(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT));
        row.friendName.setText(name);
        row.friendElo.setText(getString(R.string.friends_elo, elo));
    }

    private void header(int text) {
        android.widget.TextView t = new android.widget.TextView(this);
        t.setText(text);
        t.setTextAppearance(R.style.TextAppearance_Quarto_SectionTitle);
        int p = Math.round(8 * getResources().getDisplayMetrics().density);
        t.setPadding(p, p * 2, p, 0);
        b.list.addView(t);
    }

    private void note(int text) {
        note(getString(text));
    }

    private void note(String text) {
        android.widget.TextView t = new android.widget.TextView(this);
        t.setText(text);
        t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        int p = Math.round(8 * getResources().getDisplayMetrics().density);
        t.setPadding(p, p, p, p);
        b.list.addView(t);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
