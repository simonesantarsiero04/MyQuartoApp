package com.example.myquarto.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.myquarto.R;
import com.example.myquarto.databinding.ItemConditionBinding;
import com.example.myquarto.databinding.ViewConditionsPickerBinding;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.game.WinPattern;
import com.example.myquarto.game.WinPreset;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Scelta delle condizioni di vittoria: una tendina con Classic, 2x2, 3x3, Totale e
 * Personalizzato, e sotto gli interruttori delle singole famiglie di linee, sempre visibili:
 * con un preset mostrano quali sono attive ma sono bloccati, con Personalizzato si possono cambiare.
 */
public final class ConditionsPicker {
    public interface Listener {
        void onChanged(WinConditions conditions);
    }

    private final Context context;
    private final ViewConditionsPickerBinding b;
    private final Map<WinPattern, ItemConditionBinding> rows = new EnumMap<>(WinPattern.class);
    private final Set<WinPattern> custom = EnumSet.noneOf(WinPattern.class);
    /** Voce scelta nella tendina: 0..3 i preset, 4 personalizzato. */
    private int choice;
    @Nullable
    private Listener listener;

    public ConditionsPicker(ViewGroup parent, WinConditions initial) {
        context = parent.getContext();
        b = ViewConditionsPickerBinding.inflate(LayoutInflater.from(context), parent, true);
        List<String> items = new ArrayList<>();
        for (WinPreset p : WinPreset.values()) items.add(context.getString(presetName(p)));
        items.add(context.getString(R.string.preset_custom));
        b.preset.setSimpleItems(items.toArray(new String[0]));
        b.preset.setOnItemClickListener((parentView, view, position, id) -> select(position, true));

        for (WinPattern p : WinPattern.values()) {
            ItemConditionBinding row = ItemConditionBinding.inflate(LayoutInflater.from(context), b.customRows, true);
            row.conditionName.setText(WinText.patternName(p));
            row.conditionCount.setText(context.getResources().getQuantityString(R.plurals.win_count, p.lines().size(), p.lines().size()));
            row.conditionIcon.setDemoLines(Collections.singletonList(WinText.exampleLine(p)));
            row.conditionSwitch.setOnCheckedChangeListener((sw, checked) -> {
                if (checked == custom.contains(p)) return;
                if (!checked && custom.size() == 1) {
                    sw.setChecked(true);
                    Toast.makeText(context, R.string.settings_need_one_condition, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (checked) custom.add(p);
                else custom.remove(p);
                changed();
            });
            row.getRoot().setOnClickListener(v -> {
                if (isCustom()) row.conditionSwitch.toggle();
            });
            rows.put(p, row);
        }
        setConditions(initial);
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    public View getRoot() {
        return b.getRoot();
    }

    public void setConditions(WinConditions c) {
        custom.clear();
        custom.addAll(c.isEmpty() ? WinPreset.DEFAULT.conditions.patterns() : c.patterns());
        WinPreset preset = WinPreset.of(c);
        select(preset == null ? WinPreset.values().length : preset.ordinal(), false);
    }

    public WinConditions getConditions() {
        return choice < WinPreset.values().length ? WinPreset.values()[choice].conditions : new WinConditions(custom);
    }

    /** Seleziona la voce della tendina (posizione) e aggiorna testo, riepilogo e interruttori. */
    void select(int position, boolean fromUser) {
        choice = position;
        b.preset.setText(b.preset.getAdapter().getItem(position).toString(), false);
        boolean isCustom = position >= WinPreset.values().length;
        if (!isCustom && fromUser) {
            // passando a personalizzato si parte dall'ultimo preset scelto
            custom.clear();
            custom.addAll(WinPreset.values()[position].conditions.patterns());
        }
        // le righe restano sempre visibili; con un preset mostrano lo stato ma non si possono cambiare
        for (Map.Entry<WinPattern, ItemConditionBinding> e : rows.entrySet()) {
            ItemConditionBinding row = e.getValue();
            row.conditionSwitch.setChecked(custom.contains(e.getKey()));
            row.conditionSwitch.setClickable(isCustom);
            row.conditionSwitch.setFocusable(isCustom);
            row.conditionSwitch.setAlpha(isCustom ? 1f : 0.7f);
            row.getRoot().setClickable(isCustom);
            row.getRoot().setFocusable(isCustom);
        }
        if (fromUser) changed();
    }

    boolean isCustom() {
        return choice >= WinPreset.values().length;
    }

    private void changed() {
        if (listener != null) listener.onChanged(getConditions());
    }

    public static int presetName(WinPreset p) {
        switch (p) {
            case CLASSIC: return R.string.preset_classic;
            case SQUARES_2x2: return R.string.preset_2x2;
            case SQUARES_3x3: return R.string.preset_3x3;
            default: return R.string.preset_total;
        }
    }

    /** Nome breve delle condizioni: il nome del preset oppure "Personalizzato". */
    public static String shortName(Context c, WinConditions wc) {
        WinPreset p = WinPreset.of(wc);
        return c.getString(p == null ? R.string.preset_custom : presetName(p));
    }

    /** Elenco delle famiglie attive, es. "Righe, colonne, diagonali, angoli". */
    public static String summary(Context c, WinConditions wc) {
        StringBuilder sb = new StringBuilder();
        for (WinPattern p : WinPattern.values()) {
            if (!wc.isEnabled(p)) continue;
            String name = c.getString(WinText.patternName(p));
            if (sb.length() > 0) {
                sb.append(", ");
                name = name.substring(0, 1).toLowerCase(java.util.Locale.ROOT) + name.substring(1);
            }
            sb.append(name);
        }
        return sb.toString();
    }
}
