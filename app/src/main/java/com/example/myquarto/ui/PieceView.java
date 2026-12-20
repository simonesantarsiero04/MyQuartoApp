package com.example.myquarto.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/** Un singolo pezzo (es. quello da piazzare), oppure uno spazio vuoto tratteggiato. */
public class PieceView extends View {
    private final PieceRenderer renderer = new PieceRenderer();
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private PieceColors colors = PieceColors.defaults();
    private int pieceId = -1;

    public PieceView(Context context) {
        this(context, null);
    }

    public PieceView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        TypedArray ta = context.obtainStyledAttributes(new int[]{com.google.android.material.R.attr.colorOutline});
        emptyPaint.setColor(ta.getColor(0, Color.GRAY));
        ta.recycle();
        emptyPaint.setStyle(Paint.Style.STROKE);
    }

    public void setColors(PieceColors colors) {
        this.colors = colors;
        invalidate();
    }

    public void setPiece(int pieceId) {
        if (this.pieceId != pieceId) {
            this.pieceId = pieceId;
            invalidate();
        }
    }

    public int getPiece() {
        return pieceId;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float s = Math.min(w - getPaddingLeft() - getPaddingRight(), h - getPaddingTop() - getPaddingBottom());
        emptyPaint.setStrokeWidth(Math.max(2f, s * 0.03f));
        emptyPaint.setPathEffect(new DashPathEffect(new float[]{s * 0.08f, s * 0.06f}, 0));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = Math.min(getWidth() - getPaddingLeft() - getPaddingRight(), getHeight() - getPaddingTop() - getPaddingBottom());
        float cx = getPaddingLeft() + (getWidth() - getPaddingLeft() - getPaddingRight()) / 2f;
        float cy = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom()) / 2f;
        if (pieceId >= 0) {
            renderer.draw(canvas, pieceId, cx, cy, s, colors, 1f, 1f);
        } else {
            canvas.drawRoundRect(cx - s * 0.4f, cy - s * 0.4f, cx + s * 0.4f, cy + s * 0.4f, s * 0.12f, s * 0.12f, emptyPaint);
        }
    }
}
