# Quarto! for Android

Quarto is a two‑player board game invented by Blaise Müller, played on a 4×4 board with 16 unique pieces.
Each piece has four attributes – size (large/small), shape (square/round), colour (set A/set B) and
fill (solid/hollow). You win by completing a group of four pieces that share an attribute – but the
piece you place is always chosen by your opponent.

Completely free, no ads.

## Features

- **Three game modes** from the home screen:
  - **Computer** – AI with 7 levels (Beginner → Master), choose who starts (random / me / computer).
  - **Local** – two players face to face on one phone: each player's panel is turned towards their side.
  - **Online** – create a game, share a 6‑character code, your friend joins; rematch with alternating
    starter. Requires a Firebase project, see [FIREBASE_SETUP.md](FIREBASE_SETUP.md).
- **Win conditions** (Settings): rows, columns, diagonals, 2×2 squares, 3×3 square corners,
  board corners and **rhombi** (the 4 "diamonds" around the inner cells, e.g. a2‑b1‑c2‑b3).
- **Landscape game screen** in every mode: board and, next to it, the shared reserve of pieces at the
  same size.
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
| `online` | `OnlineGame`: Firebase Realtime Database + anonymous auth; moves are appended to `games/<code>/moves` and replayed by both sides. |
| `ui` | Activities (`HomeActivity`, `GameActivity`, `SettingsActivity`, `TutorialActivity`) and custom views (`BoardView`, `PieceTrayView`, `PieceRenderer`, `HueBarView`), `ChessClock`. |

## Build and test

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # rules, AI and Robolectric UI tests
```
