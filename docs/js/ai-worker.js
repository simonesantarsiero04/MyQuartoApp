// L'AI pensa in un thread separato, così la pagina resta fluida.
import { QuartoGame } from "./game.js";
import { QuartoAI } from "./ai.js";

const ais = {};
self.onmessage = (e) => {
  const { id, level, mask, starter, history, me } = e.data;
  const ai = ais[level] || (ais[level] = new QuartoAI(level));
  const game = QuartoGame.replay(mask, starter, history);
  self.postMessage({ id, decision: ai.decide(game, me) });
};
