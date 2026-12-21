// Schermata di gioco: locale, contro il computer e online (come GameActivity su Android).
import { QuartoGame, other, AI_ELO, AI_ENGINE } from "./game.js";
import { BoardView, TrayView, drawPieceCanvas } from "./render.js";
import {
  t, esc, el, icon, dialog, popupMenu, showMessage, hideMessage, shareText,
  goBack, setLeaveGuard, prefs, APP_URL,
} from "./core.js";
import { shortName } from "./widgets.js";

const FINAL_CALL_SECONDS = 7;
const AI_MIN_THINK_MS = 650;
const AI_STEP_MS = 550;
const TIMEOUT_GRACE_MS = 8000;
const AI_PLAYER = 2;
const SHORT = 2000, LONG = 3500;

export const levelLabel = (level) => t("ai_level_format", level + 1, t("ai_level_names")[level]);
export const timeLabel = (minutes) => (minutes <= 0 ? t("time_unlimited") : t("time_minutes", minutes));
export const joinLink = (code) => `${APP_URL}?join=${code}`;

// ------------------------------------------------------------------ AI in un worker

let worker = null;
let workerFailed = false;
let nextRequest = 1;
const waiting = new Map();

function decide(job) {
  if (!worker && !workerFailed) {
    try {
      worker = new Worker(new URL("./ai-worker.js", import.meta.url), { type: "module" });
      worker.onmessage = (e) => {
        const cb = waiting.get(e.data.id);
        waiting.delete(e.data.id);
        if (cb) cb(e.data.decision);
      };
      worker.onerror = () => {
        workerFailed = true;
        worker = null;
        // le richieste in corso si rifanno nel thread principale
        const pending = [...waiting.values()];
        waiting.clear();
        pending.forEach((p) => p.retry());
      };
    } catch {
      workerFailed = true;
    }
  }
  return new Promise((resolve) => {
    const local = async () => {
      const { QuartoAI } = await import("./ai.js");
      setTimeout(() => resolve(new QuartoAI(job.level).decide(QuartoGame.replay(job.mask, job.starter, job.history), job.me)), 0);
    };
    if (!worker) { local(); return; }
    const id = nextRequest++;
    const cb = (d) => resolve(d);
    cb.retry = local;
    waiting.set(id, cb);
    worker.postMessage({ ...job, id });
  });
}

// ------------------------------------------------------------------ orologio

class Clock {
  constructor(minutes, onUpdate, onTimeout) {
    this.total = minutes * 60000;
    this.onUpdate = onUpdate;
    this.onTimeout = onTimeout;
    this.active = 1;
    this.timer = null;
    this.reset(1);
  }

  reset(first) {
    this.stop();
    this.left = { 1: this.total, 2: this.total };
    this.active = first;
    this.onUpdate();
  }

  start() {
    if (this.timer) return;
    this.last = Date.now();
    this.timer = setInterval(() => this.tick(), 250);
  }

  tick() {
    if (!this.timer) return;
    const now = Date.now();
    this.left[this.active] -= now - this.last;
    this.last = now;
    if (this.left[this.active] <= 0) {
      this.left[this.active] = 0;
      this.stop();
      this.onUpdate();
      this.onTimeout(this.active);
      return;
    }
    this.onUpdate();
  }

  setActive(p) {
    if (p === this.active) return;
    if (this.timer) this.tick();
    this.active = p;
    this.last = Date.now();
    this.onUpdate();
  }

  stop() {
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
  }

  get running() { return !!this.timer; }

  text(p) {
    const s = Math.ceil(Math.max(0, this.left[p]) / 1000);
    return `${String(Math.floor(s / 60)).padStart(2, "0")}:${String(s % 60).padStart(2, "0")}`;
  }
}

// ------------------------------------------------------------------ schermata

/**
 * params: {mode: "local"|"ai"|"online", level, code (per entrare), host: {conditions, rated,
 * isPublic, inviteUid, minutes} (per creare)}.
 */
export function gameScreen(params) {
  const mode = params.mode || "local";
  const colors = prefs.colors();
  let conditions = prefs.conditions();
  const aiLevel = Math.max(0, Math.min(AI_ENGINE.length - 1, params.level ?? prefs.aiLevel()));

  const root = el(`<div class="screen game-screen mode-${mode}">
    <header class="topbar game-topbar">
      <button class="icon-btn back" aria-label="Back">${icon("back")}</button>
      <h1 class="topbar-title"></h1>
      <div class="topbar-actions">
        <button class="icon-btn undo" title="${esc(t("action_undo"))}" aria-label="${esc(t("action_undo"))}">${icon("undo")}</button>
        <button class="icon-btn more" aria-label="${esc(t("menu_more"))}">${icon("more")}</button>
      </div>
    </header>
    <main class="game-layout">
      <section class="panel panel-left"></section>
      <div class="board-area"><canvas class="board-canvas"></canvas></div>
      <div class="side-area">
        <div class="tray-box"><div class="tray-title">${esc(t("tray_title"))}</div><canvas class="tray-canvas"></canvas></div>
      </div>
      <section class="panel panel-right"></section>
    </main></div>`);

  const $ = (s) => root.querySelector(s);
  const titleEl = $(".topbar-title");
  const board = new BoardView($(".board-canvas"), colors);
  const tray = new TrayView($(".tray-canvas"), colors);

  function makePanel(section) {
    section.innerHTML = `<div class="pcard">
        <div class="pcard-head"><span class="avatar"></span><span class="pname"></span><span class="pclock" hidden></span></div>
        <div class="pstatus"><div class="pst-line"><span class="pst-icon"></span><span class="pst-text"></span></div>
          <div class="pst-reason" hidden></div>
          <div class="pseries" hidden title="${esc(t("series_desc"))}"><span class="pseries-label">${esc(t("series_label"))}</span>
            <span class="rec-win"></span><span class="rec-loss"></span><span class="rec-draw"></span></div></div>
        <div class="pcard-row">
          <div class="hand"><canvas class="hand-piece"></canvas><span class="hand-label">${esc(t("in_hand"))}</span></div>
          <button class="btn quarto">${esc(t("button_quarto"))}</button>
          <div class="pend" hidden>
            <button class="btn filled pend-again"></button>
            <button class="btn tonal pend-home">${esc(t("action_home"))}</button>
            <button class="btn text pend-friend" hidden>${icon("personAdd")}<span></span></button>
          </div>
        </div></div>`;
    const q = (s) => section.querySelector(s);
    return {
      card: q(".pcard"), avatar: q(".avatar"), name: q(".pname"), clock: q(".pclock"), status: q(".pst-text"),
      statusIcon: q(".pst-icon"), reason: q(".pst-reason"), series: q(".pseries"), piece: q(".hand-piece"), hand: q(".hand"),
      quarto: q(".quarto"), end: q(".pend"), again: q(".pend-again"), home: q(".pend-home"), friend: q(".pend-friend"),
    };
  }
  const barLeft = makePanel($(".panel-left"));
  const barRight = makePanel($(".panel-right"));
  barLeft.avatar.innerHTML = icon(mode === "ai" ? "computer" : mode === "online" ? "online" : "person");
  barRight.avatar.innerHTML = icon("person");

  // ---------------------------------------------------------------- stato

  let game = null;
  let destroyed = false;
  let nextLocalStarter = 1;
  let aiGen = 0, aiBusy = false;
  let clock = null;
  let finalCallLeft = 0, finalTimer = null;
  const timers = new Set();
  const later = (fn, ms) => {
    const id = setTimeout(() => { timers.delete(id); if (!destroyed) fn(); }, ms);
    timers.add(id);
    return id;
  };
  // online
  let online = null, net = null;
  let myPlayer = 1, sentMoves = 0, onlineReady = false, opponentLeft = false, rematchMine = false;
  let waitingDlg = null, offlineShown = false, rated = null, h2hDone = null;
  const onlineLabels = {};
  let wakeLock = null;
  // serie di partite tra gli stessi giocatori (solo locale e online), azzerata all'uscita
  const series = { draw: 0 };
  let counted = false;

  const rightPlayer = () => (mode === "online" ? myPlayer : 1);
  const leftPlayer = () => other(rightPlayer());
  const isHuman = (p) => (mode === "ai" ? p !== AI_PLAYER : mode === "online" ? p === myPlayer : true);
  const isMe = (p) => (mode === "ai" && p !== AI_PLAYER) || (mode === "online" && p === myPlayer);
  const seat = (p) => (mode === "online" ? (p === myPlayer ? "me" : "opp") : String(p));
  const endPanelPlayer = () => rightPlayer();
  const playerName = (p) => {
    if (mode === "ai") return t(p === AI_PLAYER ? "player_computer" : "player_you");
    if (mode === "online") return t(p === myPlayer ? "player_you" : "player_opponent");
    return t(p === 1 ? "player_1" : "player_2");
  };

  function setTitle(s) { titleEl.textContent = s; }
  if (mode === "local") setTitle(t("mode_local"));
  else if (mode === "ai") setTitle(t("mode_ai", levelLabel(aiLevel)));
  else setTitle(t("mode_online", params.code || "…"));

  function makeClock(minutes) {
    clock = new Clock(minutes, onTime, onPlayerTimeout);
  }

  // ---------------------------------------------------------------- partita

  function startNewGame(starter) {
    aiGen++;
    aiBusy = false;
    stopFinalCall();
    counted = false;
    game = new QuartoGame(conditions, starter);
    tray.shuffle();
    if (clock) {
      clock.reset(starter);
      clock.start();
    }
    board.setWins([]);
    afterStateChange();
  }

  function playAgain() {
    if (mode === "local") {
      nextLocalStarter = other(game.starter);
      startNewGame(nextLocalStarter);
    } else if (mode === "ai") {
      startNewGame(Math.random() < 0.5 ? 1 : 2);
    } else if (opponentLeft) {
      showMessage(t("online_opponent_left"), SHORT);
    } else if (online) {
      rematchMine = true;
      online.requestRematch();
      updateAgainButtons();
      showMessage(t("rematch_waiting"), LONG);
    }
  }

  function afterStateChange() {
    if (!game) { render(); return; }
    stopFinalCall();
    if (mode === "online") {
      publishNewMoves();
      updateRating();
    }
    render();
    if (game.isOver) {
      if (clock) clock.stop();
      board.setWins(game.wins);
      countResult();
      showResult();
      return;
    }
    if (clock) clock.setActive(game.current);
    const current = game.current;
    if (game.phase === "FINAL_CALL" && isHuman(current)) {
      finalCallLeft = FINAL_CALL_SECONDS;
      finalTimer = later(onFinalCallTick, 1000);
      render();
    }
    if (mode === "ai" && current === AI_PLAYER) scheduleAi();
  }

  function onFinalCallTick() {
    finalTimer = null;
    if (!game || game.phase !== "FINAL_CALL") return;
    finalCallLeft--;
    if (finalCallLeft <= 0) {
      game.declareDraw();
      afterStateChange();
    } else {
      render();
      finalTimer = later(onFinalCallTick, 1000);
    }
  }

  function stopFinalCall() {
    if (finalTimer) { clearTimeout(finalTimer); timers.delete(finalTimer); finalTimer = null; }
  }

  // ---------------------------------------------------------------- input

  const notYourTurn = () => !game || game.isOver || !isHuman(game.current) || aiBusy || (mode === "online" && !onlineReady);

  tray.onPieceTap = (piece) => {
    if (!game || game.isOver) return;
    if (notYourTurn()) { showMessage(t("toast_not_your_turn"), SHORT); return; }
    if (game.phase !== "GIVE") { showMessage(t("toast_place_first"), SHORT); return; }
    if (game.give(game.current, piece)) afterStateChange();
  };

  board.onCellTap = (cell) => {
    if (!game || game.isOver) return;
    if (notYourTurn()) { showMessage(t("toast_not_your_turn"), SHORT); return; }
    if (game.phase === "GIVE") { showMessage(t("toast_choose_first"), SHORT); return; }
    if (game.phase !== "PLACE") return;
    if (game.board[cell] >= 0) { showMessage(t("toast_cell_taken"), SHORT); return; }
    if (game.place(game.current, cell)) afterStateChange();
  };

  function onQuarto(player) {
    if (!game || game.isOver || !isHuman(player)) return;
    const r = game.callQuarto(player);
    if (r === "REJECTED") showMessage(t("toast_not_your_turn"), SHORT);
    else if (r === "NO_QUARTO") showMessage(t("no_quarto"), SHORT);
    else afterStateChange();
  }
  barLeft.quarto.addEventListener("click", () => onQuarto(leftPlayer()));
  barRight.quarto.addEventListener("click", () => onQuarto(rightPlayer()));

  // ---------------------------------------------------------------- AI

  function scheduleAi() {
    if (aiBusy) return;
    aiBusy = true;
    render();
    const gen = ++aiGen;
    const t0 = performance.now();
    const job = { level: AI_ENGINE[aiLevel], mask: game.mask, starter: game.starter, history: game.history.map((m) => ({ ...m })), me: AI_PLAYER };
    decide(job).then((d) => {
      later(() => applyAi(gen, d), Math.max(0, AI_MIN_THINK_MS - (performance.now() - t0)));
    });
  }

  function applyAi(gen, d) {
    if (gen !== aiGen || !game || game.isOver) return;
    if (!d) { aiBusy = false; return; }
    if (d.callQuartoNow) {
      aiBusy = false;
      game.callQuarto(AI_PLAYER);
      afterStateChange();
      return;
    }
    if (game.phase === "FINAL_CALL") {
      aiBusy = false;
      game.declareDraw();
      afterStateChange();
      return;
    }
    if (d.cell >= 0 && game.phase === "PLACE") {
      game.place(AI_PLAYER, d.cell);
      render();
      later(() => {
        if (gen !== aiGen || game.isOver) return;
        aiBusy = false;
        if (d.callQuartoAfterPlace) game.callQuarto(AI_PLAYER);
        else if (game.phase === "FINAL_CALL") game.declareDraw();
        else if (d.give >= 0) game.give(AI_PLAYER, d.give);
        afterStateChange();
      }, AI_STEP_MS);
      return;
    }
    aiBusy = false;
    if (d.give >= 0 && game.phase === "GIVE") game.give(AI_PLAYER, d.give);
    afterStateChange();
  }

  // ---------------------------------------------------------------- annulla

  function canUndo() {
    if (!game || game.isOver || mode === "online") return false;
    return game.history.some((m) => isHuman(m.player));
  }

  function undo() {
    if (!canUndo()) return;
    aiGen++;
    aiBusy = false;
    const h = game.history.slice();
    let replayed;
    if (mode === "local") {
      h.pop();
      replayed = QuartoGame.replay(conditions, game.starter, h);
    } else {
      // si torna a prima dell'ultima azione del giocatore umano
      for (;;) {
        const removed = h.pop();
        replayed = QuartoGame.replay(conditions, game.starter, h);
        if (!h.length || (isHuman(removed.player) && isHuman(replayed.current))) break;
      }
    }
    game = replayed;
    afterStateChange();
  }

  // ---------------------------------------------------------------- disegno

  function render() {
    if (!game) {
      board.setInteractive(false);
      tray.setState(0xffff, false);
      renderBar(barLeft, leftPlayer());
      renderBar(barRight, rightPlayer());
      updateMenu();
      return;
    }
    const humanTurn = !game.isOver && isHuman(game.current) && !aiBusy && (mode !== "online" || onlineReady);
    board.setBoard(game.board, game.lastPlaced);
    board.setInteractive(humanTurn && game.phase === "PLACE");
    tray.setState(game.available, humanTurn && game.phase === "GIVE");
    renderBar(barLeft, leftPlayer());
    renderBar(barRight, rightPlayer());
    updateMenu();
  }

  function renderBar(bar, player) {
    bar.name.textContent = mode === "online" && onlineLabels[player] ? onlineLabels[player] : playerName(player);
    const over = !game || game.isOver;
    const active = !over && game.current === player;
    bar.card.classList.toggle("active", active);
    bar.card.classList.toggle("dim", !over && !active);
    const inHand = active && game.phase === "PLACE" ? game.pieceInHand : -1;
    bar.hand.classList.toggle("empty", inHand < 0);
    bar.hand.style.visibility = game ? "visible" : "hidden";
    bar.piece.dataset.piece = String(inHand);
    drawPieceCanvas(bar.piece, inHand, colors);
    const human = isHuman(player);
    bar.quarto.style.visibility = human ? "visible" : "hidden";
    bar.quarto.disabled = !(active && human && !aiBusy && (mode !== "online" || onlineReady));
    bar.clock.hidden = !clock;
    bar.status.textContent = statusFor(player, active, human);
    renderEnd(bar, player);
  }

  // fine partita: il risultato va nei pannelli, la riserva resta visibile ma spenta
  function renderEnd(bar, player) {
    const over = !!game && game.isOver;
    const w = over ? game.winner : -1;
    bar.card.classList.toggle("won", over && w === player);
    bar.card.classList.toggle("lost", over && w !== 0 && w !== player);
    bar.card.classList.toggle("drawn", over && w === 0);
    bar.statusIcon.innerHTML = !over ? "" : icon(w === 0 ? "draw" : w === player ? "trophy" : "close");
    const showsButtons = over && player === endPanelPlayer();
    bar.end.hidden = !showsButtons;
    bar.quarto.hidden = over;
    bar.hand.hidden = over;
    const reason = over && showsButtons && (game.endReason === "TIMEOUT" || game.endReason === "RESIGN") ? resultReason() : "";
    bar.reason.textContent = reason;
    bar.reason.hidden = !reason;
    const showSeries = over && mode !== "ai" && (mode === "local" || player === endPanelPlayer());
    bar.series.hidden = !showSeries;
    if (showSeries) {
      const me = seat(player), opp = seat(other(player));
      bar.series.querySelector(".rec-win").textContent = series[me] || 0;
      bar.series.querySelector(".rec-loss").textContent = series[opp] || 0;
      bar.series.querySelector(".rec-draw").textContent = series.draw;
    }
    $(".tray-box").classList.toggle("ended", over);
  }

  function statusFor(player, active, human) {
    if (!game) return t(online && online.isHost && online.code ? "status_waiting_opponent_join" : "status_connecting");
    if (game.isOver) {
      const w = game.winner;
      if (w === 0) return t("result_draw_title");
      if (isMe(player)) return t(w === player ? "result_you_win" : "result_you_lose");
      return t(w === player ? "status_winner" : "status_loser");
    }
    if (!active) return t("status_waiting");
    if (!human) {
      if (mode === "ai") return t("status_ai_thinking");
      return t(game.phase === "FINAL_CALL" ? "status_final_wait" : "status_opponent_turn");
    }
    switch (game.phase) {
      case "GIVE": return t("status_choose_piece");
      case "PLACE": return t("status_place_piece");
      case "FINAL_CALL": return t("status_final_call", Math.max(finalCallLeft, 0));
      default: return "";
    }
  }

  function updateMenu() {
    const undoBtn = $(".undo");
    undoBtn.hidden = mode === "online";
    undoBtn.disabled = !canUndo();
  }

  function onTime() {
    if (!clock) return;
    for (const [bar, p] of [[barRight, rightPlayer()], [barLeft, leftPlayer()]]) {
      bar.clock.textContent = clock.text(p);
      bar.clock.classList.toggle("running", clock.active === p && clock.running);
      bar.clock.classList.toggle("low", clock.left[p] < 20000);
    }
  }

  function onPlayerTimeout(p) {
    if (!game || game.isOver) return;
    if (mode === "online" && p !== myPlayer) {
      // il tempo dell'avversario lo dichiara il suo dispositivo; se non arriva lo dichiariamo noi
      const g = game;
      later(() => {
        if (game !== g || game.isOver || !online) return;
        game.timeout(p);
        online.sendMove(game.history.length - 1, game.history[game.history.length - 1]);
        sentMoves = game.history.length;
        afterStateChange();
      }, TIMEOUT_GRACE_MS);
      return;
    }
    aiGen++;
    aiBusy = false;
    game.timeout(p);
    afterStateChange();
  }

  // ---------------------------------------------------------------- risultato

  function resultReason() {
    const w = game.winner;
    switch (game.endReason) {
      case "QUARTO": return isMe(w) ? t("result_reason_quarto_you") : t("result_reason_quarto", playerName(w));
      case "TIMEOUT": return isMe(other(w)) ? t("result_reason_timeout_you") : t("result_reason_timeout", playerName(other(w)));
      case "RESIGN": return isMe(other(w)) ? t("result_reason_resign_you") : t("result_reason_resign", playerName(other(w)));
      default: return t("result_reason_draw");
    }
  }

  function countResult() {
    if (counted || mode === "ai") return;
    counted = true;
    const k = game.winner === 0 ? "draw" : seat(game.winner);
    series[k] = (series[k] || 0) + 1;
  }

  function showResult() {
    if (!game || !game.isOver) return;
    hideMessage();
    render();
    updateAgainButtons();
    updateAddFriend();
  }

  function updateAgainButtons() {
    const b = (endPanelPlayer() === rightPlayer() ? barRight : barLeft).again;
    b.textContent = t(mode === "online" ? (rematchMine ? "status_waiting" : "result_rematch") : "result_play_again");
    b.disabled = mode === "online" && (rematchMine || opponentLeft);
  }

  async function updateAddFriend() {
    const b = barRight.friend;
    b.hidden = true;
    if (mode !== "online" || !online || !net) return;
    const opp = online.opponentUid;
    if (!opp || (await net.isFriend(opp)) || destroyed || !game || !game.isOver) return;
    b.disabled = false;
    b.querySelector("span").textContent = t("friends_add");
    b.hidden = false;
    b.onclick = () => {
      const label = onlineLabels[other(myPlayer)];
      const cut = label ? label.lastIndexOf(" · ") : -1;
      const name = !label ? t("player_opponent") : cut > 0 ? label.slice(0, cut) : label;
      net.addFriend(opp, name).catch(() => {});
      b.querySelector("span").textContent = t("friends_added");
      b.disabled = true;
    };
  }

  for (const bar of [barLeft, barRight]) {
    bar.home.addEventListener("click", () => goHome());
    bar.again.addEventListener("click", () => playAgain());
  }

  // ---------------------------------------------------------------- uscita

  function gameInProgress() {
    if (mode === "online") return onlineReady && !!game && !game.isOver && !opponentLeft;
    return !!game && !game.isOver && game.history.length > 0;
  }

  async function confirmLeave() {
    if (!gameInProgress()) return true;
    const ok = await dialog({
      title: t("confirm_leave_title"),
      body: t(mode === "online" ? "confirm_leave_online_message" : "confirm_leave_message"),
      buttons: [{ label: t("action_cancel"), value: false }, { label: t("action_leave"), value: true, kind: "filled" }],
    }).done;
    if (ok !== true) return false;
    if (mode === "online" && game && !game.isOver) {
      game.resign(myPlayer);
      publishNewMoves();
      updateRating();
    }
    return true;
  }

  function goHome() {
    setLeaveGuard(null);
    goBack();
  }

  setLeaveGuard(confirmLeave);
  $(".back").addEventListener("click", async () => { if (await confirmLeave()) goHome(); });
  $(".undo").addEventListener("click", undo);

  async function confirmNewGame() {
    if (!gameInProgress()) { playAgain(); return; }
    const ok = await dialog({
      title: t("action_new_game"), body: t("confirm_leave_message"),
      buttons: [{ label: t("action_cancel"), value: false }, { label: t("action_start"), value: true, kind: "filled" }],
    }).done;
    if (ok === true) playAgain();
  }

  async function confirmResign() {
    if (!game || game.isOver) return;
    const ok = await dialog({
      title: t("confirm_resign_title"),
      buttons: [{ label: t("action_cancel"), value: false }, { label: t("action_resign"), value: true, kind: "filled" }],
    }).done;
    if (ok !== true || !game || game.isOver) return;
    aiGen++;
    aiBusy = false;
    game.resign(mode === "online" ? myPlayer : 1);
    afterStateChange();
  }

  $(".more").addEventListener("click", (e) => {
    const items = [];
    if (mode !== "online") items.push({ label: t("action_new_game"), iconName: "replay", onClick: confirmNewGame });
    if (mode !== "local" && game && !game.isOver) items.push({ label: t("action_resign"), iconName: "flag", onClick: confirmResign });
    if (mode === "online" && online && online.code) items.push({ label: t("online_share_code"), iconName: "share", onClick: shareCode });
    if (!items.length) return;
    popupMenu(e.currentTarget, items);
  });

  // ---------------------------------------------------------------- online

  function updateRating() {
    if (!online || !game || !online.code) return;
    recordHeadToHead();
    if (!online.rated) return;
    if (!rated || !rated.matches(online.code, online.round)) rated = new net.RatedGame(online.code, online.round);
    const placed = game.history.some((m) => m.type === "P");
    if (placed) rated.begin(online.opponentUid);
    if (game.isOver) {
      const w = game.winner;
      rated.finish(w === myPlayer ? "WIN" : w === 0 ? "DRAW" : "LOSS");
    }
  }

  function recordHeadToHead() {
    if (!game.isOver || !online.opponentUid) return;
    const key = `${online.code}/${online.round}`;
    if (key === h2hDone) return;
    if (!game.history.some((m) => m.type === "P")) return;
    h2hDone = key;
    const mine = net.myUid();
    if (!mine) return;
    const w = game.winner;
    net.recordResult(online.code, online.round, online.opponentUid, w === 0 ? net.DRAW : w === myPlayer ? mine : online.opponentUid);
  }

  async function loadOnlineLabels() {
    if (!online) return;
    const opponent = other(myPlayer);
    const mine = net.myUid();
    if (mine) {
      const p = await net.loadPlayer(mine);
      if (p) onlineLabels[myPlayer] = `${p.name} · ${p.elo}`;
      if (!destroyed) render();
    }
    const opp = online.opponentUid;
    if (opp) {
      const p = await net.loadPlayer(opp);
      if (p) onlineLabels[opponent] = `${p.name} · ${p.elo}`;
      if (!destroyed) render();
    }
  }

  function publishNewMoves() {
    if (!online || !game) return;
    const h = game.history;
    for (let i = sentMoves; i < h.length; i++) {
      if (h[i].player === myPlayer || h[i].type === "D") online.sendMove(i, h[i]);
    }
    sentMoves = Math.max(sentMoves, h.length);
  }

  function shareCode() {
    if (!online || !online.code) return;
    shareText(t("online_share_text", online.code, joinLink(online.code)));
  }

  function closeWaiting() {
    if (waitingDlg) { waitingDlg.close(); waitingDlg = null; }
  }

  function showWaiting(code) {
    closeWaiting();
    if (!code) {
      waitingDlg = dialog({
        title: t("status_connecting"), body: t("status_waiting"), cancelable: false,
        buttons: [{ label: t("action_cancel"), onClick: goHome }],
      });
      return;
    }
    const content = el(`<div class="code-box"><p class="dialog-text">${esc(t("online_code_message"))}</p>
        <div class="big-code">${esc(code)}</div><p class="muted center">${esc(t("status_waiting_opponent_join"))}</p></div>`);
    waitingDlg = dialog({
      title: t("online_code_title"), content, cancelable: false,
      buttons: [
        { label: t("action_cancel"), onClick: goHome },
        {
          label: t("online_copy_code"), close: false, onClick: () => {
            navigator.clipboard.writeText(code).then(() => showMessage(t("online_copied"), SHORT), () => {});
            return false;
          },
        },
        { label: t("online_share_code"), kind: "filled", close: false, onClick: () => { shareCode(); return false; } },
      ],
    });
  }

  const listener = {
    onCreated(code) {
      setTitle(t("mode_online", code));
      showWaiting(code);
      render();
    },
    onRoundStarted(me, starter, mask, round) {
      myPlayer = me;
      conditions = mask;
      onlineReady = true;
      rematchMine = false;
      sentMoves = 0;
      if (waitingDlg) {
        closeWaiting();
        if (online.isHost) showMessage(t("online_joined"), SHORT);
      }
      setTitle(t("mode_online", `${online.code} · ${t(online.rated ? "online_mode_rated" : "online_mode_friendly")} · ${shortName(mask)}`
        + (online.minutes > 0 ? ` · ${t("time_minutes_short", online.minutes)}` : "")));
      if (online.minutes > 0 && !clock) makeClock(online.minutes);
      startNewGame(starter);
      loadOnlineLabels();
    },
    onMoves(moves) {
      if (!game) return;
      const local = game.history.length;
      if (moves.length <= local) return; // le nostre mosse sono già applicate
      let ok = true;
      for (let i = local; i < moves.length; i++) {
        if (!game.apply(moves[i])) { ok = false; break; }
      }
      if (!ok) {
        try { game = QuartoGame.replay(conditions, game.starter, moves); } catch { return; }
      }
      sentMoves = Math.max(sentMoves, moves.length);
      afterStateChange();
    },
    onOpponentPresence(isOnline) {
      if (isOnline) {
        if (offlineShown) hideMessage();
        offlineShown = false;
      } else if (onlineReady && game && !game.isOver) {
        showMessage(t("online_opponent_disconnected"), 0);
        offlineShown = true;
      }
    },
    onOpponentLeft() {
      opponentLeft = true;
      offlineShown = false;
      closeWaiting();
      showMessage(t("online_opponent_left"), LONG);
      if (game && !game.isOver) {
        game.resign(other(myPlayer));
        sentMoves = game.history.length; // non va pubblicata
        afterStateChange();
      } else {
        updateAgainButtons();
        render();
      }
    },
    onRematch(mine, theirs) {
      rematchMine = mine;
      updateAgainButtons();
      if (theirs && !mine && game && game.isOver) {
        showMessage(t("rematch_requested"), LONG, { label: t("result_rematch"), onClick: playAgain });
      }
    },
    onError(kind, detail) {
      closeWaiting();
      const msg = kind === "NOT_FOUND" ? t("online_error_not_found", detail)
        : kind === "FULL" ? t("online_error_full") : t("online_error_generic", detail || "?");
      if (onlineReady && game) { showMessage(msg, LONG); return; }
      dialog({ title: t("menu_online"), body: msg, cancelable: false, buttons: [{ label: t("action_ok"), onClick: goHome }] });
    },
  };

  async function startOnline() {
    render();
    showWaiting(null);
    try {
      net = await import("./online.js");
    } catch (e) {
      listener.onError("GENERIC", e.message);
      return;
    }
    if (destroyed) return;
    if (params.code) online = net.OnlineGame.join(params.code, listener);
    else online = net.OnlineGame.host(params.host, listener);
  }

  // ---------------------------------------------------------------- avvio

  if (mode === "local") {
    if (prefs.timerEnabled()) makeClock(prefs.timerMinutes());
    startNewGame(1);
  } else if (mode === "ai") {
    startNewGame(Math.random() < 0.5 ? 1 : 2);
  } else {
    startOnline();
  }

  // ridisegno quando cambia la dimensione
  const ro = new ResizeObserver(() => {
    board.draw();
    tray.draw();
    for (const bar of [barLeft, barRight]) drawPieceCanvas(bar.piece, Number(bar.piece.dataset.piece ?? -1), colors);
  });
  [$(".board-canvas"), $(".tray-canvas"), barLeft.piece, barRight.piece].forEach((c) => ro.observe(c));

  const onUnload = (e) => {
    if (gameInProgress()) { e.preventDefault(); e.returnValue = ""; }
  };
  window.addEventListener("beforeunload", onUnload);
  const keepAwake = async () => {
    try {
      if (document.visibilityState === "visible" && navigator.wakeLock) wakeLock = await navigator.wakeLock.request("screen");
    } catch { /* non disponibile */ }
  };
  document.addEventListener("visibilitychange", keepAwake);
  keepAwake();

  return {
    el: root,
    mounted() { board.draw(); tray.draw(); },
    busy: gameInProgress,
    destroy() {
      destroyed = true;
      aiGen++;
      timers.forEach(clearTimeout);
      timers.clear();
      if (clock) clock.stop();
      if (online) online.leave();
      closeWaiting();
      ro.disconnect();
      board.setWins([]);
      window.removeEventListener("beforeunload", onUnload);
      document.removeEventListener("visibilitychange", keepAwake);
      if (wakeLock) wakeLock.release().catch(() => {});
    },
    // per le prove automatiche
    debug: { get game() { return game; }, get aiBusy() { return aiBusy; }, tray, board },
  };
}

export { AI_ELO };
