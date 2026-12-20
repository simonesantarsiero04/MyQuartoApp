package com.example.myquarto.ui;

import android.content.Context;

import com.example.myquarto.R;
import com.example.myquarto.game.Win;
import com.example.myquarto.game.WinLine;
import com.example.myquarto.game.WinPattern;

import java.util.ArrayList;
import java.util.List;

/** Descrizioni leggibili delle vittorie e delle famiglie di linee vincenti. */
public final class WinText {
    private WinText() {
    }

    /** Es. "Tutti piccoli e forati". */
    public static String attributes(Context ctx, Win w) {
        List<String> parts = new ArrayList<>();
        if (w.shares(0)) parts.add(ctx.getString(w.sharedValue(0) == 1 ? R.string.attr_small : R.string.attr_large));
        if (w.shares(1)) parts.add(ctx.getString(w.sharedValue(1) == 1 ? R.string.attr_round : R.string.attr_square));
        if (w.shares(2)) parts.add(ctx.getString(R.string.attr_color));
        if (w.shares(3)) parts.add(ctx.getString(w.sharedValue(3) == 1 ? R.string.attr_hollow : R.string.attr_solid));
        StringBuilder sb = new StringBuilder();
        String and = " " + ctx.getString(R.string.attr_and) + " ";
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(i == parts.size() - 1 ? and : ", ");
            sb.append(parts.get(i));
        }
        return ctx.getString(R.string.win_all_format, sb.toString());
    }

    public static int patternName(WinPattern p) {
        switch (p) {
            case ROW: return R.string.win_rows;
            case COLUMN: return R.string.win_cols;
            case DIAGONAL: return R.string.win_diag;
            case SQUARE_2x2: return R.string.win_2x2;
            case SQUARE_3x3: return R.string.win_3x3;
            case SQUARE_4x4: return R.string.win_4x4;
            default: return R.string.win_rhombus;
        }
    }

    /** Una linea d'esempio da mostrare nelle illustrazioni di ciascuna famiglia. */
    public static WinLine exampleLine(WinPattern p) {
        List<WinLine> lines = p.lines();
        switch (p) {
            case ROW: return lines.get(1);
            case COLUMN: return lines.get(2);
            case SQUARE_2x2: return lines.get(4);
            case RHOMBUS: return lines.get(2); // centro b2: a2, b1, c2, b3 (l'esempio del README)
            default: return lines.get(0);
        }
    }
}
