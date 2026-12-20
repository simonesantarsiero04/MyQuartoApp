# Abilitare il gioco online (Firebase)

Il gioco online usa **Firebase Realtime Database** con **accesso anonimo**. Il piano gratuito (Spark) basta.
Senza configurazione l'app funziona lo stesso: la voce "Online" spiega che il gioco online non è configurato.

1. Vai su <https://console.firebase.google.com> e crea un progetto (Google Analytics non serve).
2. **Build → Authentication → Inizia → Metodo di accesso → Anonimo → Abilita.**
3. **Build → Realtime Database → Crea database** (scegli una regione, ad es. `europe-west1`, modalità bloccata).
   Crealo *prima* di scaricare il file di configurazione: così il file contiene l'URL del database.
4. **Impostazioni progetto → Aggiungi app → Android**, nome pacchetto `com.example.myquarto`.
   Scarica `google-services.json` e copialo in `app/google-services.json`.
5. **Realtime Database → Regole**: incolla il contenuto di [`database.rules.json`](database.rules.json) e pubblica.
6. Ricompila l'app (`./gradlew assembleDebug`). Il plugin `google-services` si attiva da solo quando il file è presente.

Per giocare: un giocatore sceglie **Online → Crea**, condivide il codice di 6 caratteri, l'altro sceglie **Partecipa** e lo inserisce.

> Nota: `google-services.json` non è un segreto in senso stretto, ma se il repository è pubblico puoi tenerlo fuori da git
> (aggiungilo a `.gitignore`) e limitare la chiave API alla tua app dalla Google Cloud Console.
