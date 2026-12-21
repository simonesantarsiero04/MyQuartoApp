// Strumenti comuni: testi (IT/EN), preferenze, icone, finestre di dialogo, messaggi, navigazione.
import { STRINGS } from "./strings.js";
import { DEFAULT_MASK } from "./game.js";
import { PieceColors, DEFAULT_HUE_A, DEFAULT_HUE_B } from "./render.js";
import { CONTACT } from "./contact.js";

export const VERSION = "2.0";
export const APP_URL = "https://simonesantarsiero04.github.io/MyQuartoApp/";
export const APK_URL = "https://github.com/simonesantarsiero04/MyQuartoApp/releases/latest/download/Quarto.apk";
/** Indirizzo per "Contattaci" (in contact.js); se è vuoto la voce non compare. */
export const CONTACT_EMAIL = CONTACT;

// ------------------------------------------------------------------ preferenze

const store = {
  get(k, def) {
    try {
      const v = localStorage.getItem("quarto." + k);
      return v === null ? def : JSON.parse(v);
    } catch {
      return def;
    }
  },
  set(k, v) {
    try { localStorage.setItem("quarto." + k, JSON.stringify(v)); } catch { /* modalità privata */ }
  },
};

export const prefs = {
  colors: () => new PieceColors(store.get("hueA", DEFAULT_HUE_A), store.get("hueB", DEFAULT_HUE_B)),
  setColors: (a, b) => { store.set("hueA", a); store.set("hueB", b); },
  conditions: () => store.get("conditions", DEFAULT_MASK) || DEFAULT_MASK,
  setConditions: (m) => store.set("conditions", m),
  timerEnabled: () => store.get("timer", false),
  timerMinutes: () => store.get("timerMinutes", 3),
  setTimer: (on, min) => { store.set("timer", on); store.set("timerMinutes", min); },
  aiLevel: () => Math.max(0, Math.min(4, store.get("aiLevel5", 2))),
  setAiLevel: (l) => store.set("aiLevel5", l),
  onlineConditions: () => store.get("onlineConditions", DEFAULT_MASK) || DEFAULT_MASK,
  onlineRated: () => store.get("onlineRated", true),
  onlinePublic: () => store.get("onlinePublic", true),
  onlineMinutes: () => store.get("onlineMinutes", 5),
  setOnline: (mask, rated, pub, minutes) => {
    store.set("onlineConditions", mask); store.set("onlineRated", rated);
    store.set("onlinePublic", pub); store.set("onlineMinutes", minutes);
  },
  lang: () => store.get("lang", null),
  setLang: (l) => store.set("lang", l),
};

// ------------------------------------------------------------------ testi

export function lang() {
  const saved = prefs.lang();
  if (saved === "it" || saved === "en") return saved;
  return (navigator.language || "en").toLowerCase().startsWith("it") ? "it" : "en";
}

function format(s, args) {
  let i = 0;
  return s.replace(/%(?:(\d+)\$)?([sd])/g, (m, n) => {
    const v = args[n ? Number(n) - 1 : i++];
    return v === undefined ? m : String(v);
  });
}

/** Testo tradotto con gli argomenti (%1$s, %1$d come su Android). */
export function t(name, ...args) {
  const v = STRINGS[lang()][name] ?? STRINGS.en[name];
  if (v === undefined) return name;
  return typeof v === "string" ? format(v, args) : v;
}

export function plural(name, n) {
  const v = STRINGS[lang()][name] || STRINGS.en[name];
  return format(n === 1 ? v.one : v.other || v.one, [n]);
}

export function esc(s) {
  return String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
}

// ------------------------------------------------------------------ icone (Material)

const P = {
  account: "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 4c1.93 0 3.5 1.57 3.5 3.5S13.93 13 12 13s-3.5-1.57-3.5-3.5S10.07 6 12 6zm0 14c-2.03 0-4.43-.82-6.14-2.88C7.55 15.8 9.68 15 12 15s4.45.8 6.14 2.12C16.43 19.18 14.03 20 12 20z",
  more: "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z",
  back: "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
  computer: "M15 9H9v6h6V9zm-2 4h-2v-2h2v2zm8-2V9h-2V7c0-1.1-.9-2-2-2h-2V3h-2v2h-2V3H9v2H7c-1.1 0-2 .9-2 2v2H3v2h2v2H3v2h2v2c0 1.1.9 2 2 2h2v2h2v-2h2v2h2v-2h2c1.1 0 2-.9 2-2v-2h2v-2h-2v-2h2zm-4 6H7V7h10v10z",
  people: "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z",
  online: "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z",
  settings: "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.870c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z",
  info: "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z",
  share: "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z",
  mail: "M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z",
  undo: "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 3.160-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z",
  replay: "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8z",
  flag: "M14.4 6L14 4H5v17h2v-7h5.6l.4 2h7V6z",
  trophy: "M19 5h-2V3H7v2H5c-1.1 0-2 .9-2 2v1c0 2.55 1.92 4.63 4.39 4.94.63 1.5 1.98 2.63 3.61 2.96V19H7v2h10v-2h-4v-3.1c1.63-.33 2.98-1.46 3.61-2.96C19.08 12.63 21 10.55 21 8V7c0-1.1-.9-2-2-2zM5 8V7h2v3.82C5.84 10.4 5 9.3 5 8zm14 0c0 1.3-.84 2.4-2 2.82V7h2v1z",
  draw: "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm5 12H7v-2h10v2zm0-4H7V8h10v2z",
  timer: "M15 1H9v2h6V1zm-4 13h2V8h-2v6zm8.03-6.61l1.42-1.42c-.43-.51-.9-.99-1.41-1.41l-1.42 1.42C16.07 4.74 14.12 4 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9 9-4.03 9-9c0-2.12-.74-4.07-1.97-5.61zM12 20c-3.87 0-7-3.13-7-7s3.13-7 7-7 7 3.13 7 7-3.13 7-7 7z",
  search: "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
  edit: "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
  personAdd: "M15 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm-9-2V7H4v3H1v2h3v3h2v-3h3v-2H6zm9 4c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z",
  refresh: "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z",
  chevron: "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z",
  install: "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z",
  person: "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z",
  palette: "M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9c-.83 0-1.5-.67-1.5-1.5S5.67 9 6.5 9 8 9.67 8 10.5 7.33 12 6.5 12zm3-4C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5s1.5.67 1.5 1.5S10.33 8 9.5 8zm5 0c-.83 0-1.5-.67-1.5-1.5S13.67 5 14.5 5s1.5.67 1.5 1.5S15.33 8 14.5 8zm3 4c-.83 0-1.5-.67-1.5-1.5S16.67 9 17.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z",
  logout: "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z",
  close: "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z",
  copy: "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z",
};

export function icon(name, cls = "") {
  return `<svg class="icon ${cls}" viewBox="0 0 24 24" aria-hidden="true"><path d="${P[name] || ""}"/></svg>`;
}

export const GOOGLE_LOGO = `<svg class="icon google" viewBox="0 0 48 48" aria-hidden="true"><path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"/><path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.960-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"/><path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"/><path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.730-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"/></svg>`;

// ------------------------------------------------------------------ elementi

export function el(html) {
  const tpl = document.createElement("template");
  tpl.innerHTML = html.trim();
  return tpl.content.firstElementChild;
}

// ------------------------------------------------------------------ finestre di dialogo

/**
 * Finestra modale. buttons: [{label, value, kind: "text"|"filled"|"tonal", close, onClick, id}].
 * Restituisce {el, close, done, button}: `done` si risolve con il valore del pulsante premuto
 * (null se la finestra si chiude toccando fuori, quando è cancelable).
 */
export function dialog({ title = "", body = "", content = null, buttons = [{ label: t("action_ok"), value: true }], cancelable = true, wide = false, iconName = null }) {
  const overlay = el(`<div class="overlay"><div class="dialog ${wide ? "wide" : ""}" role="dialog" aria-modal="true">
      ${iconName ? `<div class="dialog-icon">${icon(iconName)}</div>` : ""}
      ${title ? `<h2 class="dialog-title">${esc(title)}</h2>` : ""}
      <div class="dialog-body">${body ? `<p class="dialog-text">${esc(body)}</p>` : ""}</div>
      <div class="dialog-buttons"></div></div></div>`);
  if (content) overlay.querySelector(".dialog-body").append(content);
  let resolve;
  const done = new Promise((r) => (resolve = r));
  const close = (v = null) => {
    if (!overlay.isConnected) return;
    overlay.classList.add("closing");
    setTimeout(() => overlay.remove(), 150);
    resolve(v);
  };
  const box = overlay.querySelector(".dialog-buttons");
  for (const b of buttons) {
    const btn = el(`<button class="btn ${b.kind || "text"}">${esc(b.label)}</button>`);
    btn.addEventListener("click", () => {
      if (b.onClick && b.onClick() === false) return;
      if (b.close !== false) close(b.value === undefined ? b.label : b.value);
    });
    if (b.id) btn.dataset.id = b.id;
    box.append(btn);
  }
  if (cancelable) overlay.addEventListener("click", (e) => { if (e.target === overlay) close(null); });
  document.body.append(overlay);
  return { el: overlay, close, done, button: (id) => box.querySelector(`[data-id="${id}"]`) };
}

export const alertDialog = (title, body, iconName) => dialog({ title, body, iconName }).done;

export async function confirmDialog(title, body, okLabel, cancelLabel = t("action_cancel")) {
  const v = await dialog({ title, body, buttons: [{ label: cancelLabel, value: false }, { label: okLabel, value: true }] }).done;
  return v === true;
}

/** Menu a comparsa sotto un pulsante: items [{label, iconName, onClick}]. */
export function popupMenu(anchor, items) {
  const r = anchor.getBoundingClientRect();
  const overlay = el(`<div class="menu-overlay"><div class="menu" role="menu"></div></div>`);
  const menu = overlay.firstElementChild;
  for (const it of items) {
    const b = el(`<button class="menu-item" role="menuitem">${it.iconName ? icon(it.iconName) : ""}<span>${esc(it.label)}</span></button>`);
    b.addEventListener("click", () => { overlay.remove(); it.onClick(); });
    menu.append(b);
  }
  overlay.addEventListener("click", (e) => { if (e.target === overlay) overlay.remove(); });
  document.body.append(overlay);
  menu.style.top = `${Math.min(r.bottom + 4, window.innerHeight - menu.offsetHeight - 8)}px`;
  menu.style.left = `${Math.max(8, Math.min(r.right - menu.offsetWidth, window.innerWidth - menu.offsetWidth - 8))}px`;
}

// ------------------------------------------------------------------ messaggi

let msgTimer = null;
/** Messaggio dell'app in basso (stesso stile della versione Android). duration in ms, 0 = finché non si chiude. */
export function showMessage(text, duration = 2000, action = null) {
  let box = document.getElementById("app-message");
  if (!box) {
    box = el(`<div id="app-message" class="app-message" role="status"><span class="msg-text"></span><button class="msg-action"></button></div>`);
    box.addEventListener("click", (e) => { if (!e.target.closest(".msg-action")) hideMessage(); });
    document.body.append(box);
  }
  box.querySelector(".msg-text").textContent = text;
  const a = box.querySelector(".msg-action");
  a.hidden = !action;
  if (action) {
    a.textContent = action.label;
    a.onclick = () => { hideMessage(); action.onClick(); };
  }
  clearTimeout(msgTimer);
  box.classList.add("show");
  if (duration > 0) msgTimer = setTimeout(hideMessage, duration);
}

export function hideMessage() {
  clearTimeout(msgTimer);
  document.getElementById("app-message")?.classList.remove("show");
}

export const currentMessage = () => {
  const b = document.getElementById("app-message");
  return b && b.classList.contains("show") ? b.querySelector(".msg-text").textContent : null;
};

// ------------------------------------------------------------------ condivisione

export async function shareText(text, url) {
  try {
    if (navigator.share) {
      await navigator.share(url ? { text, url } : { text });
      return;
    }
  } catch (e) {
    if (e && e.name === "AbortError") return;
  }
  try {
    await navigator.clipboard.writeText(url && !text.includes(url) ? `${text} ${url}` : text);
    showMessage(t("share_copied"), 2500);
  } catch {
    dialog({ title: t("menu_share"), body: text });
  }
}

// ------------------------------------------------------------------ navigazione

const screens = {};
let current = null;
let leaveGuard = null;

export function registerScreen(name, factory) { screens[name] = factory; }

/** La schermata mostrata ora ({el, destroy?, busy?…}). */
export const currentScreen = () => current;

/** Funzione async che restituisce false per impedire di lasciare la schermata (es. partita in corso). */
export function setLeaveGuard(fn) { leaveGuard = fn; }

export function navigate(name, params = {}, replace = false) {
  const state = { name, params };
  if (replace) history.replaceState(state, "", name === "home" ? "#" : "#" + name);
  else history.pushState(state, "", "#" + name);
  show(name, params);
}

export function goBack() {
  if (history.state && history.state.name !== "home") history.back();
  else navigate("home", {}, true);
}

function show(name, params) {
  const factory = screens[name] || screens.home;
  if (current && current.destroy) current.destroy();
  leaveGuard = null;
  hideMessage();
  document.querySelectorAll(".overlay, .menu-overlay").forEach((o) => o.remove());
  const root = document.getElementById("app");
  root.innerHTML = "";
  current = factory(params || {});
  root.append(current.el);
  if (current.mounted) current.mounted();
  window.scrollTo(0, 0);
}

let restoring = false;
window.addEventListener("popstate", async (e) => {
  if (restoring) { restoring = false; return; }
  if (leaveGuard) {
    const guard = leaveGuard;
    restoring = true;
    history.forward(); // si resta qui finché l'utente non conferma
    const ok = await guard();
    if (!ok) return;
    leaveGuard = null;
    navigate("home", {}, true);
    return;
  }
  const st = e.state || { name: "home", params: {} };
  show(st.name, st.params);
});

export function startRouter() {
  const name = location.hash.replace(/^#\/?/, "") || "home";
  history.replaceState({ name: "home", params: {} }, "", "#");
  show("home", {});
  // la partita non sopravvive a un ricaricamento: si riparte dalla home
  if (screens[name] && name !== "home" && name !== "game") navigate(name);
}

/** Barra in alto con freccia indietro e titolo. */
export function topBar(title, actionsHtml = "") {
  const bar = el(`<header class="topbar"><button class="icon-btn back" aria-label="Back">${icon("back")}</button>
    <h1 class="topbar-title">${esc(title)}</h1><div class="topbar-actions">${actionsHtml}</div></header>`);
  bar.querySelector(".back").addEventListener("click", () => goBack());
  return bar;
}

export function isStandalone() {
  return window.matchMedia("(display-mode: standalone)").matches || navigator.standalone === true;
}

export function isIos() {
  return /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
}
