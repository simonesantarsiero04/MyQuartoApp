package com.example.myquarto.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * La riserva dei pezzi ancora da giocare, in comune ai due giocatori: una griglia 4x4 grande quanto
 * la scacchiera, con i pezzi disposti in ordine casuale a ogni partita. Toccando un pezzo lo si
 * sceglie per l'avversario.
 */
public class PieceTrayView extends View {

    public interface OnPieceTapListener {
        void onPieceTap(int pieceId);
    }

    /** Ordine di visualizzazione, riga per riga: il pezzo nella posizione i è order[i]. */
    private final int[] order = {0, 2, 8, 10, 1, 3, 9, 11, 4, 6, 12, 14, 5, 7, 13, 15};
    private static final int COLUMNS = 4, ROWS = 4;

    private final PieceRenderer renderer = new PieceRenderer();
    private PieceColors colors = PieceColors.defaults();
    private int availableMask = 0xFFFF;
    private boolean selectable;
    private OnPieceTapListener listener;
    private float slot;

    private final Paint slotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();
    private final int highlight;

    public PieceTrayView(Context context) {
        this(context, null);
    }

    public PieceTrayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        TypedArray ta = context.obtainStyledAttributes(new int[]{
                com.google.android.material.R.attr.colorPrimaryContainer,
                com.google.android.material.R.attr.colorOutline});
        highlight = ta.getColor(0, Color.LTGRAY);
        emptyPaint.setColor(ta.getColor(1, Color.GRAY));
        ta.recycle();
        emptyPaint.setStyle(Paint.Style.STROKE);
    }

    public void setColors(PieceColors colors) {
        this.colors = colors;
        invalidate();
    }

    /** Dispone i 16 pezzi in un ordine casuale (all'inizio di ogni partita). */
    public void shuffle(java.util.Random random) {
        for (int i = order.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int t = order[i];
            order[i] = order[j];
            order[j] = t;
        }
        invalidate();
    }

    /** Copia dell'ordine attuale (per i test). */
    public int[] getOrder() {
        return order.clone();
    }

    public void setAvailableMask(int mask) {
        this.availableMask = mask;
        invalidate();
    }

    public void setSelectable(boolean selectable) {
        this.selectable = selectable;
        invalidate();
    }

    public void setOnPieceTapListener(OnPieceTapListener l) {
        this.listener = l;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec), h = MeasureSpec.getSize(heightMeasureSpec);
        int size;
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) size = w;
        else if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) size = h;
        else size = Math.min(w, h);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        slot = Math.min(w / (float) COLUMNS, h / (float) ROWS);
        emptyPaint.setStrokeWidth(slot * 0.03f);
        emptyPaint.setPathEffect(new DashPathEffect(new float[]{slot * 0.08f, slot * 0.06f}, 0));
    }

    private float left() {
        return (getWidth() - slot * COLUMNS) / 2f;
    }

    private float top() {
        return (getHeight() - slot * ROWS) / 2f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (slot <= 0) return;
        for (int i = 0; i < 16; i++) {
            int id = order[i];
            float x = left() + (i % COLUMNS) * slot, y = top() + (i / COLUMNS) * slot;
            float cx = x + slot / 2f, cy = y + slot / 2f;
            boolean available = (availableMask & (1 << id)) != 0;
            if (available) {
                if (selectable) {
                    slotPaint.setColor(highlight);
                    tmp.set(x + slot * 0.05f, y + slot * 0.05f, x + slot * 0.95f, y + slot * 0.95f);
                    canvas.drawRoundRect(tmp, slot * 0.2f, slot * 0.2f, slotPaint);
                }
                renderer.draw(canvas, id, cx, cy, slot * 0.9f, colors, 1f, selectable ? 1f : 0.85f);
            } else {
                canvas.drawCircle(cx, cy, slot * 0.18f, emptyPaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (listener == null) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int col = (int) ((e.getX() - left()) / slot), row = (int) ((e.getY() - top()) / slot);
            if (col >= 0 && col < COLUMNS && row >= 0 && row < ROWS) {
                int id = order[row * COLUMNS + col];
                if ((availableMask & (1 << id)) != 0) {
                    performClick();
                    listener.onPieceTap(id);
                }
            }
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Per i test. */
    public void tapPiece(int id) {
        if (listener != null && (availableMask & (1 << id)) != 0) listener.onPieceTap(id);
    }
}
