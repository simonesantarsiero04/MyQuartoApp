// Tutto ciò che usa Firebase: accesso con Google, profilo ed ELO, classifica, amici, inviti,
// lista delle partite e la partita online. Stesso database e stesso protocollo dell'app Android.
import {
  initializeApp, getAuth, onAuthStateChanged, GoogleAuthProvider, signInWithPopup, signInWithCredential, signOut,
  connectAuthEmulator, setPersistence, browserLocalPersistence,
  getDatabase, ref, child, get, set, update, remove, onValue, onChildAdded, onChildChanged,
  onChildRemoved, onDisconnect, runTransaction, serverTimestamp, query, orderByChild,
  limitToLast, limitToFirst, startAt, endAt, connectDatabaseEmulator,
} from "../vendor/firebase.js";
import { FIREBASE_CONFIG } from "./config.js";
import { decodeMove, encodeMove, eloDelta, ELO_START, ELO_K, DEFAULT_MASK } from "./game.js";

// ------------------------------------------------------------------ inizializzazione

const params = new URLSearchParams(location.search);
/** ?emu=1: usa gli emulatori locali di Firebase (solo per le prove). */
const EMULATOR = params.get("emu") === "1";

const app = initializeApp(EMULATOR ? { ...FIREBASE_CONFIG, databaseURL: "http://127.0.0.1:9000?ns=quarto-test-default-rtdb" } : FIREBASE_CONFIG);
export const auth = getAuth(app);
const db = getDatabase(app);
if (EMULATOR) {
  connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
  connectDatabaseEmulator(db, "127.0.0.1", 9000);
}
setPersistence(auth, browserLocalPersistence).catch(() => {});

const root = () => ref(db);
const users = () => ref(db, "users");

// ------------------------------------------------------------------ account

let currentUser = null;
let authKnown = false;
const userListeners = new Set();
onAuthStateChanged(auth, (u) => {
  currentUser = u;
  authKnown = true;
  if (u) ensureProfile(u);
  userListeners.forEach((cb) => cb(u));
});

export const me = () => currentUser;
export const myUid = () => (currentUser ? currentUser.uid : null);
export const isSignedIn = () => !!currentUser;
/** cb(user) a ogni cambio di accesso (anche subito, se lo stato è già noto). Restituisce lo stop. */
export function onUser(cb) {
  userListeners.add(cb);
  if (authKnown) cb(currentUser);
  return () => userListeners.delete(cb);
}

export function displayName(u) {
  if (!u) return null;
  if (u.displayName && u.displayName.trim()) return u.displayName.trim();
  return u.email && u.email.includes("@") ? u.email.slice(0, u.email.indexOf("@")) : null;
}

/** Accesso con Google in una finestra a comparsa. Errore "popup-blocked" se il browser la blocca. */
export async function signIn() {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });
  const r = await signInWithPopup(auth, provider);
  return r.user;
}

export const signOutUser = () => signOut(auth);

if (EMULATOR) {
  // solo per le prove con l'emulatore: accesso con un account Google finto
  window.__testSignIn = (sub, name) => signInWithCredential(auth, GoogleAuthProvider.credential(
    JSON.stringify({ sub, email: `${sub}@example.com`, email_verified: true, name })));
}

// ------------------------------------------------------------------ profilo ed ELO

const intOf = (v, def) => (typeof v === "number" ? Math.trunc(v) : def);

function player(uid, v) {
  v = v || {};
  return {
    uid,
    name: typeof v.name === "string" ? v.name : "?",
    photo: typeof v.photo === "string" ? v.photo : null,
    elo: intOf(v.elo, ELO_START),
    games: intOf(v.games, 0),
    wins: intOf(v.wins, 0),
    losses: intOf(v.losses, 0),
    draws: intOf(v.draws, 0),
  };
}

export const searchKey = (name) => name.toLowerCase();

/** Crea il profilo (1200 punti) se manca e aggiorna foto e chiave di ricerca. */
export function ensureProfile(u) {
  const name = displayName(u);
  const nm = name == null ? "Player" : name.slice(0, 40);
  const photo = u.photoURL || null;
  return runTransaction(child(users(), u.uid), (d) => {
    d = d || {};
    if (d.elo === undefined && d.games === undefined) {
      d.elo = ELO_START; d.games = 0; d.wins = 0; d.losses = 0; d.draws = 0;
    }
    if (d.name == null) d.name = nm;
    if (typeof d.name === "string") d.search = searchKey(d.name);
    d.photo = photo;
    return d;
  }).catch((e) => console.warn("profilo", e));
}

export function rename(uid, name) {
  return update(child(users(), uid), { name, search: searchKey(name) });
}

export async function loadPlayer(uid) {
  try {
    const s = await get(child(users(), uid));
    return s.exists() ? player(uid, s.val()) : null;
  } catch {
    return null;
  }
}

/** Segue il profilo: cb(player|null). Restituisce lo stop. */
export function watchPlayer(uid, cb) {
  return onValue(child(users(), uid), (s) => cb(s.exists() ? player(uid, s.val()) : null), () => cb(null));
}

export async function ranking(limit = 50) {
  const s = await get(query(users(), orderByChild("elo"), limitToLast(limit * 2)));
  const list = [];
  s.forEach((c) => {
    const p = player(c.key, c.val());
    if (p.games > 0) list.unshift(p); // dal più alto
  });
  return list.slice(0, limit);
}

/** Tutti i giocatori iscritti (per la ricerca in qualsiasi punto del nome). */
export async function allPlayers() {
  const s = await get(users());
  const list = [];
  s.forEach((c) => { list.push(player(c.key, c.val())); });
  return list;
}

export async function searchPlayers(prefix, limit = 30) {
  const q = searchKey(prefix.trim());
  const s = await get(query(users(), orderByChild("search"), startAt(q), endAt(q + "\uf8ff"), limitToFirst(limit)));
  const list = [];
  s.forEach((c) => { list.push(player(c.key, c.val())); });
  return list;
}

/**
 * Una partita classificata: alla prima mossa la si conta come sconfitta (così abbandonare non
 * conviene), a fine partita si corregge in vittoria o patta. Come Rating.Game su Android.
 */
export class RatedGame {
  constructor(code, round) {
    this.code = code;
    this.round = round;
    this.beginRequested = false;
    this.begun = false;
    this.finishRequested = false;
    this.pendingOutcome = null;
  }

  matches(code, round) { return this.code === code && this.round === round; }

  async begin(opponentUid) {
    if (this.beginRequested || !opponentUid || !currentUser) return;
    this.beginRequested = true;
    const uid = currentUser.uid;
    const opp = await loadPlayer(opponentUid);
    const oppElo = opp ? opp.elo : ELO_START;
    const { code, round } = this;
    try {
      await runTransaction(child(users(), uid), (d) => {
        if (d === null) return d; // dati locali assenti: il server rimanda quelli veri
        const p = d.pending || {};
        if (p.game === code && intOf(p.round, 0) === round) return; // già contata
        const elo = intOf(d.elo, ELO_START);
        d.elo = elo + eloDelta(elo, oppElo, 0);
        d.games = intOf(d.games, 0) + 1;
        d.losses = intOf(d.losses, 0) + 1;
        d.pending = { game: code, round };
        return d;
      });
    } catch (e) {
      console.warn("inizio partita", e);
    }
    this.begun = true;
    if (this.pendingOutcome) this.settle(this.pendingOutcome);
  }

  /** outcome: "WIN" | "DRAW" | "LOSS" */
  finish(outcome) {
    if (this.finishRequested || !this.beginRequested) return;
    this.finishRequested = true;
    if (this.begun) this.settle(outcome);
    else this.pendingOutcome = outcome;
  }

  settle(outcome) {
    if (!currentUser) return;
    const { code, round } = this;
    runTransaction(child(users(), currentUser.uid), (d) => {
      if (d === null) return d;
      const p = d.pending || {};
      if (p.game !== code || intOf(p.round, 0) !== round) return;
      if (outcome !== "LOSS") {
        d.elo = intOf(d.elo, ELO_START) + (outcome === "WIN" ? ELO_K : ELO_K / 2);
        d.losses = intOf(d.losses, 0) - 1;
        const key = outcome === "WIN" ? "wins" : "draws";
        d[key] = intOf(d[key], 0) + 1;
      }
      d.pending = null;
      return d;
    }).catch((e) => console.warn("fine partita", e));
  }
}

// ------------------------------------------------------------------ lista delle partite

const LOBBY_MAX_AGE_MS = 2 * 60 * 60 * 1000;

async function publishLobby(code, uid, options) {
  const p = await loadPlayer(uid);
  const r = ref(db, "lobby/" + code);
  onDisconnect(r).remove();
  await set(r, {
    host: uid, name: p ? p.name : "?", elo: p ? p.elo : ELO_START,
    conditions: options.conditions, rated: options.rated, minutes: options.minutes,
    created: serverTimestamp(),
  });
}

function removeLobby(code) {
  const r = ref(db, "lobby/" + code);
  onDisconnect(r).cancel();
  remove(r).catch(() => {});
}

export async function listLobby() {
  const mine = myUid() || "";
  const s = await get(query(ref(db, "lobby"), orderByChild("created"), limitToLast(50)));
  const out = [];
  const now = Date.now();
  s.forEach((c) => {
    const v = c.val() || {};
    const e = {
      code: c.key, host: v.host, name: typeof v.name === "string" ? v.name : "?",
      elo: intOf(v.elo, ELO_START), conditions: intOf(v.conditions, 0) || DEFAULT_MASK,
      rated: v.rated === true, minutes: intOf(v.minutes, 0), created: intOf(v.created, 0),
    };
    if (!e.host || e.host === mine || now - e.created > LOBBY_MAX_AGE_MS) return;
    out.unshift(e);
  });
  return out;
}

// ------------------------------------------------------------------ amici e scontri diretti

export const DRAW = "draw";
const pairKey = (a, b) => (a < b ? `${a}_${b}` : `${b}_${a}`);

export function recordResult(code, round, opponentUid, winner) {
  const mine = myUid();
  if (!mine || !opponentUid || opponentUid === mine) return;
  // se l'altro dispositivo l'ha già scritto, la regola rifiuta la seconda scrittura: va bene così
  set(ref(db, `h2h/${pairKey(mine, opponentUid)}/${code}/${round}`), winner).catch(() => {});
}

/** Vittorie, sconfitte e patte contro un altro giocatore (null se non si può leggere). */
export async function headToHead(otherUid) {
  const mine = myUid();
  if (!mine) return null;
  try {
    const s = await get(ref(db, `h2h/${pairKey(mine, otherUid)}`));
    const r = { wins: 0, losses: 0, draws: 0 };
    s.forEach((game) => {
      game.forEach((round) => {
        const w = round.val();
        if (typeof w !== "string") return;
        if (w === DRAW) r.draws++;
        else if (w === mine) r.wins++;
        else r.losses++;
      });
    });
    return r;
  } catch {
    return null;
  }
}

export function addFriend(uid, name) {
  const mine = myUid();
  if (!mine || uid === mine) return Promise.resolve();
  return set(ref(db, `friends/${mine}/${uid}`), { name: String(name).slice(0, 40) });
}

export function removeFriend(uid) {
  const mine = myUid();
  return mine ? remove(ref(db, `friends/${mine}/${uid}`)) : Promise.resolve();
}

export async function isFriend(uid) {
  const mine = myUid();
  if (!mine) return false;
  try {
    return (await get(ref(db, `friends/${mine}/${uid}`))).exists();
  } catch {
    return false;
  }
}

/** Gli amici con nome ed ELO aggiornati, in ordine alfabetico. */
export async function listFriends() {
  const mine = myUid();
  if (!mine) return null;
  const s = await get(ref(db, `friends/${mine}`));
  const entries = [];
  s.forEach((c) => { entries.push([c.key, (c.val() || {}).name]); });
  const out = await Promise.all(entries.map(async ([uid, saved]) => {
    const p = await loadPlayer(uid);
    return { uid, name: p ? p.name : (saved || "?"), elo: p ? p.elo : ELO_START, photo: p ? p.photo : null };
  }));
  return out.sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: "base" }));
}

// ------------------------------------------------------------------ inviti

const INVITE_MAX_AGE_MS = 15 * 60 * 1000;

async function sendInvite(toUid, code, options) {
  const mine = myUid();
  if (!mine) return;
  const p = await loadPlayer(mine);
  const r = ref(db, `invites/${toUid}/${mine}`);
  onDisconnect(r).remove();
  await set(r, {
    code, name: p ? p.name : "?", elo: p ? p.elo : ELO_START,
    conditions: options.conditions, rated: options.rated, minutes: options.minutes,
    time: serverTimestamp(),
  });
}

function cancelInvite(toUid) {
  const mine = myUid();
  if (!mine) return;
  const r = ref(db, `invites/${toUid}/${mine}`);
  onDisconnect(r).cancel();
  remove(r).catch(() => {});
}

export function dismissInvite(fromUid) {
  const mine = myUid();
  if (mine) remove(ref(db, `invites/${mine}/${fromUid}`)).catch(() => {});
}

/** Inviti in arrivo: onInvite(invite), onGone(fromUid). Restituisce lo stop. */
export function watchInvites(onInvite, onGone) {
  const mine = myUid();
  if (!mine) return () => {};
  const r = ref(db, `invites/${mine}`);
  const handle = (s) => {
    const v = s.val() || {};
    if (typeof v.code !== "string") return;
    const inv = {
      fromUid: s.key, code: v.code, name: typeof v.name === "string" ? v.name : "?",
      elo: intOf(v.elo, ELO_START), conditions: intOf(v.conditions, 0) || DEFAULT_MASK,
      rated: v.rated === true, minutes: intOf(v.minutes, 0), time: intOf(v.time, 0),
    };
    if (Date.now() - inv.time > INVITE_MAX_AGE_MS) {
      remove(s.ref).catch(() => {});
      return;
    }
    onInvite(inv);
  };
  const stops = [
    onChildAdded(r, handle, () => {}),
    onChildChanged(r, handle, () => {}),
    onChildRemoved(r, (s) => onGone(s.key), () => {}),
  ];
  return () => stops.forEach((f) => f());
}

// ------------------------------------------------------------------ partita online

export const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
export const CODE_LENGTH = 6;

export function isValidCode(code) {
  return typeof code === "string" && code.length === CODE_LENGTH && [...code].every((c) => ALPHABET.includes(c));
}

function randomCode() {
  const a = new Uint32Array(CODE_LENGTH);
  crypto.getRandomValues(a);
  return [...a].map((x) => ALPHABET[x % ALPHABET.length]).join("");
}

/**
 * Partita tra due dispositivi su games/<CODICE>; vedi OnlineGame.java per la struttura.
 * listener: onCreated(code), onRoundStarted(me, starter, mask, round), onMoves(moves),
 * onOpponentPresence(online), onOpponentLeft(), onRematch(mine, theirs), onError(kind, detail)
 * con kind "NOT_FOUND" | "FULL" | "GENERIC".
 */
export class OnlineGame {
  /** options: {conditions, rated, isPublic, inviteUid, minutes} */
  static host(options, listener) {
    const g = new OnlineGame(listener, true);
    g.options = options;
    g.rated = options.rated;
    const starter = crypto.getRandomValues(new Uint8Array(1))[0] & 1 ? 1 : 2;
    g.withUser((uid) => g.create(uid, starter, 0));
    return g;
  }

  static join(code, listener) {
    const g = new OnlineGame(listener, false);
    g.code = code;
    g.withUser((uid) => g.joinAs(uid));
    return g;
  }

  constructor(listener, isHost) {
    this.listener = listener;
    this.isHost = isHost;
    this.myPlayer = isHost ? 1 : 2;
    this.code = null;
    this.node = null;
    this.stopListen = null;
    this.lastRound = -1;
    this.lastMoveCount = -1;
    this.lastPresence = null;
    this.leftNotified = false;
    this.closed = false;
    this.hostUid = null;
    this.guestUid = null;
    this.options = null;
    this.rated = false;
    this.minutes = 0;
    this.lobbyRemoved = false;
  }

  withUser(action) {
    if (currentUser) action(currentUser.uid);
    else this.fail("GENERIC", "login");
  }

  async create(uid, starter, attempt) {
    if (this.closed) return;
    if (attempt > 5) { this.fail("GENERIC", "code"); return; }
    const candidate = randomCode();
    const node = ref(db, "games/" + candidate);
    const o = this.options;
    try {
      const r = await runTransaction(node, (cur) => {
        if (cur !== null) return; // il codice esiste già
        return {
          host: uid, conditions: o.conditions, starter, round: 0, rated: !!o.rated,
          public: !!o.isPublic, minutes: o.minutes || 0, created: serverTimestamp(),
        };
      });
      if (!r.committed) { this.create(uid, starter, attempt + 1); return; }
    } catch (e) {
      this.fail("GENERIC", e.message);
      return;
    }
    if (this.closed) { remove(node).catch(() => {}); return; }
    this.code = candidate;
    this.node = node;
    this.listener.onCreated(candidate);
    this.attach();
    if (o.isPublic) publishLobby(candidate, uid, o).catch(() => {});
    if (o.inviteUid) sendInvite(o.inviteUid, candidate, o).catch(() => {});
  }

  async joinAs(uid) {
    if (this.closed) return;
    const node = ref(db, "games/" + this.code);
    let snap;
    try {
      snap = await get(node);
    } catch (e) {
      this.fail("GENERIC", e.message);
      return;
    }
    const v = snap.val();
    if (!v || !v.host || v.left != null) { this.fail("NOT_FOUND", this.code); return; }
    if (v.host === uid) {
      // lo stesso account che rientra nella propria partita
      this.myPlayer = 1;
      this.node = node;
      this.attach();
      return;
    }
    try {
      const r = await runTransaction(child(node, "guest"), (cur) => {
        if (cur === null || cur === uid) return uid;
        return; // c'è già un altro ospite
      });
      if (!r.committed) { this.fail("FULL", this.code); return; }
    } catch (e) {
      this.fail("GENERIC", e.message);
      return;
    }
    this.node = node;
    this.attach();
  }

  attach() {
    if (this.closed || !this.node) return;
    const presence = child(this.node, "presence/" + this.myPlayer);
    onDisconnect(presence).set(false);
    set(presence, true).catch(() => {});
    this.stopListen = onValue(this.node, (s) => { if (!this.closed) this.onSnapshot(s); },
      (e) => this.fail("GENERIC", e.message));
  }

  onSnapshot(snap) {
    const L = this.listener;
    if (!snap.exists()) {
      if (!this.leftNotified) { this.leftNotified = true; L.onOpponentLeft(); }
      return;
    }
    const v = snap.val();
    const opponent = this.myPlayer === 1 ? 2 : 1;
    if (v.left === opponent && !this.leftNotified) {
      this.leftNotified = true;
      L.onOpponentLeft();
    }
    this.hostUid = typeof v.host === "string" ? v.host : null;
    this.guestUid = typeof v.guest === "string" ? v.guest : null;
    this.rated = v.rated === true;
    this.minutes = intOf(v.minutes, 0);
    if (!this.hostUid || !this.guestUid) return;
    if (this.isHost && !this.lobbyRemoved) {
      // l'avversario è arrivato: la partita sparisce dalla lista e l'invito non serve più
      this.lobbyRemoved = true;
      this.removeLobbyAndInvite();
    }

    const presence = v.presence || {};
    const oppOnline = presence[opponent] === true;
    if (this.lastPresence === null || this.lastPresence !== oppOnline) {
      this.lastPresence = oppOnline;
      L.onOpponentPresence(oppOnline);
    }

    const round = intOf(v.round, 0);
    if (round !== this.lastRound) {
      this.lastRound = round;
      this.lastMoveCount = -1;
      L.onRoundStarted(this.myPlayer, intOf(v.starter, 1), intOf(v.conditions, 0) || DEFAULT_MASK, round);
    }

    // le mosse arrivano come array oppure come oggetto {indice: mossa}
    const raw = v.moves || {};
    const moves = [];
    for (let i = 0; ; i++) {
      const m = raw[i];
      if (typeof m !== "string") break; // buco: si aspetta il resto
      try { moves.push(decodeMove(m)); } catch { break; }
    }
    if (moves.length !== this.lastMoveCount) {
      this.lastMoveCount = moves.length;
      L.onMoves(moves);
    }

    const rematch = v.rematch || {};
    const mine = rematch[this.myPlayer] === true, theirs = rematch[opponent] === true;
    L.onRematch(mine, theirs);
    if (this.isHost && mine && theirs) {
      update(this.node, {
        moves: null, rematch: null,
        starter: intOf(v.starter, 1) === 1 ? 2 : 1, // si alterna chi inizia
        round: round + 1,
      }).catch(() => {});
    }
  }

  /** Pubblica la mossa con indice `index` (= numero di mosse già giocate nel round). */
  sendMove(index, move) {
    if (!this.node || this.closed) return;
    set(child(this.node, "moves/" + index), encodeMove(move)).catch((e) => this.fail("GENERIC", e.message));
  }

  requestRematch() {
    if (!this.node || this.closed) return;
    set(child(this.node, "rematch/" + this.myPlayer), true).catch(() => {});
  }

  /** Lascia la partita definitivamente. */
  leave() {
    if (this.closed) return;
    this.closed = true;
    if (!this.node) return;
    if (this.stopListen) this.stopListen();
    const presence = child(this.node, "presence/" + this.myPlayer);
    onDisconnect(presence).cancel();
    set(presence, false).catch(() => {});
    set(child(this.node, "left"), this.myPlayer).catch(() => {});
    if (this.isHost && !this.lobbyRemoved) {
      this.lobbyRemoved = true;
      this.removeLobbyAndInvite();
    }
  }

  removeLobbyAndInvite() {
    if (!this.code || !this.options) return;
    if (this.options.isPublic) removeLobby(this.code);
    if (this.options.inviteUid) cancelInvite(this.options.inviteUid);
  }

  get opponentUid() { return this.myPlayer === 1 ? this.guestUid : this.hostUid; }
  get round() { return this.lastRound; }

  fail(kind, detail) {
    console.warn("online", kind, detail);
    setTimeout(() => { if (!this.closed) this.listener.onError(kind, detail); }, 0);
  }
}

export { root };
