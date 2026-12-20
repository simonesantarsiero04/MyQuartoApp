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
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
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

    /** Mostra gli amici il cui nome contiene il testo cercato. */
    void show() {
        if (!loaded) return;
        String q = b.search.getText() == null ? "" : b.search.getText().toString().trim().toLowerCase(Locale.ROOT);
        b.list.removeAllViews();
        int shown = 0;
        for (Friends.Friend f : all) {
            if (!q.isEmpty() && !f.name.toLowerCase(Locale.ROOT).contains(q)) continue;
            shown++;
            ItemFriendBinding row = ItemFriendBinding.inflate(getLayoutInflater(), b.list, true);
            row.friendInitial.setText(f.name.isEmpty() ? "?" : f.name.substring(0, 1).toUpperCase(Locale.ROOT));
            row.friendName.setText(f.name);
            row.friendElo.setText(getString(R.string.friends_elo, f.elo));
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
        b.status.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
        b.status.setText(all.isEmpty() ? R.string.friends_empty : R.string.friends_no_match);
    }
}
