<p align="center"><img src="docs/img/banner-it.jpg" alt="AutoDusk. Ti addormenti davanti a un video? Il telefono se ne accorge."></p>

<p align="center">
  <b>Ti addormenti davanti a un video? Il telefono se ne accorge.</b><br>
  Android 10 o successivo · Niente pubblicità · Niente account · Nessun accesso a Internet
</p>

**[Sito](https://narvacorp.org/it/autodusk/)** · **[La storia di come è nata](https://narvacorp.org/it/narvalog/autodusk/)** · **[Scarica la beta](https://github.com/narvacorp/autodusk/releases)**

<sub>[Read in English](README.md)</sub>

Le app dei video tengono lo schermo acceso. Se ti addormenti, vanno avanti fino a mattina. E se ti svegli alle tre, rimetti un video e ti riaddormenti, succede di nuovo.

AutoDusk resta di guardia **per tutta la notte**, non solo per il primo sonno: quando smetti di toccare lo schermo abbassa piano audio e luce, mette in pausa il video e blocca il telefono. Al mattino ti sveglia.

## Uno sguardo

<p align="center">
  <img src="docs/img/pannello-it.jpg" width="200" alt="Pannello principale con il conto alla rovescia">
  <img src="docs/img/sveglia-it.jpg" width="200" alt="Orari settimanali della sveglia">
  <img src="docs/img/squillo-it.jpg" width="200" alt="Sveglia che suona, con Rimanda e Spegni">
  <img src="docs/img/isola-it.jpg" width="200" alt="Il conto alla rovescia di AutoDusk nella pillola di Isola">
</p>

## Cosa fa

- **Sfuma.** Dopo 10 minuti senza tocchi abbassa volume e luminosità in 90 secondi, poi mette in pausa e blocca. I due tempi li scegli tu.
- **Un tocco annulla tutto**, anche a metà.
- **Prima chiede.** Poco prima compare un avviso silenzioso, «Stai ancora guardando?».
- **Le chiamate vengono prima.** Mentre il telefono squilla l'oscuramento aspetta; se rispondi, si annulla.
- **Non disturbare**, se lo vuoi: nella fascia notturna squillano solo i contatti Preferiti.
- **Una sveglia a parte:** un orario per ogni giorno, volume che sale piano, due tasti grandi, «Salta domani». Puoi usare solo quella, o lasciarla spenta.

## Funziona insieme a Isola

Se usi [Isola](https://github.com/narvacorp/isola), la nostra Home per Android, non devi configurare niente. La pillola mostra il conto alla rovescia di AutoDusk e con un tocco si apre con i tasti **Rinvia** e **Ferma monitoraggio**. Quando suona la sveglia, la vedi anche lì. La pillola vive solo nella schermata Home.

AutoDusk funziona altrettanto bene con qualsiasi altra Home.

## Installazione

1. Scarica il file `.apk` da [Releases](https://github.com/narvacorp/autodusk/releases).
2. Aprilo sul telefono e, se Android lo chiede, consenti l'installazione da quell'app.
3. Apri AutoDusk e segui la configurazione.
4. Segna come Preferiti in rubrica le persone che possono chiamarti di notte.

È una **beta**, firmata con una chiave di prova. Quando arriverà quella definitiva dovrai disinstallarla e reinstallarla. Per le prime mattine tieni attiva anche la tua sveglia di sempre.

**Se Accessibilità o Accesso alle notifiche risultano bloccati:** apri Info app, tocca i tre puntini in alto a destra e scegli «Consenti impostazioni con restrizioni». Succede con le app non installate da uno store.

## Cosa chiede, e perché

| Permesso | A cosa serve |
|---|---|
| Notifiche | Tasti Rinvia e Ferma, avvisi |
| Allarmi esatti | Fascia notturna e sveglia puntuali |
| Esenzione batteria | Non essere sospesa di notte |
| Sovrapposizione alle app | Il velo scuro e il rilevamento dei tocchi |
| Schermo intero | La sveglia sopra il blocco |
| Accessibilità | Bloccare lo schermo e accorgersi degli scorrimenti. **Non legge il contenuto** |
| Accesso alle notifiche | Mettere in pausa il player |
| Non disturbare | Far squillare solo i Preferiti |

I tocchi si rilevano con una finestra di un pixel che sa solo *che* hai toccato, non dove né cosa. L'app non ha il permesso di usare Internet: dal telefono non esce niente.

## Cosa è stato provato

| Dove | Cosa |
|---|---|
| Motorola edge 60, Android 17 | Oscuramento, pausa e blocco con YouTube, anche dopo un secondo video; tocco che annulla; sveglia a telefono bloccato, rimando e spegnimento |
| Solo emulatore, Android 15 | Chiamata durante l'anteprima dell'oscuramento; Non disturbare con i Preferiti; sveglia dopo un riavvio con il telefono mai sbloccato; la pillola di Isola |
| Non ancora provato | Chiamate WhatsApp e WeChat; podcast a schermo spento; consumo di una notte intera senza cavo; Android da 10 a 14 |

Gli altri limiti sono nei [punti aperti](docs/superpowers/review-aperti.md).

AutoDusk parla 26 lingue europee e segue quella del telefono. I testi originali sono in italiano. Gli altri sono tradotti con l'AI e non ancora riletti da madrelingua: le correzioni sono benvenute.

## Per chi sviluppa

Kotlin e Jetpack Compose. Servono JDK 17 o 21 e l'Android SDK.

```sh
sh gradlew :app:assemblePersonal        # versione ottimizzata per l'uso quotidiano
sh gradlew :app:testDebugUnitTest       # controlli automatici
```

L'app finisce in `app/build/outputs/apk/personal/`, firmata con la tua chiave di debug. I testi sono in `app/src/main/res/values*/strings.xml`.

## Licenza e crediti

AutoDusk è software libero con licenza [GPL-3.0](LICENSE): puoi usarlo, studiarlo e modificarlo; se lo ridistribuisci, il codice deve restare aperto. Nessuna garanzia.

Nata come prototipo in AI Studio, poi rivista e riscritta con Claude Code e Codex. Alcune idee di comportamento vengono da [SleepGuard](https://github.com/OlafDrechsler/SleepGuard) di Olaf Drechsler; il codice è stato scritto da zero. I caratteri Plus Jakarta Sans e JetBrains Mono seguono la SIL Open Font License.

AutoDusk è un progetto indipendente, non affiliato a Google, YouTube o Motorola. Non è un dispositivo medico.
