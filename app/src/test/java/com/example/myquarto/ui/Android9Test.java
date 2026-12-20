package com.example.myquarto.ui;

import static org.junit.Assert.assertNotNull;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;

import com.example.myquarto.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowDialog;

/** Le schermate principali si aprono anche su Android 9 (API 28). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "it-w411dp-h891dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class Android9Test {
    @Test
    public void mainScreensOpen() throws Exception {
        HomeActivity home = Robolectric.buildActivity(HomeActivity.class).setup().get();
        home.findViewById(R.id.card_ai).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(ShadowDialog.getLatestDialog());
        ShadowDialog.getLatestDialog().dismiss();
        NewGameDialogs.showOnlineSetup(home, null, null);
        shadowOf(Looper.getMainLooper()).idle();
        Robolectric.buildActivity(ProfileActivity.class).setup();
        Robolectric.buildActivity(FriendsActivity.class).setup();
        Robolectric.buildActivity(SettingsActivity.class).setup();
        Robolectric.buildActivity(TutorialActivity.class).setup();
        UiFlowTest.idle();
        Robolectric.buildActivity(GameActivity.class, GameActivity.aiIntent(home, 2, Prefs.STARTER_RANDOM)).setup();
        Robolectric.buildActivity(GameActivity.class, GameActivity.localIntent(home)).setup();
        UiFlowTest.idle();
    }
}
