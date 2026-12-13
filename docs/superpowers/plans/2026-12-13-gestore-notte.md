# Gestore della notte — piano

**Spec:** ../specs/2026-12-13-gestore-notte-design.md
**Esecuzione:** Claude e Codex in parallelo, su file separati; revisione incrociata alla fine.
**Vincoli:** minSdk 24, targetSdk 36, Kotlin + Compose, nessuna nuova libreria, testi in italiano, TDD sulla logica pura.

## A. Codex — sveglia (solo file nuovi in `com/example/alarm/` e test in `test/java/com/example/alarm/`)
- [ ] `AlarmConfig` + calcolo del prossimo squillo (giorni, salta il prossimo, spenta, cambio ora legale), con test
- [ ] Persistenza in storage device-protected; `WakeAlarmScheduler.reschedule(context)` con `setAlarmClock`
- [ ] Receiver (squillo, boot anche prima dello sblocco, cambio ora), servizio che suona, schermata a tutto schermo
- [ ] `AlarmScreen()` composable; `WakeAlarmState.ringing: StateFlow<Boolean>`
- [ ] `docs/superpowers/alarm-manifest.xml` con voci da aggiungere al manifest

## B. Claude — base, «Non disturbare», integrazione
- [ ] `SleepTimer` puro (inattività, snooze) con test
- [ ] Finestra oraria: avvio solo in fascia, «Ferma» fino a fine fascia, con test
- [ ] Tocchi: sentinella `FLAG_WATCH_OUTSIDE_TOUCH`; accessibilità solo scorrimento e blocco
- [ ] Schermo spento, chiamate, pausa verificata, test fade innocuo, niente `WRITE_SETTINGS`, solo `specialUse`
- [ ] `DndController` sulla fascia, con permesso in checklist
- [ ] Integrazione sveglia: manifest, navigazione, il fade si annulla se la sveglia suona
- [ ] `gradlew.bat`, firma debug di ripiego, README

## Modi di guasto da controllare
1. Riavvio notturno senza sblocco: la sveglia suona comunque.
2. «Non disturbare» già acceso dall'utente: alla fine della fascia resta acceso.
3. Permesso negato (allarmi esatti, Non disturbare, overlay): l'app lo dice, non fallisce in silenzio.
4. Sveglia mentre il velo è attivo: il velo sparisce.
5. Chiamata durante il fade: il fade si ferma e il volume torna.
