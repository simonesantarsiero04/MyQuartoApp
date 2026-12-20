package com.example.myquarto.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.view.GravityCompat;

import com.example.myquarto.BuildConfig;
import com.example.myquarto.R;
import com.example.myquarto.databinding.ActivityHomeBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Schermata principale: menu laterale (come in UltimateTTT) con Nuova partita → Computer / Locale /
 * Online e Altro → Impostazioni, Tutorial, Contattaci, Condividi, Info; bandierina per la lingua.
 */
public class HomeActivity extends AppCompatActivity {
    public static final String PROJECT_URL = "https://github.com/simonesantarsiero04/MyQuartoAndroidApp";

    private ActivityHomeBinding b;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityHomeBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());

        b.toolbar.setNavigationOnClickListener(v -> b.drawerLayout.openDrawer(GravityCompat.START));
        b.toolbar.inflateMenu(R.menu.menu_home);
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

        b.navView.setNavigationItemSelectedListener(item -> {
            b.drawerLayout.closeDrawer(GravityCompat.START);
            onNavigationItem(item.getItemId());
            return true;
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (b.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    b.drawerLayout.closeDrawer(GravityCompat.START);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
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
        if (item.getItemId() != R.id.action_language) return false;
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
        if (id == R.id.nav_start_ai) {
            NewGameDialogs.showAiDialog(this);
        } else if (id == R.id.nav_start_local) {
            startActivity(GameActivity.localIntent(this));
        } else if (id == R.id.nav_start_online) {
            NewGameDialogs.showOnlineDialog(this);
        } else if (id == R.id.nav_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
        } else if (id == R.id.nav_tutorial) {
            startActivity(new Intent(this, TutorialActivity.class));
        } else if (id == R.id.nav_feedback) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.menu_feedback)
                    .setIcon(R.drawable.ic_mail)
                    .setMessage(R.string.feedback_message)
                    .setPositiveButton(R.string.feedback_open, (d, w) -> openUrl(PROJECT_URL + "/issues"))
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
        } else if (id == R.id.nav_share) {
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text, PROJECT_URL));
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

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException ignored) {
            // nessun browser: niente da fare
        }
    }
}
