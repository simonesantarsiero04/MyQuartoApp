# Quarto! web (PWA)

L'app web installabile è in `docs/` e si pubblica con GitHub Pages (branch `claude/web-app`, cartella `/docs`).
Usa lo stesso database Firebase dell'app Android.

- `npm install` e `npm run vendor`: ricrea `docs/vendor/firebase.js` (Firebase per il browser).
- `python3 gen-strings.py`: ricrea `docs/js/strings.js` dai testi Android più `web-strings.json`.
- `python3 build-sw.py`: aggiorna `docs/sw.js` (da eseguire dopo ogni modifica, così gli utenti ricevono la nuova versione).
- `npm test`: prove della logica di gioco e dell'AI.
- Prova in locale: `python3 -m http.server -d ../docs 8000`, poi apri http://localhost:8000/
  (con `?emu=1` usa gli emulatori di Firebase su 127.0.0.1).
