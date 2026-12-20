package com.example.myquarto.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

/**
 * Contenitore con un solo figlio che può essere ruotato di ±90°: il figlio viene misurato con
 * larghezza e altezza scambiate, così dopo la rotazione occupa esattamente lo spazio del
 * contenitore. I tocchi seguono la rotazione (lo fa già il sistema per le viste trasformate).
 * Serve al pannello di ciascun giocatore nella partita locale, letto dal proprio lato del telefono.
 */
public class RotatedFrame extends ViewGroup {
    private int angle;

    public RotatedFrame(Context context) {
        this(context, null);
    }

    public RotatedFrame(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    /** 0, 90 (il lato alto del contenuto va a destra) o -90 (va a sinistra). */
    public void setAngle(int angle) {
        this.angle = angle;
        requestLayout();
    }

    public int getAngle() {
        return angle;
    }

    private boolean rotated() {
        return angle == 90 || angle == -90;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec), h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
        int cw = w - getPaddingLeft() - getPaddingRight(), ch = h - getPaddingTop() - getPaddingBottom();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            if (rotated()) {
                child.measure(MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY));
            } else {
                child.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        float cx = getPaddingLeft() + (getWidth() - getPaddingLeft() - getPaddingRight()) / 2f;
        float cy = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom()) / 2f;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
            int left = Math.round(cx - w / 2f), top = Math.round(cy - h / 2f);
            child.layout(left, top, left + w, top + h);
            child.setPivotX(w / 2f);
            child.setPivotY(h / 2f);
            child.setRotation(angle);
        }
    }
}
