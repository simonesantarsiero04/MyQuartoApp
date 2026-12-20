package com.example.myquarto.ui;

import android.app.Activity;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.myquarto.R;
import com.example.myquarto.databinding.DialogAiBinding;
import com.example.myquarto.databinding.DialogOnlineBinding;
import com.example.myquarto.databinding.ItemLobbyGameBinding;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.online.Lobby;
import com.example.myquarto.online.OnlineGame;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.Locale;

/** I dialoghi "Nuova partita contro il computer" e "Online" (Crea / Partecipa). */
public final class NewGameDialogs {
    private NewGameDialogs() {
    }

    /** Minuti per giocatore proposti per le partite online (0 = senza limite). */
    static final int[] TIME_OPTIONS = {1, 3, 5, 10, 15, 30, 0};
    public static final int DEFAULT_MINUTES = 5;

    public static String timeLabel(android.content.Context c, int minutes) {
        return minutes <= 0 ? c.getString(R.string.time_unlimited) : c.getString(R.string.time_minutes, minutes);
    }

    public static String levelLabel(Activity a, int level) {
        String[] names = a.getResources().getStringArray(R.array.ai_level_names);
        return a.getString(R.string.ai_level_format, level + 1, names[level]);
    }

    public static void showAiDialog(Activity a) {
        Prefs prefs = new Prefs(a);
        DialogAiBinding v = DialogAiBinding.inflate(a.getLayoutInflater());
        v.levelSlider.setValue(prefs.aiLevel());
        v.levelName.setText(levelLabel(a, prefs.aiLevel()));
        v.levelElo.setText(a.getString(R.string.ai_level_elo, AiRatings.elo(prefs.aiLevel())));
        v.levelSlider.addOnChangeListener((s, value, fromUser) -> {
            v.levelName.setText(levelLabel(a, (int) value));
            v.levelElo.setText(a.getString(R.string.ai_level_elo, AiRatings.elo((int) value)));
        });

        new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.dialog_ai_title)
                .setView(v.getRoot())
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_start, (d, w) -> {
                    int level = (int) v.levelSlider.getValue();
                    prefs.setAiChoice(level, Prefs.STARTER_RANDOM);
                    a.startActivity(GameActivity.aiIntent(a, level, Prefs.STARTER_RANDOM));
                })
                .show();
    }

    public static void showOnlineDialog(Activity a) {
        if (!OnlineGame.isAvailable(a)) {
            new MaterialAlertDialogBuilder(a)
                    .setTitle(R.string.online_unavailable_title)
                    .setIcon(R.drawable.ic_online)
                    .setMessage(R.string.online_unavailable_message)
                    .setPositiveButton(R.string.action_ok, null)
                    .show();
            return;
        }
        if (!com.example.myquarto.online.Account.isSignedIn(a)) {
            new MaterialAlertDialogBuilder(a)
                    .setTitle(R.string.online_login_title)
                    .setIcon(R.drawable.ic_account)
                    .setMessage(R.string.online_login_message)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.profile_login,
                            (d, w) -> a.startActivity(new android.content.Intent(a, ProfileActivity.class)
                                    .putExtra(ProfileActivity.EXTRA_SIGN_IN, true)))
                    .show();
            return;
        }
        showOnlineSetup(a, null, null);
    }

    /**
     * Finestra "Gioca online": crea una partita (condizioni, classificata o amichevole, pubblica)
     * oppure unisciti a una della lista globale o con un codice. Con {@code friendUid} serve per
     * sfidare un amico: solo la scheda "Crea", e la partita è privata con invito.
     */
    public static void showOnlineSetup(Activity a, @Nullable String friendUid, @Nullable String friendName) {
        Prefs prefs = new Prefs(a);
        boolean challenge = friendUid != null;
        DialogOnlineBinding v = DialogOnlineBinding.inflate(a.getLayoutInflater());
        ConditionsPicker picker = new ConditionsPicker(v.conditionsBox, prefs.onlineConditions());
        v.modeGroup.check(prefs.onlineRated() ? R.id.mode_rated : R.id.mode_friendly);
        Runnable hints = () -> {
            boolean rated = v.modeGroup.getCheckedButtonId() == R.id.mode_rated;
            v.modeHint.setText(rated ? R.string.online_mode_rated_hint : R.string.online_mode_friendly_hint);
            v.publicHint.setText(v.publicSwitch.isChecked() ? R.string.online_public_hint : R.string.online_private_hint);
        };
        v.modeGroup.addOnButtonCheckedListener((g, id, checked) -> hints.run());
        // tempo per giocatore
        String[] timeLabels = new String[TIME_OPTIONS.length];
        for (int i = 0; i < TIME_OPTIONS.length; i++) timeLabels[i] = timeLabel(a, TIME_OPTIONS[i]);
        v.time.setSimpleItems(timeLabels);
        int[] minutes = {prefs.onlineMinutes()};
        v.time.setText(timeLabel(a, minutes[0]), false);
        v.time.setOnItemClickListener((p, view, pos, id) -> minutes[0] = TIME_OPTIONS[pos]);
        v.publicSwitch.setChecked(prefs.onlinePublic());
        v.publicSwitch.setOnCheckedChangeListener((sw, c) -> hints.run());
        hints.run();
        if (challenge) {
            v.onlineTabs.setVisibility(View.GONE);
            v.publicSwitch.setVisibility(View.GONE);
            v.publicHint.setVisibility(View.GONE);
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(a)
                .setView(v.getRoot())
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(challenge ? R.string.friends_challenge : R.string.action_create, null);
        if (challenge) builder.setTitle(a.getString(R.string.friends_challenge_title, friendName));
        AlertDialog dialog = builder.create();

        v.lobbyRefresh.setOnClickListener(btn -> loadLobby(a, v, dialog));
        v.onlineTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean create = tab.getPosition() == 0;
                v.paneCreate.setVisibility(create ? View.VISIBLE : View.GONE);
                v.paneJoin.setVisibility(create ? View.GONE : View.VISIBLE);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(create ? R.string.action_create : R.string.action_join);
                if (!create) loadLobby(a, v, dialog);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn -> {
            if (v.onlineTabs.getSelectedTabPosition() == 0 || challenge) {
                WinConditions conditions = picker.getConditions();
                boolean rated = v.modeGroup.getCheckedButtonId() == R.id.mode_rated;
                boolean isPublic = !challenge && v.publicSwitch.isChecked();
                prefs.setOnlineChoice(conditions, rated, challenge ? prefs.onlinePublic() : isPublic, minutes[0]);
                dialog.dismiss();
                a.startActivity(GameActivity.onlineHostIntent(a, new OnlineGame.Options(conditions, rated, isPublic, friendUid, minutes[0])));
            } else {
                String code = v.onlineCode.getText() == null ? "" : v.onlineCode.getText().toString().trim().toUpperCase(Locale.ROOT);
                if (!OnlineGame.isValidCode(code)) {
                    v.onlineCodeLayout.setError(a.getString(R.string.dialog_online_join_hint));
                    return;
                }
                dialog.dismiss();
                a.startActivity(GameActivity.onlineJoinIntent(a, code));
            }
        }));
        dialog.show();
    }

    /** Carica la lista globale delle partite disponibili nella scheda "Unisciti". */
    static void loadLobby(Activity a, DialogOnlineBinding v, AlertDialog dialog) {
        v.lobbyStatus.setVisibility(View.VISIBLE);
        v.lobbyStatus.setText(R.string.profile_ranking_loading);
        v.lobbyList.removeAllViews();
        Lobby.list(games -> {
            if (a.isFinishing() || !dialog.isShowing()) return;
            v.lobbyList.removeAllViews();
            if (games == null) {
                v.lobbyStatus.setText(R.string.lobby_error);
                return;
            }
            v.lobbyStatus.setText(games.isEmpty() ? R.string.lobby_empty : R.string.lobby_hint);
            int max = Math.round(260 * a.getResources().getDisplayMetrics().density);
            for (Lobby.Entry e : games) {
                ItemLobbyGameBinding row = ItemLobbyGameBinding.inflate(a.getLayoutInflater(), v.lobbyList, true);
                row.lobbyName.setText(a.getString(R.string.player_with_elo, e.name, e.elo));
                row.lobbyRules.setText(timeLabel(a, e.minutes) + " · " + ConditionsPicker.shortName(a, e.conditions)
                        + "\n" + ConditionsPicker.summary(a, e.conditions));
                row.lobbyMode.setText(e.rated ? R.string.online_mode_rated : R.string.online_mode_friendly);
                row.getRoot().setOnClickListener(x -> {
                    dialog.dismiss();
                    a.startActivity(GameActivity.onlineJoinIntent(a, e.code));
                });
            }
            v.lobbyScroll.post(() -> {
                android.view.ViewGroup.LayoutParams lp = v.lobbyScroll.getLayoutParams();
                lp.height = v.lobbyList.getHeight() > max ? max : android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
                v.lobbyScroll.setLayoutParams(lp);
            });
        });
    }

}
