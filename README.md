# Mauro ModWatch per Android

L'app per il telefono di [mauro-modwatch](https://github.com/mauronofrio/mauro-modwatch), il software per Bangle.js 2. Essenziale e fatta solo per questo orologio.

## Cosa fa

- **Orologi:** fino a 2 collegati insieme, abbinati con il codice, ricollegati appena sono a portata (Companion Device Manager); nome, collegamento attivo, dimentica.
- **Notifiche** per orologio, app per app (di serie le più diffuse), solo con il telefono bloccato se si vuole; nei gruppi anche chi scrive; **risposte rapide** dall'orologio; eliminate sull'orologio, cancellate anche sul telefono.
- **Chiamate** telefoniche e delle app (WhatsApp, Telegram e le sue versioni, Instagram, Signal...), con Rifiuta dall'orologio.
- **Musica** del telefono sull'orologio, con i comandi; **Trova** il telefono dall'orologio e l'orologio dall'app.
- **Meteo** da Open-Meteo: posizione del telefono o città scelta.
- **Mauro ModWatch sull'orologio:** installazione e aggiornamenti dalle versioni pubblicate su GitHub; avvio, avvio automatico, riavvio; **quadranti e lingua** con l'editor di ModWatch dentro l'app.
- Avviso di batteria scarica, ora sincronizzata, tema chiaro e scuro.

## Requisiti

Android 12 o successivo. Per compilare: Android Studio (o l'SDK Android) e Java 17.

```
./gradlew :core:test :app:installDebug
```

`:core` è Kotlin puro (collegamento, messaggi, logica) con i suoi test; `:app` è l'app Android. Il progetto è in [docs/design.md](docs/design.md).

## Versioni pubblicate

Un tag `vX.Y.Z` (uguale a `versionName` in `app/build.gradle.kts`) fa compilare a GitHub l'APK firmato e lo pubblica nelle Releases. La chiave di firma resta dell'autore: va creata una volta (`keytool -genkeypair -v -keystore mauro-modwatch.jks -keyalg RSA -keysize 4096 -validity 10000 -alias mauro-modwatch`) e caricata nei segreti del repository (Settings → Secrets and variables → Actions): `KEYSTORE_BASE64` (il file in base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Senza la stessa chiave, gli aggiornamenti non si installano sopra la versione precedente: conservala bene.

## Licenza

Doppia licenza: [GPL v3](LICENSE), gratuita, oppure una licenza commerciale per chi vuole rivenderla senza gli obblighi della GPL. Dettagli in [COMMERCIAL.md](COMMERCIAL.md).
