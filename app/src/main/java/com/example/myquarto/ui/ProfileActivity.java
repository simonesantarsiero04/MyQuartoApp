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

    private ActivityProfileBinding b;
    private boolean busy;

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
        showUser(Account.current(this));

        LinearLayout elo = addSection(R.string.profile_elo_title, R.string.profile_elo_text);
        elo.addView(bigValue("—"));
        addSection(R.string.profile_ranking_title, R.string.profile_ranking_text);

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
        if (user == null) {
            b.profileName.setText(R.string.profile_guest);
            b.profileSubtitle.setText(R.string.profile_guest_desc);
            b.profileLogin.setText(R.string.profile_login);
            return;
        }
        String name = Account.displayName(user);
        b.profileName.setText(name != null ? name : getString(R.string.profile_player));
        b.profileSubtitle.setText(user.getEmail() != null ? user.getEmail() : "");
        b.profileLogin.setText(R.string.profile_logout);
        loadPhoto(Account.photo(user));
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
                        .setMessage(getString(R.string.profile_login_error, message == null ? "?" : message))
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
