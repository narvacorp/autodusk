# 🌙 NightGuard Sleep

*Ti addormenti davanti a un video. Il telefono se ne accorge, abbassa piano il volume, mette in pausa, si blocca. E al mattino ti sveglia.*

App Android per la notte, scritta in Kotlin e Jetpack Compose. Lavora tutta sul telefono: l'app non ha il permesso di accedere a Internet.

<p align="center">
  <img src="docs/img/dashboard.png" width="260" alt="Schermata principale">&nbsp;&nbsp;
  <img src="docs/img/sveglia.png" width="260" alt="Impostazioni della sveglia">&nbsp;&nbsp;
  <img src="docs/img/squillo.png" width="260" alt="Sveglia che suona, con i tasti Rimanda e Spegni">
</p>

## Il problema

YouTube, Netflix e simili tengono lo schermo acceso. Se ti addormenti, vanno avanti fino a mattina. E se ti risvegli alle tre, rimetti un video e ti riaddormenti dopo cinque minuti, succede di nuovo.

NightGuard Sleep resta di guardia **per tutta la fascia notturna**, non solo per il primo sonno.

## Come funziona una notte

```mermaid
flowchart LR
    A["22:00<br/>Guardia attiva<br/>Non disturbare"] --> B{"Stai toccando<br/>lo schermo?"}
    B -- "sì" --> B
    B -- "no, da 10 min" --> C["«Stai ancora<br/>guardando?»"]
    C -- "tocco" --> B
    C -- "silenzio" --> D["Fade di 90 s:<br/>volume giù,<br/>velo scuro"]
    D --> E["Pausa e<br/>blocco schermo"]
    E -- "nuovo video<br/>nella notte" --> B
    E --> F["06:00<br/>Fine fascia"]
    F --> G["⏰ Sveglia"]
```

## Cosa fa

### Ti lascia dormire
- **Fade graduale** di volume e luminosità; al termine pausa e blocco, poi il volume torna com'era.
- **Un tocco annulla tutto**, anche a fade iniziato.
- **Funziona a schermo spento** con podcast e audiolibri.
- **Se il player ignora la pausa**, il volume resta a zero finché non torni.
- **Chiamate:** mentre il telefono squilla il fade aspetta; se rispondi si annulla.

### Ti lascia raggiungibile
- Nella fascia oraria accende **Non disturbare**: squillano solo i contatti **Preferiti**.
- Sveglie e audio dei video restano udibili.

### Ti sveglia
- Orario diverso per ogni giorno della settimana, suoneria a scelta, volume che sale piano, vibrazione.
- Due tasti grandi: **Rimanda** (in primo piano) e **Spegni**.
- **Salta domani** senza disattivare la sveglia.
- Suona anche dopo un riavvio, prima dello sblocco; se il telefono era spento, avvisa con «Sveglia mancata».
- È indipendente: puoi spegnerla e usare il resto.

## Impostazioni

| Voce | Predefinito | Intervallo |
|---|---|---|
| Fascia oraria | 22:00 – 06:00 | qualsiasi, anche a cavallo della mezzanotte |
| Inattività prima del fade | 10 min | 1 – 60 min |
| Durata del fade | 90 s | 5 – 180 s |
| Rinvio del fade | 10 min | 5 – 30 min |
| Fade anche su video senza audio | spento | — |

**Ferma monitoraggio** vale fino alla fine della fascia in corso. «Non disturbare» resta attivo, la sveglia non cambia.

## Batteria

Di notte l'app fa poco: conta i secondi e aspetta. Fuori dalla fascia il monitoraggio è fermo e la sveglia usa l'allarme di sistema.

Misura sul Motorola edge 60, monitoraggio acceso e schermo acceso senza video, in percentuale di un core:

| Processo | Senza ottimizzazione | Ora |
|---|---|---|
| App | 1,7% | 1,0% |
| Interfaccia di sistema (0,7% ad app ferma) | 8,2% | 1,2% |

La stima è al massimo circa 1% di batteria a notte, video escluso. Non è ancora stata misurata senza cavo su una notte intera.

## Installazione

1. Compila l'APK (vedi sotto) e installalo, via cavo con `adb install -r app/build/outputs/apk/debug/app-debug.apk` oppure copiandolo sul telefono.
2. Apri l'app e segui la configurazione guidata.
3. Se **Accessibilità** o **Accesso alle notifiche** risultano bloccati: *Info app → ⋮ → Consenti impostazioni con restrizioni*.
4. Segna come **Preferiti** in rubrica chi deve poterti chiamare di notte.

### Permessi, e perché

| Permesso | A cosa serve |
|---|---|
| Notifiche | Comandi Rinvia e Ferma, avvisi |
| Allarmi esatti | Fascia oraria e sveglia puntuali |
| Esenzione batteria | Non essere sospesa di notte |
| Sovrapposizione alle app | Velo scuro e rilevamento dei tocchi |
| Schermo intero | Sveglia sopra il blocco |
| Accessibilità | Blocco dello schermo e scorrimenti; **non legge il contenuto** |
| Accesso alle notifiche | Mettere in pausa i player |
| Non disturbare | Far squillare solo i Preferiti |

I tocchi vengono rilevati con una finestra di 1 pixel che sa solo *che* hai toccato, non dove né cosa.

## Compilare

Servono Android SDK e JDK 17 o 21 (va bene quello di Android Studio).

```bash
gradlew.bat testDebugUnitTest assembleDebug lintDebug   # Windows
./gradlew testDebugUnitTest assembleDebug lintDebug     # Linux, macOS
```

`debug.keystore` è facoltativo: se manca si usa la chiave debug standard.

## Dentro il codice

```
app/src/main/java/com/example/
├── service/     monitoraggio, fade, pausa, blocco
├── timer/       conto di inattività e rinvio (logica pura)
├── scheduler/   fascia oraria e riavvio
├── dnd/         Non disturbare
├── alarm/       sveglia, indipendente dal resto
├── overlay/     velo scuro, avviso, rilevamento tocchi
└── ui/          schermate Compose
```

La spec è in [`docs/superpowers/specs`](docs/superpowers/specs), i limiti noti in [`docs/superpowers/review-aperti.md`](docs/superpowers/review-aperti.md).

## Stato

Uso personale. Provata su un **Motorola edge 60 con Android 17**; il minimo dichiarato è Android 7, mai provato.

| Provato sul telefono | Da provare |
|---|---|
| Fade, pausa e blocco con YouTube, anche dopo un nuovo video | Non disturbare con i Preferiti |
| Tocco che annulla il fade | Chiamate durante il fade, anche WhatsApp e WeChat |
| Sveglia a telefono bloccato, rinvio, spegnimento | Sveglia dopo un riavvio |
| | Fade a schermo spento con podcast e audiolibri |
| | Fade di 90 s (le prove erano a 45 s) |

Per le prime mattine, tieni attiva anche la sveglia del telefono.

## Crediti

Nata come prototipo in AI Studio, poi rivista e riscritta con Claude Code e Codex, con revisioni di Gemini e Muse. Alcune idee di comportamento vengono da [SleepGuard](https://github.com/OlafDrechsler/SleepGuard) di Olaf Drechsler; il codice è stato scritto da zero.
