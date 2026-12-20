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
import com.example.myquarto.online.OnlineGame;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Pagina del profilo utente: intestazione (avatar, nome, accesso) e sotto un elenco di sezioni.
 * Per aggiungere informazioni in futuro basta una nuova chiamata ad {@link #addSection}.
 * Login, punteggio ELO e classifica mondiale si attivano con l'account online.
 */
public class ProfileActivity extends AppCompatActivity {
    private ActivityProfileBinding b;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationOnClickListener(v -> finish());

        b.profileName.setText(R.string.profile_guest);
        b.profileSubtitle.setText(R.string.profile_guest_desc);
        b.profileLogin.setOnClickListener(v -> onLogin());

        LinearLayout elo = addSection(R.string.profile_elo_title, R.string.profile_elo_text);
        elo.addView(bigValue("—"));
        addSection(R.string.profile_ranking_title, R.string.profile_ranking_text);
    }

    private void onLogin() {
        boolean online = OnlineGame.isAvailable(this);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.profile_login)
                .setIcon(R.drawable.ic_account)
                .setMessage(online ? R.string.profile_login_soon : R.string.online_unavailable_message)
                .setPositiveButton(R.string.action_ok, null)
                .show();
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
