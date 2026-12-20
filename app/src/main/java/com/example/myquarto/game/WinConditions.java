package com.example.myquarto.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Le famiglie di linee vincenti attive in una partita. Immutabile. */
public final class WinConditions {
    public static final WinConditions DEFAULT = new WinConditions(EnumSet.of(
            WinPattern.ROW, WinPattern.COLUMN, WinPattern.DIAGONAL,
            WinPattern.SQUARE_2x2, WinPattern.SQUARE_4x4));

    public static final WinConditions ALL = new WinConditions(EnumSet.allOf(WinPattern.class));

    private final Set<WinPattern> patterns;
    private final List<WinLine> lines;

    public WinConditions(Set<WinPattern> patterns) {
        EnumSet<WinPattern> copy = patterns.isEmpty() ? EnumSet.noneOf(WinPattern.class) : EnumSet.copyOf(patterns);
        this.patterns = Collections.unmodifiableSet(copy);
        List<WinLine> l = new ArrayList<>();
        for (WinPattern p : copy) l.addAll(p.lines());
        this.lines = Collections.unmodifiableList(l);
    }

    public static WinConditions of(WinPattern... patterns) {
        EnumSet<WinPattern> s = EnumSet.noneOf(WinPattern.class);
        Collections.addAll(s, patterns);
        return new WinConditions(s);
    }

    public boolean isEnabled(WinPattern p) {
        return patterns.contains(p);
    }

    public Set<WinPattern> patterns() {
        return patterns;
    }

    /** Tutte le linee vincenti attive, nell'ordine delle famiglie. */
    public List<WinLine> lines() {
        return lines;
    }

    public boolean isEmpty() {
        return patterns.isEmpty();
    }

    /** Bitmask (bit = ordinal) per salvare/condividere le impostazioni. */
    public int toMask() {
        int m = 0;
        for (WinPattern p : patterns) m |= 1 << p.ordinal();
        return m;
    }

    public static WinConditions fromMask(int mask) {
        EnumSet<WinPattern> s = EnumSet.noneOf(WinPattern.class);
        for (WinPattern p : WinPattern.values()) if ((mask & (1 << p.ordinal())) != 0) s.add(p);
        return new WinConditions(s);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WinConditions && ((WinConditions) o).patterns.equals(patterns);
    }

    @Override
    public int hashCode() {
        return patterns.hashCode();
    }

    @Override
    public String toString() {
        return patterns.toString();
    }
}
