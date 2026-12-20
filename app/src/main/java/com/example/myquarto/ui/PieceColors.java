package com.example.myquarto.ui;

import android.graphics.Color;

/**
 * I colori dei due set di pezzi, ricavati da una tinta (0..360) scelta dall'utente.
 * Per evitare set indistinguibili si confrontano i colori nello spazio CIELAB (ΔE76).
 */
public final class PieceColors {
    public static final float DEFAULT_HUE_A = 28f;   // arancione, come i pezzi del logo
    public static final float DEFAULT_HUE_B = 155f;  // verde
    /** Sotto questa distanza percettiva i due set sono considerati troppo simili. */
    public static final double MIN_DELTA_E = 32;

    public final float hueA, hueB;
    private final int[] base = new int[2], light = new int[2], dark = new int[2], hole = new int[2];

    public PieceColors(float hueA, float hueB) {
        this.hueA = hueA;
        this.hueB = hueB;
        fill(0, hueA);
        fill(1, hueB);
    }

    public static PieceColors defaults() {
        return new PieceColors(DEFAULT_HUE_A, DEFAULT_HUE_B);
    }

    private void fill(int set, float hue) {
        base[set] = baseColor(hue);
        light[set] = Color.HSVToColor(new float[]{hue, 0.38f, 1.0f});
        dark[set] = Color.HSVToColor(new float[]{hue, 0.85f, 0.55f});
        hole[set] = Color.HSVToColor(new float[]{hue, 0.9f, 0.28f});
    }

    public static int baseColor(float hue) {
        return Color.HSVToColor(new float[]{hue, 0.72f, 0.90f});
    }

    /** set 0 = colore A (pezzi "chiari"), 1 = colore B (pezzi "scuri"). */
    public int base(int set) { return base[set]; }

    public int light(int set) { return light[set]; }

    public int dark(int set) { return dark[set]; }

    public int hole(int set) { return hole[set]; }

    public boolean tooSimilar() {
        return tooSimilar(hueA, hueB);
    }

    public static boolean tooSimilar(float hueA, float hueB) {
        return deltaE(baseColor(hueA), baseColor(hueB)) < MIN_DELTA_E;
    }

    // ------------------------------------------------------------ CIELAB

    public static double deltaE(int c1, int c2) {
        double[] a = toLab(c1), b = toLab(c2);
        double dl = a[0] - b[0], da = a[1] - b[1], db = a[2] - b[2];
        return Math.sqrt(dl * dl + da * da + db * db);
    }

    static double[] toLab(int color) {
        double r = lin(Color.red(color) / 255.0), g = lin(Color.green(color) / 255.0), b = lin(Color.blue(color) / 255.0);
        double x = (r * 0.4124 + g * 0.3576 + b * 0.1805) / 0.95047;
        double y = (r * 0.2126 + g * 0.7152 + b * 0.0722);
        double z = (r * 0.0193 + g * 0.1192 + b * 0.9505) / 1.08883;
        double fx = f(x), fy = f(y), fz = f(z);
        return new double[]{116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)};
    }

    private static double lin(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double f(double t) {
        return t > 0.008856 ? Math.cbrt(t) : (7.787 * t + 16.0 / 116);
    }
}
