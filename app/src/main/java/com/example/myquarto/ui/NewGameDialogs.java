package com.example.myquarto.ui;

import android.app.Activity;
import android.view.View;
import android.widget.RadioGroup;

import androidx.appcompat.app.AlertDialog;

import com.example.myquarto.R;
import com.example.myquarto.databinding.DialogAiBinding;
import com.example.myquarto.databinding.DialogOnlineBinding;
import com.example.myquarto.online.OnlineGame;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.Locale;

/** I dialoghi "Nuova partita contro il computer" e "Online" (Crea / Partecipa). */
public final class NewGameDialogs {
    private NewGameDialogs() {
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
        v.levelSlider.addOnChangeListener((s, value, fromUser) -> v.levelName.setText(levelLabel(a, (int) value)));
        check(v.starterGroup, prefs.aiStarter(), R.id.starter_random, R.id.starter_me, R.id.starter_opponent);

        new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.dialog_ai_title)
                .setView(v.getRoot())
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_start, (d, w) -> {
                    int level = (int) v.levelSlider.getValue();
                    int starter = checked(v.starterGroup, R.id.starter_random, R.id.starter_me, R.id.starter_opponent);
                    prefs.setAiChoice(level, starter);
                    a.startActivity(GameActivity.aiIntent(a, level, starter));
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
        Prefs prefs = new Prefs(a);
        DialogOnlineBinding v = DialogOnlineBinding.inflate(a.getLayoutInflater());
        check(v.onlineStarterGroup, prefs.onlineStarter(), R.id.online_starter_random, R.id.online_starter_me, R.id.online_starter_opponent);

        AlertDialog dialog = new MaterialAlertDialogBuilder(a)
                .setView(v.getRoot())
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_create, null)
                .create();

        v.onlineTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean create = tab.getPosition() == 0;
                v.paneCreate.setVisibility(create ? View.VISIBLE : View.GONE);
                v.paneJoin.setVisibility(create ? View.GONE : View.VISIBLE);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(create ? R.string.action_create : R.string.action_join);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn -> {
            if (v.onlineTabs.getSelectedTabPosition() == 0) {
                int starter = checked(v.onlineStarterGroup, R.id.online_starter_random, R.id.online_starter_me, R.id.online_starter_opponent);
                prefs.setOnlineStarter(starter);
                dialog.dismiss();
                a.startActivity(GameActivity.onlineHostIntent(a, starter));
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

    private static void check(RadioGroup g, int value, int idRandom, int idMe, int idOpponent) {
        g.check(value == Prefs.STARTER_ME ? idMe : value == Prefs.STARTER_OPPONENT ? idOpponent : idRandom);
    }

    private static int checked(RadioGroup g, int idRandom, int idMe, int idOpponent) {
        int id = g.getCheckedRadioButtonId();
        if (id == idMe) return Prefs.STARTER_ME;
        if (id == idOpponent) return Prefs.STARTER_OPPONENT;
        return Prefs.STARTER_RANDOM;
    }
}
