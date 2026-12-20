package com.example.myquarto.online;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.os.CancellationSignal;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

/**
 * Account del giocatore: accesso con Google tramite Firebase Auth.
 * L'accesso è obbligatorio per il gioco online e per la classifica; le partite in locale e contro
 * il computer non lo richiedono.
 */
public final class Account {
    /** Messaggio d'errore: sul dispositivo non c'è nessun account Google. */
    public static final String NO_ACCOUNT = "no_account";

    private Account() {
    }

    public interface Callback {
        void onSignedIn(@NonNull FirebaseUser user);

        /** @param cancelled true se è stato l'utente a chiudere la finestra di scelta dell'account */
        void onError(boolean cancelled, @Nullable String message);
    }

    /** L'utente collegato con un account vero (non anonimo), oppure null. */
    @Nullable
    public static FirebaseUser current(Context context) {
        if (!OnlineGame.isAvailable(context)) return null;
        try {
            FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
            return u != null && !u.isAnonymous() ? u : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isSignedIn(Context context) {
        return current(context) != null;
    }

    @Nullable
    public static String displayName(FirebaseUser user) {
        String n = user.getDisplayName();
        if (n != null && !n.trim().isEmpty()) return n.trim();
        String e = user.getEmail();
        return e != null && e.contains("@") ? e.substring(0, e.indexOf('@')) : null;
    }

    @Nullable
    public static Uri photo(FirebaseUser user) {
        return user.getPhotoUrl();
    }

    /** L'identificativo "client web" generato dal plugin google-services, oppure null se manca. */
    @Nullable
    static String webClientId(Context context) {
        int id = context.getResources().getIdentifier("default_web_client_id", "string", context.getPackageName());
        return id == 0 ? null : context.getString(id);
    }

    /** Mostra la scelta dell'account Google e accede a Firebase con quello scelto. */
    public static void signInWithGoogle(Activity activity, Callback callback) {
        String clientId = webClientId(activity);
        if (clientId == null || !OnlineGame.isAvailable(activity)) {
            callback.onError(false, "google-services");
            return;
        }
        GetSignInWithGoogleOption option = new GetSignInWithGoogleOption.Builder(clientId).build();
        GetCredentialRequest request = new GetCredentialRequest.Builder().addCredentialOption(option).build();
        CredentialManager.create(activity).getCredentialAsync(activity, request, new CancellationSignal(),
                ContextCompat.getMainExecutor(activity),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        firebaseSignIn(response.getCredential(), callback);
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        callback.onError(e instanceof GetCredentialCancellationException,
                                e instanceof NoCredentialException ? NO_ACCOUNT : e.getMessage());
                    }
                });
    }

    private static void firebaseSignIn(Credential credential, Callback callback) {
        if (!(credential instanceof CustomCredential)
                || !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
            callback.onError(false, "credential " + credential.getType());
            return;
        }
        String idToken;
        try {
            idToken = GoogleIdTokenCredential.createFrom(credential.getData()).getIdToken();
        } catch (Exception e) {
            callback.onError(false, e.getMessage());
            return;
        }
        AuthCredential firebaseCredential = GoogleAuthProvider.getCredential(idToken, null);
        FirebaseAuth.getInstance().signInWithCredential(firebaseCredential)
                .addOnSuccessListener(r -> {
                    if (r.getUser() != null) callback.onSignedIn(r.getUser());
                    else callback.onError(false, "auth");
                })
                .addOnFailureListener(e -> callback.onError(false, e.getMessage()));
    }

    public static void signOut(Context context) {
        try {
            FirebaseAuth.getInstance().signOut();
        } catch (Exception ignored) {
        }
        CredentialManager.create(context).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                new CancellationSignal(), ContextCompat.getMainExecutor(context),
                new CredentialManagerCallback<Void, ClearCredentialException>() {
                    @Override
                    public void onResult(Void unused) {
                    }

                    @Override
                    public void onError(@NonNull ClearCredentialException e) {
                    }
                });
    }
}
