import test from "node:test";
import assert from "node:assert/strict";
import { performance } from "node:perf_hooks";
globalThis.performance ??= performance;
const G = await import("../../docs/js/game.js");
const { QuartoAI } = await import("../../docs/js/ai.js");

test("numero di linee per famiglia come su Android", () => {
  const counts = Object.fromEntries(G.PATTERNS.map((p) => [p, G.LINES[p].length]));
  assert.deepEqual(counts, { ROW: 4, COLUMN: 4, DIAGONAL: 2, SQUARE_2x2: 9, SQUARE_3x3: 4, SQUARE_4x4: 1, RHOMBUS: 4 });
});

test("maschere dei preset uguali a quelle Android", () => {
  // bit = ordinal: ROW 0, COLUMN 1, DIAGONAL 2, SQUARE_2x2 3, SQUARE_3x3 4, SQUARE_4x4 5, RHOMBUS 6
  assert.equal(G.PRESETS[0].mask, 0b0100111);
  assert.equal(G.PRESETS[3].mask, 0b1111111);
});

test("codifica delle mosse", () => {
  for (const s of ["G1:5", "P2:10", "Q1", "D0", "T2", "R1"]) assert.equal(G.encodeMove(G.decodeMove(s)), s);
});

test("riga vincente e chiamata", () => {
  const g = new G.QuartoGame(G.DEFAULT_MASK, 1);
  // quattro pezzi pieni (bit3=0) sulla riga 0
  const moves = [["G", 1, 0], ["P", 2, 0], ["G", 2, 1], ["P", 1, 1], ["G", 1, 2], ["P", 2, 2], ["G", 2, 3], ["P", 1, 3]];
  for (const [type, player, value] of moves) assert.ok(g.apply({ type, player, value }));
  assert.equal(g.callQuarto(1), "WIN");
  assert.equal(g.winner, 1);
  assert.equal(g.wins.length, 1);
  assert.equal(G.encodeMove(g.history.at(-1)), "Q1");
});

test("chiamata sbagliata e turno", () => {
  const g = new G.QuartoGame(G.DEFAULT_MASK, 2);
  assert.equal(g.callQuarto(1), "REJECTED");
  assert.equal(g.callQuarto(2), "NO_QUARTO");
  assert.ok(!g.give(1, 3));
  assert.ok(g.give(2, 3));
  assert.equal(g.current, 1);
});

test("patta a scacchiera piena", () => {
  const mask = G.maskOf(["SQUARE_4x4"]);
  const g = new G.QuartoGame(mask, 1);
  const order = [0, 15, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14];
  const cells = [0, 3, 1, 2, 4, 5, 6, 7, 8, 9, 10, 11, 13, 14, 15, 12];
  for (let i = 0; i < 16; i++) {
    assert.ok(g.give(g.current, order[i]));
    assert.ok(g.place(g.current, cells[i]));
  }
  assert.equal(g.phase, "FINAL_CALL");
  assert.ok(g.declareDraw());
  assert.equal(g.winner, 0);
});

test("ELO come su Android", () => {
  assert.equal(G.eloDelta(1200, 1200, 0), -10);
  assert.equal(G.eloDelta(1200, 1200, 1), 10);
  assert.equal(G.eloDelta(1215, 1184, 0), -11);
});

function playAi(levelA, levelB, starter) {
  const ais = { 1: new QuartoAI(levelA), 2: new QuartoAI(levelB) };
  const g = new G.QuartoGame(G.DEFAULT_MASK, starter);
  for (let guard = 0; guard < 100 && !g.isOver; guard++) {
    const me = g.current;
    const d = ais[me].decide(g, me);
    if (d.callQuartoNow) { g.callQuarto(me); continue; }
    if (g.phase === "FINAL_CALL") { g.declareDraw(); continue; }
    if (d.cell >= 0) {
      assert.ok(g.place(me, d.cell));
      if (d.callQuartoAfterPlace) { g.callQuarto(me); continue; }
      if (g.phase === "FINAL_CALL") { g.declareDraw(); continue; }
    }
    if (g.phase === "GIVE") assert.ok(g.give(me, d.give), "give " + d.give);
  }
  assert.ok(g.isOver);
  return g.winner;
}

test("l'AI gioca partite complete a tutti i livelli", () => {
  for (let l = 0; l <= 6; l++) playAi(l, l, 1 + (l % 2));
});

test("il livello 6 batte quasi sempre il livello 0", () => {
  let wins = 0;
  for (let i = 0; i < 6; i++) if (playAi(6, 0, 1 + (i % 2)) === 1) wins++;
  assert.ok(wins >= 5, "vittorie " + wins);
});

test("l'AI forte non regala un pezzo vincente", () => {
  const g = new G.QuartoGame(G.DEFAULT_MASK, 2);
  // riga 0 con tre pezzi pieni (0,1,2): dare un pezzo pieno farebbe vincere
  for (const [p, c] of [[0, 0], [1, 1], [2, 2]]) {
    g.give(g.current, p);
    g.place(g.current, c);
  }
  const me = g.current;
  const d = new QuartoAI(4).decide(g, me);
  assert.ok(d.give >= 8, "deve dare un pezzo forato, non " + d.give);
});
