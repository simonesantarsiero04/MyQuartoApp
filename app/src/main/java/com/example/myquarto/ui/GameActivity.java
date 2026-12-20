package com.example.myquarto.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.myquarto.R;
import com.example.myquarto.ai.QuartoAI;
import com.example.myquarto.databinding.ActivityGameBinding;
import com.example.myquarto.databinding.DialogResultBinding;
import com.example.myquarto.databinding.ItemPlayerBarBinding;
import com.example.myquarto.databinding.ItemWinRowBinding;
import com.example.myquarto.game.Move;
import com.example.myquarto.game.QuartoGame;
import com.example.myquarto.game.Win;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.online.OnlineGame;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Schermata di gioco per le tre modalità: locale (due giocatori sullo stesso telefono), contro il
 * computer e online. La logica delle regole è in {@link QuartoGame}; qui si gestiscono turni,
 * interfaccia, AI, orologio e sincronizzazione online.
 */
public class GameActivity extends AppCompatActivity implements ChessClock.ChessClockListener, OnlineGame.Listener {

    public enum Mode { LOCAL, AI, ONLINE }

    private static final String EXTRA_MODE = "mode", EXTRA_LEVEL = "level", EXTRA_STARTER = "starter", EXTRA_CODE = "code";
    /** Secondi per chiamare Quarto! dopo aver riempito la scacchiera. */
    static final int FINAL_CALL_SECONDS = 7;
    private static final long AI_MIN_THINK_MS = 650;
    private static final long AI_STEP_MS = 550;

    public static Intent localIntent(Context c) {
        return new Intent(c, GameActivity.class).putExtra(EXTRA_MODE, Mode.LOCAL.name());
    }

    public static Intent aiIntent(Context c, int level, int starterChoice) {
        return new Intent(c, GameActivity.class).putExtra(EXTRA_MODE, Mode.AI.name())
                .putExtra(EXTRA_LEVEL, level).putExtra(EXTRA_STARTER, starterChoice);
    }

    public static Intent onlineHostIntent(Context c, int starterChoice) {
        return new Intent(c, GameActivity.class).putExtra(EXTRA_MODE, Mode.ONLINE.name()).putExtra(EXTRA_STARTER, starterChoice);
    }

    public static Intent onlineJoinIntent(Context c, String code) {
        return new Intent(c, GameActivity.class).putExtra(EXTRA_MODE, Mode.ONLINE.name()).putExtra(EXTRA_CODE, code);
    }

    private ActivityGameBinding b;
    private Prefs prefs;
    private PieceColors colors;
    private Mode mode;
    private QuartoGame game;
    private WinConditions conditions;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    // locale
    private int nextLocalStarter = 1;
    // AI
    private int aiLevel, starterChoice;
    private final int aiPlayer = 2;
    private QuartoAI ai;
    private ExecutorService aiExecutor;
    private int aiGeneration;
    private boolean aiBusy;
    // online
    private OnlineGame online;
    private int myPlayer = 1;
    private int sentMoves;
    private boolean onlineReady;
    private boolean opponentLeft;
    private boolean rematchMine;
    private AlertDialog waitingDialog;
    private Snackbar offlineSnackbar;
    private Snackbar noQuartoSnackbar;
    // orologio e chiamata finale
    private ChessClock clock;
    private int finalCallLeft;
    private final Runnable finalCallTick = this::onFinalCallTick;
    // risultato
    private AlertDialog resultDialog;
    private DialogResultBinding resultBinding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityGameBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        prefs = new Prefs(this);
        colors = prefs.colors();
        Intent in = getIntent();
        mode = Mode.valueOf(in.getStringExtra(EXTRA_MODE) == null ? Mode.LOCAL.name() : in.getStringExtra(EXTRA_MODE));
        starterChoice = in.getIntExtra(EXTRA_STARTER, Prefs.STARTER_RANDOM);
        aiLevel = in.getIntExtra(EXTRA_LEVEL, 3);
        conditions = prefs.winConditions();

        setupToolbar();
        setupViews();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                confirmLeave();
            }
        });

        switch (mode) {
            case LOCAL:
                if (prefs.timerEnabled()) clock = new ChessClock(prefs.timerMinutes(), this);
                startNewGame(1);
                break;
            case AI:
                ai = new QuartoAI(aiLevel);
                aiExecutor = Executors.newSingleThreadExecutor();
                if (prefs.timerEnabled()) clock = new ChessClock(prefs.timerMinutes(), this);
                startNewGame(resolveAiStarter());
                break;
            case ONLINE:
                startOnline(in.getStringExtra(EXTRA_CODE));
                break;
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        aiGeneration++;
        if (aiExecutor != null) aiExecutor.shutdownNow();
        if (clock != null) clock.stop();
        if (online != null) online.leave();
        if (resultDialog != null) resultDialog.dismiss();
        if (waitingDialog != null) waitingDialog.dismiss();
        super.onDestroy();
    }

    // ================================================================ setup

    private void setupToolbar() {
        switch (mode) {
            case LOCAL:
                b.toolbar.setTitle(R.string.mode_local);
                break;
            case AI:
                b.toolbar.setTitle(getString(R.string.mode_ai, NewGameDialogs.levelLabel(this, aiLevel)));
                break;
            case ONLINE:
                b.toolbar.setTitle(getString(R.string.mode_online, "…"));
                break;
        }
        b.toolbar.setNavigationOnClickListener(v -> confirmLeave());
        b.toolbar.inflateMenu(R.menu.menu_game);
        b.toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_undo) undo();
            else if (id == R.id.action_new_game) confirmNewGame();
            else if (id == R.id.action_resign) confirmResign();
            else if (id == R.id.action_share_code) shareCode();
            return true;
        });
    }

    private void setupViews() {
        b.board.setColors(colors);
        b.tray.setColors(colors);
        b.barTop.playerPiece.setColors(colors);
        b.barBottom.playerPiece.setColors(colors);
        b.board.setOnCellTapListener(this::onCellTap);
        b.tray.setOnPieceTapListener(this::onPieceTap);
        b.barTop.playerQuarto.setOnClickListener(v -> onQuartoPressed(topPlayer()));
        b.barBottom.playerQuarto.setOnClickListener(v -> onQuartoPressed(bottomPlayer()));
        b.bannerResult.setOnClickListener(v -> showResult());
        b.bannerHome.setOnClickListener(v -> goHome());
        b.bannerAgain.setOnClickListener(v -> playAgain());

        boolean rotate = mode == Mode.LOCAL && prefs.faceToFace();
        b.barTop.getRoot().setRotation(rotate ? 180f : 0f);

        b.barTop.playerAvatar.setImageResource(mode == Mode.AI ? R.drawable.ic_computer : mode == Mode.ONLINE ? R.drawable.ic_online : R.drawable.ic_person);
        b.barBottom.playerAvatar.setImageResource(R.drawable.ic_person);
    }

    // ================================================================ giocatori

    int bottomPlayer() {
        return mode == Mode.ONLINE ? myPlayer : 1;
    }

    int topPlayer() {
        return QuartoGame.other(bottomPlayer());
    }

    boolean isHuman(int player) {
        switch (mode) {
            case AI: return player != aiPlayer;
            case ONLINE: return player == myPlayer;
            default: return true;
        }
    }

    String playerName(int player) {
        switch (mode) {
            case AI: return getString(player == aiPlayer ? R.string.player_computer : R.string.player_you);
            case ONLINE: return getString(player == myPlayer ? R.string.player_you : R.string.player_opponent);
            default: return getString(player == 1 ? R.string.player_1 : R.string.player_2);
        }
    }

    private int resolveAiStarter() {
        if (starterChoice == Prefs.STARTER_ME) return 1;
        if (starterChoice == Prefs.STARTER_OPPONENT) return aiPlayer;
        return random.nextBoolean() ? 1 : 2;
    }

    // ================================================================ partita

    private void startNewGame(int starter) {
        aiGeneration++;
        aiBusy = false;
        stopFinalCall();
        hideResult();
        game = new QuartoGame(conditions, starter);
        if (clock != null) {
            clock.reset(starter);
            clock.start();
        }
        b.board.setWins(Collections.emptyList());
        afterStateChange();
    }

    private void playAgain() {
        switch (mode) {
            case LOCAL:
                nextLocalStarter = QuartoGame.other(game.getStarter());
                startNewGame(nextLocalStarter);
                break;
            case AI:
                startNewGame(resolveAiStarter());
                break;
            case ONLINE:
                if (opponentLeft) {
                    Toast.makeText(this, R.string.online_opponent_left, Toast.LENGTH_SHORT).show();
                } else if (online != null) {
                    rematchMine = true;
                    online.requestRematch();
                    updateAgainButtons();
                    Snackbar.make(b.getRoot(), R.string.rematch_waiting, Snackbar.LENGTH_LONG).show();
                }
                break;
        }
    }

    /** Dopo ogni cambiamento di stato: aggiorna la UI e fa partire ciò che serve (AI, timer…). */
    private void afterStateChange() {
        if (game == null) {
            render();
            return;
        }
        stopFinalCall();
        if (mode == Mode.ONLINE) publishNewMoves();
        render();
        if (game.isOver()) {
            if (clock != null) clock.stop();
            b.board.setWins(game.getWins());
            showResult();
            return;
        }
        if (clock != null) clock.setActivePlayer(game.getCurrentPlayer());
        int current = game.getCurrentPlayer();
        if (game.getPhase() == QuartoGame.Phase.FINAL_CALL && isHuman(current)) {
            finalCallLeft = FINAL_CALL_SECONDS;
            handler.postDelayed(finalCallTick, 1000);
            render();
        }
        if (mode == Mode.AI && current == aiPlayer) scheduleAi();
    }

    private void onFinalCallTick() {
        if (game == null || game.getPhase() != QuartoGame.Phase.FINAL_CALL) return;
        finalCallLeft--;
        if (finalCallLeft <= 0) {
            game.declareDraw();
            afterStateChange();
        } else {
            render();
            handler.postDelayed(finalCallTick, 1000);
        }
    }

    private void stopFinalCall() {
        handler.removeCallbacks(finalCallTick);
    }

    // ================================================================ input

    @VisibleForTesting
    void onPieceTap(int pieceId) {
        if (game == null || game.isOver()) return;
        int current = game.getCurrentPlayer();
        if (!isHuman(current) || aiBusy) {
            toast(R.string.toast_not_your_turn);
            return;
        }
        if (game.getPhase() != QuartoGame.Phase.GIVE) {
            toast(R.string.toast_place_first);
            return;
        }
        if (game.give(current, pieceId)) afterStateChange();
    }

    @VisibleForTesting
    void onCellTap(int cell) {
        if (game == null || game.isOver()) return;
        int current = game.getCurrentPlayer();
        if (!isHuman(current) || aiBusy) {
            toast(R.string.toast_not_your_turn);
            return;
        }
        if (game.getPhase() == QuartoGame.Phase.GIVE) {
            toast(R.string.toast_choose_first);
            return;
        }
        if (game.getPhase() != QuartoGame.Phase.PLACE) return;
        if (game.getPieceAt(cell) >= 0) {
            toast(R.string.toast_cell_taken);
            return;
        }
        if (game.place(current, cell)) afterStateChange();
    }

    @VisibleForTesting
    void onQuartoPressed(int player) {
        if (game == null || game.isOver() || !isHuman(player)) return;
        QuartoGame.CallResult r = game.callQuarto(player);
        switch (r) {
            case REJECTED:
                toast(R.string.toast_not_your_turn);
                break;
            case NO_QUARTO:
                noQuartoSnackbar = Snackbar.make(b.getRoot(), R.string.no_quarto, Snackbar.LENGTH_SHORT);
                noQuartoSnackbar.show();
                break;
            default:
                afterStateChange();
        }
    }

    // ================================================================ AI

    private void scheduleAi() {
        if (aiBusy) return;
        aiBusy = true;
        render();
        final int gen = ++aiGeneration;
        final QuartoGame snapshot = QuartoGame.replay(game.getConditions(), game.getStarter(), game.getHistory());
        aiExecutor.submit(() -> {
            long t0 = System.currentTimeMillis();
            QuartoAI.Decision d = ai.decide(snapshot, aiPlayer);
            long wait = Math.max(0, AI_MIN_THINK_MS - (System.currentTimeMillis() - t0));
            handler.postDelayed(() -> applyAi(gen, d), wait);
        });
    }

    private void applyAi(int gen, @Nullable QuartoAI.Decision d) {
        if (gen != aiGeneration || isFinishing() || game == null || game.isOver()) return;
        if (d == null) {
            aiBusy = false;
            return;
        }
        if (d.callQuartoNow) {
            aiBusy = false;
            game.callQuarto(aiPlayer);
            afterStateChange();
            return;
        }
        if (game.getPhase() == QuartoGame.Phase.FINAL_CALL) {
            aiBusy = false;
            game.declareDraw();
            afterStateChange();
            return;
        }
        if (d.cell >= 0 && game.getPhase() == QuartoGame.Phase.PLACE) {
            game.place(aiPlayer, d.cell);
            render();
            handler.postDelayed(() -> {
                if (gen != aiGeneration || game.isOver()) return;
                aiBusy = false;
                if (d.callQuartoAfterPlace) game.callQuarto(aiPlayer);
                else if (game.getPhase() == QuartoGame.Phase.FINAL_CALL) game.declareDraw();
                else if (d.give >= 0) game.give(aiPlayer, d.give);
                afterStateChange();
            }, AI_STEP_MS);
            return;
        }
        aiBusy = false;
        if (d.give >= 0 && game.getPhase() == QuartoGame.Phase.GIVE) game.give(aiPlayer, d.give);
        afterStateChange();
    }

    // ================================================================ annulla

    boolean canUndo() {
        if (game == null || game.isOver() || mode == Mode.ONLINE) return false;
        for (Move m : game.getHistory()) if (isHuman(m.player)) return true;
        return false;
    }

    @VisibleForTesting
    void undo() {
        if (!canUndo()) return;
        aiGeneration++;
        aiBusy = false;
        List<Move> h = new ArrayList<>(game.getHistory());
        QuartoGame replayed;
        if (mode == Mode.LOCAL) {
            h.remove(h.size() - 1);
            replayed = QuartoGame.replay(conditions, game.getStarter(), h);
        } else {
            // si torna a prima dell'ultima azione del giocatore umano
            while (true) {
                Move removed = h.remove(h.size() - 1);
                replayed = QuartoGame.replay(conditions, game.getStarter(), h);
                if (h.isEmpty() || (isHuman(removed.player) && isHuman(replayed.getCurrentPlayer()))) break;
            }
        }
        game = replayed;
        afterStateChange();
    }

    // ================================================================ rendering

    private void render() {
        if (game == null) {
            b.board.setInteractive(false);
            b.tray.setSelectable(false);
            b.tray.setAvailableMask(0xFFFF);
            renderBar(b.barTop, topPlayer());
            renderBar(b.barBottom, bottomPlayer());
            updateMenu();
            return;
        }
        int current = game.getCurrentPlayer();
        boolean humanTurn = !game.isOver() && isHuman(current) && !aiBusy && (mode != Mode.ONLINE || onlineReady);
        b.board.setBoard(game.getBoard(), game.getLastPlacedCell());
        b.board.setInteractive(humanTurn && game.getPhase() == QuartoGame.Phase.PLACE);
        b.tray.setAvailableMask(game.getAvailableMask());
        b.tray.setSelectable(humanTurn && game.getPhase() == QuartoGame.Phase.GIVE);
        renderBar(b.barTop, topPlayer());
        renderBar(b.barBottom, bottomPlayer());
        updateMenu();
    }

    private void renderBar(ItemPlayerBarBinding bar, int player) {
        bar.playerName.setText(playerName(player));
        boolean over = game == null || game.isOver();
        boolean active = !over && game.getCurrentPlayer() == player;
        bar.playerCard.setStrokeWidth(active ? dp(2.5f) : 0);
        bar.playerCard.setAlpha(over || active ? 1f : 0.82f);
        bar.playerPiece.setPiece(active && game.getPhase() == QuartoGame.Phase.PLACE ? game.getPieceInHand() : -1);
        bar.playerPiece.setVisibility(game == null ? View.INVISIBLE : View.VISIBLE);

        boolean human = isHuman(player);
        bar.playerQuarto.setVisibility(human ? View.VISIBLE : View.GONE);
        bar.playerQuarto.setEnabled(active && human && !aiBusy && (mode != Mode.ONLINE || onlineReady));
        bar.playerClock.setVisibility(clock != null ? View.VISIBLE : View.GONE);
        bar.playerStatus.setText(statusFor(player, active, human));
    }

    private String statusFor(int player, boolean active, boolean human) {
        if (game == null) {
            return getString(online != null && online.isHost() && online.getCode() != null
                    ? R.string.status_waiting_opponent_join : R.string.status_connecting);
        }
        if (game.isOver()) return getString(R.string.status_game_over);
        if (!active) return getString(R.string.status_waiting);
        if (!human) {
            if (mode == Mode.AI) return getString(R.string.status_ai_thinking);
            return getString(game.getPhase() == QuartoGame.Phase.FINAL_CALL ? R.string.status_final_wait : R.string.status_opponent_turn);
        }
        switch (game.getPhase()) {
            case GIVE: return getString(R.string.status_choose_piece);
            case PLACE: return getString(R.string.status_place_piece);
            case FINAL_CALL: return getString(R.string.status_final_call, Math.max(finalCallLeft, 0));
            default: return "";
        }
    }

    private void updateMenu() {
        Menu m = b.toolbar.getMenu();
        if (m.findItem(R.id.action_undo) == null) return;
        m.findItem(R.id.action_undo).setVisible(mode != Mode.ONLINE);
        m.findItem(R.id.action_undo).setEnabled(canUndo());
        m.findItem(R.id.action_undo).getIcon().setAlpha(canUndo() ? 255 : 90);
        m.findItem(R.id.action_new_game).setVisible(mode != Mode.ONLINE);
        m.findItem(R.id.action_resign).setVisible(mode != Mode.LOCAL && game != null && !game.isOver());
        m.findItem(R.id.action_share_code).setVisible(mode == Mode.ONLINE && online != null && online.getCode() != null);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    // ================================================================ risultato

    private String resultTitle() {
        int w = game.getWinner();
        if (w == 0) return getString(R.string.result_draw_title);
        if (mode == Mode.LOCAL) return getString(R.string.result_player_wins, playerName(w));
        return getString(isHuman(w) ? R.string.result_you_win : R.string.result_you_lose);
    }

    private String resultReason() {
        int w = game.getWinner();
        switch (game.getEndReason()) {
            case QUARTO: return getString(R.string.result_reason_quarto, playerName(w));
            case TIMEOUT: return getString(R.string.result_reason_timeout, playerName(QuartoGame.other(w)));
            case RESIGN: return getString(R.string.result_reason_resign, playerName(QuartoGame.other(w)));
            default: return getString(R.string.result_reason_draw);
        }
    }

    @VisibleForTesting
    void showResult() {
        if (game == null || !game.isOver()) return;
        b.resultBanner.setVisibility(View.GONE);
        b.tray.setVisibility(View.VISIBLE);
        b.board.setFocusedWin(-1);
        if (resultDialog != null && resultDialog.isShowing()) return;

        resultBinding = DialogResultBinding.inflate(getLayoutInflater());
        DialogResultBinding r = resultBinding;
        r.resultTitle.setText(resultTitle());
        r.resultReason.setText(resultReason());
        boolean draw = game.getWinner() == 0;
        r.resultIcon.setImageResource(draw ? R.drawable.ic_handshake : R.drawable.ic_trophy);
        List<Win> wins = game.getWins();
        for (int i = 0; i < wins.size(); i++) {
            ItemWinRowBinding row = ItemWinRowBinding.inflate(getLayoutInflater(), r.resultWins, false);
            row.winDot.setBackgroundTintList(ColorStateList.valueOf(BoardView.WIN_COLORS[i % BoardView.WIN_COLORS.length]));
            row.winAttrs.setText(WinText.attributes(this, wins.get(i)));
            row.winPosition.setText(WinText.position(this, wins.get(i).line));
            final int index = i;
            row.getRoot().setOnClickListener(v -> {
                closeResultToBoard();
                b.board.setFocusedWin(index);
            });
            r.resultWins.addView(row.getRoot());
        }
        r.resultHome.setOnClickListener(v -> goHome());
        r.resultAgain.setOnClickListener(v -> {
            if (mode == Mode.ONLINE) playAgain();
            else {
                resultDialog.dismiss();
                playAgain();
            }
        });
        r.resultClose.setOnClickListener(v -> closeResultToBoard());

        resultDialog = new MaterialAlertDialogBuilder(this)
                .setView(r.getRoot())
                .setOnCancelListener(d -> showBanner())
                .create();
        updateAgainButtons();
        resultDialog.show();
    }

    /** Chiude la finestra del risultato per guardare la scacchiera con le linee evidenziate. */
    private void closeResultToBoard() {
        if (resultDialog != null) resultDialog.dismiss();
        showBanner();
    }

    private void showBanner() {
        if (game == null || !game.isOver()) return;
        if (noQuartoSnackbar != null) noQuartoSnackbar.dismiss();
        b.bannerText.setText(resultTitle());
        b.resultBanner.setVisibility(View.VISIBLE);
        b.tray.setVisibility(View.INVISIBLE);
        updateAgainButtons();
    }

    private void hideResult() {
        if (resultDialog != null) resultDialog.dismiss();
        resultDialog = null;
        resultBinding = null;
        b.resultBanner.setVisibility(View.GONE);
        b.tray.setVisibility(View.VISIBLE);
        b.board.setFocusedWin(-1);
    }

    private void updateAgainButtons() {
        int text = mode == Mode.ONLINE ? (rematchMine ? R.string.status_waiting : R.string.result_rematch) : R.string.result_play_again;
        boolean enabled = !(mode == Mode.ONLINE && (rematchMine || opponentLeft));
        b.bannerAgain.setText(text);
        b.bannerAgain.setEnabled(enabled);
        if (resultBinding != null) {
            resultBinding.resultAgain.setText(text);
            resultBinding.resultAgain.setEnabled(enabled);
        }
    }

    // ================================================================ uscita

    private boolean gameInProgress() {
        if (mode == Mode.ONLINE) return onlineReady && game != null && !game.isOver() && !opponentLeft;
        return game != null && !game.isOver() && game.getMoveCount() > 0;
    }

    private void confirmLeave() {
        if (!gameInProgress()) {
            goHome();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_leave_title)
                .setMessage(mode == Mode.ONLINE ? R.string.confirm_leave_online_message : R.string.confirm_leave_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_leave, (d, w) -> {
                    if (mode == Mode.ONLINE && game != null && !game.isOver()) {
                        game.resign(myPlayer);
                        publishNewMoves();
                    }
                    goHome();
                })
                .show();
    }

    private void confirmNewGame() {
        if (!gameInProgress()) {
            playAgain();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_new_game)
                .setMessage(R.string.confirm_leave_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_start, (d, w) -> playAgain())
                .show();
    }

    private void confirmResign() {
        if (game == null || game.isOver()) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_resign_title)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_resign, (d, w) -> {
                    aiGeneration++;
                    aiBusy = false;
                    game.resign(mode == Mode.ONLINE ? myPlayer : 1);
                    afterStateChange();
                })
                .show();
    }

    private void goHome() {
        if (online != null) {
            online.leave();
        }
        finish();
    }

    // ================================================================ orologio

    @Override
    public void onTimeUpdated(String p1Time, String p2Time, int p1Sec, int p2Sec, boolean isP1Active) {
        setClock(b.barBottom, bottomPlayer() == 1 ? p1Time : p2Time, bottomPlayer() == 1 ? isP1Active : !isP1Active);
        setClock(b.barTop, topPlayer() == 1 ? p1Time : p2Time, topPlayer() == 1 ? isP1Active : !isP1Active);
    }

    private void setClock(ItemPlayerBarBinding bar, String time, boolean active) {
        bar.playerClock.setText(time);
        bar.playerClock.setTextColor(ContextCompat.getColor(this, active ? R.color.clock_active : R.color.clock_inactive));
    }

    @Override
    public void onPlayerTimeout(int playerNumber) {
        if (game == null || game.isOver()) return;
        aiGeneration++;
        aiBusy = false;
        game.timeout(playerNumber);
        afterStateChange();
    }

    // ================================================================ online

    private void startOnline(@Nullable String joinCode) {
        render();
        if (joinCode == null) {
            Boolean hostStarts = starterChoice == Prefs.STARTER_ME ? Boolean.TRUE
                    : starterChoice == Prefs.STARTER_OPPONENT ? Boolean.FALSE : null;
            online = OnlineGame.host(this, hostStarts, conditions, this);
            showWaiting(null);
        } else {
            b.toolbar.setTitle(getString(R.string.mode_online, joinCode));
            online = OnlineGame.join(this, joinCode, this);
            showWaiting(null);
        }
    }

    /** code == null: "Connessione…"; altrimenti mostra il codice da condividere. */
    private void showWaiting(@Nullable String code) {
        if (waitingDialog != null) waitingDialog.dismiss();
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this).setCancelable(false)
                .setNegativeButton(R.string.action_cancel, (d, w) -> goHome());
        if (code == null) {
            builder.setTitle(R.string.status_connecting).setMessage(R.string.status_waiting);
        } else {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(24), dp(8), dp(24), 0);
            TextView msg = new TextView(this);
            msg.setText(R.string.online_code_message);
            TextView codeView = new TextView(this);
            codeView.setText(code);
            codeView.setTextIsSelectable(true);
            codeView.setGravity(Gravity.CENTER);
            codeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40);
            codeView.setLetterSpacing(0.25f);
            codeView.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
            codeView.setPadding(0, dp(16), 0, dp(8));
            TextView waiting = new TextView(this);
            waiting.setText(R.string.status_waiting_opponent_join);
            waiting.setGravity(Gravity.CENTER);
            box.addView(msg);
            box.addView(codeView);
            box.addView(waiting);
            builder.setTitle(R.string.online_code_title).setView(box)
                    .setPositiveButton(R.string.online_share_code, null)
                    .setNeutralButton(R.string.online_copy_code, null);
        }
        waitingDialog = builder.create();
        waitingDialog.show();
        if (code != null) {
            waitingDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> shareCode());
            waitingDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Quarto", code));
                toast(R.string.online_copied);
            });
        }
    }

    private void shareCode() {
        if (online == null || online.getCode() == null) return;
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.online_share_text, online.getCode()));
        startActivity(Intent.createChooser(send, getString(R.string.online_share_code)));
    }

    /** Invia al server le mosse locali non ancora pubblicate. */
    private void publishNewMoves() {
        if (online == null || game == null) return;
        List<Move> h = game.getHistory();
        for (int i = sentMoves; i < h.size(); i++) {
            if (h.get(i).player == myPlayer || h.get(i).type == Move.Type.DRAW) online.sendMove(i, h.get(i));
        }
        sentMoves = Math.max(sentMoves, h.size());
    }

    @Override
    public void onCreated(String code) {
        b.toolbar.setTitle(getString(R.string.mode_online, code));
        showWaiting(code);
        render();
    }

    @Override
    public void onRoundStarted(int me, int starter, WinConditions conds, int round) {
        myPlayer = me;
        conditions = conds;
        onlineReady = true;
        rematchMine = false;
        sentMoves = 0;
        if (waitingDialog != null) {
            waitingDialog.dismiss();
            waitingDialog = null;
            if (online.isHost()) Snackbar.make(b.getRoot(), R.string.online_joined, Snackbar.LENGTH_SHORT).show();
        }
        b.toolbar.setTitle(getString(R.string.mode_online, online.getCode()));
        startNewGame(starter);
    }

    @Override
    public void onMoves(List<Move> moves) {
        if (game == null) return;
        int local = game.getMoveCount();
        if (moves.size() <= local) return; // le nostre mosse sono già applicate
        boolean ok = true;
        for (int i = local; i < moves.size(); i++) {
            if (!game.apply(moves.get(i))) {
                ok = false;
                break;
            }
        }
        if (!ok) {
            try {
                game = QuartoGame.replay(conditions, game.getStarter(), moves);
            } catch (IllegalStateException e) {
                return;
            }
        }
        sentMoves = Math.max(sentMoves, moves.size());
        afterStateChange();
    }

    @Override
    public void onOpponentPresence(boolean isOnline) {
        if (isOnline) {
            if (offlineSnackbar != null) offlineSnackbar.dismiss();
            offlineSnackbar = null;
        } else if (onlineReady && game != null && !game.isOver()) {
            offlineSnackbar = Snackbar.make(b.getRoot(), R.string.online_opponent_disconnected, Snackbar.LENGTH_INDEFINITE);
            offlineSnackbar.show();
        }
    }

    @Override
    public void onOpponentLeft() {
        opponentLeft = true;
        if (offlineSnackbar != null) offlineSnackbar.dismiss();
        if (waitingDialog != null) {
            waitingDialog.dismiss();
            waitingDialog = null;
        }
        Toast.makeText(this, R.string.online_opponent_left, Toast.LENGTH_LONG).show();
        if (game != null && !game.isOver()) {
            game.resign(QuartoGame.other(myPlayer));
            sentMoves = game.getMoveCount(); // non va pubblicata
            afterStateChange();
        } else {
            updateAgainButtons();
            render();
        }
    }

    @Override
    public void onRematch(boolean mine, boolean opponent) {
        rematchMine = mine;
        updateAgainButtons();
        if (opponent && !mine && game != null && game.isOver()) {
            Snackbar.make(b.getRoot(), R.string.rematch_requested, Snackbar.LENGTH_LONG)
                    .setAction(R.string.result_rematch, v -> playAgain()).show();
        }
    }

    @Override
    public void onError(OnlineGame.Error error, @Nullable String detail) {
        if (waitingDialog != null) {
            waitingDialog.dismiss();
            waitingDialog = null;
        }
        String msg;
        switch (error) {
            case NOT_FOUND: msg = getString(R.string.online_error_not_found, detail); break;
            case FULL: msg = getString(R.string.online_error_full); break;
            default: msg = getString(R.string.online_error_generic, detail == null ? "?" : detail);
        }
        if (onlineReady && game != null) {
            Snackbar.make(b.getRoot(), msg, Snackbar.LENGTH_LONG).show();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.menu_online)
                .setMessage(msg)
                .setCancelable(false)
                .setPositiveButton(R.string.action_ok, (d, w) -> goHome())
                .show();
    }

    // ================================================================ test

    @VisibleForTesting
    QuartoGame getGame() {
        return game;
    }

    @VisibleForTesting
    boolean isAiBusy() {
        return aiBusy;
    }
}
