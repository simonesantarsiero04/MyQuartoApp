// Avvio dell'app web: home, impostazioni, Come si gioca, profilo, amici, finestre di nuova partita,
// inviti, installazione. La partita è in gamescreen.js, Firebase in online.js (caricato quando serve).
import {
  t, plural, esc, el, icon, GOOGLE_LOGO, dialog, alertDialog, popupMenu, showMessage, shareText,
  registerScreen, navigate, startRouter, topBar, prefs, lang, VERSION, APP_URL, APK_URL,
  CONTACT_EMAIL, isStandalone, isIos, currentScreen,
} from "./core.js";
import { PRESETS, PATTERNS, LINES, exampleLine, findAll, DEFAULT_MASK, AI_ELO, EMPTY } from "./game.js";
import { PieceColors, BoardView, drawPieceCanvas, DEFAULT_HUE_A, DEFAULT_HUE_B } from "./render.js";
import { conditionsPicker, hueBar, miniBoard, presetName, summary, shortName, PATTERN_NAME } from "./widgets.js";
import { gameScreen, levelLabel, timeLabel } from "./gamescreen.js";

const SOURCE_URL = "https://github.com/simonesantarsiero04/MyQuartoApp";
const TIME_OPTIONS = [1, 3, 5, 10, 15, 30, 0];
const NAME_MIN = 3, NAME_MAX = 20;

document.documentElement.lang = lang();
document.title = t("app_name");

// ------------------------------------------------------------------ Firebase (caricato al bisogno)

let netPromise = null;
/** Il modulo online.js (Firebase). Si carica la prima volta che serve. */
function net() {
  if (!netPromise) {
    netPromise = import("./online.js").then((m) => {
      m.onUser((u) => {
        userChanged(u);
      });
      return m;
    });
    netPromise.catch(() => { netPromise = null; });
  }
  return netPromise;
}
let user = null;
let authKnown = false;
const userCallbacks = new Set();
function userChanged(u) {
  user = u;
  authKnown = true;
  try { localStorage.setItem("quarto.signedIn", u ? "1" : "0"); } catch { /* */ }
  if (u) startInvites();
  else stopInvites();
  userCallbacks.forEach((cb) => cb(u));
}
const wasSignedIn = () => { try { return localStorage.getItem("quarto.signedIn") === "1"; } catch { return false; } };

async function signIn() {
  if (!navigator.onLine) { alertDialog(t("profile_login_error_title"), t("offline_online")); return null; }
  try {
    const m = await net();
    return await m.signIn();
  } catch (e) {
    const code = (e && e.code) || (e && e.message) || "?";
    if (code === "auth/popup-closed-by-user" || code === "auth/cancelled-popup-request") return null;
    if (code === "auth/popup-blocked") alertDialog(t("profile_login_error_title"), t("profile_login_popup"));
    else alertDialog(t("profile_login_error_title"), t("profile_login_error", code.replace("auth/", "")));
    return null;
  }
}

// ------------------------------------------------------------------ inviti degli amici

let stopInviteWatch = null;
const pendingInvites = new Map();
const inviteDialogs = new Map();

async function startInvites() {
  if (stopInviteWatch) return;
  const m = await net();
  stopInviteWatch = m.watchInvites((inv) => {
    pendingInvites.set(inv.fromUid, inv);
    showInvites();
  }, (from) => {
    pendingInvites.delete(from);
    const d = inviteDialogs.get(from);
    inviteDialogs.delete(from);
    if (d) d.close();
  });
}

function stopInvites() {
  if (stopInviteWatch) stopInviteWatch();
  stopInviteWatch = null;
  pendingInvites.clear();
}

/** Mostra gli inviti in attesa, se non si sta giocando una partita. */
function showInvites() {
  const scr = currentScreen();
  if (scr && scr.busy && scr.busy()) return;
  for (const inv of pendingInvites.values()) {
    if (inviteDialogs.has(inv.fromUid) && inviteDialogs.get(inv.fromUid).el.isConnected) continue;
    const msg = t("invite_message", inv.name, inv.elo, t(inv.rated ? "mode_rated_lower" : "mode_friendly_lower"),
      shortName(inv.conditions), timeLabel(inv.minutes));
    const d = dialog({
      title: t("invite_title", inv.name), body: msg, iconName: "online", cancelable: false,
      buttons: [
        { label: t("invite_decline"), onClick: () => net().then((m) => m.dismissInvite(inv.fromUid)) },
        {
          label: t("invite_accept"), kind: "filled", onClick: () => {
            net().then((m) => m.dismissInvite(inv.fromUid));
            pendingInvites.delete(inv.fromUid);
            setTimeout(() => navigate("game", { mode: "online", code: inv.code }), 0);
          },
        },
      ],
    });
    d.done.then(() => inviteDialogs.delete(inv.fromUid));
    inviteDialogs.set(inv.fromUid, d);
  }
}

// ------------------------------------------------------------------ installazione

let installPrompt = null;
window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  installPrompt = e;
});

async function install() {
  if (isStandalone()) { alertDialog(t("menu_install"), t("install_done"), "install"); return; }
  if (installPrompt) {
    installPrompt.prompt();
    try { await installPrompt.userChoice; } catch { /* */ }
    installPrompt = null;
    return;
  }
  alertDialog(t("menu_install"), t(isIos() ? "install_message_ios" : "install_message_other"), "install");
}

// ------------------------------------------------------------------ finestre di nuova partita

function aiDialog() {
  let level = prefs.aiLevel();
  const content = el(`<div class="ai-dialog">
      <label class="field-label">${esc(t("dialog_difficulty"))}</label>
      <input type="range" min="0" max="4" step="1" class="slider" value="${level}">
      <div class="ai-level-name"></div><div class="ai-level-elo muted"></div></div>`);
  const slider = content.querySelector("input");
  const upd = () => {
    content.querySelector(".ai-level-name").textContent = levelLabel(level);
    content.querySelector(".ai-level-elo").textContent = t("ai_level_elo", AI_ELO[level]);
  };
  slider.addEventListener("input", () => { level = Number(slider.value); upd(); });
  upd();
  dialog({
    title: t("dialog_ai_title"), content, iconName: "computer",
    buttons: [{ label: t("action_cancel"), value: false }, {
      label: t("action_start"), kind: "filled", onClick: () => {
        prefs.setAiLevel(level);
        setTimeout(() => navigate("game", { mode: "ai", level }), 0);
      },
    }],
  });
}

async function onlineDialog() {
  if (!navigator.onLine) { alertDialog(t("menu_online"), t("offline_online"), "online"); return; }
  try {
    await net();
  } catch {
    alertDialog(t("menu_online"), t("offline_online"), "online");
    return;
  }
  if (!user) {
    const ok = await dialog({
      title: t("online_login_title"), body: t("online_login_message"), iconName: "account",
      buttons: [{ label: t("action_cancel"), value: false }, { label: t("profile_login"), value: true, kind: "filled" }],
    }).done;
    if (ok !== true) return;
    if (!(await signIn())) return;
  }
  onlineSetup(null, null);
}

/** "Gioca online": crea (condizioni, classificata/amichevole, tempo, pubblica) o partecipa. Con friendUid: sfida. */
function onlineSetup(friendUid, friendName) {
  const challenge = !!friendUid;
  const content = el(`<div class="online-dialog">
      <div class="tabs" ${challenge ? "hidden" : ""}>
        <button class="tab active" data-tab="create">${esc(t("dialog_online_tab_create"))}</button>
        <button class="tab" data-tab="join">${esc(t("dialog_online_tab_join"))}</button></div>
      <div class="pane pane-create">
        <div class="cond-host"></div>
        <div class="field"><span class="field-label">${esc(t("online_mode_title"))}</span>
          <div class="segmented"><button data-rated="1">${esc(t("online_mode_rated"))}</button><button data-rated="0">${esc(t("online_mode_friendly"))}</button></div>
          <div class="hint mode-hint"></div></div>
        <label class="field"><span class="field-label">${esc(t("time_title"))}</span><select class="select time"></select></label>
        <label class="switch-row public-row" ${challenge ? "hidden" : ""}><span>${esc(t("online_public"))}</span><input type="checkbox" class="switch public"></label>
        <div class="hint public-hint" ${challenge ? "hidden" : ""}></div>
      </div>
      <div class="pane pane-join" hidden>
        <div class="lobby-head"><span class="section-label">${esc(t("lobby_title"))}</span>
          <button class="icon-btn small lobby-refresh" title="${esc(t("lobby_refresh"))}">${icon("refresh")}</button></div>
        <div class="lobby-status muted"></div>
        <div class="lobby-list"></div>
        <label class="field"><span class="field-label">${esc(t("dialog_online_code"))}</span>
          <input class="input code-input" maxlength="6" autocapitalize="characters" autocomplete="off" spellcheck="false" placeholder="ABC123"></label>
        <div class="hint join-hint">${esc(t("dialog_online_join_hint"))}</div>
      </div></div>`);
  const q = (s) => content.querySelector(s);
  const picker = conditionsPicker(prefs.onlineConditions());
  q(".cond-host").append(picker.el);
  let ratedChoice = prefs.onlineRated();
  const pub = q(".public");
  pub.checked = prefs.onlinePublic();
  const hints = () => {
    content.querySelectorAll(".segmented button").forEach((b) => b.classList.toggle("active", (b.dataset.rated === "1") === ratedChoice));
    q(".mode-hint").textContent = t(ratedChoice ? "online_mode_rated_hint" : "online_mode_friendly_hint");
    q(".public-hint").textContent = t(pub.checked ? "online_public_hint" : "online_private_hint");
  };
  content.querySelectorAll(".segmented button").forEach((b) => b.addEventListener("click", () => { ratedChoice = b.dataset.rated === "1"; hints(); }));
  pub.addEventListener("change", hints);
  hints();
  const time = q(".time");
  TIME_OPTIONS.forEach((m) => time.append(new Option(timeLabel(m), String(m))));
  time.value = String(TIME_OPTIONS.includes(prefs.onlineMinutes()) ? prefs.onlineMinutes() : 5);

  let tab = "create";
  const d = dialog({
    title: challenge ? t("friends_challenge_title", friendName) : t("home_card_online_title"),
    content, wide: true, iconName: challenge ? null : "online",
    buttons: [
      { label: t("action_cancel"), value: false },
      { label: challenge ? t("friends_challenge") : t("action_create"), kind: "filled", id: "go", close: false, onClick: go },
    ],
  });

  function go() {
    if (tab === "create" || challenge) {
      const mask = picker.mask();
      const minutes = Number(time.value);
      const isPublic = !challenge && pub.checked;
      prefs.setOnline(mask, ratedChoice, challenge ? prefs.onlinePublic() : isPublic, minutes);
      d.close(true);
      setTimeout(() => navigate("game", {
        mode: "online", host: { conditions: mask, rated: ratedChoice, isPublic, inviteUid: friendUid, minutes },
      }), 0);
    } else {
      const code = q(".code-input").value.trim().toUpperCase();
      net().then((m) => {
        if (!m.isValidCode(code)) {
          q(".code-input").classList.add("error");
          q(".join-hint").classList.add("error");
          return;
        }
        d.close(true);
        setTimeout(() => navigate("game", { mode: "online", code }), 0);
      });
    }
  }

  content.querySelectorAll(".tab").forEach((b) => b.addEventListener("click", () => {
    tab = b.dataset.tab;
    content.querySelectorAll(".tab").forEach((x) => x.classList.toggle("active", x === b));
    q(".pane-create").hidden = tab !== "create";
    q(".pane-join").hidden = tab !== "join";
    d.button("go").textContent = t(tab === "create" ? "action_create" : "action_join");
    if (tab === "join") loadLobby();
  }));
  q(".code-input").addEventListener("input", (e) => {
    e.target.value = e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, "");
    e.target.classList.remove("error");
    q(".join-hint").classList.remove("error");
  });
  q(".code-input").addEventListener("keydown", (e) => { if (e.key === "Enter") go(); });
  q(".lobby-refresh").addEventListener("click", loadLobby);

  async function loadLobby() {
    const status = q(".lobby-status"), list = q(".lobby-list");
    status.textContent = t("profile_ranking_loading");
    list.innerHTML = "";
    let games;
    try {
      games = await (await net()).listLobby();
    } catch {
      status.textContent = t("lobby_error");
      return;
    }
    if (!d.el.isConnected) return;
    status.textContent = t(games.length ? "lobby_hint" : "lobby_empty");
    for (const g of games) {
      const row = el(`<button class="lobby-row">
          <span class="lobby-main"><span class="lobby-name">${esc(t("player_with_elo", g.name, g.elo))}</span>
          <span class="lobby-rules">${esc(timeLabel(g.minutes))} · ${esc(shortName(g.conditions))}<br><span class="muted">${esc(summary(g.conditions))}</span></span></span>
          <span class="chip ${g.rated ? "rated" : ""}">${esc(t(g.rated ? "online_mode_rated" : "online_mode_friendly"))}</span></button>`);
      row.addEventListener("click", () => {
        d.close(true);
        setTimeout(() => navigate("game", { mode: "online", code: g.code }), 0);
      });
      list.append(row);
    }
  }
}

// ------------------------------------------------------------------ menu della home

function aboutDialog() {
  dialog({
    title: t("about_title"), body: t("about_message", VERSION), iconName: "info",
    buttons: [
      { label: t("android_app"), onClick: () => window.open(APK_URL, "_blank", "noopener") },
      { label: t("about_source"), onClick: () => window.open(SOURCE_URL, "_blank", "noopener") },
      { label: t("action_ok"), kind: "filled" },
    ],
  });
}

function contactDialog() {
  dialog({
    title: t("menu_feedback"), body: t("feedback_message", CONTACT_EMAIL), iconName: "mail",
    buttons: [
      { label: t("action_cancel") },
      { label: t("feedback_open"), kind: "filled", onClick: () => { location.href = `mailto:${CONTACT_EMAIL}?subject=${encodeURIComponent(t("app_name"))}`; } },
    ],
  });
}

function moreMenu(anchor) {
  const items = [
    { label: t("menu_install"), iconName: "install", onClick: install },
    { label: t("menu_share"), iconName: "share", onClick: () => shareText(t("share_text", APP_URL)) },
  ];
  if (CONTACT_EMAIL) items.push({ label: t("menu_feedback"), iconName: "mail", onClick: contactDialog });
  items.push({ label: t("menu_about"), iconName: "info", onClick: aboutDialog });
  popupMenu(anchor, items);
}

function langMenu(anchor) {
  const set = (l) => {
    if (l === lang()) return;
    prefs.setLang(l);
    location.reload();
  };
  popupMenu(anchor, [
    { label: t("language_italian"), onClick: () => set("it") },
    { label: t("language_english"), onClick: () => set("en") },
  ]);
}

const flag = () => (lang() === "it" ? "🇮🇹" : "🇬🇧");

function avatarHtml(u, cls = "avatar-img") {
  return u && u.photoURL
    ? `<img class="${cls}" src="${esc(u.photoURL)}" alt="" referrerpolicy="no-referrer">`
    : icon("account");
}

// ------------------------------------------------------------------ home

registerScreen("home", () => {
  const root = el(`<div class="screen home">
    <header class="appbar">
      <button class="icon-btn profile-btn" aria-label="${esc(t("profile_title"))}">${icon("account")}</button>
      <h1 class="appbar-title">${esc(t("app_name"))}</h1>
      <button class="icon-btn flag-btn" aria-label="${esc(t("language"))}">${flag()}</button>
      <button class="icon-btn more-btn" aria-label="${esc(t("menu_more"))}">${icon("more")}</button>
    </header>
    <main class="home-body">
      <div class="hero"><img class="hero-logo" src="icons/logo.png" alt="">
        <div><div class="hero-title">${esc(t("app_name"))}</div><div class="hero-tagline">${esc(t("app_tagline"))}</div></div></div>
      <div class="home-cards">
        ${card("ai", "computer", "home_card_computer_title", "home_card_computer_desc")}
        ${card("local", "people", "home_card_local_title", "home_card_local_desc")}
        ${card("online", "online", "home_card_online_title", "home_card_online_desc")}
      </div>
      <div class="home-buttons">
        <button class="btn tonal big settings-btn">${icon("settings")}<span>${esc(t("menu_settings"))}</span></button>
        <button class="btn tonal big rules-btn">${icon("info")}<span>${esc(t("home_rules"))}</span></button>
      </div>
    </main></div>`);
  function card(id, ic, title, desc) {
    return `<button class="home-card" data-card="${id}"><span class="card-icon">${icon(ic)}</span>
      <span class="card-text"><span class="card-title">${esc(t(title))}</span><span class="card-desc">${esc(t(desc))}</span></span>
      <span class="card-chevron">${icon("chevron")}</span></button>`;
  }
  const q = (s) => root.querySelector(s);
  q('[data-card="ai"]').addEventListener("click", aiDialog);
  q('[data-card="local"]').addEventListener("click", () => navigate("game", { mode: "local" }));
  q('[data-card="online"]').addEventListener("click", onlineDialog);
  q(".settings-btn").addEventListener("click", () => navigate("settings"));
  q(".rules-btn").addEventListener("click", () => navigate("rules"));
  q(".profile-btn").addEventListener("click", () => navigate("profile"));
  q(".flag-btn").addEventListener("click", (e) => langMenu(e.currentTarget));
  q(".more-btn").addEventListener("click", (e) => moreMenu(e.currentTarget));
  const showUser = (u) => { q(".profile-btn").innerHTML = avatarHtml(u); };
  userCallbacks.add(showUser);
  if (authKnown) showUser(user);
  return {
    el: root,
    mounted() { setTimeout(showInvites, 300); },
    destroy() { userCallbacks.delete(showUser); },
  };
});

// ------------------------------------------------------------------ impostazioni

registerScreen("settings", () => {
  const root = el(`<div class="screen settings"><main class="page">
    <section class="card">
      <h2 class="card-heading">${icon("palette")}${esc(t("settings_colors"))}</h2>
      <p class="muted">${esc(t("settings_colors_desc"))}</p>
      <div class="set-row set-a"><span class="set-label">${esc(t("settings_set_a"))}</span><div class="set-bar"></div><div class="set-preview"></div></div>
      <div class="set-row set-b"><span class="set-label">${esc(t("settings_set_b"))}</span><div class="set-bar"></div><div class="set-preview"></div></div>
      <p class="warning too-similar" hidden>${esc(t("settings_colors_too_similar"))}</p>
      <button class="btn text colors-reset">${esc(t("settings_colors_reset"))}</button>
    </section>
    <section class="card">
      <h2 class="card-heading">${icon("trophy")}${esc(t("settings_win_conditions"))}</h2>
      <p class="muted">${esc(t("settings_win_conditions_desc"))}</p>
      <div class="cond-host"></div>
    </section>
    <section class="card">
      <h2 class="card-heading">${icon("timer")}${esc(t("settings_timer"))}</h2>
      <label class="switch-row"><span>${esc(t("settings_timer_enable"))}</span><input type="checkbox" class="switch timer-switch"></label>
      <p class="muted">${esc(t("settings_timer_desc"))}</p>
      <div class="timer-label"></div>
      <input type="range" class="slider timer-slider" min="1" max="15" step="1">
    </section></main></div>`);
  root.prepend(topBar(t("settings_title")));
  const q = (s) => root.querySelector(s);
  let { hueA, hueB } = prefs.colors();
  const previews = { a: [], b: [] };
  for (const [k, ids] of [["a", [0, 3, 9, 10]], ["b", [4, 7, 13, 14]]]) {
    for (const id of ids) {
      const c = el(`<canvas class="preview-piece"></canvas>`);
      c.dataset.id = id;
      previews[k].push(c);
      q(`.set-${k} .set-preview`).append(c);
    }
  }
  const drawPreviews = () => {
    const colors = new PieceColors(hueA, hueB);
    [...previews.a, ...previews.b].forEach((c) => drawPieceCanvas(c, Number(c.dataset.id), colors));
    q(".too-similar").hidden = !PieceColors.tooSimilar(hueA, hueB);
  };
  const save = () => { if (!PieceColors.tooSimilar(hueA, hueB)) prefs.setColors(hueA, hueB); };
  const barA = hueBar(hueA, (h) => { hueA = h; drawPreviews(); save(); });
  const barB = hueBar(hueB, (h) => { hueB = h; drawPreviews(); save(); });
  q(".set-a .set-bar").append(barA.el);
  q(".set-b .set-bar").append(barB.el);
  q(".colors-reset").addEventListener("click", () => {
    hueA = DEFAULT_HUE_A; hueB = DEFAULT_HUE_B;
    barA.set(hueA); barB.set(hueB);
    prefs.setColors(hueA, hueB);
    drawPreviews();
  });

  const picker = conditionsPicker(prefs.conditions(), (m) => prefs.setConditions(m));
  q(".cond-host").append(picker.el);

  const sw = q(".timer-switch"), sl = q(".timer-slider");
  sw.checked = prefs.timerEnabled();
  sl.value = String(Math.max(1, Math.min(15, prefs.timerMinutes())));
  const updTimer = () => {
    q(".timer-label").textContent = t("settings_timer_minutes", Number(sl.value));
    sl.disabled = !sw.checked;
    q(".timer-label").classList.toggle("disabled", !sw.checked);
  };
  sw.addEventListener("change", () => { prefs.setTimer(sw.checked, Number(sl.value)); updTimer(); });
  sl.addEventListener("input", () => { prefs.setTimer(sw.checked, Number(sl.value)); updTimer(); });
  updTimer();
  return { el: root, mounted: drawPreviews };
});

// ------------------------------------------------------------------ Come si gioca

const DEMO_MOVES = [[1, 0], [8, 2], [6, 13], [9, 7], [13, 4], [10, 11], [11, 14]];

registerScreen("rules", () => {
  const colors = prefs.colors();
  const root = el(`<div class="screen rules"><main class="page"></main></div>`);
  root.prepend(topBar(t("tutorial_title")));
  const page = root.querySelector(".page");
  const intro = esc(t("tutorial_intro", "\u0001")).replace("\u0001", `<b><i>${esc(t("tutorial_intro_one"))}</i></b>`);
  page.append(el(`<p class="rules-intro">${intro}</p>`));

  const section = (title, text) => {
    const s = el(`<section class="card rules-section"><h2 class="card-heading">${esc(t(title))}</h2>
      ${text ? `<p class="rules-text">${esc(t(text))}</p>` : ""}<div class="rules-body"></div></section>`);
    page.append(s);
    return s.querySelector(".rules-body");
  };
  const piece = (id, w = 40, h = 44) => {
    const c = el(`<canvas class="rules-piece" style="width:${w}px;height:${h}px"></canvas>`);
    c.dataset.id = id;
    return c;
  };

  // Gruppi possibili
  const grid = el(`<div class="pattern-grid"></div>`);
  for (const p of PATTERNS) {
    const all = LINES[p];
    let lines;
    if (p === "SQUARE_2x2" || p === "DIAGONAL" || p === "RHOMBUS" || p === "SQUARE_3x3") lines = all.length <= 9 ? all : [exampleLine(p)];
    else lines = [exampleLine(p)];
    const tile = el(`<div class="pattern-tile"><span class="pattern-name">${esc(t(PATTERN_NAME[p]))}</span>
      <span class="muted small">${esc(plural("win_count", all.length))}</span></div>`);
    tile.prepend(miniBoard(lines, 130, colors));
    grid.append(tile);
  }
  section("tutorial_patterns_title").append(grid);

  // I pezzi
  const pairs = el(`<div class="piece-pairs"></div>`);
  for (const pair of [[0, 1], [0, 2], [0, 4], [0, 8]]) {
    const g = el(`<div class="piece-pair"></div>`);
    pair.forEach((id) => g.append(piece(id, 36, 40)));
    pairs.append(g);
  }
  section("tutorial_pieces_title", "tutorial_pieces_text").append(pairs);

  // Il turno
  const row = el(`<div class="piece-row"></div>`);
  [3, 6, 9, 12, 15].forEach((id) => row.append(piece(id)));
  section("tutorial_turn_title", "tutorial_turn_text").append(row);

  // Chiamare Quarto!, con l'animazione
  const demoCanvas = el(`<canvas class="demo-board"></canvas>`);
  const caption = el(`<div class="demo-caption"></div>`);
  const qb = section("tutorial_quarto_title", "tutorial_quarto_text");
  qb.append(demoCanvas, caption);
  const demo = new BoardView(demoCanvas, colors);
  let step = 0, timer = null;
  const tick = () => {
    const board = new Array(16).fill(EMPTY);
    if (step > DEMO_MOVES.length) step = 0;
    const n = Math.min(step, DEMO_MOVES.length);
    for (let i = 0; i < n; i++) board[DEMO_MOVES[i][0]] = DEMO_MOVES[i][1];
    if (step === DEMO_MOVES.length) {
      demo.setBoard(board, -1);
      demo.setWins(findAll(board, DEFAULT_MASK));
      caption.textContent = t("button_quarto");
    } else {
      demo.setWins([]);
      demo.setBoard(board, n > 0 ? DEMO_MOVES[n - 1][0] : -1);
      caption.textContent = "";
    }
    const delay = step === DEMO_MOVES.length ? 2600 : 900;
    step++;
    timer = setTimeout(tick, delay);
  };

  // Le combinazioni pronte
  const pb = section("tutorial_presets_title", "tutorial_presets_text");
  for (const p of PRESETS) pb.append(el(`<p class="preset-line"><b>${esc(presetName(p))}</b>: ${esc(summary(p.mask))}</p>`));

  section("tutorial_modes_title", "tutorial_modes_text");
  page.append(el(`<p class="rules-tip"><b>${esc(t("tutorial_tip_label"))}</b> ${esc(t("tutorial_tip"))}</p>`));

  const drawAll = () => {
    page.querySelectorAll(".rules-piece").forEach((c) => drawPieceCanvas(c, Number(c.dataset.id), colors));
    page.querySelectorAll(".mini-board").forEach((c) => c.boardView.draw());
    demo.draw();
  };
  return {
    el: root,
    mounted() { drawAll(); tick(); },
    destroy() { clearTimeout(timer); demo.setWins([]); },
  };
});

// ------------------------------------------------------------------ profilo

registerScreen("profile", () => {
  const root = el(`<div class="screen profile"><main class="page">
    <section class="card profile-card"></section>
    <section class="card"><h2 class="card-heading">${icon("trophy")}${esc(t("profile_elo_title"))}</h2>
      <p class="muted">${esc(t("profile_elo_text"))}</p></section>
    <section class="card"><h2 class="card-heading">${icon("people")}${esc(t("friends_title"))}</h2>
      <p class="muted">${esc(t("friends_section_text"))}</p>
      <button class="btn tonal friends-btn">${icon("people")}<span>${esc(t("friends_open"))}</span></button></section>
    <section class="card"><h2 class="card-heading">${icon("online")}${esc(t("profile_ranking_title"))}</h2>
      <p class="muted">${esc(t("profile_ranking_text"))}</p>
      <div class="ranking-status muted"></div><div class="ranking-list"></div></section>
    </main></div>`);
  root.prepend(topBar(t("profile_title")));
  const q = (s) => root.querySelector(s);
  const card = q(".profile-card");
  let stopWatch = null;
  let rankingFor = null;

  q(".friends-btn").addEventListener("click", () => navigate("friends"));

  function guest() {
    card.innerHTML = `<div class="profile-head"><span class="profile-avatar">${icon("account")}</span>
      <div><div class="profile-name">${esc(t("profile_guest"))}</div><div class="muted">${esc(t("profile_guest_desc"))}</div></div></div>
      <button class="btn google-btn">${GOOGLE_LOGO}<span>${esc(t("profile_login"))}</span></button>`;
    card.querySelector(".google-btn").addEventListener("click", async () => {
      const u = await signIn();
      if (u) showMessage(t("profile_welcome", u.displayName || t("profile_player")), 2500);
    });
    q(".ranking-status").textContent = t("profile_ranking_login");
    q(".ranking-list").innerHTML = "";
    rankingFor = null;
  }

  function signedIn(u, m) {
    card.innerHTML = `<div class="profile-head"><span class="profile-avatar">${avatarHtml(u, "profile-photo")}</span>
      <div class="profile-who"><div class="profile-name-row"><span class="profile-name">${esc(displayNameOf(u))}</span>
        <button class="icon-btn small edit-name" title="${esc(t("profile_name_title"))}">${icon("edit")}</button></div>
        <div class="muted email"></div></div>
        <div class="profile-elo"><span class="elo-value">…</span><span class="muted small">ELO</span></div></div>
      <div class="profile-stats muted"></div>
      <button class="btn text logout-btn">${icon("logout")}<span>${esc(t("profile_logout"))}</span></button>`;
    card.querySelector(".email").textContent = u.email || "";
    let currentName = displayNameOf(u);
    card.querySelector(".edit-name").addEventListener("click", () => editName(u.uid, currentName, m));
    card.querySelector(".logout-btn").addEventListener("click", async () => {
      const ok = await dialog({
        title: t("profile_logout"), body: t("profile_logout_message"),
        buttons: [{ label: t("action_cancel"), value: false }, { label: t("profile_logout"), value: true, kind: "filled" }],
      }).done;
      if (ok === true) m.signOutUser();
    });
    if (stopWatch) stopWatch();
    stopWatch = m.watchPlayer(u.uid, (p) => {
      if (!p) return;
      currentName = p.name;
      card.querySelector(".profile-name").textContent = p.name;
      card.querySelector(".elo-value").textContent = String(p.elo);
      card.querySelector(".profile-stats").textContent = p.games > 0
        ? t("profile_stats", p.games, p.wins, p.draws, p.losses) : t("profile_no_games");
    });
    if (rankingFor !== u.uid) loadRanking(u.uid, m);
  }

  async function loadRanking(uid, m) {
    rankingFor = uid;
    const status = q(".ranking-status"), list = q(".ranking-list");
    status.textContent = t("profile_ranking_loading");
    list.innerHTML = "";
    let best;
    try {
      best = await m.ranking(50);
    } catch {
      status.textContent = t("profile_ranking_error");
      return;
    }
    if (rankingFor !== uid) return;
    status.textContent = best.length ? "" : t("profile_ranking_empty");
    best.forEach((p, i) => {
      list.append(el(`<div class="rank-row ${p.uid === uid ? "me" : ""}"><span class="rank-pos">${i < 3 ? ["🥇", "🥈", "🥉"][i] : i + 1}</span>
        <span class="rank-name">${esc(p.name)}</span><span class="rank-elo">${p.elo}</span></div>`));
    });
  }

  const onU = (u) => {
    if (!u) { if (stopWatch) stopWatch(); stopWatch = null; guest(); return; }
    net().then((m) => signedIn(u, m));
  };
  card.innerHTML = `<div class="muted">${esc(t("profile_ranking_loading"))}</div>`;
  net().then(() => {
    userCallbacks.add(onU);
    if (authKnown) onU(user);
  }, () => guest());
  return {
    el: root,
    destroy() { userCallbacks.delete(onU); if (stopWatch) stopWatch(); },
  };
});

function displayNameOf(u) {
  if (u.displayName && u.displayName.trim()) return u.displayName.trim();
  return u.email ? u.email.split("@")[0] : t("profile_player");
}

function editName(uid, current, m) {
  const content = el(`<label class="field"><span class="field-label">${esc(t("profile_name_hint"))}</span>
    <input class="input" maxlength="${NAME_MAX}" autocomplete="nickname"><span class="hint name-error"></span>
    <span class="counter muted small"></span></label>`);
  const input = content.querySelector("input");
  input.value = current || "";
  const counter = () => { content.querySelector(".counter").textContent = `${input.value.length}/${NAME_MAX}`; };
  input.addEventListener("input", counter);
  counter();
  const save = () => {
    const name = input.value.replace(/[\u0000-\u001f\u007f]/g, "").trim().replace(/\s+/g, " ");
    if (name.length < NAME_MIN) {
      content.querySelector(".name-error").textContent = t("profile_name_short", NAME_MIN);
      content.querySelector(".name-error").classList.add("error");
      return false;
    }
    m.rename(uid, name).catch(() => showMessage(t("profile_name_error"), 2500));
    return true;
  };
  const d = dialog({
    title: t("profile_name_title"), content,
    buttons: [{ label: t("action_cancel") }, { label: t("action_save"), kind: "filled", onClick: () => save() }],
  });
  input.addEventListener("keydown", (e) => { if (e.key === "Enter" && save()) d.close(true); });
  setTimeout(() => { input.focus(); input.select(); }, 50);
}

// ------------------------------------------------------------------ amici

registerScreen("friends", () => {
  const root = el(`<div class="screen friends"><main class="page">
    <label class="search-box">${icon("search")}<input class="search" type="search" placeholder="${esc(t("friends_search"))}" autocomplete="off"></label>
    <div class="friends-status muted"></div>
    <div class="friends-list"></div></main></div>`);
  root.prepend(topBar(t("friends_title")));
  const q = (s) => root.querySelector(s);
  const search = q(".search"), status = q(".friends-status"), list = q(".friends-list");
  let m = null, all = [], loaded = false, everyone = null, loadingEveryone = false;
  let players = null, playersQuery = null, searchTimer = null, destroyed = false;
  const records = new Map(), loadingRecords = new Set();
  const query = () => search.value.trim().toLowerCase();

  search.addEventListener("input", () => {
    show();
    clearTimeout(searchTimer);
    searchTimer = setTimeout(searchPlayers, 400);
  });

  async function load() {
    m = await net();
    const onU = async (u) => {
      if (!u) { status.textContent = t("profile_ranking_login"); list.innerHTML = ""; return; }
      if (!loaded) status.textContent = t("profile_ranking_loading");
      try {
        all = await m.listFriends();
      } catch {
        status.textContent = t("lobby_error");
        return;
      }
      if (destroyed) return;
      loaded = true;
      show();
    };
    userCallbacks.add(onU);
    cleanup.push(() => userCallbacks.delete(onU));
    if (authKnown) onU(user);
  }
  const cleanup = [];

  async function searchPlayers() {
    const qq = query();
    if (qq.length < 2 || !user) { players = null; playersQuery = qq; show(); return; }
    if (!everyone) {
      if (loadingEveryone) return;
      loadingEveryone = true;
      try {
        everyone = await m.allPlayers();
      } catch {
        everyone = null;
        players = [];
        playersQuery = query();
        loadingEveryone = false;
        show();
        return;
      }
      loadingEveryone = false;
      if (destroyed) return;
      searchPlayers();
      return;
    }
    const found = everyone.filter((p) => p.name.toLowerCase().includes(qq));
    found.sort((x, y) => {
      const sx = x.name.toLowerCase().startsWith(qq), sy = y.name.toLowerCase().startsWith(qq);
      return sx !== sy ? (sx ? -1 : 1) : x.name.localeCompare(y.name, undefined, { sensitivity: "base" });
    });
    players = found.slice(0, 30);
    playersQuery = qq;
    show();
  }

  function row(name, elo, photo) {
    return el(`<div class="friend-row"><span class="friend-initial">${photo ? `<img src="${esc(photo)}" alt="" referrerpolicy="no-referrer">` : esc((name[0] || "?").toUpperCase())}</span>
      <span class="friend-main"><span class="friend-name">${esc(name)}</span><span class="muted small">${esc(t("friends_elo", elo))}</span></span>
      <span class="friend-record" hidden><span class="rec-win"></span><span class="rec-loss"></span><span class="rec-draw"></span></span>
      <button class="btn tonal small friend-action"></button></div>`);
  }
  const header = (text) => list.append(el(`<div class="list-header">${esc(text)}</div>`));
  const note = (text) => list.append(el(`<div class="list-note muted">${esc(text)}</div>`));

  function showRecord(r, uid) {
    const rec = records.get(uid);
    if (!rec) {
      if (!loadingRecords.has(uid)) {
        loadingRecords.add(uid);
        m.headToHead(uid).then((x) => {
          loadingRecords.delete(uid);
          if (!x || destroyed) return;
          records.set(uid, x);
          show();
        });
      }
      return;
    }
    const box = r.querySelector(".friend-record");
    box.hidden = false;
    box.title = t("friends_record", rec.wins, rec.losses, rec.draws);
    box.querySelector(".rec-win").textContent = rec.wins;
    box.querySelector(".rec-loss").textContent = rec.losses;
    box.querySelector(".rec-draw").textContent = rec.draws;
  }

  function askRemove(f) {
    dialog({
      title: t("friends_remove_title", f.name),
      buttons: [{ label: t("action_cancel") }, {
        label: t("friends_remove"), kind: "filled", onClick: () => {
          m.removeFriend(f.uid).catch(() => {});
          all = all.filter((x) => x !== f);
          show();
        },
      }],
    });
  }

  function onLongPress(node, fn) {
    let timer = null;
    node.addEventListener("contextmenu", (e) => { e.preventDefault(); fn(); });
    node.addEventListener("pointerdown", (e) => {
      if (e.target.closest("button")) return;
      timer = setTimeout(fn, 550);
    });
    ["pointerup", "pointerleave", "pointercancel", "pointermove"].forEach((ev) => node.addEventListener(ev, (e) => {
      if (ev === "pointermove" && Math.abs(e.movementX) + Math.abs(e.movementY) < 4) return;
      clearTimeout(timer);
    }));
  }

  function show() {
    if (!loaded) return;
    const qq = query();
    list.innerHTML = "";
    const ids = new Set(all.map((f) => f.uid));
    let shown = 0;
    for (const f of all) {
      if (qq && !f.name.toLowerCase().includes(qq)) continue;
      if (shown++ === 0 && qq) header(t("friends_my"));
      const r = row(f.name, f.elo, f.photo);
      const b = r.querySelector(".friend-action");
      b.textContent = t("friends_challenge");
      b.addEventListener("click", () => onlineSetup(f.uid, f.name));
      onLongPress(r, () => askRemove(f));
      showRecord(r, f.uid);
      list.append(r);
    }
    if (!qq) {
      status.textContent = all.length ? "" : t("friends_empty");
      if (all.length) note(t("players_hint"));
      return;
    }
    status.textContent = "";
    if (shown === 0) note(t("friends_no_match"));
    header(t("players_title"));
    if (qq.length < 2) { note(t("players_hint")); return; }
    if (!players || qq !== playersQuery) { note(t("profile_ranking_loading")); return; }
    let found = 0;
    for (const p of players) {
      if (user && p.uid === user.uid) continue;
      found++;
      const r = row(p.name, p.elo, p.photo);
      const b = r.querySelector(".friend-action");
      const friend = ids.has(p.uid);
      b.textContent = t(friend ? "players_is_friend" : "players_add");
      b.disabled = friend;
      b.addEventListener("click", () => {
        m.addFriend(p.uid, p.name).catch(() => {});
        all.push({ uid: p.uid, name: p.name, elo: p.elo, photo: p.photo });
        all.sort((x, y) => x.name.localeCompare(y.name, undefined, { sensitivity: "base" }));
        showMessage(t("players_added", p.name), 2000);
        show();
      });
      list.append(r);
    }
    if (!found) note(t("players_none", qq));
  }

  load().catch(() => { status.textContent = t("lobby_error"); });
  return { el: root, destroy() { destroyed = true; clearTimeout(searchTimer); cleanup.forEach((f) => f()); } };
});

// ------------------------------------------------------------------ partita

registerScreen("game", (params) => gameScreen(params));

// ------------------------------------------------------------------ avvio

startRouter();

// Firebase si carica subito solo se l'utente aveva già fatto l'accesso (inviti e foto del profilo),
// oppure se il link contiene il codice di una partita.
const joinCode = new URLSearchParams(location.search).get("join");
if (joinCode) {
  const url = new URL(location.href);
  url.searchParams.delete("join");
  history.replaceState(history.state, "", url.pathname + url.search + url.hash);
}
if (wasSignedIn() || joinCode) {
  net().then((m) => {
    if (!joinCode) return;
    const code = joinCode.trim().toUpperCase();
    if (!m.isValidCode(code)) return;
    const go = () => navigate("game", { mode: "online", code });
    const once = (u) => {
      userCallbacks.delete(once);
      if (u) { go(); return; }
      dialog({
        title: t("online_login_title"), body: t("online_login_message"), iconName: "account",
        buttons: [{ label: t("action_cancel") }, { label: t("profile_login"), kind: "filled", onClick: () => { signIn().then((x) => { if (x) go(); }); } }],
      });
    };
    userCallbacks.add(once);
    if (authKnown) once(user);
  }).catch(() => {});
}

window.addEventListener("online", () => document.body.classList.remove("offline"));
window.addEventListener("offline", () => document.body.classList.add("offline"));

// service worker: funzionamento offline e aggiornamenti
if ("serviceWorker" in navigator && !new URLSearchParams(location.search).has("nosw")) {
  {
    let reloading = false;
    const hadController = !!navigator.serviceWorker.controller;
    navigator.serviceWorker.addEventListener("controllerchange", () => {
      if (reloading || !hadController) return;
      reloading = true;
      location.reload();
    });
    navigator.serviceWorker.register("sw.js").then((reg) => {
      reg.addEventListener("updatefound", () => {
        const w = reg.installing;
        if (!w) return;
        w.addEventListener("statechange", () => {
          if (w.state === "installed" && navigator.serviceWorker.controller) {
            const scr = currentScreen();
            if (scr && scr.busy && scr.busy()) return; // non si interrompe una partita
            showMessage(lang() === "it" ? "Nuova versione disponibile" : "New version available", 0,
              { label: lang() === "it" ? "Aggiorna" : "Update", onClick: () => w.postMessage("skipWaiting") });
          }
        });
      });
    }).catch(() => {});
  }
}

// per le prove automatiche
window.quarto = { currentScreen, navigate };
