package com.example.myquarto.ui;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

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
    private ActivityTutorialBinding b;
    private PieceColors colors;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityTutorialBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationOnClickListener(v -> finish());
        colors = new Prefs(this).colors();

        // Lo scopo: le 4 coppie di caratteristiche
        LinearLayout goal = section(R.string.tutorial_goal_title, R.string.tutorial_goal_text);
        LinearLayout pairs = row();
        int[][] examples = {{0, 1}, {0, 2}, {0, 4}, {0, 8}};
        for (int[] pair : examples) {
            LinearLayout group = new LinearLayout(this);
            group.setOrientation(LinearLayout.HORIZONTAL);
            group.setGravity(Gravity.CENTER);
            for (int id : pair) group.addView(piece(id), new LinearLayout.LayoutParams(dp(36), dp(40)));
            pairs.addView(group, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        goal.addView(pairs);

        // Il turno: esempio di partita con una vittoria
        LinearLayout turn = section(R.string.tutorial_turn_title, R.string.tutorial_turn_text);
        LinearLayout tray = row();
        for (int id : new int[]{3, 6, 9, 12, 15}) tray.addView(piece(id), new LinearLayout.LayoutParams(0, dp(44), 1f));
        turn.addView(tray);

        LinearLayout quarto = section(R.string.tutorial_quarto_title, R.string.tutorial_quarto_text);
        BoardView demo = new BoardView(this);
        demo.setColors(colors);
        int[] board = new int[16];
        Arrays.fill(board, VictoryCheck.EMPTY);
        // riga b: quattro pezzi rotondi (bit 1 = 1)
        board[8] = 2;
        board[9] = 7;
        board[10] = 11;
        board[11] = 14;
        board[1] = 0;
        board[6] = 13;
        demo.setBoard(board, -1);
        demo.setWins(VictoryCheck.findAll(board, WinConditions.DEFAULT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), dp(220));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(8);
        quarto.addView(demo, lp);

        // Le condizioni di vittoria
        LinearLayout patterns = section(R.string.tutorial_patterns_title, R.string.tutorial_patterns_text);
        WinPattern[] all = WinPattern.values();
        for (int i = 0; i < all.length; i += 2) {
            LinearLayout r = row();
            for (int k = i; k < Math.min(all.length, i + 2); k++) r.addView(patternTile(all[k]), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (i + 1 >= all.length) r.addView(new LinearLayout(this), new LinearLayout.LayoutParams(0, 1, 1f));
            patterns.addView(r);
        }

        section(R.string.tutorial_modes_title, R.string.tutorial_modes_text);
    }

    private LinearLayout patternTile(WinPattern p) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(4), dp(10), dp(4), dp(4));
        BoardView v = new BoardView(this);
        List<WinLine> lines = p.lines().size() <= 4 ? p.lines() : Collections.singletonList(WinText.exampleLine(p));
        v.setDemoLines(lines.size() > 1 && p != WinPattern.DIAGONAL && p != WinPattern.RHOMBUS && p != WinPattern.SQUARE_3x3
                ? Collections.singletonList(WinText.exampleLine(p)) : lines);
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
        s.sectionText.setText(text);
        return s.sectionBody;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
