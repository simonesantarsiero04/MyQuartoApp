package com.example.myquarto.ui;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.myquarto.game.WinConditions;

/** Impostazioni persistenti dell'app. */
public final class Prefs {
    private static final String FILE = "quarto_settings";
    private static final String HUE_A = "hue_a", HUE_B = "hue_b", CONDITIONS = "win_conditions",
            TIMER = "timer_enabled", TIMER_MIN = "timer_minutes", FACE = "face_to_face",
            AI_LEVEL = "ai_level", AI_STARTER = "ai_starter", ONLINE_STARTER = "online_starter";

    /** Chi inizia: casuale, io, l'avversario (computer o amico online). */
    public static final int STARTER_RANDOM = 0, STARTER_ME = 1, STARTER_OPPONENT = 2;

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public PieceColors colors() {
        return new PieceColors(sp.getFloat(HUE_A, PieceColors.DEFAULT_HUE_A), sp.getFloat(HUE_B, PieceColors.DEFAULT_HUE_B));
    }

    public void setColors(float hueA, float hueB) {
        sp.edit().putFloat(HUE_A, hueA).putFloat(HUE_B, hueB).apply();
    }

    public WinConditions winConditions() {
        return WinConditions.fromMask(sp.getInt(CONDITIONS, WinConditions.DEFAULT.toMask()));
    }

    public void setWinConditions(WinConditions c) {
        sp.edit().putInt(CONDITIONS, c.toMask()).apply();
    }

    public boolean timerEnabled() {
        return sp.getBoolean(TIMER, false);
    }

    public int timerMinutes() {
        return sp.getInt(TIMER_MIN, 3);
    }

    public void setTimer(boolean enabled, int minutes) {
        sp.edit().putBoolean(TIMER, enabled).putInt(TIMER_MIN, minutes).apply();
    }

    public boolean faceToFace() {
        return sp.getBoolean(FACE, true);
    }

    public void setFaceToFace(boolean value) {
        sp.edit().putBoolean(FACE, value).apply();
    }

    public int aiLevel() {
        return sp.getInt(AI_LEVEL, 3);
    }

    public int aiStarter() {
        return sp.getInt(AI_STARTER, STARTER_RANDOM);
    }

    public void setAiChoice(int level, int starter) {
        sp.edit().putInt(AI_LEVEL, level).putInt(AI_STARTER, starter).apply();
    }

    public int onlineStarter() {
        return sp.getInt(ONLINE_STARTER, STARTER_RANDOM);
    }

    public void setOnlineStarter(int starter) {
        sp.edit().putInt(ONLINE_STARTER, starter).apply();
    }
}
