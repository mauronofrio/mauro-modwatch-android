# Mauro ModWatch per Android

L'app per il telefono di [mauro-modwatch](https://github.com/mauronofrio/mauro-modwatch), il software per Bangle.js 2. Essenziale e fatta solo per questo orologio.

## Schermate

Schermata principale, orologio con la sezione Salute, passi del giorno e obiettivo dei passi (app in inglese):

<p>
<img src="docs/img/home.png" width="216" alt="Schermata principale">
<img src="docs/img/watch.png" width="216" alt="Schermata dell'orologio">
<img src="docs/img/health.png" width="216" alt="Salute: passi">
<img src="docs/img/goal.png" width="216" alt="Obiettivo dei passi">
</p>

## Cosa fa

- **Orologi:** fino a 2 collegati insieme, abbinati con il codice, ricollegati appena sono a portata (Companion Device Manager); nome, collegamento attivo, dimentica.
- **Notifiche** per orologio, app per app (di serie le più diffuse), solo con il telefono bloccato se si vuole; nei gruppi anche chi scrive; con le **emoji** (disegnate dal telefono, mandate come piccole immagini); eliminate sull'orologio, cancellate anche sul telefono.
- **Chiamate** telefoniche e delle app (WhatsApp, Telegram e le sue versioni, Instagram, Signal...), con Rifiuta dall'orologio.
- **Musica** del telefono sull'orologio, con i comandi (Play senza lettore aperto avvia quello scelto in Impostazioni → Musica, o l'ultimo usato); **Trova** il telefono dall'orologio e l'orologio dall'app.
- **Meteo** da Open-Meteo: posizione del telefono o città scelta.
- **Mauro ModWatch sull'orologio:** installazione e aggiornamenti dalle versioni pubblicate su GitHub (la versione nuova prende il posto della vecchia solo quando tutti i file sono arrivati e verificati); avvio, avvio automatico, riavvio; **lingua**; **carattere** (quelli pubblicati, o un TTF/OTF o pacchetto .bin dal telefono, che resta solo lì); **quadranti** con l'editor di ModWatch dentro l'app (scegliere, mandare, eliminare); **pagine e app**: ordine, e cosa sta a tutto schermo o nella lista.
- **Salute:** passi, battito e sonno registrati dall'orologio, chiesti ogni 20 minuti (fino a 7 giorni indietro se è rimasto scollegato) e conservati solo sul telefono; sezione Salute con le schede Passi, Battito e Sonno, ognuna per giorno, mese e anno. La misura del battito (spenta o ogni 5–60 minuti) e l'obiettivo dei passi si scelgono dalla schermata dell'orologio.
- **Backup** di ogni orologio in un file salvato dove vuoi (Download, Drive...): impostazioni nell'app, storico di salute e, con l'orologio collegato, impostazioni, sveglie, quadranti e lingua salvati sull'orologio. Si ripristina dopo una reinstallazione o un reset; l'abbinamento va rifatto.
- **Aggiornamenti dell'app:** quando la apri controlla le Releases di GitHub (al massimo ogni 6 ore); se c'è una versione nuova propone Più tardi, Novità o Scarica (l'APK si apre nel browser), e un'icona in alto la ricorda. Le versioni di sviluppo non controllano.
- **Consumi:** il Bluetooth accelera solo per installazioni e backup, e i dati di salute viaggiano insieme allo stato dell'orologio. Luminosità e risparmio energetico si scelgono sull'orologio.
- Avviso di batteria scarica, ora sincronizzata, tema chiaro e scuro.
- **Lingue:** inglese, italiano, spagnolo, francese, tedesco, portoghese, russo, cinese e giapponese; segue la lingua di Android, o quella scelta nelle impostazioni dell'app (Lingua dell'app, da Android 13; è la stessa di Impostazioni → App → Mauro ModWatch → Lingua). I testi sono in `app/src/main/res/values*/strings.xml` (`values` è l'inglese, usato anche per le lingue non tradotte); nel codice si usano con `tr(R.string.nome)`.

## Requisiti

Android 12 o successivo. Per compilare: Android Studio (o l'SDK Android) e Java 17.

```
./gradlew :core:test :app:installDebug
```

`:core` è Kotlin puro (collegamento, messaggi, logica) con i suoi test; `:app` è l'app Android. Il progetto è in [docs/design.md](docs/design.md); le scelte fatte e scartate, per l'app e per l'orologio, in [mauro-modwatch/docs/decisioni.md](https://github.com/mauronofrio/mauro-modwatch/blob/main/docs/decisioni.md).

Per lo sviluppo, da adb (il ricevitore chiede il permesso DUMP, che le app non hanno):

```
adb shell am broadcast -a it.mauronofrio.modwatch.PAUSE  -p it.mauronofrio.modwatch    libera l'orologio per il PC
adb shell am broadcast -a it.mauronofrio.modwatch.RESUME -p it.mauronofrio.modwatch
adb shell am broadcast -a it.mauronofrio.modwatch.TEST_NOTIFY -p it.mauronofrio.modwatch --es title "Prova 😀" --es body "..."
```

## Versioni pubblicate

**Scarica l'app:** l'APK dell'ultima versione è nelle [Releases](https://github.com/mauronofrio/mauro-modwatch-android/releases/latest). Android chiede di permettere l'installazione dal browser la prima volta; gli aggiornamenti successivi li segnala l'app stessa.

Un tag `vX.Y.Z` (uguale a `versionName` in `app/build.gradle.kts`) fa compilare a GitHub l'APK firmato e lo pubblica nelle Releases. La chiave di firma resta dell'autore: va creata una volta (`keytool -genkeypair -v -keystore mauro-modwatch.jks -keyalg RSA -keysize 4096 -validity 10000 -alias mauro-modwatch`) e caricata nei segreti del repository (Settings → Secrets and variables → Actions): `KEYSTORE_BASE64` (il file in base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Senza la stessa chiave, gli aggiornamenti non si installano sopra la versione precedente: conservala bene.

## Licenza

Doppia licenza: [GPL v3](LICENSE), gratuita, oppure una licenza commerciale per chi vuole rivenderla senza gli obblighi della GPL. Dettagli in [COMMERCIAL.md](COMMERCIAL.md).
