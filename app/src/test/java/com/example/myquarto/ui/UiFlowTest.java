package com.example.myquarto.ui;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import android.view.ViewGroup;
import androidx.test.core.app.ApplicationProvider;

import com.example.myquarto.R;
import com.example.myquarto.game.QuartoGame;
import com.example.myquarto.game.WinConditions;
import com.example.myquarto.game.WinPattern;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;

/**
 * Prova l'app "dal vivo" con Robolectric: schermate, partite e dialoghi. Se la proprietà di
 * sistema screenshots.dir è impostata salva anche gli screenshot.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-port-xxhdpi")
public class UiFlowTest {
    /** La partita è sempre in orizzontale. */
    static final String LAND_IT = "it-w891dp-h411dp-land-xxhdpi";
    private Context ctx;

    @Before
    public void setUp() {
        ctx = ApplicationProvider.getApplicationContext();
        ctx.getSharedPreferences("quarto_settings", Context.MODE_PRIVATE).edit().clear().commit();
    }

    // ------------------------------------------------------------ helper

    static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    static void shot(View root, String name) throws Exception {
        idle();
        String dir = System.getProperty("screenshots.dir");
        if (dir == null || root.getWidth() == 0) return;
        Bitmap bmp = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(Color.WHITE);
        root.draw(c);
        new File(dir).mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    static void shot(Activity a, String name) throws Exception {
        shot(a.getWindow().getDecorView(), name);
    }

    /** Tutto il contenuto della prima ScrollView, anche la parte fuori dallo schermo. */
    static void shotFull(Activity a, String name) throws Exception {
        idle();
        View child = findScroll(a.getWindow().getDecorView());
        if (child == null) return;
        int w = child.getWidth();
        child.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        child.layout(0, 0, w, child.getMeasuredHeight());
        shot(child, name);
    }

    static View findScroll(View v) {
        if (v instanceof android.widget.ScrollView) return ((android.widget.ScrollView) v).getChildAt(0);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View r = findScroll(((ViewGroup) v).getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    static void shotDialog(String name) throws Exception {
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull(d);
        shot(d.getWindow().getDecorView(), name);
    }

    /** Dà il pezzo e lo piazza, come farebbero due giocatori umani toccando lo schermo. */
    static void giveAndPlace(GameActivity a, int piece, int cell) {
        a.onPieceTap(piece);
        idle();
        a.onCellTap(cell);
        idle();
    }

    GameActivity startLocal() {
        return Robolectric.buildActivity(GameActivity.class, GameActivity.localIntent(ctx)).setup().get();
    }

    static String text(Activity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    // ------------------------------------------------------------ home

    @Test
    public void homeAndMenu() throws Exception {
        ActivityController<HomeActivity> c = Robolectric.buildActivity(HomeActivity.class).setup();
        HomeActivity home = c.get();
        shot(home, "01_home");

        home.findViewById(R.id.card_ai).performClick();
        shotDialog("03_dialog_ai");
        ShadowDialog.getLatestDialog().dismiss();

        home.findViewById(R.id.card_online).performClick();
        shotDialog("04_dialog_online_accesso");
        ShadowDialog.getLatestDialog().dismiss();

        home.onNavigationItem(R.id.nav_about);
        shotDialog("05_info");
    }

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-xxhdpi")
    public void onlineSetupDialog() throws Exception {
        HomeActivity home = Robolectric.buildActivity(HomeActivity.class).setup().get();
        NewGameDialogs.showOnlineSetup(home, null, null);
        shotDialog("42_online_crea");
        android.app.Dialog d = ShadowDialog.getLatestDialog();
        // tendina: scegliendo "Personalizzata" compaiono gli interruttori
        android.widget.AutoCompleteTextView preset = d.findViewById(R.id.preset);
        assertEquals("Classica", preset.getText().toString());
        preset.getOnItemClickListener().onItemClick(null, null, 4, 4);
        assertEquals(View.VISIBLE, d.findViewById(R.id.custom_rows).getVisibility());
        shotDialog("43_online_personalizzata");
        d.dismiss();

        NewGameDialogs.showOnlineSetup(home, "uid-amico", "Marco");
        shotDialog("44_sfida_amico");
        ShadowDialog.getLatestDialog().dismiss();

        home.findViewById(R.id.card_ai).performClick();
        shotDialog("45_dialog_ai_elo");
        ShadowDialog.getLatestDialog().dismiss();
    }

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-xxhdpi")
    public void tutorialPresets() throws Exception {
        TutorialActivity t = Robolectric.buildActivity(TutorialActivity.class).setup().get();
        shotFull(t, "46_tutorial_completo");
    }

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-xxhdpi")
    public void friendsPage() throws Exception {
        FriendsActivity f = Robolectric.buildActivity(FriendsActivity.class).setup().get();
        shot(f, "47_amici");
        // scontri diretti: io 3 vittorie, 2 sconfitte, 1 patta contro Marco
        com.example.myquarto.online.Friends.Record r = new com.example.myquarto.online.Friends.Record();
        r.wins = 3;
        r.losses = 2;
        r.draws = 1;
        java.util.Map<String, com.example.myquarto.online.Friends.Record> recs = new java.util.HashMap<>();
        recs.put("u1", r);
        recs.put("u2", new com.example.myquarto.online.Friends.Record());
        f.showForTest(java.util.Arrays.asList(new com.example.myquarto.online.Friends.Friend("u1", "Marco", 1234),
                new com.example.myquarto.online.Friends.Friend("u2", "TreeD", 1184)), recs);
        idle();
        View row = ((ViewGroup) f.findViewById(R.id.list)).getChildAt(0);
        assertEquals("3", ((TextView) row.findViewById(R.id.friend_wins)).getText().toString());
        assertEquals("2", ((TextView) row.findViewById(R.id.friend_losses)).getText().toString());
        assertEquals("1", ((TextView) row.findViewById(R.id.friend_draws)).getText().toString());
        shot(f, "48_amici_scontri");
    }

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-xxhdpi")
    public void profilePage() throws Exception {
        HomeActivity home = Robolectric.buildActivity(HomeActivity.class).setup().get();
        androidx.appcompat.widget.Toolbar tb = home.findViewById(R.id.toolbar);
        assertTrue(tb.getTitle() == null || tb.getTitle().length() == 0); // niente scritta in alto
        ProfileActivity p = Robolectric.buildActivity(ProfileActivity.class).setup().get();
        assertEquals("Ospite", text(p, R.id.profile_name));
        shot(p, "06_profilo");
    }

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-xxhdpi")
    public void homeItalian() throws Exception {
        HomeActivity home = Robolectric.buildActivity(HomeActivity.class).setup().get();
        assertEquals("it", LocaleHelper.current(home));
        assertEquals("🇮🇹", LocaleHelper.flag(home));
        shot(home, "01_home_it");
    }

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-night-xxhdpi")
    public void homeDarkMode() throws Exception {
        HomeActivity home = Robolectric.buildActivity(HomeActivity.class).setup().get();
        shot(home, "01_home_dark");
    }

    // ------------------------------------------------------------ partita locale

    @Test
    @Config(qualifiers = LAND_IT)
    public void localGameWithTwoSimultaneousWins() throws Exception {
        GameActivity a = startLocal();
        shot(a, "10_partita_inizio");
        QuartoGame g = a.getGame();
        assertEquals(1, g.getCurrentPlayer());

        // tocco sbagliato: prima bisogna scegliere un pezzo
        a.onCellTap(0);
        assertEquals(-1, g.getPieceAt(0));

        giveAndPlace(a, 9, 0);
        giveAndPlace(a, 11, 4);
        a.onPieceTap(13);
        idle();
        shot(a, "11_partita_pezzo_da_piazzare");
        a.onCellTap(8);
        idle();
        giveAndPlace(a, 0, 13);
        giveAndPlace(a, 2, 14);
        giveAndPlace(a, 6, 15);
        a.onPieceTap(1);
        idle();
        // chiamata sbagliata: nessun quarto, si continua
        int caller = a.getGame().getCurrentPlayer();
        a.onQuartoPressed(caller);
        idle();
        assertFalse(a.getGame().isOver());
        // messaggio disegnato dall'app, non un Toast di sistema
        assertEquals("Nessun Quarto sulla scacchiera: si continua!", String.valueOf(a.getMessage().currentText()));
        shot(a, "12a_messaggio_nessun_quarto");
        a.onCellTap(12);
        idle();
        int placer = a.getGame().getCurrentPlayer();
        a.onQuartoPressed(placer);
        idle();

        g = a.getGame();
        assertTrue(g.isOver());
        assertEquals(placer, g.getWinner());
        assertEquals(2, g.getWins().size());
        // nessuna finestra: la scacchiera resta visibile con le vittorie e il riquadro del risultato
        assertNull(ShadowDialog.getLatestDialog());
        // nessuna finestra: risultato nei pannelli, pulsanti nel pannello di destra, riserva visibile
        View right = a.findViewById(R.id.panel_right), left = a.findViewById(R.id.panel_left);
        assertEquals(View.VISIBLE, right.findViewById(R.id.player_end).getVisibility());
        assertEquals(View.GONE, left.findViewById(R.id.player_end).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.tray).getVisibility());
        View winnerPanel = placer == 1 ? right : left;
        assertEquals("Ha vinto!", ((TextView) winnerPanel.findViewById(R.id.player_status)).getText().toString());
        assertEquals(View.VISIBLE, right.findViewById(R.id.player_series).getVisibility());
        int[] s1 = a.seriesFor(1);
        assertEquals(placer == 1 ? 1 : 0, s1[0]);
        assertEquals(placer == 1 ? 0 : 1, s1[1]);
        assertEquals(0, s1[2]);
        shot(a, "12_vittoria_doppia");

        right.findViewById(R.id.player_again).performClick();
        idle();
        assertFalse(a.getGame().isOver());
        assertEquals(0, a.getGame().getMoveCount());
        assertEquals(2, a.getGame().getStarter()); // si alterna chi inizia
        assertEquals(View.GONE, right.findViewById(R.id.player_end).getVisibility());
        assertEquals(View.VISIBLE, right.findViewById(R.id.player_quarto).getVisibility());
        assertEquals(1, a.seriesFor(1)[0] + a.seriesFor(1)[1]); // la serie resta
    }

    @Test
    @Config(qualifiers = LAND_IT)
    public void rhombusWin() throws Exception {
        new Prefs(ctx).setWinConditions(WinConditions.of(WinPattern.RHOMBUS));
        GameActivity a = startLocal();
        // rombo a2, b1, c2, b3 con quattro pezzi forati
        giveAndPlace(a, 8, 13);
        giveAndPlace(a, 10, 8);
        giveAndPlace(a, 12, 5);
        giveAndPlace(a, 14, 10);
        a.onQuartoPressed(a.getGame().getCurrentPlayer());
        idle();
        assertTrue(a.getGame().isOver());
        assertEquals(WinPattern.RHOMBUS, a.getGame().getWins().get(0).line.pattern);
        assertEquals(9, a.getGame().getWins().get(0).line.index); // centro b2 = casella 9
        shot(a, "15_rombo");
    }

    @Test
    @Config(qualifiers = LAND_IT)
    public void drawWhenNobodyCallsAfterLastPiece() throws Exception {
        new Prefs(ctx).setWinConditions(WinConditions.of(WinPattern.SQUARE_4x4));
        GameActivity a = startLocal();
        int[] order = {0, 15, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
        int[] cells = {0, 3, 1, 2, 4, 5, 6, 7, 8, 9, 10, 11, 13, 14, 15, 12};
        for (int i = 0; i < 16; i++) giveAndPlace(a, order[i], cells[i]);
        assertEquals(QuartoGame.Phase.FINAL_CALL, a.getGame().getPhase());
        shot(a, "17_scacchiera_piena_countdown");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(GameActivity.FINAL_CALL_SECONDS + 1));
        assertTrue(a.getGame().isOver());
        assertEquals(0, a.getGame().getWinner());
        assertEquals(QuartoGame.EndReason.DRAW, a.getGame().getEndReason());
        assertEquals(View.VISIBLE, a.findViewById(R.id.panel_right).findViewById(R.id.player_end).getVisibility());
        assertEquals(1, a.seriesFor(1)[2]);
        shot(a, "18_patta");
    }

    @Test
    public void trayIsShuffledEachGame() {
        GameActivity a = startLocal();
        PieceTrayView tray = a.findViewById(R.id.tray);
        java.util.Set<String> orders = new java.util.HashSet<>();
        for (int i = 0; i < 5; i++) {
            int[] order = tray.getOrder();
            int mask = 0;
            for (int id : order) mask |= 1 << id;
            assertEquals(0xFFFF, mask); // sempre tutti e 16 i pezzi
            orders.add(java.util.Arrays.toString(order));
            a.playAgainForTest();
        }
        assertTrue(orders.size() > 1);
    }

    @Test
    public void undoInLocalGame() {
        GameActivity a = startLocal();
        giveAndPlace(a, 3, 5);
        assertEquals(2, a.getGame().getMoveCount());
        a.undo();
        assertEquals(1, a.getGame().getMoveCount());
        assertEquals(QuartoGame.Phase.PLACE, a.getGame().getPhase());
        assertEquals(-1, a.getGame().getPieceAt(5));
    }

    // ------------------------------------------------------------ AI

    static void waitForAi(GameActivity a) throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
            if (!a.isAiBusy()) return;
            Thread.sleep(20);
        }
        fail("l'AI non ha risposto");
    }

    @Test
    @Config(qualifiers = LAND_IT)
    public void resignAgainstAiSaysHaiAbbandonato() throws Exception {
        GameActivity a = Robolectric.buildActivity(GameActivity.class, GameActivity.aiIntent(ctx, 1, Prefs.STARTER_ME)).setup().get();
        a.getGame().resign(1);
        a.showResult();
        idle();
        View right = a.findViewById(R.id.panel_right);
        assertEquals("Hai abbandonato", ((TextView) right.findViewById(R.id.player_reason)).getText().toString());
        assertEquals("Hai perso", ((TextView) right.findViewById(R.id.player_status)).getText().toString());
        assertEquals(View.GONE, right.findViewById(R.id.player_series).getVisibility()); // niente serie contro il computer
    }

    @Test
    @Config(qualifiers = LAND_IT)
    public void playAgainstAiAndUndo() throws Exception {
        Intent in = GameActivity.aiIntent(ctx, 4, Prefs.STARTER_ME);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, in).setup().get();
        assertEquals(1, a.getGame().getCurrentPlayer());
        a.onPieceTap(5);
        idle();
        assertTrue(a.isAiBusy());
        shot(a, "20_ai_pensa");
        waitForAi(a);
        QuartoGame g = a.getGame();
        assertEquals(3, g.getMoveCount()); // G1, P2, G2
        assertEquals(1, g.getCurrentPlayer());
        assertEquals(QuartoGame.Phase.PLACE, g.getPhase());
        shot(a, "21_ai_ha_giocato");

        // l'umano non può muovere mentre... è il suo turno: piazza e dà
        int empty = 0;
        while (g.getPieceAt(empty) >= 0) empty++;
        a.onCellTap(empty);
        idle();
        int give = 0;
        while (!a.getGame().isAvailable(give)) give++;
        a.onPieceTap(give);
        idle();
        waitForAi(a);
        assertTrue(a.getGame().getMoveCount() >= 6 || a.getGame().isOver());

        // annulla: si torna a prima dell'ultima azione dell'umano
        if (!a.getGame().isOver()) {
            a.undo(); // annulla il pezzo dato (e la risposta dell'AI)
            idle();
            assertEquals(1, a.getGame().getCurrentPlayer());
            assertEquals(QuartoGame.Phase.GIVE, a.getGame().getPhase());
            assertEquals(4, a.getGame().getMoveCount());
            a.undo(); // annulla il piazzamento
            idle();
            assertEquals(QuartoGame.Phase.PLACE, a.getGame().getPhase());
            assertEquals(3, a.getGame().getMoveCount());
        }
    }

    @Test
    public void aiStartsWhenChosen() throws Exception {
        Intent in = GameActivity.aiIntent(ctx, 0, Prefs.STARTER_OPPONENT);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, in).setup().get();
        waitForAi(a);
        assertEquals(1, a.getGame().getMoveCount());
        assertEquals(1, a.getGame().getCurrentPlayer());
        assertEquals(QuartoGame.Phase.PLACE, a.getGame().getPhase());
    }

    @Test
    public void noTimerAgainstAi() {
        new Prefs(ctx).setTimer(true, 3);
        GameActivity ai = Robolectric.buildActivity(GameActivity.class, GameActivity.aiIntent(ctx, 2, Prefs.STARTER_ME)).setup().get();
        assertEquals(View.GONE, ai.findViewById(R.id.player_clock).getVisibility());
        GameActivity local = startLocal();
        assertEquals(View.VISIBLE, local.findViewById(R.id.player_clock).getVisibility());
        assertEquals(180f, local.findViewById(R.id.panel_left).getRotation(), 0f); // giocatore 2 di fronte
        assertEquals(0f, ai.findViewById(R.id.panel_left).getRotation(), 0f);
    }

    // ------------------------------------------------------------ impostazioni e tutorial

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-xxhdpi")
    public void settingsColorsAndConditions() throws Exception {
        SettingsActivity s = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        shot(s, "30_impostazioni");
        // colori troppo simili: rifiutati
        s.setHuesForTest(40f, 45f, true);
        PieceColors c = new Prefs(ctx).colors();
        assertFalse(PieceColors.tooSimilar(c.hueA, c.hueB));
        assertEquals(View.VISIBLE, s.findViewById(R.id.colors_warning).getVisibility());
        // colori diversi: accettati
        s.setHuesForTest(280f, 50f, true);
        c = new Prefs(ctx).colors();
        assertEquals(280f, c.hueA, 0.01);
        assertEquals(50f, c.hueB, 0.01);
        shot(s, "31_impostazioni_colori_nuovi");

    }

    @Test
    @Config(qualifiers = LAND_IT)
    public void customColorsInGame() throws Exception {
        new Prefs(ctx).setColors(280f, 50f);
        GameActivity a = startLocal();
        giveAndPlace(a, 0, 5);
        giveAndPlace(a, 15, 6);
        shot(a, "32_partita_colori_nuovi");
    }

    @Test
    @Config(qualifiers = "it-w411dp-h891dp-port-xxhdpi")
    public void tutorial() throws Exception {
        TutorialActivity t = Robolectric.buildActivity(TutorialActivity.class).setup().get();
        View content = t.findViewById(R.id.content);
        idle();
        // disegna tutto il contenuto scorrevole
        int w = content.getWidth();
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        content.layout(0, 0, w, content.getMeasuredHeight());
        shot(content, "40_tutorial");
        t.showDemoQuarto();
        content.layout(0, 0, w, content.getMeasuredHeight());
        shot(content, "41_tutorial_animazione_quarto");
    }

    @Test
    public void colorSimilarity() {
        assertTrue(PieceColors.tooSimilar(30, 32));
        assertFalse(PieceColors.tooSimilar(PieceColors.DEFAULT_HUE_A, PieceColors.DEFAULT_HUE_B));
        assertFalse(PieceColors.tooSimilar(0, 180));
    }
}
