package com.example.myquarto.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.myquarto.R;

/**
 * Messaggio disegnato dall'app (al posto di Toast e Snackbar di sistema): un riquadro arrotondato
 * nei colori dell'app che compare in basso al centro e scompare da solo, con un'eventuale azione.
 */
public class GameMessage {
    public static final long SHORT = 2000, LONG = 3500, INDEFINITE = -1;
    private static final long FADE_MS = 180;

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout box;
    private TextView text, action;
    private final Runnable hide = this::dismiss;

    public GameMessage(Activity activity) {
        this.activity = activity;
    }

    public void show(int res, long duration) {
        show(activity.getString(res), duration, null, null);
    }

    public void show(CharSequence msg, long duration) {
        show(msg, duration, null, null);
    }

    /** Mostra il messaggio (sostituisce quello visibile); {@code duration} in ms oppure {@link #INDEFINITE}. */
    public void show(CharSequence msg, long duration, @Nullable CharSequence actionLabel, @Nullable Runnable onAction) {
        ensureView();
        handler.removeCallbacks(hide);
        text.setText(msg);
        action.setVisibility(actionLabel == null ? View.GONE : View.VISIBLE);
        action.setText(actionLabel);
        action.setOnClickListener(onAction == null ? null : v -> {
            dismiss();
            onAction.run();
        });
        box.animate().cancel();
        if (box.getVisibility() != View.VISIBLE) {
            box.setAlpha(0f);
            box.setTranslationY(dp(16));
            box.setVisibility(View.VISIBLE);
        }
        box.animate().alpha(1f).translationY(0).setDuration(FADE_MS).start();
        if (duration > 0) handler.postDelayed(hide, duration);
    }

    public boolean isShowing() {
        return box != null && box.getVisibility() == View.VISIBLE;
    }

    /** Il testo visibile in questo momento, o null (usato dai test). */
    @Nullable
    public CharSequence currentText() {
        return isShowing() ? text.getText() : null;
    }

    public void dismiss() {
        handler.removeCallbacks(hide);
        if (box == null || box.getVisibility() != View.VISIBLE) return;
        box.animate().cancel();
        box.animate().alpha(0f).translationY(dp(16)).setDuration(FADE_MS)
                .withEndAction(() -> box.setVisibility(View.GONE)).start();
    }

    /** Toglie il messaggio senza animazione (es. quando la schermata si chiude). */
    public void clear() {
        handler.removeCallbacks(hide);
        if (box != null) {
            box.animate().cancel();
            box.setVisibility(View.GONE);
        }
    }

    private void ensureView() {
        if (box != null) return;
        box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(18), dp(12), dp(14), dp(12));
        box.setElevation(dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(ContextCompat.getColor(activity, R.color.brand_primary_dark));
        bg.setStroke(dp(2), ContextCompat.getColor(activity, R.color.quarto_button));
        box.setBackground(bg);
        box.setClickable(true);
        box.setOnClickListener(v -> dismiss());

        text = new TextView(activity);
        text.setTextColor(0xFFFFFFFF);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(text, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        action = new TextView(activity);
        action.setTextColor(ContextCompat.getColor(activity, R.color.quarto_button));
        action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        action.setTypeface(Typeface.DEFAULT_BOLD);
        action.setAllCaps(true);
        action.setPadding(dp(16), dp(4), dp(4), dp(4));
        action.setVisibility(View.GONE);
        box.addView(action);

        FrameLayout root = activity.findViewById(android.R.id.content);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(24);
        lp.leftMargin = lp.rightMargin = dp(24);
        box.setVisibility(View.GONE);
        root.addView(box, lp);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, activity.getResources().getDisplayMetrics()));
    }
}
