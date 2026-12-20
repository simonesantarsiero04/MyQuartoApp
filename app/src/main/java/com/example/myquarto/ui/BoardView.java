package com.example.myquarto.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.Nullable;

import com.example.myquarto.game.VictoryCheck;
import com.example.myquarto.game.Win;
import com.example.myquarto.game.WinLine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * La scacchiera 4x4: disegna caselle, pezzi, coordinate (righe a–d dal basso, colonne 1–4 da
 * sinistra) e le linee vincenti evidenziate, ognuna con un proprio colore.
 */
public class BoardView extends View {

    public interface OnCellTapListener {
        void onCellTap(int cell);
    }

    /** Colori per evidenziare più vittorie contemporaneamente. */
    public static final int[] WIN_COLORS = {
            0xFFFFD54F, 0xFF4DD0E1, 0xFFF06292, 0xFFAED581, 0xFFBA68C8, 0xFFFF8A65, 0xFF90CAF9, 0xFFE6EE9C
    };

    private final PieceRenderer renderer = new PieceRenderer();
    private PieceColors colors = PieceColors.defaults();
    private final int[] board = new int[16];
    private int lastCell = -1;
    private List<Win> wins = Collections.emptyList();
    private int focusedWin = -1;
    private boolean interactive;
    private OnCellTapListener listener;

    // linee mostrate senza pezzi (tutorial / impostazioni)
    private List<WinLine> demoLines = Collections.emptyList();

    private final Paint boardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wellStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint winFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint winStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boardRect = new RectF();
    private final RectF tmp = new RectF();
    private final Path path = new Path();

    private float cell, margin;
    private float placeAnim = 1f;
    private float pulse = 0f;
    private ValueAnimator placeAnimator, pulseAnimator;

    public BoardView(Context context) {
        this(context, null);
    }

    public BoardView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        Arrays.fill(board, VictoryCheck.EMPTY);
        wellStroke.setStyle(Paint.Style.STROKE);
        winStroke.setStyle(Paint.Style.STROKE);
        winStroke.setStrokeCap(Paint.Cap.ROUND);
        winStroke.setStrokeJoin(Paint.Join.ROUND);
        ringPaint.setStyle(Paint.Style.STROKE);
        markerPaint.setColor(Color.WHITE);
    }

    // ------------------------------------------------------------ API

    public void setColors(PieceColors colors) {
        this.colors = colors;
        invalidate();
    }

    public void setOnCellTapListener(OnCellTapListener l) {
        this.listener = l;
    }

    /** Aggiorna lo stato; se è stato appena piazzato un nuovo pezzo parte una piccola animazione. */
    public void setBoard(int[] newBoard, int lastPlaced) {
        boolean animate = lastPlaced >= 0 && lastPlaced != lastCell && board[lastPlaced] == VictoryCheck.EMPTY
                && newBoard[lastPlaced] != VictoryCheck.EMPTY;
        System.arraycopy(newBoard, 0, board, 0, 16);
        lastCell = lastPlaced;
        if (animate && isAttachedToWindow()) {
            if (placeAnimator != null) placeAnimator.cancel();
            placeAnimator = ValueAnimator.ofFloat(0f, 1f);
            placeAnimator.setDuration(260);
            placeAnimator.setInterpolator(new OvershootInterpolator(1.6f));
            placeAnimator.addUpdateListener(a -> {
                placeAnim = (float) a.getAnimatedValue();
                invalidate();
            });
            placeAnimator.start();
        } else {
            placeAnim = 1f;
        }
        invalidate();
    }

    public void setWins(List<Win> wins) {
        this.wins = wins == null ? Collections.emptyList() : new ArrayList<>(wins);
        this.focusedWin = -1;
        if (!this.wins.isEmpty()) startPulse();
        else stopPulse();
        invalidate();
    }

    /** Evidenzia solo la vittoria i-esima (-1 = tutte). */
    public int getFocusedWin() {
        return focusedWin;
    }

    public void setFocusedWin(int index) {
        this.focusedWin = index;
        invalidate();
    }

    public void setDemoLines(List<WinLine> lines) {
        this.demoLines = lines == null ? Collections.emptyList() : lines;
        invalidate();
    }

    public void setInteractive(boolean interactive) {
        this.interactive = interactive;
        invalidate();
    }

    // ------------------------------------------------------------ layout

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        int wm = MeasureSpec.getMode(widthMeasureSpec), hm = MeasureSpec.getMode(heightMeasureSpec);
        int size;
        if (wm == MeasureSpec.UNSPECIFIED && hm == MeasureSpec.UNSPECIFIED) size = 600;
        else if (wm == MeasureSpec.UNSPECIFIED) size = h;
        else if (hm == MeasureSpec.UNSPECIFIED) size = w;
        else size = Math.min(w, h);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float size = Math.min(w, h);
        margin = size * 0.02f;
        float boardSize = size - 2 * margin;
        float left = (w - size) / 2f + margin;
        float top = (h - size) / 2f + margin;
        boardRect.set(left, top, left + boardSize, top + boardSize);
        float pad = boardSize * 0.035f;
        cell = (boardSize - 2 * pad) / 4f;
        boardPaint.setShader(new LinearGradient(boardRect.left, boardRect.top, boardRect.right, boardRect.bottom,
                0xFF455A64, 0xFF263238, Shader.TileMode.CLAMP));
    }

    private float pad() {
        return boardRect.width() * 0.035f;
    }

    private float cellLeft(int col) {
        return boardRect.left + pad() + col * cell;
    }

    private float cellTop(int row) {
        return boardRect.top + pad() + row * cell;
    }

    private float cx(int c) {
        return cellLeft(c % 4) + cell / 2f;
    }

    private float cy(int c) {
        return cellTop(c / 4) + cell / 2f;
    }

    // ------------------------------------------------------------ disegno

    @Override
    protected void onDraw(Canvas canvas) {
        if (cell <= 0) return;
        float r = boardRect.width() * 0.05f;
        canvas.drawRoundRect(boardRect, r, r, boardPaint);

        // caselle
        for (int c = 0; c < 16; c++) {
            float inset = cell * 0.06f;
            tmp.set(cellLeft(c % 4) + inset, cellTop(c / 4) + inset, cellLeft(c % 4) + cell - inset, cellTop(c / 4) + cell - inset);
            boolean empty = board[c] == VictoryCheck.EMPTY;
            wellPaint.setColor(empty && interactive ? 0xFF607D8B : 0xFF37474F);
            canvas.drawRoundRect(tmp, cell * 0.16f, cell * 0.16f, wellPaint);
            wellStroke.setStrokeWidth(cell * 0.025f);
            wellStroke.setColor(empty && interactive ? 0xFF90A4AE : 0xFF1E282D);
            canvas.drawRoundRect(tmp, cell * 0.16f, cell * 0.16f, wellStroke);
        }

        // linee dimostrative (tutorial)
        if (!demoLines.isEmpty()) drawDemoLines(canvas);

        // vittorie: area e contorno dietro ai pezzi
        int[] ringCount = new int[16];
        for (int i = 0; i < wins.size(); i++) {
            if (focusedWin >= 0 && focusedWin != i) continue;
            int color = WIN_COLORS[i % WIN_COLORS.length];
            WinLine line = wins.get(i).line;
            int level = 0;
            for (int k = 0; k < 4; k++) level = Math.max(level, ringCount[line.cell(k)]);
            drawLineHighlight(canvas, line, color, level, 0.75f + 0.25f * pulse);
            for (int k = 0; k < 4; k++) ringCount[line.cell(k)]++;
        }

        // pezzi
        for (int c = 0; c < 16; c++) {
            if (board[c] == VictoryCheck.EMPTY) continue;
            float scale = 1f, alpha = 1f;
            if (c == lastCell && placeAnim < 1f) {
                scale = 0.4f + 0.6f * placeAnim;
                alpha = Math.min(1f, 0.3f + placeAnim);
            }
            renderer.draw(canvas, board[c], cx(c), cy(c), cell, colors, scale, alpha);
        }

        // indicatore dell'ultimo pezzo piazzato
        if (lastCell >= 0 && board[lastCell] != VictoryCheck.EMPTY && wins.isEmpty()) {
            markerPaint.setAlpha(200);
            canvas.drawCircle(cellLeft(lastCell % 4) + cell * 0.86f, cellTop(lastCell / 4) + cell * 0.14f, cell * 0.045f, markerPaint);
        }
    }

    /**
     * Linee dimostrative: per ognuna il poligono che unisce le caselle; l'anello attorno a una casella
     * è pieno se la casella appartiene a una sola linea, tratteggiato a colori alterni se è condivisa.
     */
    private void drawDemoLines(Canvas canvas) {
        int n = demoLines.size();
        int[] count = new int[16];
        for (WinLine l : demoLines) for (int k = 0; k < 4; k++) count[l.cell(k)]++;
        for (int i = 0; i < n; i++) drawLinePolygon(canvas, demoLines.get(i), WIN_COLORS[i % WIN_COLORS.length], 1f);
        ringPaint.setStrokeWidth(cell * 0.07f);
        ringPaint.setAlpha(255);
        float dash = cell * 0.11f;
        float inset = cell * 0.06f;
        for (int c = 0; c < 16; c++) {
            if (count[c] == 0) continue;
            tmp.set(cellLeft(c % 4) + inset, cellTop(c / 4) + inset, cellLeft(c % 4) + cell - inset, cellTop(c / 4) + cell - inset);
            int seen = 0;
            for (int i = 0; i < n; i++) {
                WinLine l = demoLines.get(i);
                boolean has = false;
                for (int k = 0; k < 4; k++) if (l.cell(k) == c) has = true;
                if (!has) continue;
                ringPaint.setColor(WIN_COLORS[i % WIN_COLORS.length]);
                ringPaint.setPathEffect(count[c] == 1 ? null
                        : new DashPathEffect(new float[]{dash, dash * (count[c] - 1)}, dash * seen));
                canvas.drawRoundRect(tmp, cell * 0.16f, cell * 0.16f, ringPaint);
                seen++;
            }
        }
        ringPaint.setPathEffect(null);
    }

    private void drawLineHighlight(Canvas canvas, WinLine line, int color, int level, float intensity) {
        drawLinePolygon(canvas, line, color, intensity);

        // anello attorno a ogni casella
        ringPaint.setColor(color);
        ringPaint.setAlpha(Math.round(255 * intensity));
        ringPaint.setStrokeWidth(cell * 0.07f);
        for (int k = 0; k < 4; k++) {
            int c = line.cell(k);
            float inset = cell * (0.06f + 0.085f * level);
            tmp.set(cellLeft(c % 4) + inset, cellTop(c / 4) + inset, cellLeft(c % 4) + cell - inset, cellTop(c / 4) + cell - inset);
            canvas.drawRoundRect(tmp, cell * 0.16f, cell * 0.16f, ringPaint);
        }
    }

    private void drawLinePolygon(Canvas canvas, WinLine line, int color, float intensity) {
        // poligono che unisce i centri delle 4 caselle (ordinate per angolo attorno al baricentro)
        float mx = 0, my = 0;
        for (int k = 0; k < 4; k++) {
            mx += cx(line.cell(k));
            my += cy(line.cell(k));
        }
        mx /= 4f;
        my /= 4f;
        Integer[] order = {0, 1, 2, 3};
        final float fmx = mx, fmy = my;
        Arrays.sort(order, (a, b) -> Double.compare(
                Math.atan2(cy(line.cell(a)) - fmy, cx(line.cell(a)) - fmx),
                Math.atan2(cy(line.cell(b)) - fmy, cx(line.cell(b)) - fmx)));
        path.reset();
        for (int k = 0; k < 4; k++) {
            int c = line.cell(order[k]);
            if (k == 0) path.moveTo(cx(c), cy(c));
            else path.lineTo(cx(c), cy(c));
        }
        path.close();
        winFill.setColor(color);
        winFill.setAlpha(Math.round(55 * intensity));
        canvas.drawPath(path, winFill);
        winStroke.setColor(color);
        winStroke.setAlpha(Math.round(170 * intensity));
        winStroke.setStrokeWidth(cell * 0.06f);
        canvas.drawPath(path, winStroke);
    }

    private void startPulse() {
        if (pulseAnimator != null || !isAttachedToWindow()) return;
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
        pulseAnimator.setDuration(900);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.addUpdateListener(a -> {
            pulse = (float) a.getAnimatedValue();
            invalidate();
        });
        pulseAnimator.start();
    }

    private void stopPulse() {
        if (pulseAnimator != null) pulseAnimator.cancel();
        pulseAnimator = null;
        pulse = 1f;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!wins.isEmpty()) startPulse();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopPulse();
        if (placeAnimator != null) placeAnimator.cancel();
        super.onDetachedFromWindow();
    }

    // ------------------------------------------------------------ input

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (listener == null) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int c = cellAt(e.getX(), e.getY());
            if (c >= 0) {
                performClick();
                listener.onCellTap(c);
            }
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    public int cellAt(float x, float y) {
        float left = boardRect.left + pad(), top = boardRect.top + pad();
        int col = (int) Math.floor((x - left) / cell);
        int row = (int) Math.floor((y - top) / cell);
        if (col < 0 || col > 3 || row < 0 || row > 3) return -1;
        return row * 4 + col;
    }

    /** Per i test: tocca la casella come farebbe un utente. */
    public void tapCell(int c) {
        if (listener != null) listener.onCellTap(c);
    }
}
