package com.example.myquarto.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myquarto.R;
import com.example.myquarto.databinding.ActivitySettingsBinding;
import com.example.myquarto.databinding.ItemColorSetBinding;
import com.example.myquarto.databinding.ItemConditionBinding;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.game.WinPattern;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** Impostazioni: colori dei pezzi, condizioni di vittoria, timer, modalità faccia a faccia. */
public class SettingsActivity extends AppCompatActivity {
    private static final int[] PREVIEW = {0, 10, 9, 3}; // grande quadrato pieno, grande rotondo forato, ...

    private ActivitySettingsBinding b;
    private Prefs prefs;
    private float hueA, hueB;
    private final Set<WinPattern> enabled = EnumSet.noneOf(WinPattern.class);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationOnClickListener(v -> finish());
        prefs = new Prefs(this);

        // ---- colori
        PieceColors c = prefs.colors();
        hueA = c.hueA;
        hueB = c.hueB;
        b.setA.setLabel.setText(R.string.settings_set_a);
        b.setB.setLabel.setText(R.string.settings_set_b);
        b.setA.hueBar.setHue(hueA);
        b.setB.hueBar.setHue(hueB);
        b.setA.hueBar.setOnHueChangeListener((h, finished) -> onHue(true, h, finished));
        b.setB.hueBar.setOnHueChangeListener((h, finished) -> onHue(false, h, finished));
        b.colorsReset.setOnClickListener(v -> {
            hueA = PieceColors.DEFAULT_HUE_A;
            hueB = PieceColors.DEFAULT_HUE_B;
            b.setA.hueBar.setHue(hueA);
            b.setB.hueBar.setHue(hueB);
            prefs.setColors(hueA, hueB);
            updatePreviews(hueA, hueB);
        });
        updatePreviews(hueA, hueB);

        // ---- condizioni di vittoria
        enabled.addAll(prefs.winConditions().patterns());
        for (WinPattern p : WinPattern.values()) {
            ItemConditionBinding row = ItemConditionBinding.inflate(getLayoutInflater(), b.conditions, true);
            row.conditionName.setText(WinText.patternName(p));
            row.conditionCount.setText(getResources().getQuantityString(R.plurals.win_count, p.lines().size(), p.lines().size()));
            row.conditionIcon.setShowCoordinates(false);
            row.conditionIcon.setDemoLines(Collections.singletonList(WinText.exampleLine(p)));
            row.conditionSwitch.setChecked(enabled.contains(p));
            row.conditionSwitch.setOnCheckedChangeListener((sw, checked) -> {
                if (!checked && enabled.size() == 1 && enabled.contains(p)) {
                    sw.setChecked(true);
                    Toast.makeText(this, R.string.settings_need_one_condition, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (checked) enabled.add(p);
                else enabled.remove(p);
                prefs.setWinConditions(new WinConditions(enabled));
            });
            row.getRoot().setOnClickListener(v -> row.conditionSwitch.toggle());
        }

        // ---- timer
        b.timerSwitch.setChecked(prefs.timerEnabled());
        b.timerSlider.setValue(Math.max(1, Math.min(15, prefs.timerMinutes())));
        updateTimerUi();
        b.timerSwitch.setOnCheckedChangeListener((sw, checked) -> {
            prefs.setTimer(checked, (int) b.timerSlider.getValue());
            updateTimerUi();
        });
        b.timerSlider.addOnChangeListener((s, value, fromUser) -> {
            prefs.setTimer(b.timerSwitch.isChecked(), (int) value);
            updateTimerUi();
        });

        // ---- partita locale
        b.faceSwitch.setChecked(prefs.faceToFace());
        b.faceSwitch.setOnCheckedChangeListener((sw, checked) -> prefs.setFaceToFace(checked));
    }

    private void onHue(boolean setA, float hue, boolean finished) {
        float a = setA ? hue : hueA, bb = setA ? hueB : hue;
        boolean similar = PieceColors.tooSimilar(a, bb);
        if (!finished) {
            updatePreviews(a, bb);
            return;
        }
        if (similar) {
            // si torna all'ultimo valore valido
            (setA ? b.setA.hueBar : b.setB.hueBar).setHue(setA ? hueA : hueB);
            updatePreviews(hueA, hueB);
            b.colorsWarning.setVisibility(View.VISIBLE);
            return;
        }
        if (setA) hueA = hue;
        else hueB = hue;
        prefs.setColors(hueA, hueB);
        updatePreviews(hueA, hueB);
    }

    private void updatePreviews(float a, float bHue) {
        PieceColors colors = new PieceColors(a, bHue);
        bind(b.setA, colors, 0);
        bind(b.setB, colors, 4);
        b.colorsWarning.setVisibility(colors.tooSimilar() ? View.VISIBLE : View.GONE);
    }

    private static void bind(ItemColorSetBinding set, PieceColors colors, int colorBit) {
        PieceView[] views = {set.preview1, set.preview2, set.preview3, set.preview4};
        for (int i = 0; i < 4; i++) {
            views[i].setColors(colors);
            views[i].setPiece(PREVIEW[i] | colorBit);
        }
    }

    private void updateTimerUi() {
        boolean on = b.timerSwitch.isChecked();
        b.timerSlider.setEnabled(on);
        b.timerLabel.setAlpha(on ? 1f : 0.5f);
        b.timerLabel.setText(getString(R.string.settings_timer_minutes, (int) b.timerSlider.getValue()));
    }

    /** Per i test. */
    void setHuesForTest(float a, float bHue, boolean finished) {
        onHue(true, a, finished);
        onHue(false, bHue, finished);
    }
}
