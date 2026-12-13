# NightGuard Sleep (AutoDusk)

App Android (Kotlin, Jetpack Compose) che gestisce la notte: ti addormenti davanti a un video o un audio, resti raggiungibile solo dai Preferiti, ti svegli con la tua sveglia.

**Stato:** compila e supera i test; il comportamento notturno non è ancora stato provato su un telefono.

## Cosa fa
- **Fascia oraria** (predefinita 22:00–06:00): conto alla rovescia di inattività, avviso, fade di volume e velo scuro, pausa, blocco schermo. Funziona anche a schermo spento mentre qualcosa suona.
- **Tocchi:** una finestra overlay di 1 pixel rileva i tocchi senza leggere nulla; senza il permesso overlay restano gli scorrimenti via Accessibilità.
- **Rinvia / Ferma:** «Ferma» vale fino alla fine della fascia.
- **Chiamate:** il timer si sospende.
- **Non disturbare** nella fascia: chiamano solo i contatti Preferiti; sveglie e media restano udibili.
- **Sveglia** indipendente: orario per giorno, suoneria, volume crescente, vibrazione, rimando, «Salta domani»; suona anche dopo un riavvio, prima dello sblocco.
- **Test fade-out:** solo anteprima, non mette in pausa e non blocca.

## Permessi
Notifiche, allarmi esatti, esenzione batteria, overlay, Non disturbare, schermo intero, accesso alle notifiche (per mettere in pausa i player), Accessibilità (blocco schermo).

## Build
```
gradlew.bat testDebugUnitTest assembleDebug lintDebug
```
Serve JDK 17 o 21 (quello di Android Studio). `debug.keystore` è facoltativo.

## Da provare sul telefono
Tocchi, pausa e blocco sui player usati; chiamate WhatsApp/WeChat in Non disturbare; sveglia dopo riavvio; opacità del velo.
