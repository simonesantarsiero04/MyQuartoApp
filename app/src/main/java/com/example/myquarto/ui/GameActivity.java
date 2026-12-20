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

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.myquarto.R;
import com.example.myquarto.ai.QuartoAI;
import com.example.myquarto.databinding.ActivityGameBinding;
import com.example.myquarto.databinding.ItemWinRowBinding;
import com.example.myquarto.game.Move;
import com.example.myquarto.game.QuartoGame;
import com.example.myquarto.game.Win;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.online.Account;
import com.example.myquarto.online.Friends;
import com.example.myquarto.online.OnlineGame;
import com.example.myquarto.online.Rating;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Schermata di gioco per le tre modalità: locale (due giocatori sullo stesso telefono), contro il
 * computer e online. Sempre in orizzontale: ai lati i pannelli dei giocatori, al centro la
 * scacchiera e accanto la riserva dei pezzi, in comune, grande quanto la scacchiera e mescolata a
 * ogni partita. La logica delle regole è in {@link QuartoGame}; qui si gestiscono turni,
 * interfaccia, AI, orologio e sincronizzazione online.
 */
public class GameActivity extends AppCompatActivity implements ChessClock.ChessClockListener, OnlineGame.Listener {

    public enum Mode { LOCAL, AI, ONLINE }

    private static final String EXTRA_MODE = "mode", EXTRA_LEVEL = "level", EXTRA_STARTER = "starter", EXTRA_CODE = "code",
            EXTRA_CONDITIONS = "conditions", EXTRA_RATED = "rated", EXTRA_PUBLIC = "public", EXTRA_INVITE = "invite",
            EXTRA_MINUTES = "minutes";
    /** Online: margine prima di dichiarare scaduto il tempo di un avversario che non lo comunica. */
    static final long TIMEOUT_GRACE_MS = 8000;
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

    public static Intent onlineHostIntent(Context c, OnlineGame.Options o) {
        return new Intent(c, GameActivity.class).putExtra(EXTRA_MODE, Mode.ONLINE.name())
                .putExtra(EXTRA_CONDITIONS, o.conditions.toMask()).putExtra(EXTRA_RATED, o.rated)
                .putExtra(EXTRA_PUBLIC, o.isPublic).putExtra(EXTRA_INVITE, o.inviteUid)
                .putExtra(EXTRA_MINUTES, o.minutes);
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
    private GameMessage message;
    private boolean offlineShown;
    /** Partita online valida per la classifica ELO (round corrente). */
    private Rating.Game rated;
    /** Nomi e punteggi dei giocatori online, per i pannelli (indice = giocatore). */
    private final String[] onlineLabels = new String[3];
    // orologio e chiamata finale
    private ChessClock clock;
    private int finalCallLeft;
    private final Runnable finalCallTick = this::onFinalCallTick;
    // pannelli dei giocatori: a sinistra e a destra
    private PlayerBar barLeft, barRight;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityGameBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        message = new GameMessage(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowInsetsControllerCompat insets = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        insets.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        insets.hide(WindowInsetsCompat.Type.systemBars());

        prefs = new Prefs(this);
        colors = prefs.colors();
        Intent in = getIntent();
        mode = Mode.valueOf(in.getStringExtra(EXTRA_MODE) == null ? Mode.LOCAL.name() : in.getStringExtra(EXTRA_MODE));
        starterChoice = in.getIntExtra(EXTRA_STARTER, Prefs.STARTER_RANDOM);
        aiLevel = in.getIntExtra(EXTRA_LEVEL, 3);
        conditions = in.hasExtra(EXTRA_CONDITIONS) ? WinConditions.fromMask(in.getIntExtra(EXTRA_CONDITIONS, 0)) : prefs.winConditions();
        if (conditions.isEmpty()) conditions = prefs.winConditions();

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
                // niente orologio contro il computer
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
        if (waitingDialog != null) waitingDialog.dismiss();
        message.clear();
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
        barLeft = PlayerBar.inflate(b.panelLeft);
        barRight = PlayerBar.inflate(b.panelRight);
        // partita locale: il giocatore 2 siede di fronte, il suo pannello è capovolto
        b.panelLeft.setRotation(mode == Mode.LOCAL ? 180f : 0f);
        b.board.setColors(colors);
        b.tray.setColors(colors);
        barLeft.piece.setColors(colors);
        barRight.piece.setColors(colors);
        b.board.setOnCellTapListener(this::onCellTap);
        b.tray.setOnPieceTapListener(this::onPieceTap);
        barLeft.quarto.setOnClickListener(v -> onQuartoPressed(leftPlayer()));
        barRight.quarto.setOnClickListener(v -> onQuartoPressed(rightPlayer()));
        b.bannerHome.setOnClickListener(v -> goHome());
        b.bannerAgain.setOnClickListener(v -> playAgain());

        barLeft.avatar.setImageResource(mode == Mode.AI ? R.drawable.ic_computer : mode == Mode.ONLINE ? R.drawable.ic_online : R.drawable.ic_person);
        barRight.avatar.setImageResource(R.drawable.ic_person);
    }

    // ================================================================ giocatori

    /** A destra: io (online), io contro il computer, il giocatore 1 in locale. */
    int rightPlayer() {
        return mode == Mode.ONLINE ? myPlayer : 1;
    }

    int leftPlayer() {
        return QuartoGame.other(rightPlayer());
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
        b.tray.shuffle(random);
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
                    message.show(R.string.online_opponent_left, GameMessage.SHORT);
                } else if (online != null) {
                    rematchMine = true;
                    online.requestRematch();
                    updateAgainButtons();
                    message.show(R.string.rematch_waiting, GameMessage.LONG);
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
        if (mode == Mode.ONLINE) {
            publishNewMoves();
            updateRating();
        }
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
                message.show(R.string.no_quarto, GameMessage.SHORT);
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
            renderBar(barLeft, leftPlayer());
            renderBar(barRight, rightPlayer());
            updateMenu();
            return;
        }
        int current = game.getCurrentPlayer();
        boolean humanTurn = !game.isOver() && isHuman(current) && !aiBusy && (mode != Mode.ONLINE || onlineReady);
        b.board.setBoard(game.getBoard(), game.getLastPlacedCell());
        b.board.setInteractive(humanTurn && game.getPhase() == QuartoGame.Phase.PLACE);
        b.tray.setAvailableMask(game.getAvailableMask());
        b.tray.setSelectable(humanTurn && game.getPhase() == QuartoGame.Phase.GIVE);
        renderBar(barLeft, leftPlayer());
        renderBar(barRight, rightPlayer());
        updateMenu();
    }

    private void renderBar(PlayerBar bar, int player) {
        bar.name.setText(mode == Mode.ONLINE && onlineLabels[player] != null ? onlineLabels[player] : playerName(player));
        boolean over = game == null || game.isOver();
        boolean active = !over && game.getCurrentPlayer() == player;
        bar.card.setStrokeWidth(active ? dp(2.5f) : 0);
        bar.card.setAlpha(over || active ? 1f : 0.82f);
        bar.piece.setPiece(active && game.getPhase() == QuartoGame.Phase.PLACE ? game.getPieceInHand() : -1);
        bar.piece.setVisibility(game == null ? View.INVISIBLE : View.VISIBLE);

        boolean human = isHuman(player);
        bar.quarto.setVisibility(human ? View.VISIBLE : View.INVISIBLE);
        bar.quarto.setEnabled(active && human && !aiBusy && (mode != Mode.ONLINE || onlineReady));
        bar.clock.setVisibility(clock != null ? View.VISIBLE : View.GONE);
        bar.status.setText(statusFor(player, active, human));
    }

    private String statusFor(int player, boolean active, boolean human) {
        if (game == null) {
            return getString(online != null && online.isHost() && online.getCode() != null
                    ? R.string.status_waiting_opponent_join : R.string.status_connecting);
        }
        if (game.isOver()) {
            if (game.getWinner() == player) return getString(R.string.status_winner);
            return getString(R.string.status_game_over);
        }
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
        message.show(res, GameMessage.SHORT);
    }

    // ================================================================ risultato

    private String resultTitle() {
        int w = game.getWinner();
        if (w == 0) return getString(R.string.result_draw_title);
        if (mode == Mode.LOCAL) return getString(R.string.result_player_wins, playerName(w));
        return getString(isHuman(w) ? R.string.result_you_win : R.string.result_you_lose);
    }

    /** True se il giocatore è "Tu" (contro il computer o online), per le frasi in seconda persona. */
    private boolean isMe(int player) {
        return (mode == Mode.AI && player != aiPlayer) || (mode == Mode.ONLINE && player == myPlayer);
    }

    private String resultReason() {
        int w = game.getWinner();
        switch (game.getEndReason()) {
            case QUARTO: return isMe(w) ? getString(R.string.result_reason_quarto_you)
                    : getString(R.string.result_reason_quarto, playerName(w));
            case TIMEOUT: return isMe(QuartoGame.other(w)) ? getString(R.string.result_reason_timeout_you)
                    : getString(R.string.result_reason_timeout, playerName(QuartoGame.other(w)));
            case RESIGN: return isMe(QuartoGame.other(w)) ? getString(R.string.result_reason_resign_you)
                    : getString(R.string.result_reason_resign, playerName(QuartoGame.other(w)));
            default: return getString(R.string.result_reason_draw);
        }
    }

    /**
     * Fine partita: niente finestra, la scacchiera resta visibile con le linee vincenti evidenziate e
     * al posto della riserva compare il riquadro con il risultato, le vittorie e i pulsanti.
     */
    @VisibleForTesting
    void showResult() {
        if (game == null || !game.isOver()) return;
        message.dismiss();
        b.board.setFocusedWin(-1);
        b.bannerText.setText(resultTitle());
        b.bannerReason.setText(resultReason());
        b.bannerIcon.setImageResource(game.getWinner() == 0 ? R.drawable.ic_handshake : R.drawable.ic_trophy);
        b.bannerWins.removeAllViews();
        List<Win> wins = game.getWins();
        for (int i = 0; i < wins.size(); i++) {
            ItemWinRowBinding row = ItemWinRowBinding.inflate(getLayoutInflater(), b.bannerWins, false);
            row.winDot.setBackgroundTintList(ColorStateList.valueOf(BoardView.WIN_COLORS[i % BoardView.WIN_COLORS.length]));
            row.winAttrs.setText(WinText.attributes(this, wins.get(i)));
            final int index = i;
            // tocco su una vittoria: la si evidenzia da sola; un secondo tocco le mostra di nuovo tutte
            row.getRoot().setOnClickListener(v -> b.board.setFocusedWin(b.board.getFocusedWin() == index ? -1 : index));
            b.bannerWins.addView(row.getRoot());
        }
        b.resultBanner.setVisibility(View.VISIBLE);
        b.tray.setVisibility(View.INVISIBLE);
        updateAgainButtons();
        updateAddFriend();
    }

    /** Online, a fine partita: "Aggiungi agli amici" se l'avversario non lo è già. */
    private void updateAddFriend() {
        b.bannerAddFriend.setVisibility(View.GONE);
        if (mode != Mode.ONLINE || online == null) return;
        String opp = online.getOpponentUid();
        if (opp == null) return;
        com.example.myquarto.online.Friends.isFriend(opp, already -> {
            if (already || isFinishing() || game == null || !game.isOver()) return;
            b.bannerAddFriend.setEnabled(true);
            b.bannerAddFriend.setText(R.string.friends_add);
            b.bannerAddFriend.setVisibility(View.VISIBLE);
            b.bannerAddFriend.setOnClickListener(v -> {
                String label = onlineLabels[QuartoGame.other(myPlayer)];
                int cut = label == null ? -1 : label.lastIndexOf(" · ");
                String name = label == null ? getString(R.string.player_opponent) : cut > 0 ? label.substring(0, cut) : label;
                com.example.myquarto.online.Friends.add(opp, name);
                b.bannerAddFriend.setText(R.string.friends_added);
                b.bannerAddFriend.setEnabled(false);
            });
        });
    }

    private void hideResult() {
        b.resultBanner.setVisibility(View.GONE);
        b.tray.setVisibility(View.VISIBLE);
        b.board.setFocusedWin(-1);
    }

    private void updateAgainButtons() {
        int text = mode == Mode.ONLINE ? (rematchMine ? R.string.status_waiting : R.string.result_rematch) : R.string.result_play_again;
        boolean enabled = !(mode == Mode.ONLINE && (rematchMine || opponentLeft));
        b.bannerAgain.setText(text);
        b.bannerAgain.setEnabled(enabled);
    }

    // ================================================================ uscita

    /** true durante una partita in corso (gli inviti in arrivo diventano notifiche). */
    boolean isBusy() {
        return gameInProgress();
    }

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
        setClock(barRight, rightPlayer() == 1 ? p1Time : p2Time, rightPlayer() == 1 ? isP1Active : !isP1Active);
        setClock(barLeft, leftPlayer() == 1 ? p1Time : p2Time, leftPlayer() == 1 ? isP1Active : !isP1Active);
    }

    private void setClock(PlayerBar bar, String time, boolean active) {
        bar.clock.setText(time);
        bar.clock.setTextColor(ContextCompat.getColor(this, active ? R.color.clock_active : R.color.clock_inactive));
    }

    @Override
    public void onPlayerTimeout(int playerNumber) {
        if (game == null || game.isOver()) return;
        if (mode == Mode.ONLINE && playerNumber != myPlayer) {
            // il tempo dell'avversario lo dichiara il suo telefono; se non arriva (disconnesso), lo
            // dichiariamo noi dopo un margine per i ritardi di rete
            QuartoGame g = game;
            handler.postDelayed(() -> {
                if (game != g || game.isOver() || online == null) return;
                game.timeout(playerNumber);
                online.sendMove(game.getMoveCount() - 1, game.getHistory().get(game.getMoveCount() - 1));
                sentMoves = game.getMoveCount();
                afterStateChange();
            }, TIMEOUT_GRACE_MS);
            return;
        }
        aiGeneration++;
        aiBusy = false;
        game.timeout(playerNumber);
        afterStateChange();
    }

    // ================================================================ online

    /** Classifica ELO: la partita conta dalla prima mossa; a fine partita si registra il risultato. */
    private void updateRating() {
        if (online == null || game == null || online.getCode() == null) return;
        recordHeadToHead();
        if (!online.isRated()) return;
        if (rated == null || !rated.matches(online.getCode(), online.getRound())) {
            rated = new Rating.Game(online.getCode(), online.getRound());
        }
        boolean placed = false;
        for (Move m : game.getHistory()) if (m.type == Move.Type.PLACE) placed = true;
        if (placed) rated.begin(online.getOpponentUid());
        if (game.isOver()) {
            int w = game.getWinner();
            rated.finish(w == myPlayer ? Rating.Outcome.WIN : w == 0 ? Rating.Outcome.DRAW : Rating.Outcome.LOSS);
        }
    }

    /** Codice e round dell'ultima partita già registrata negli scontri diretti. */
    @Nullable
    private String headToHeadDone;

    /** A fine partita (se è stato piazzato almeno un pezzo) salva il risultato contro questo avversario. */
    private void recordHeadToHead() {
        if (!game.isOver()) return;
        String key = online.getCode() + "/" + online.getRound();
        if (key.equals(headToHeadDone)) return;
        boolean placed = false;
        for (Move m : game.getHistory()) if (m.type == Move.Type.PLACE) placed = true;
        if (!placed) return;
        headToHeadDone = key;
        com.google.firebase.auth.FirebaseUser user = Account.current(this);
        String me = user == null ? "" : user.getUid();
        int w = game.getWinner();
        String winner = w == 0 ? Friends.DRAW : w == myPlayer ? me : online.getOpponentUid();
        Friends.recordResult(online.getCode(), online.getRound(), online.getOpponentUid(), winner, err -> {
            if (!isFinishing()) message.show(getString(R.string.h2h_save_error, err), GameMessage.LONG);
        });
    }

    /** Nomi e punteggi nei pannelli: "Nome · 1234". Si aggiorna a ogni round. */
    private void loadOnlineLabels() {
        if (online == null) return;
        int opponent = QuartoGame.other(myPlayer);
        com.google.firebase.auth.FirebaseUser me = Account.current(this);
        if (me != null) {
            Rating.load(me.getUid(), p -> {
                if (p != null) onlineLabels[myPlayer] = p.name + " · " + p.elo;
                render();
            });
        }
        String oppUid = online.getOpponentUid();
        if (oppUid != null) {
            Rating.load(oppUid, p -> {
                if (p != null) onlineLabels[opponent] = p.name + " · " + p.elo;
                render();
            });
        }
    }

    private void startOnline(@Nullable String joinCode) {
        render();
        com.google.firebase.auth.FirebaseUser me = Account.current(this);
        if (me != null) Rating.ensureProfile(me);
        if (joinCode == null) {
            Intent in = getIntent();
            online = OnlineGame.host(this, new OnlineGame.Options(conditions, in.getBooleanExtra(EXTRA_RATED, true),
                    in.getBooleanExtra(EXTRA_PUBLIC, false), in.getStringExtra(EXTRA_INVITE),
                    in.getIntExtra(EXTRA_MINUTES, 0)), this);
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
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.online_share_text, online.getCode(), HomeActivity.DOWNLOAD_URL));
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
            if (online.isHost()) message.show(R.string.online_joined, GameMessage.SHORT);
        }
        b.toolbar.setTitle(getString(R.string.mode_online, online.getCode() + " · "
                + getString(online.isRated() ? R.string.online_mode_rated : R.string.online_mode_friendly)
                + " · " + ConditionsPicker.shortName(this, conds)
                + (online.getMinutes() > 0 ? " · " + getString(R.string.time_minutes_short, online.getMinutes()) : "")));
        // orologio: ognuno ha gli stessi minuti; ogni telefono comunica la scadenza del proprio tempo
        if (online.getMinutes() > 0 && clock == null) clock = new ChessClock(online.getMinutes(), this);
        startNewGame(starter);
        loadOnlineLabels();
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
            if (offlineShown) message.dismiss();
            offlineShown = false;
        } else if (onlineReady && game != null && !game.isOver()) {
            message.show(R.string.online_opponent_disconnected, GameMessage.INDEFINITE);
            offlineShown = true;
        }
    }

    @Override
    public void onOpponentLeft() {
        opponentLeft = true;
        offlineShown = false;
        if (waitingDialog != null) {
            waitingDialog.dismiss();
            waitingDialog = null;
        }
        message.show(R.string.online_opponent_left, GameMessage.LONG);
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
            message.show(getString(R.string.rematch_requested), GameMessage.LONG, getString(R.string.result_rematch), this::playAgain);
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
            message.show(msg, GameMessage.LONG);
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
    GameMessage getMessage() {
        return message;
    }

    @VisibleForTesting
    QuartoGame getGame() {
        return game;
    }

    @VisibleForTesting
    void playAgainForTest() {
        playAgain();
    }

    @VisibleForTesting
    boolean isAiBusy() {
        return aiBusy;
    }
}
