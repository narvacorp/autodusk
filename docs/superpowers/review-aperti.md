# Revisioni del 13/12/2026 (Codex, Gemini, Muse)

Corretti i rilievi su sveglia, volume, «Non disturbare», tocchi e avvio dei servizi (vedi la cronologia).

## Aperti
- Una sveglia che sta suonando assorbe quella successiva (casi tipo 23:59 e 00:00).
- Riportando indietro la data, una sveglia già suonata può suonare di nuovo.
- Sveglia interrotta dalla morte del processo: Android dovrebbe ripeterla (START_REDELIVER_INTENT), non provato.
- Riavvio oltre 10 minuti dopo l'orario: niente suoneria, solo la notifica «Sveglia mancata».
- Squillo durante il fade: il fade aspetta; se rispondi si annulla. Provato il 24/12/2026 su emulatore, con l'anteprima.
- «Ferma monitoraggio» non spegne «Non disturbare» (deciso il 13/12 con Codex Astra e Opus).
- Dopo un cambio d'ora una sveglia superata da meno di 10 minuti suona (scelta voluta).
- Gli scorrimenti automatici di un'app possono rimandare il fade (scelta: meglio di un blocco a chi è sveglio).

## Scelta da confermare
Con il volume sveglia sotto la metà, la sveglia lo alza mentre suona e poi lo rimette.

## Prove
- Telefono (Motorola edge 60, 13/12/2026): fade, pausa e blocco con YouTube, tocco che annulla, sveglia a telefono bloccato, rimando.
- Solo emulatore (Android 15, 24/12/2026): squillo durante l'anteprima, «Non disturbare» con i Preferiti e ripristino a fine fascia, sveglia dopo un riavvio senza sblocco, conto alla rovescia e sveglia nella pillola di Isola.
- Da provare: chiamate WhatsApp e WeChat, podcast a schermo spento, consumo di una notte, Android da 10 a 14.
- Traduzioni fatte con l'AI, non rilette da madrelingua. Le abbreviazioni «s» e «m» dei tasti rapidi restano uguali in tutte le lingue.
