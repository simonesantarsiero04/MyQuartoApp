package com.example.myquarto.ui;

import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myquarto.R;
import com.example.myquarto.databinding.ActivitySettingsBinding;
import com.example.myquarto.databinding.ItemColorSetBinding;


/** Impostazioni: colori dei pezzi, condizioni di vittoria, timer, modalità faccia a faccia. */
public class SettingsActivity extends AppCompatActivity {
    private static final int[] PREVIEW = {0, 10, 9, 3}; // grande quadrato pieno, grande rotondo forato, ...

    private ActivitySettingsBinding b;
    private Prefs prefs;
    private float hueA, hueB;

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

        // ---- condizioni di vittoria (partite in locale e contro il computer)
        ConditionsPicker picker = new ConditionsPicker(b.conditions, prefs.winConditions());
        picker.setListener(prefs::setWinConditions);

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
