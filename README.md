# Quarto! for Android

Quarto is a two‑player board game invented by Blaise Müller, played on a 4×4 board with 16 unique pieces.
Each piece has four attributes – size (large/small), shape (square/round), colour (set A/set B) and
fill (solid/hollow). You win by completing a group of four pieces that share an attribute – but the
piece you place is always chosen by your opponent.

Completely free, no ads.

## Features

- **Three game modes** from the home screen (who starts is always drawn at random):
  - **Computer** – AI with 7 levels (Beginner → Master), each with an ELO rating estimated by a simulated
    tournament between the levels (`AiEloSimulation`, run with `-PaiElo=N`).
  - **Local** – two players on one phone.
  - **Online** (Google sign‑in) – create a **ranked** or **friendly** game with chosen win conditions and
    wait in the global **list of available games**, join someone else's game (from the list or with a
    6‑character code), or **challenge a friend** from the Friends page (the invite appears in their app).
    Requires a Firebase project, see [FIREBASE_SETUP.md](FIREBASE_SETUP.md).
- **ELO rating and world ranking** (top 50) in the Profile, computed on the phone with K = 20
  (R' = R + 20·(S − E)); the database rules in `database.rules.json` reject anything else. Editable
  player name; friends list with search.
- **Win conditions**: ready‑made sets – Classic (rows, columns, diagonals, board corners), 2×2 squares,
  3×3 squares, Total (everything, rhombi included) – or Custom.
- **Landscape game screen** in every mode: board and, next to it, the shared reserve of pieces at the
  same size, shuffled at the start of every game.
- **All wins are shown**: when Quarto is called every winning group is highlighted on the board in its own
  colour and listed next to it, with Home / Play again.
- **Piece colours**: pick each set's hue on a colour bar; too‑similar colours (CIELAB ΔE) are refused.
- **English and Italian**, switchable from the flag in the home toolbar (per‑app language).
- Optional chess clock (local games), undo (local and vs computer), animated tutorial, light/dark theme.

## Architecture

| Package | Content |
|---|---|
| `game` | Pure Java rules: `Piece` (4‑bit id), `WinPattern`/`WinLine`/`WinConditions`, `VictoryCheck` (finds all wins), `Move` (string encoding), `QuartoGame` (turn engine, replayable history). |
| `ai` | `QuartoAI`: negamax with alpha‑beta, transposition table, iterative deepening with a time budget; weak levels play deliberately imperfectly. |
| `online` | `OnlineGame` (moves appended to `games/<code>/moves` and replayed by both sides), `Account` (Google sign‑in), `Rating` (ELO, ranking), `Lobby` (available games), `Friends` (friends and invites). |
| `ui` | Activities (`HomeActivity`, `GameActivity`, `SettingsActivity`, `TutorialActivity`, `ProfileActivity`, `FriendsActivity`) and custom views (`BoardView`, `PieceTrayView`, `PieceRenderer`, `HueBarView`), `ChessClock`. |

## Build and test

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # rules, AI and Robolectric UI tests
```
