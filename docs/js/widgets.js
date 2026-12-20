// Componenti riutilizzabili: scelta delle condizioni di vittoria, barra delle tinte, mini scacchiere.
import { PATTERNS, PRESETS, presetOf, isEnabled, maskOf, patternsOf, exampleLine, LINES } from "./game.js";
import { BoardView, hsv } from "./render.js";
import { t, plural, esc, el, showMessage, prefs } from "./core.js";

export const PATTERN_NAME = {
  ROW: "win_rows", COLUMN: "win_cols", DIAGONAL: "win_diag", SQUARE_2x2: "win_2x2",
  SQUARE_3x3: "win_3x3", SQUARE_4x4: "win_4x4", RHOMBUS: "win_rhombus",
};
const PRESET_NAME = { CLASSIC: "preset_classic", SQUARES_2x2: "preset_2x2", SQUARES_3x3: "preset_3x3", TOTAL: "preset_total" };

export const presetName = (p) => t(PRESET_NAME[p.id]);
/** Nome breve delle condizioni: il preset oppure "Personalizzata". */
export const shortName = (mask) => { const p = presetOf(mask); return p ? presetName(p) : t("preset_custom"); };

/** Elenco delle famiglie attive, es. "Righe, colonne, diagonali, vertici della scacchiera". */
export function summary(mask) {
  return patternsOf(mask).map((p, i) => {
    const n = t(PATTERN_NAME[p]);
    return i ? n.charAt(0).toLowerCase() + n.slice(1) : n;
  }).join(", ");
}

/** Testo di una vittoria, es. "Tutti piccoli e forati". */
export function winText(w) {
  const parts = [];
  const shares = (a) => (w.sharedMask & (1 << a)) !== 0;
  const val = (a) => (w.sharedValues >> a) & 1;
  if (shares(0)) parts.push(t(val(0) ? "attr_small" : "attr_large"));
  if (shares(1)) parts.push(t(val(1) ? "attr_round" : "attr_square"));
  if (shares(2)) parts.push(t("attr_color"));
  if (shares(3)) parts.push(t(val(3) ? "attr_hollow" : "attr_solid"));
  const and = ` ${t("attr_and")} `;
  const text = parts.map((p, i) => (i === 0 ? p : (i === parts.length - 1 ? and : ", ") + p)).join("");
  return t("win_all_format", text);
}

/** Mini scacchiera con linee d'esempio (si ridisegna quando entra nella pagina). */
export function miniBoard(lines, size, colors = prefs.colors()) {
  const c = el(`<canvas class="mini-board" style="width:${size}px;height:${size}px"></canvas>`);
  const v = new BoardView(c, colors);
  v.demoLines = lines;
  requestAnimationFrame(() => v.draw());
  c.boardView = v;
  return c;
}

/**
 * Tendina Classica / 2×2 / 3×3 / Totale / Personalizzata e sotto gli interruttori delle famiglie,
 * sempre visibili: con un preset mostrano quali sono attive ma sono bloccati.
 */
export function conditionsPicker(initialMask, onChange = () => {}) {
  const root = el(`<div class="cond-picker">
      <label class="field"><span class="field-label">${esc(t("conditions_title"))}</span>
        <select class="select preset"></select></label>
      <div class="cond-rows"></div></div>`);
  const select = root.querySelector(".preset");
  PRESETS.forEach((p, i) => select.append(new Option(presetName(p), String(i))));
  select.append(new Option(t("preset_custom"), "custom"));
  const custom = new Set(patternsOf(initialMask || PRESETS[0].mask));
  const rows = {};
  for (const p of PATTERNS) {
    const n = LINES[p].length;
    const row = el(`<label class="cond-row"><span class="cond-icon"></span>
        <span class="cond-text"><span class="cond-name">${esc(t(PATTERN_NAME[p]))}</span>
        <span class="cond-count">${esc(plural("win_count", n))}</span></span>
        <input type="checkbox" class="switch" role="switch"></label>`);
    row.querySelector(".cond-icon").append(miniBoard([exampleLine(p)], 48));
    const sw = row.querySelector("input");
    sw.addEventListener("change", () => {
      if (!sw.checked && custom.size === 1) {
        sw.checked = true;
        showMessage(t("settings_need_one_condition"));
        return;
      }
      sw.checked ? custom.add(p) : custom.delete(p);
      onChange(api.mask());
    });
    rows[p] = row;
    root.querySelector(".cond-rows").append(row);
  }
  const isCustom = () => select.value === "custom";
  function refresh() {
    for (const p of PATTERNS) {
      const sw = rows[p].querySelector("input");
      sw.checked = custom.has(p);
      sw.disabled = !isCustom();
      rows[p].classList.toggle("locked", !isCustom());
    }
  }
  select.addEventListener("change", () => {
    if (!isCustom()) {
      custom.clear();
      patternsOf(PRESETS[Number(select.value)].mask).forEach((p) => custom.add(p));
    }
    refresh();
    onChange(api.mask());
  });
  const api = {
    el: root,
    mask: () => (isCustom() ? maskOf([...custom]) : PRESETS[Number(select.value)].mask),
    set(mask) {
      custom.clear();
      patternsOf(mask).forEach((p) => custom.add(p));
      const p = presetOf(mask);
      select.value = p ? String(PRESETS.indexOf(p)) : "custom";
      refresh();
    },
  };
  api.set(initialMask || PRESETS[0].mask);
  return api;
}

/** Barra arcobaleno per scegliere una tinta (0..360). */
export function hueBar(hue, onChange) {
  const root = el(`<div class="hue-bar" role="slider" aria-valuemin="0" aria-valuemax="360" tabindex="0"><div class="hue-thumb"></div></div>`);
  const thumb = root.firstElementChild;
  let value = hue;
  const paint = () => {
    thumb.style.left = `${(value / 360) * 100}%`;
    const [r, g, b] = hsv(value, 0.72, 0.9);
    thumb.style.background = `rgb(${r},${g},${b})`;
    root.setAttribute("aria-valuenow", String(Math.round(value)));
  };
  const fromEvent = (e) => {
    const r = root.getBoundingClientRect();
    value = Math.max(0, Math.min(360, ((e.clientX - r.left) / r.width) * 360));
    paint();
    onChange(value);
  };
  root.addEventListener("pointerdown", (e) => { root.setPointerCapture(e.pointerId); fromEvent(e); });
  root.addEventListener("pointermove", (e) => { if (root.hasPointerCapture(e.pointerId)) fromEvent(e); });
  root.addEventListener("keydown", (e) => {
    if (e.key === "ArrowLeft" || e.key === "ArrowRight") {
      value = Math.max(0, Math.min(360, value + (e.key === "ArrowLeft" ? -5 : 5)));
      paint();
      onChange(value);
    }
  });
  paint();
  return { el: root, set(v) { value = v; paint(); } };
}

export { isEnabled };
