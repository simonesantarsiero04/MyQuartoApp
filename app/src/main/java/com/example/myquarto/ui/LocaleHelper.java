package com.example.myquarto.ui;

import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.Locale;

/** Lingua dell'app (italiano / inglese), scelta con la bandierina in home. */
public final class LocaleHelper {
    private LocaleHelper() {
    }

    /** "it" o "en": la lingua effettivamente in uso. */
    public static String current(Context context) {
        LocaleListCompat app = AppCompatDelegate.getApplicationLocales();
        Locale l = !app.isEmpty() ? app.get(0) : context.getResources().getConfiguration().getLocales().get(0);
        return l != null && "it".equals(l.getLanguage()) ? "it" : "en";
    }

    public static String flag(Context context) {
        return "it".equals(current(context)) ? "🇮🇹" : "🇬🇧";
    }

    public static void set(String language) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language));
    }
}
