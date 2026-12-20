package com.example.myquarto.ui;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.example.myquarto.R;
import com.example.myquarto.online.Account;
import com.example.myquarto.online.Friends;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.HashMap;
import java.util.Map;

/**
 * Riceve gli inviti degli amici finché l'app è aperta o in sottofondo: con l'app in primo piano
 * mostra una finestra, altrimenti una notifica di sistema. (Le notifiche push con l'app chiusa
 * richiederebbero un server, non disponibile nel piano gratuito di Firebase.)
 */
public final class InviteCenter implements Application.ActivityLifecycleCallbacks, Friends.InviteListener {
    static final String CHANNEL = "invites";
    static final String EXTRA_JOIN_CODE = "join_code", EXTRA_FROM = "invite_from";

    @Nullable
    private static InviteCenter instance;

    private final Context app;
    @Nullable
    private Runnable stop;
    @Nullable
    private Activity resumed;
    private final Map<String, AlertDialog> dialogs = new HashMap<>();
    private final Map<String, Friends.Invite> pending = new HashMap<>();

    private InviteCenter(Context app) {
        this.app = app.getApplicationContext();
    }

    /** Avvia l'ascolto degli inviti (se l'utente ha fatto l'accesso). Si può chiamare più volte. */
    public static void start(Activity a) {
        if (!Account.isSignedIn(a)) return;
        if (instance == null) {
            instance = new InviteCenter(a);
            a.getApplication().registerActivityLifecycleCallbacks(instance);
            instance.resumed = a;
        }
        if (instance.stop == null) instance.stop = Friends.watchInvites(instance);
    }

    /** Ferma l'ascolto (all'uscita dall'account). */
    public static void stop() {
        if (instance != null && instance.stop != null) {
            instance.stop.run();
            instance.stop = null;
        }
    }

    // ------------------------------------------------------------ inviti

    @Override
    public void onInvite(Friends.Invite invite) {
        pending.put(invite.fromUid, invite);
        if (resumed != null && !resumed.isFinishing() && !(resumed instanceof GameActivity && ((GameActivity) resumed).isBusy())) {
            showDialog(resumed, invite);
        } else {
            notify(invite);
        }
    }

    @Override
    public void onInviteGone(String fromUid) {
        pending.remove(fromUid);
        AlertDialog d = dialogs.remove(fromUid);
        if (d != null && d.isShowing()) d.dismiss();
        NotificationManagerCompat.from(app).cancel(fromUid.hashCode());
    }

    private void showDialog(Activity a, Friends.Invite i) {
        AlertDialog old = dialogs.remove(i.fromUid);
        if (old != null && old.isShowing()) old.dismiss();
        AlertDialog d = new MaterialAlertDialogBuilder(a)
                .setTitle(a.getString(R.string.invite_title, i.name))
                .setIcon(R.drawable.ic_online)
                .setMessage(message(a, i))
                .setNegativeButton(R.string.invite_decline, (x, w) -> Friends.dismiss(i.fromUid))
                .setPositiveButton(R.string.invite_accept, (x, w) -> accept(a, i.fromUid, i.code))
                .setCancelable(false)
                .show();
        d.setOwnerActivity(a);
        dialogs.put(i.fromUid, d);
        NotificationManagerCompat.from(app).cancel(i.fromUid.hashCode());
    }

    static String message(Context c, Friends.Invite i) {
        return c.getString(R.string.invite_message, i.name, i.elo,
                c.getString(i.rated ? R.string.mode_rated_lower : R.string.mode_friendly_lower),
                ConditionsPicker.shortName(c, i.conditions), NewGameDialogs.timeLabel(c, i.minutes));
    }

    static void accept(Activity a, String fromUid, String code) {
        Friends.dismiss(fromUid);
        a.startActivity(GameActivity.onlineJoinIntent(a, code));
    }

    private void notify(Friends.Invite i) {
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, app.getString(R.string.invite_channel),
                    NotificationManager.IMPORTANCE_HIGH));
        }
        // il permesso delle notifiche esiste da Android 13; prima sono permesse di base
        if (android.os.Build.VERSION.SDK_INT >= 33
                && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return;
        Intent open = new Intent(app, HomeActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_JOIN_CODE, i.code).putExtra(EXTRA_FROM, i.fromUid);
        PendingIntent pi = PendingIntent.getActivity(app, i.fromUid.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder n = new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_online)
                .setContentTitle(app.getString(R.string.invite_title, i.name))
                .setContentText(message(app, i))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message(app, i)))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(pi);
        NotificationManagerCompat.from(app).notify(i.fromUid.hashCode(), n.build());
    }

    /** Apertura dalla notifica: entra subito nella partita dell'invito. */
    static boolean handleIntent(Activity a, @Nullable Intent in) {
        if (in == null || in.getStringExtra(EXTRA_JOIN_CODE) == null) return false;
        String code = in.getStringExtra(EXTRA_JOIN_CODE);
        String from = in.getStringExtra(EXTRA_FROM);
        in.removeExtra(EXTRA_JOIN_CODE);
        if (from != null) accept(a, from, code);
        else a.startActivity(GameActivity.onlineJoinIntent(a, code));
        return true;
    }

    // ------------------------------------------------------------ attività in primo piano

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
        resumed = activity;
        // inviti arrivati mentre l'app era in sottofondo: ora si mostrano come finestra
        if (!(activity instanceof GameActivity && ((GameActivity) activity).isBusy())) {
            for (Friends.Invite i : pending.values()) {
                AlertDialog d = dialogs.get(i.fromUid);
                if (d == null || !d.isShowing()) showDialog(activity, i);
            }
        }
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
        if (resumed == activity) resumed = null;
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
        for (Map.Entry<String, AlertDialog> e : new HashMap<>(dialogs).entrySet()) {
            if (e.getValue().getOwnerActivity() == activity || !e.getValue().isShowing()) {
                if (e.getValue().isShowing()) e.getValue().dismiss();
                dialogs.remove(e.getKey());
            }
        }
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle b) {
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle b) {
    }
}
