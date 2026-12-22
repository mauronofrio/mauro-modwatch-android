# Passo 1 – Base, abbinamento e collegamento: piano di implementazione

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** un'app Android installata sul telefono che si abbina all'orologio con il codice, resta collegata in sottofondo, si ricollega da sola appena l'orologio è a portata, sincronizza l'ora e mostra batteria e firmware.

**Architecture:** due moduli Gradle. `:core` è una libreria Kotlin/JVM pura (nessuna dipendenza Android: il compilatore lo garantisce) con pacchetti, controllo di flusso, escape del testo e messaggi. `:app` contiene Companion Device Manager, il servizio in primo piano con il collegamento GATT e la schermata Compose.

**Tech Stack:** Gradle 8.14 (wrapper), Android Gradle Plugin 8.13.1, Kotlin 2.2.20, Jetpack Compose (BOM 2025.08.00, Material 3), kotlinx-serialization-json 1.9.0 in `:core`, kotlinx-coroutines 1.10.2, JUnit 4.13.2.

**Spec:** `docs/design.md`

## Global Constraints

- applicationId e namespace `it.mauronofrio.modwatch`; nome sul telefono "ModWatch".
- minSdk 31 (Android 12), targetSdk 36, compileSdk 36; JVM toolchain 17.
- `:core` non dipende da nessuna libreria Android.
- Codice scritto da zero: Gadgetbridge solo come riferimento, nessuna riga copiata.
- Testi dell'interfaccia in italiano; nomi nel codice in inglese, commenti in italiano.
- Commit a nome dell'utente (identità git già configurata), senza attribuzioni a Claude.
- Protocollo (da `docs/design.md`): UART Nordic `6e400001-b5a3-f393-e0a9-e50e24dcca9e`, scrittura su `6e400002-…`, notifiche da `6e400003-…`; MTU richiesto 131; comandi `\x10…\n` in latin-1; XOFF = 19 pausa, XON = 17 ripresa; ora con `setTime(s);E.setTimeZone(h);`.

## Review Focus

- Pacchetti che spezzano una riga a metà o ne contengono più d'una: le righe devono uscire intere e nell'ordine (test in Task 2).
- XOFF ricevuto e poi disconnessione: alla riconnessione l'invio non deve restare in pausa (test in Task 2).
- Testi con accenti, emoji, virgolette, a capo o il carattere DLE: l'orologio deve ricevere una stringa JavaScript valida (test in Task 3).
- Righe che non sono messaggi (eco della console, `>`, `=undefined`, JSON rotto): ignorate senza errori (test in Task 3).
- Telefono già abbinato all'orologio (da Gadgetbridge): l'app deve riusare l'abbinamento senza chiedere di nuovo il codice (verifica in Task 6).

---

### Task 1: Scheletro del progetto

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`)
- Create: `core/build.gradle.kts`, `core/src/main/kotlin/it/mauronofrio/modwatch/core/Protocol.kt`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/it/mauronofrio/modwatch/MainActivity.kt`, `app/src/main/res/values/strings.xml` (`app_name` = "ModWatch"), icona adattiva semplice
- Test: `core/src/test/kotlin/it/mauronofrio/modwatch/core/ProtocolTest.kt`

**Interfaces:**
- Produces: `object Protocol { const val SERVICE: String; const val RX: String; const val TX: String; const val MTU = 131; const val XON: Byte = 17; const val XOFF: Byte = 19 }` (UUID come stringhe; RX = dove scrive il telefono)

- [ ] **Step 1:** generare il wrapper con la distribuzione già in cache: `~/.gradle/wrapper/dists/gradle-8.14-all/*/gradle-8.14/bin/gradle.bat wrapper --gradle-version 8.14 --distribution-type all`.
- [ ] **Step 2: test** `ProtocolTest.uuidsAreNordicUart`: `assertEquals("6e400001-b5a3-f393-e0a9-e50e24dcca9e", Protocol.SERVICE)`, idem RX `…0002…`, TX `…0003…`.
- [ ] **Step 3:** `gradlew :core:test` → FAIL (Protocol non esiste); scrivere `Protocol.kt`; `gradlew :core:test` → PASS.
- [ ] **Step 4:** `MainActivity` con Compose che mostra "ModWatch"; `gradlew :app:assembleDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5:** installazione: `adb mdns services` per la porta, `adb connect`, `gradlew :app:installDebug`, `adb shell am start -n it.mauronofrio.modwatch/.MainActivity` → l'app si apre sul telefono.
- [ ] **Step 6:** commit "Scheletro dell'app: moduli core e app".

### Task 2: Pacchetti, righe e controllo di flusso (`:core`)

**Files:**
- Create: `core/src/main/kotlin/it/mauronofrio/modwatch/core/Uart.kt`
- Test: `core/src/test/kotlin/it/mauronofrio/modwatch/core/UartTest.kt`

**Interfaces:**
- Produces:
  - `fun command(js: String): ByteArray` – `\x10` + js + `\n`, latin-1 (caratteri oltre 255 → `?`).
  - `fun chunks(data: ByteArray, size: Int): List<ByteArray>`
  - `class RxParser { fun feed(packet: ByteArray): Rx; fun reset() }` con `data class Rx(val lines: List<String>, val flow: Flow?)`, `enum class Flow { PAUSE, RESUME }` (l'ultimo segnale del pacchetto vince); righe senza `\r` finale.
  - `class TxQueue { fun add(packets: List<ByteArray>); fun next(): ByteArray?; fun pause(); fun resume(); fun clear(); val isEmpty: Boolean }` – `next()` restituisce null in pausa; `clear()` svuota e toglie la pausa.

- [ ] **Step 1: test** `UartTest`:
  - `command("1+1")` = byte `[16,'1','+','1',10]`; `command("é")` contiene 0xE9; `command("😀")` contiene `?`.
  - `chunks(ByteArray(300), 128).map { it.size }` = `[128,128,44]`.
  - `RxParser`: `feed("ab".bytes)` → righe vuote; poi `feed("c\r\nde\nf".bytes)` → `["abc","de"]`; poi `feed("\n".bytes)` → `["f"]`.
  - XOFF in mezzo: `feed(byteArrayOf('a',19,'b','\n'))` → righe `["ab"]`, `flow == PAUSE`; con 19 poi 17 nello stesso pacchetto → `RESUME`.
  - `TxQueue`: add 2 pacchetti, `pause()` → `next()` null; `resume()` → primo pacchetto; `pause(); clear()` → `isEmpty` e dopo `add` `next()` non null (nessuna pausa rimasta dopo una disconnessione).
- [ ] **Step 2:** `gradlew :core:test` → FAIL.
- [ ] **Step 3:** implementare `Uart.kt` con le firme sopra.
- [ ] **Step 4:** `gradlew :core:test` → PASS.
- [ ] **Step 5:** commit "Core: pacchetti, righe e controllo di flusso".

### Task 3: Testo e messaggi (`:core`)

**Files:**
- Create: `core/src/main/kotlin/it/mauronofrio/modwatch/core/Messages.kt`
- Modify: `core/build.gradle.kts` (plugin serialization, kotlinx-serialization-json)
- Test: `core/src/test/kotlin/it/mauronofrio/modwatch/core/MessagesTest.kt`

**Interfaces:**
- Consumes: `command()` da Task 2.
- Produces:
  - `fun jsString(s: String): String` – stringa JavaScript tra virgolette: `\n \t \b \f \v`; `"`→`\"`; `\`→`\\`; DLE (16), gli altri sotto 32, 127, 173 e 0xC2..0xF4 → `\xNN`; oltre 255 → `\uNNNN`; il resto invariato.
  - `fun gb(fields: Map<String, Any?>): String` – `GB({...})` con chiavi in ordine di inserimento, stringhe via `jsString`, numeri e booleani letterali, null omessi.
  - `fun setTime(epochMs: Long, tzHours: Double): String` – `setTime(<secondi interi>);E.setTimeZone(<ore>);` più l'aggiornamento di `timezone` in `setting.json` come fa l'orologio con Gadgetbridge.
  - `sealed interface WatchMessage { data class Status(val battery: Int, val charging: Boolean); data class Version(val firmware: String); data class Other(val type: String) }` e `fun parseLine(line: String): WatchMessage?`.

- [ ] **Step 1: test** `MessagesTest`:
  - `jsString("ciao")` = `"\"ciao\""`; `jsString("a\"b\\c\nd")` = `"\"a\\\"b\\\\c\\nd\""`; `jsString("\u0010")` = `"\"\\x10\""`; `jsString("é")` = `"\"\\xe9\""`; `jsString("😀")` = `"\"\\ud83d\\ude00\""`.
  - `gb(mapOf("t" to "notify", "id" to 5, "body" to null))` = `GB({t:"notify",id:5})`.
  - `setTime(1_700_000_000_500, 1.0)` inizia con `setTime(1700000000);E.setTimeZone(1.0);`.
  - `parseLine("{\"t\":\"status\",\"bat\":87,\"chg\":1}")` = `Status(87, true)`; `parseLine("{\"t\":\"ver\",\"fw\":\"2v29\",\"hw\":2}")` = `Version("2v29")`; `parseLine("{\"t\":\"music\",\"n\":\"play\"}")` = `Other("music")`.
  - Righe ignorate: `parseLine(">")`, `parseLine("=undefined")`, `parseLine("{rotto")`, `parseLine("")` → null.
- [ ] **Step 2:** `gradlew :core:test` → FAIL.
- [ ] **Step 3:** implementare `Messages.kt` (`parseLine` con `Json.parseToJsonElement`, errori → null).
- [ ] **Step 4:** `gradlew :core:test` → PASS.
- [ ] **Step 5:** commit "Core: testo e messaggi".

### Task 4: Collegamento GATT nel servizio in primo piano (`:app`)

**Files:**
- Create: `app/src/main/java/it/mauronofrio/modwatch/link/WatchLink.kt`, `app/src/main/java/it/mauronofrio/modwatch/link/WatchService.kt`, `app/src/main/java/it/mauronofrio/modwatch/link/WatchState.kt`
- Modify: `AndroidManifest.xml` (servizio `foregroundServiceType="connectedDevice"`, permessi `BLUETOOTH_CONNECT`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS`)

**Interfaces:**
- Consumes: `Protocol`, `command`, `chunks`, `RxParser`, `TxQueue`, `gb`, `setTime`, `parseLine`.
- Produces:
  - `data class WatchState(val connection: Connection, val battery: Int?, val charging: Boolean, val firmware: String?, val timeSynced: Long?)`, `enum class Connection { NOT_PAIRED, DISCONNECTED, CONNECTING, CONNECTED }`.
  - `object WatchHub { val state: StateFlow<WatchState>; fun send(js: String) }` – unico punto di accesso per l'interfaccia e i passi successivi.
  - `class WatchService : Service` – `startForegroundService(Intent(ctx, WatchService::class.java).putExtra("address", addr))`.

- [ ] **Step 1:** `WatchLink` (una classe, un dispositivo): `connectGatt(ctx, false, cb, TRANSPORT_LE)` → `discoverServices` → `requestMtu(131)` → abilitazione notifiche su TX (descrittore `00002902-…`, `ENABLE_NOTIFICATION_VALUE`) → stato CONNECTED → invio `setTime(...)`. Una sola scrittura alla volta: la successiva parte da `onCharacteristicWrite`; dimensione pacchetto = MTU negoziato − 3. Pacchetti ricevuti → `RxParser`; `PAUSE/RESUME` → `TxQueue`; righe → `parseLine` → aggiornano `WatchState`. Alla disconnessione: `TxQueue.clear()`, `RxParser.reset()`, nuovo tentativo dopo 2 s finché il servizio è attivo.
- [ ] **Step 2:** `WatchService`: notifica fissa (canale "Collegamento", testo "Collegato a Bangle.js" / "In attesa dell'orologio"), `START_STICKY`, chiude il collegamento in `onDestroy`.
- [ ] **Step 3:** `gradlew :app:assembleDebug` → BUILD SUCCESSFUL; commit "Collegamento GATT nel servizio in primo piano".

### Task 5: Abbinamento e presenza con Companion Device Manager (`:app`)

**Files:**
- Create: `app/src/main/java/it/mauronofrio/modwatch/pair/Pairing.kt`, `app/src/main/java/it/mauronofrio/modwatch/pair/PresenceService.kt`, `app/src/main/java/it/mauronofrio/modwatch/WatchStore.kt`
- Modify: `AndroidManifest.xml` (feature `companion_device_setup`; permessi `REQUEST_COMPANION_RUN_IN_BACKGROUND`, `REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND`, `REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE`; servizio `PresenceService` con permesso `BIND_COMPANION_DEVICE_SERVICE`)

**Interfaces:**
- Consumes: `WatchService` (avvio con l'indirizzo).
- Produces:
  - `object WatchStore { fun address(ctx): String?; fun save(ctx, address: String, associationId: Int); fun clear(ctx) }` (SharedPreferences).
  - `class Pairing(activity: ComponentActivity) { fun start(onDone: (Boolean) -> Unit); fun forget() }`.
  - `class PresenceService : CompanionDeviceService` – `onDeviceAppeared` avvia `WatchService`; `onDeviceDisappeared` non lo ferma (riprova da solo).

- [ ] **Step 1:** `Pairing.start`: `AssociationRequest` con `BluetoothLeDeviceFilter` sul nome `Bangle\.js.*`, `setSingleDevice(true)`; dal risultato il `BluetoothDevice`; se non abbinato `createBond()` (Android mostra la richiesta del codice, l'orologio lo mostra); a bond completato `WatchStore.save`, `startObservingDevicePresence(address)` e avvio di `WatchService`. Se già abbinato si salta `createBond`.
- [ ] **Step 2:** `Pairing.forget`: `stopObservingDevicePresence`, `disassociate(id)`, ferma `WatchService`, `WatchStore.clear`.
- [ ] **Step 3:** all'avvio dell'app, se `WatchStore.address` esiste, avvio di `WatchService` (per quando l'app viene riaperta).
- [ ] **Step 4:** `gradlew :app:assembleDebug` → BUILD SUCCESSFUL; commit "Abbinamento e presenza con Companion Device Manager".

### Task 6: Schermata principale e prova sul telefono

**Files:**
- Create: `app/src/main/java/it/mauronofrio/modwatch/ui/HomeScreen.kt`, `app/src/main/java/it/mauronofrio/modwatch/ui/Theme.kt`
- Modify: `MainActivity.kt`

**Interfaces:**
- Consumes: `WatchHub.state`, `Pairing`, `WatchStore`.

- [ ] **Step 1:** `HomeScreen`: se `NOT_PAIRED` pulsante "Abbina orologio" (chiede prima `BLUETOOTH_CONNECT` e `POST_NOTIFICATIONS`); altrimenti scheda con stato ("Collegato", "In attesa dell'orologio", "Collegamento…"), batteria "92%" (+ "in carica"), firmware, "Ora sincronizzata alle 14:32", e in fondo "Scollega orologio" con conferma.
- [ ] **Step 2:** `gradlew :core:test :app:installDebug` → test PASS, app installata.
- [ ] **Step 3 (prova reale, con l'utente):** Gadgetbridge scollegato dall'orologio; abbinamento dall'app (con il telefono già abbinato non deve chiedere il codice); stato "Collegato", batteria e firmware come sull'orologio, ora sincronizzata; Bluetooth spento e riacceso → ricollegamento entro ~10 s; app chiusa dalle app recenti → torna collegata da sola.
- [ ] **Step 4:** commit "Schermata principale"; push su GitHub solo quando l'utente lo dice.
