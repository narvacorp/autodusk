# Gestore della notte — progetto approvato il 13/12/2026

## Scopo
Un'unica app per la notte: ti addormenti davanti a un video o un audio, resti raggiungibile solo da chi conta, ti svegli con la tua sveglia.

## Requisiti
- Fascia oraria: l'inizio accende «Non disturbare», la fine riporta com'era. Chiamano solo i Preferiti; nessun «chiamante ripetuto». Allarmi e media restano permessi.
- Sveglia separata dalla fascia: orario per giorno della settimana, suoneria a scelta, volume che sale piano, vibrazione, rimando con durata a scelta, spegni, «salta domani». Interruttore proprio: da spenta il resto funziona; suona anche con il monitoraggio spento.
- Prima la base: tocchi rilevati, intervento anche a schermo spento, pausa verificata, snooze esatto, «Ferma» valido per tutta la fascia, niente avvio fuori fascia, luminosità di sistema mai modificata, test fade senza pausa né blocco, fallback video muti spento di default, nessun intervento durante le chiamate, solo FGS `specialUse`, build riproducibile con `gradlew.bat`.

## Non obiettivi
Due flavor, pubblicazione su Play, cambio di package, accelerometro, lista di contatti propria.

## Approcci considerati
- Gestire le chiamate da sé: scartato, serve leggere il registro chiamate.
- «Non disturbare» di Android con i Preferiti: scelto.
- Sveglia sopra gli allarmi esatti esistenti: scartata a favore di `AlarmManager.setAlarmClock`, che suona anche in Doze.

## Rischi da provare sul telefono
Rilevamento tocchi con `FLAG_WATCH_OUTSIDE_TOUCH`; chiamate WhatsApp/WeChat in «Non disturbare»; opacità reale del velo; blocco e pausa.
