package com.example.myquarto.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import com.example.myquarto.game.Piece;

/**
 * Disegna un pezzo di Quarto! visto dall'alto: grande o piccolo, quadrato o rotondo, colore A o B,
 * pieno o forato (con un foro circolare al centro, come nei pezzi veri).
 */
public final class PieceRenderer {
    public static final float LARGE = 0.86f;
    public static final float SMALL = 0.56f;

    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public PieceRenderer() {
        shadow.setColor(Color.BLACK);
        stroke.setStyle(Paint.Style.STROKE);
        gloss.setStyle(Paint.Style.STROKE);
        gloss.setStrokeCap(Paint.Cap.ROUND);
    }

    /**
     * @param cx centro
     * @param cell lato della casella in cui il pezzo è inscritto
     * @param scale fattore extra (animazioni)
     * @param alpha 0..1
     */
    public void draw(Canvas c, int pieceId, float cx, float cy, float cell, PieceColors colors, float scale, float alpha) {
        Piece p = Piece.of(pieceId);
        int set = p.isDarkSet() ? 1 : 0;
        float s = cell * (p.isSmall() ? SMALL : LARGE) * scale;
        float half = s / 2f;
        float corner = s * 0.18f;
        int a = Math.round(255 * Math.max(0f, Math.min(1f, alpha)));

        // ombra
        float off = s * 0.05f;
        shadow.setAlpha(Math.round(a * 0.28f));
        r.set(cx - half + off * 0.4f, cy - half + off, cx + half + off * 0.4f, cy + half + off);
        shape(c, p, r, corner, shadow);

        // corpo con sfumatura dall'alto a sinistra
        r.set(cx - half, cy - half, cx + half, cy + half);
        body.setAlpha(a);
        body.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                new int[]{colors.light(set), colors.base(set), colors.dark(set)},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        shape(c, p, r, corner, body);

        // bordo
        stroke.setStrokeWidth(Math.max(1f, s * 0.035f));
        stroke.setColor(colors.dark(set));
        stroke.setAlpha(a);
        float inset = stroke.getStrokeWidth() / 2f;
        r.inset(inset, inset);
        shape(c, p, r, corner - inset, stroke);

        // riflesso
        gloss.setStrokeWidth(s * 0.05f);
        gloss.setColor(Color.WHITE);
        gloss.setAlpha(Math.round(a * 0.45f));
        if (p.isRound()) {
            RectF g = new RectF(cx - half * 0.72f, cy - half * 0.72f, cx + half * 0.72f, cy + half * 0.72f);
            c.drawArc(g, 200, 50, false, gloss);
        } else {
            c.drawLine(cx - half * 0.62f, cy - half * 0.70f, cx - half * 0.05f, cy - half * 0.70f, gloss);
        }

        // foro
        if (p.isHollow()) {
            float hr = s * 0.24f;
            holePaint.setShader(new RadialGradient(cx - hr * 0.25f, cy - hr * 0.25f, hr * 1.2f,
                    colors.hole(set), colors.dark(set), Shader.TileMode.CLAMP));
            holePaint.setAlpha(a);
            c.drawCircle(cx, cy, hr, holePaint);
            stroke.setColor(colors.light(set));
            stroke.setAlpha(Math.round(a * 0.8f));
            stroke.setStrokeWidth(Math.max(1f, s * 0.03f));
            c.drawCircle(cx, cy, hr, stroke);
        }
    }

    private static void shape(Canvas c, Piece p, RectF r, float corner, Paint paint) {
        if (p.isRound()) c.drawOval(r, paint);
        else c.drawRoundRect(r, corner, corner, paint);
    }
}
