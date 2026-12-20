package com.example.myquarto.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;

import com.example.myquarto.BuildConfig;
import com.example.myquarto.R;
import com.example.myquarto.databinding.ActivityHomeBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Schermata principale: le tre modalità di gioco, Impostazioni e Come si gioca; nella barra in alto la
 * bandierina per la lingua e il menu con Condividi, Contattaci e Info.
 */
public class HomeActivity extends AppCompatActivity {
    public static final String PROJECT_URL = "https://github.com/simonesantarsiero04/MyQuartoAndroidApp";
    /** Link diretto all'APK dell'ultima versione pubblicata. */
    public static final String DOWNLOAD_URL = PROJECT_URL + "/releases/latest/download/Quarto.apk";
    public static final String CONTACT_EMAIL = "simonesantarsiero04@gmail.com";

    private ActivityHomeBinding b;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityHomeBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());

        b.toolbar.setNavigationOnClickListener(v -> startActivity(new Intent(this, ProfileActivity.class)));
        b.toolbar.inflateMenu(R.menu.menu_home);
        // i tre puntini del menu: bianchi come il titolo, sulla barra blu
        if (b.toolbar.getOverflowIcon() != null) {
            b.toolbar.setOverflowIcon(b.toolbar.getOverflowIcon().mutate());
            b.toolbar.getOverflowIcon().setTint(android.graphics.Color.WHITE);
        }
        updateFlag();
        b.toolbar.setOnMenuItemClickListener(this::onToolbarItem);

        setupCard(b.cardAi.getRoot(), R.drawable.ic_computer, R.string.home_card_computer_title, R.string.home_card_computer_desc,
                v -> NewGameDialogs.showAiDialog(this));
        setupCard(b.cardLocal.getRoot(), R.drawable.ic_people, R.string.home_card_local_title, R.string.home_card_local_desc,
                v -> startActivity(GameActivity.localIntent(this)));
        setupCard(b.cardOnline.getRoot(), R.drawable.ic_online, R.string.home_card_online_title, R.string.home_card_online_desc,
                v -> NewGameDialogs.showOnlineDialog(this));
        b.buttonSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        b.buttonRules.setOnClickListener(v -> startActivity(new Intent(this, TutorialActivity.class)));
        InviteCenter.handleIntent(this, getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        InviteCenter.handleIntent(this, intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // inviti degli amici: si ascoltano finché l'app è aperta (serve l'accesso)
        if (com.example.myquarto.online.Account.isSignedIn(this)) {
            InviteCenter.start(this);
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    && !getSharedPreferences("quarto_settings", MODE_PRIVATE).getBoolean("asked_notifications", false)) {
                getSharedPreferences("quarto_settings", MODE_PRIVATE).edit().putBoolean("asked_notifications", true).apply();
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
            }
        }
    }

    private void setupCard(View card, int icon, int title, int desc, View.OnClickListener click) {
        ((ImageView) card.findViewById(R.id.card_icon)).setImageResource(icon);
        ((TextView) card.findViewById(R.id.card_title)).setText(title);
        ((TextView) card.findViewById(R.id.card_desc)).setText(desc);
        card.setOnClickListener(click);
    }

    private void updateFlag() {
        MenuItem item = b.toolbar.getMenu().findItem(R.id.action_language);
        if (item != null) item.setTitle(LocaleHelper.flag(this));
    }

    private boolean onToolbarItem(MenuItem item) {
        if (item.getItemId() != R.id.action_language) {
            onNavigationItem(item.getItemId());
            return true;
        }
        View anchor = b.toolbar.findViewById(R.id.action_language);
        PopupMenu popup = new PopupMenu(this, anchor != null ? anchor : b.toolbar);
        Menu m = popup.getMenu();
        m.add(0, 1, 0, R.string.language_italian);
        m.add(0, 2, 1, R.string.language_english);
        popup.setOnMenuItemClickListener(i -> {
            String lang = i.getItemId() == 1 ? "it" : "en";
            if (!lang.equals(LocaleHelper.current(this))) LocaleHelper.set(lang);
            return true;
        });
        popup.show();
        return true;
    }

    void onNavigationItem(int id) {
        if (id == R.id.nav_feedback) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.menu_feedback)
                    .setIcon(R.drawable.ic_mail)
                    .setMessage(getString(R.string.feedback_message, CONTACT_EMAIL))
                    .setPositiveButton(R.string.feedback_open, (d, w) -> sendEmail())
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
        } else if (id == R.id.nav_share) {
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text, DOWNLOAD_URL));
            startActivity(Intent.createChooser(send, getString(R.string.share_chooser)));
        } else if (id == R.id.nav_about) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.about_title)
                    .setIcon(R.drawable.ic_about)
                    .setMessage(getString(R.string.about_message, BuildConfig.VERSION_NAME))
                    .setPositiveButton(R.string.action_ok, null)
                    .setNeutralButton(R.string.about_source, (d, w) -> openUrl(PROJECT_URL))
                    .show();
        }
    }

    private void sendEmail() {
        Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + CONTACT_EMAIL))
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name));
        try {
            startActivity(mail);
        } catch (android.content.ActivityNotFoundException ignored) {
        }
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException ignored) {
            // nessun browser: niente da fare
        }
    }
}
