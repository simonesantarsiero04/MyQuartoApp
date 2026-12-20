package com.example.myquarto.ui;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myquarto.R;
import com.example.myquarto.databinding.ActivityProfileBinding;
import com.example.myquarto.databinding.ItemTutorialSectionBinding;
import com.example.myquarto.online.Account;
import com.example.myquarto.online.OnlineGame;
import com.example.myquarto.online.Rating;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseUser;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.drawable.RoundedBitmapDrawable;
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Pagina del profilo utente: intestazione (avatar, nome, accesso) e sotto un elenco di sezioni.
 * Per aggiungere informazioni in futuro basta una nuova chiamata ad {@link #addSection}.
 * Login, punteggio ELO e classifica mondiale si attivano con l'account online.
 */
public class ProfileActivity extends AppCompatActivity {
    /** Se true, la pagina apre subito la scelta dell'account Google. */
    public static final String EXTRA_SIGN_IN = "sign_in";

    static final int RANKING_SIZE = 50;

    private ActivityProfileBinding b;
    private boolean busy;
    private TextView eloValue, eloStats, rankingStatus;
    private LinearLayout rankingList;
    private Runnable stopWatching;
    private com.google.android.material.button.MaterialButton friendsButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationOnClickListener(v -> finish());

        b.profileLogin.setOnClickListener(v -> {
            if (Account.isSignedIn(this)) confirmSignOut();
            else onLogin();
        });
        LinearLayout elo = addSection(R.string.profile_elo_title, R.string.profile_elo_text);
        eloValue = bigValue("—");
        elo.addView(eloValue);
        eloStats = new TextView(this);
        eloStats.setGravity(Gravity.CENTER);
        eloStats.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        elo.addView(eloStats);

        LinearLayout ranking = addSection(R.string.profile_ranking_title, R.string.profile_ranking_text);
        rankingStatus = new TextView(this);
        rankingStatus.setPadding(0, dp(8), 0, 0);
        rankingStatus.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        ranking.addView(rankingStatus);
        rankingList = new LinearLayout(this);
        rankingList.setOrientation(LinearLayout.VERTICAL);
        ranking.addView(rankingList);

        LinearLayout friends = addSection(R.string.friends_title, R.string.friends_section_text);
        friendsButton = new com.google.android.material.button.MaterialButton(this);
        friendsButton.setText(R.string.friends_open);
        friendsButton.setIconResource(R.drawable.ic_people_outline);
        friendsButton.setOnClickListener(v -> startActivity(new android.content.Intent(this, FriendsActivity.class)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        friends.addView(friendsButton, lp);

        showUser(Account.current(this));

        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_SIGN_IN, false)
                && !Account.isSignedIn(this)) {
            onLogin();
        }
    }

    /** Aggiorna l'intestazione: ospite oppure nome, email e foto dell'account. */
    void showUser(@Nullable FirebaseUser user) {
        b.profileAvatar.setImageResource(R.drawable.ic_account);
        b.profileAvatar.setPadding(dp(14), dp(14), dp(14), dp(14));
        b.profileAvatar.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.brand_primary)));
        if (stopWatching != null) stopWatching.run();
        stopWatching = null;
        b.profileName.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, user == null ? 0 : R.drawable.ic_edit, 0);
        b.profileName.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(0xE0FFFFFF));
        b.profileName.setCompoundDrawablePadding(dp(8));
        b.profileName.setOnClickListener(user == null ? null : v -> editName(user.getUid()));
        b.profileName.setClickable(user != null);
        friendsButton.setEnabled(user != null);
        if (user == null) {
            b.profileName.setText(R.string.profile_guest);
            b.profileSubtitle.setText(R.string.profile_guest_desc);
            b.profileLogin.setText(R.string.profile_login);
            eloValue.setText("—");
            eloStats.setText("");
            eloStats.setVisibility(android.view.View.GONE);
            rankingList.removeAllViews();
            rankingStatus.setText(R.string.profile_ranking_login);
            rankingStatus.setVisibility(android.view.View.VISIBLE);
            return;
        }
        Rating.ensureProfile(user);
        stopWatching = Rating.watch(user.getUid(), this::showRating);
        loadRanking(user.getUid());
        String name = Account.displayName(user);
        b.profileName.setText(name != null ? name : getString(R.string.profile_player));
        b.profileSubtitle.setText(user.getEmail() != null ? user.getEmail() : "");
        b.profileLogin.setText(R.string.profile_logout);
        loadPhoto(Account.photo(user));
    }

    @Override
    protected void onDestroy() {
        if (stopWatching != null) stopWatching.run();
        super.onDestroy();
    }

    private void showRating(@Nullable Rating.Player p) {
        if (p == null || !Account.isSignedIn(this)) return;
        b.profileName.setText(p.name);
        eloValue.setText(String.valueOf(p.elo));
        eloStats.setVisibility(android.view.View.VISIBLE);
        eloStats.setText(p.games == 0 ? getString(R.string.profile_no_games)
                : getString(R.string.profile_stats, p.games, p.wins, p.draws, p.losses));
    }

    /** Dialogo per cambiare il nome con cui si compare in classifica e nelle partite online. */
    private void editName(String uid) {
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        com.google.android.material.textfield.TextInputLayout layout =
                new com.google.android.material.textfield.TextInputLayout(this);
        layout.setHint(getString(R.string.profile_name_hint));
        layout.setCounterEnabled(true);
        layout.setCounterMaxLength(NAME_MAX);
        com.google.android.material.textfield.TextInputEditText input =
                new com.google.android.material.textfield.TextInputEditText(layout.getContext());
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(NAME_MAX)});
        input.setText(b.profileName.getText());
        input.setSelectAllOnFocus(true);
        layout.addView(input);
        box.addView(layout);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.profile_name_title)
                .setView(box)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = cleanName(input.getText() == null ? "" : input.getText().toString());
            if (name.length() < NAME_MIN) {
                layout.setError(getString(R.string.profile_name_short, NAME_MIN));
                return;
            }
            dialog.dismiss();
            Rating.rename(uid, name, null, () -> Toast.makeText(this, R.string.profile_name_error, Toast.LENGTH_SHORT).show());
        }));
        dialog.show();
        input.requestFocus();
    }

    static final int NAME_MIN = 3, NAME_MAX = 20;

    /** Nome pulito: spazi ridotti, niente caratteri di controllo. */
    static String cleanName(String raw) {
        return raw.replaceAll("\\p{Cntrl}", "").trim().replaceAll("\\s+", " ");
    }

    private void loadRanking(String myUid) {
        rankingStatus.setText(R.string.profile_ranking_loading);
        rankingStatus.setVisibility(android.view.View.VISIBLE);
        Rating.ranking(RANKING_SIZE, list -> {
            if (isFinishing() || !Account.isSignedIn(this)) return;
            rankingList.removeAllViews();
            if (list == null) {
                rankingStatus.setText(R.string.profile_ranking_error);
                return;
            }
            rankingStatus.setText(list.isEmpty() ? getString(R.string.profile_ranking_empty) : "");
            rankingStatus.setVisibility(list.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
            for (int i = 0; i < list.size(); i++) rankingList.addView(rankingRow(i + 1, list.get(i), list.get(i).uid.equals(myUid)));
        });
    }

    private android.view.View rankingRow(int position, Rating.Player p, boolean me) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        if (me) row.setBackgroundResource(R.drawable.ranking_me_bg);
        TextView pos = new TextView(this);
        pos.setText(position <= 3 ? new String[]{"🥇", "🥈", "🥉"}[position - 1] : String.valueOf(position));
        pos.setMinWidth(dp(36));
        pos.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        TextView name = new TextView(this);
        name.setText(p.name);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (me) name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        TextView elo = new TextView(this);
        elo.setText(String.valueOf(p.elo));
        elo.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(pos);
        row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(elo);
        return row;
    }

    private void onLogin() {
        if (busy) return;
        if (!OnlineGame.isAvailable(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.online_unavailable_title)
                    .setIcon(R.drawable.ic_account)
                    .setMessage(R.string.online_unavailable_message)
                    .setPositiveButton(R.string.action_ok, null)
                    .show();
            return;
        }
        setBusy(true);
        Account.signInWithGoogle(this, new Account.Callback() {
            @Override
            public void onSignedIn(@NonNull FirebaseUser user) {
                setBusy(false);
                showUser(user);
                InviteCenter.start(ProfileActivity.this);
                Toast.makeText(ProfileActivity.this, getString(R.string.profile_welcome,
                        b.profileName.getText()), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(boolean cancelled, @Nullable String message) {
                setBusy(false);
                if (cancelled) return;
                new MaterialAlertDialogBuilder(ProfileActivity.this)
                        .setTitle(R.string.profile_login_error_title)
                        .setIcon(R.drawable.ic_account)
                        .setMessage(Account.NO_ACCOUNT.equals(message) ? getString(R.string.profile_login_no_account)
                                : getString(R.string.profile_login_error, message == null ? "?" : message))
                        .setPositiveButton(R.string.action_ok, null)
                        .show();
            }
        });
    }

    private void confirmSignOut() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.profile_logout)
                .setMessage(R.string.profile_logout_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.profile_logout, (d, w) -> {
                    InviteCenter.stop();
                    Account.signOut(this);
                    showUser(null);
                })
                .show();
    }

    private void setBusy(boolean value) {
        busy = value;
        b.profileLogin.setEnabled(!value);
    }

    private void loadPhoto(@Nullable Uri uri) {
        if (uri == null) return;
        String url = uri.toString().replace("=s96-c", "=s256-c");
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                try (InputStream in = c.getInputStream()) {
                    bmp = BitmapFactory.decodeStream(in);
                } finally {
                    c.disconnect();
                }
            } catch (Exception ignored) {
            }
            Bitmap result = bmp;
            if (result == null) return;
            runOnUiThread(() -> {
                if (isFinishing() || !Account.isSignedIn(this)) return;
                RoundedBitmapDrawable d = RoundedBitmapDrawableFactory.create(getResources(), result);
                d.setCircular(true);
                b.profileAvatar.setImageTintList(null);
                b.profileAvatar.setPadding(dp(4), dp(4), dp(4), dp(4));
                b.profileAvatar.setImageDrawable(d);
            });
        }, "profile-photo").start();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Aggiunge una scheda al profilo e restituisce il contenitore in cui mettere i suoi contenuti. */
    LinearLayout addSection(int title, int text) {
        ItemTutorialSectionBinding s = ItemTutorialSectionBinding.inflate(getLayoutInflater(), b.content, true);
        s.sectionTitle.setText(title);
        s.sectionText.setText(text);
        return s.sectionBody;
    }

    private TextView bigValue(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, 8, 0, 0);
        return t;
    }
}
