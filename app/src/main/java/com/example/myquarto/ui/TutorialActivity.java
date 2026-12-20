package com.example.myquarto.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.myquarto.R;
import com.example.myquarto.databinding.ActivityTutorialBinding;
import com.example.myquarto.databinding.ItemTutorialSectionBinding;
import com.example.myquarto.game.Piece;
import com.example.myquarto.game.VictoryCheck;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.game.WinLine;
import com.example.myquarto.game.WinPattern;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Regole del gioco con illustrazioni (pezzi nei colori scelti, schemi delle linee vincenti). */
public class TutorialActivity extends AppCompatActivity {
    /** Animazione di esempio: {casella, pezzo} piazzati uno alla volta; gli ultimi 4 formano la riga di rotondi. */
    private static final int[][] DEMO_MOVES = {{1, 0}, {8, 2}, {6, 13}, {9, 7}, {13, 4}, {10, 11}, {11, 14}};
    private static final long DEMO_STEP_MS = 900, DEMO_HOLD_MS = 2600;

    private ActivityTutorialBinding b;
    private PieceColors colors;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BoardView demo;
    private TextView demoCaption;
    private int demoStep;
    private final Runnable demoTick = this::demoTick;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityTutorialBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationOnClickListener(v -> finish());
        colors = new Prefs(this).colors();

        // Introduzione, fuori dai riquadri
        TextView intro = new TextView(this);
        intro.setText(android.text.Html.fromHtml(android.text.TextUtils.htmlEncode(getString(R.string.tutorial_intro, "\u0001"))
                .replace("\u0001", "<b><i>" + android.text.TextUtils.htmlEncode(getString(R.string.tutorial_intro_one)) + "</i></b>"),
                android.text.Html.FROM_HTML_MODE_COMPACT));
        intro.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        intro.setLineSpacing(0, 1.15f);
        intro.setPadding(dp(8), dp(4), dp(8), dp(14));
        b.content.addView(intro);

        // Gruppi possibili: tutti i gruppi di quattro caselle, con le immagini
        LinearLayout patterns = section(R.string.tutorial_patterns_title, 0);
        WinPattern[] all = WinPattern.values();
        for (int i = 0; i < all.length; i += 2) {
            LinearLayout r = row();
            for (int k = i; k < Math.min(all.length, i + 2); k++) r.addView(patternTile(all[k]), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (i + 1 >= all.length) r.addView(new LinearLayout(this), new LinearLayout.LayoutParams(0, 1, 1f));
            patterns.addView(r);
        }

        // I pezzi: le 4 coppie di caratteristiche
        LinearLayout pieces = section(R.string.tutorial_pieces_title, R.string.tutorial_pieces_text);
        LinearLayout pairs = row();
        int[][] examples = {{0, 1}, {0, 2}, {0, 4}, {0, 8}};
        for (int[] pair : examples) {
            LinearLayout group = new LinearLayout(this);
            group.setOrientation(LinearLayout.HORIZONTAL);
            group.setGravity(Gravity.CENTER);
            for (int id : pair) group.addView(piece(id), new LinearLayout.LayoutParams(dp(36), dp(40)));
            pairs.addView(group, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        pieces.addView(pairs);

        // Il turno
        LinearLayout turn = section(R.string.tutorial_turn_title, R.string.tutorial_turn_text);
        LinearLayout tray = row();
        for (int id : new int[]{3, 6, 9, 12, 15}) tray.addView(piece(id), new LinearLayout.LayoutParams(0, dp(44), 1f));
        turn.addView(tray);

        // Chiamare Quarto!, con l'animazione
        LinearLayout quarto = section(R.string.tutorial_quarto_title, R.string.tutorial_quarto_text);
        demo = new BoardView(this);
        demo.setColors(colors);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), dp(220));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(8);
        quarto.addView(demo, lp);
        demoCaption = new TextView(this);
        demoCaption.setGravity(Gravity.CENTER);
        demoCaption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        demoCaption.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        demoCaption.setTextColor(ContextCompat.getColor(this, R.color.quarto_button));
        demoCaption.setMinHeight(dp(32));
        quarto.addView(demoCaption);
        demoStep = 0;
        handler.post(demoTick);

        // Le combinazioni pronte
        LinearLayout presets = section(R.string.tutorial_presets_title, R.string.tutorial_presets_text);
        for (com.example.myquarto.game.WinPreset p : com.example.myquarto.game.WinPreset.values()) {
            android.widget.TextView t = new android.widget.TextView(this);
            t.setText(android.text.Html.fromHtml("<b>" + android.text.TextUtils.htmlEncode(getString(ConditionsPicker.presetName(p)))
                    + "</b>: " + android.text.TextUtils.htmlEncode(ConditionsPicker.summary(this, p.conditions)), android.text.Html.FROM_HTML_MODE_COMPACT));
            t.setPadding(0, Math.round(6 * getResources().getDisplayMetrics().density), 0, 0);
            t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            presets.addView(t);
        }

        section(R.string.tutorial_modes_title, R.string.tutorial_modes_text);

        // Consiglio finale, fuori dai riquadri
        TextView tip = new TextView(this);
        tip.setText(android.text.Html.fromHtml("<b>" + android.text.TextUtils.htmlEncode(getString(R.string.tutorial_tip_label)) + "</b> "
                + android.text.TextUtils.htmlEncode(getString(R.string.tutorial_tip)), android.text.Html.FROM_HTML_MODE_COMPACT));
        tip.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        tip.setLineSpacing(0, 1.15f);
        tip.setPadding(dp(8), dp(4), dp(8), dp(16));
        b.content.addView(tip);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Un passo dell'animazione "Chiamare Quarto!": piazza un pezzo, poi evidenzia la vittoria e ricomincia. */
    private void demoTick() {
        int[] board = new int[16];
        Arrays.fill(board, VictoryCheck.EMPTY);
        if (demoStep > DEMO_MOVES.length) demoStep = 0;
        int n = Math.min(demoStep, DEMO_MOVES.length);
        for (int i = 0; i < n; i++) board[DEMO_MOVES[i][0]] = DEMO_MOVES[i][1];
        int last = n > 0 ? DEMO_MOVES[n - 1][0] : -1;
        if (demoStep == DEMO_MOVES.length) {
            demo.setBoard(board, -1);
            demo.setWins(VictoryCheck.findAll(board, WinConditions.DEFAULT));
            demoCaption.setText(R.string.button_quarto);
        } else {
            demo.setWins(Collections.emptyList());
            demo.setBoard(board, last);
            demoCaption.setText("");
        }
        long delay = demoStep == DEMO_MOVES.length ? DEMO_HOLD_MS : DEMO_STEP_MS;
        demoStep++;
        handler.postDelayed(demoTick, delay);
    }

    /** Per i test: porta l'animazione al momento del Quarto. */
    void showDemoQuarto() {
        handler.removeCallbacks(demoTick);
        demoStep = DEMO_MOVES.length;
        demoTick();
    }

    private LinearLayout patternTile(WinPattern p) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(4), dp(10), dp(4), dp(4));
        BoardView v = new BoardView(this);
        List<WinLine> lines = p.lines().size() <= 4 ? p.lines() : Collections.singletonList(WinText.exampleLine(p));
        if (p == WinPattern.SQUARE_2x2) lines = p.lines();
        else if (lines.size() > 1 && p != WinPattern.DIAGONAL && p != WinPattern.RHOMBUS && p != WinPattern.SQUARE_3x3)
            lines = Collections.singletonList(WinText.exampleLine(p));
        v.setDemoLines(lines);
        tile.addView(v, new LinearLayout.LayoutParams(dp(130), dp(130)));
        TextView name = new TextView(this);
        name.setText(WinText.patternName(p));
        name.setGravity(Gravity.CENTER);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tile.addView(name);
        TextView count = new TextView(this);
        count.setText(getResources().getQuantityString(R.plurals.win_count, p.lines().size(), p.lines().size()));
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        count.setAlpha(0.7f);
        tile.addView(count);
        return tile;
    }

    private PieceView piece(int id) {
        PieceView v = new PieceView(this);
        v.setColors(colors);
        v.setPiece(id);
        v.setContentDescription(Piece.of(id).toShortString());
        return v;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(10), 0, 0);
        return r;
    }

    private LinearLayout section(int title, int text) {
        ItemTutorialSectionBinding s = ItemTutorialSectionBinding.inflate(getLayoutInflater(), b.content, true);
        s.sectionTitle.setText(title);
        if (text == 0) s.sectionText.setVisibility(android.view.View.GONE);
        else s.sectionText.setText(text);
        return s.sectionBody;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
