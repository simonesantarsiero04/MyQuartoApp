package com.example.myquarto.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

/** Barra arcobaleno per scegliere una tinta (0..360) trascinando un cursore. */
public class HueBarView extends View {

    public interface OnHueChangeListener {
        /** @param finished true quando l'utente solleva il dito */
        void onHueChanged(float hue, boolean finished);
    }

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private float hue;
    private OnHueChangeListener listener;

    public HueBarView(Context context) {
        this(context, null);
    }

    public HueBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        thumbStroke.setStyle(Paint.Style.STROKE);
        thumbStroke.setColor(Color.WHITE);
        setMinimumHeight(Math.round(40 * getResources().getDisplayMetrics().density));
    }

    public void setHue(float hue) {
        this.hue = ((hue % 360) + 360) % 360;
        invalidate();
    }

    public float getHue() {
        return hue;
    }

    public void setOnHueChangeListener(OnHueChangeListener l) {
        this.listener = l;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = getSuggestedMinimumHeight();
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float r = h / 2f;
        bar.set(r, h * 0.32f, w - r, h * 0.68f);
        int[] cols = new int[13];
        for (int i = 0; i < cols.length; i++) cols[i] = PieceColors.baseColor(i * 30f);
        barPaint.setShader(new LinearGradient(bar.left, 0, bar.right, 0, cols, null, Shader.TileMode.CLAMP));
        thumbStroke.setStrokeWidth(h * 0.08f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float r = bar.height() / 2f;
        canvas.drawRoundRect(bar, r, r, barPaint);
        float x = bar.left + bar.width() * hue / 360f;
        float tr = getHeight() * 0.36f;
        thumbPaint.setColor(0x40000000);
        canvas.drawCircle(x, getHeight() / 2f + tr * 0.12f, tr, thumbPaint);
        thumbPaint.setColor(PieceColors.baseColor(hue));
        canvas.drawCircle(x, getHeight() / 2f, tr, thumbPaint);
        canvas.drawCircle(x, getHeight() / 2f, tr, thumbStroke);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE:
                update(e.getX(), false);
                return true;
            case MotionEvent.ACTION_UP:
                update(e.getX(), true);
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                update(e.getX(), true);
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void update(float x, boolean finished) {
        float t = (x - bar.left) / bar.width();
        hue = Math.max(0f, Math.min(359.9f, t * 360f));
        invalidate();
        if (listener != null) listener.onHueChanged(hue, finished);
    }
}
