# Passo 1b – Più orologi, dettagli dell'orologio, impostazioni: piano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** fino a 2 orologi collegati insieme, ognuno con nome personalizzato, collegamento attivabile e "dimentica"; schede curate con icona della batteria; schermata Impostazioni con notifica fissa e avviso batteria scarica (una volta, alla soglia scelta).

**Architecture:** la logica nuova (elenco degli orologi, avviso batteria) va in `:core`, Kotlin puro con test. In `:app` il servizio tiene un collegamento per ogni orologio attivo; l'interfaccia ha tre schermate (elenco, dettagli, impostazioni) senza librerie di navigazione.

**Spec:** `docs/design.md` + richieste dell'utente del 2026-12-22: più orologi insieme (massimo 2), lista con "Aggiungi orologio", per orologio nome, scollega, dimentica; impostazioni dell'app con notifica fissa (via impostazioni di Android, non ci sono alternative) e notifica una tantum al 15% di batteria; schede più curate con icona della batteria.

## Global Constraints

- Massimo 2 orologi (`Watches.MAX = 2`): con 2 orologi il pulsante "Aggiungi orologio" è disattivato e spiega perché.
- Notifiche, ora e (nei passi successivi) meteo vanno a tutti gli orologi collegati.
- "Dimentica" toglie l'orologio dall'app; l'abbinamento di Android resta (un'app non può toglierlo): si offre di aprire le impostazioni Bluetooth.
- Avviso batteria: soglie 10, 15, 20 % (predefinita 15), disattivabile; una notifica per orologio per scarica; si riarma quando l'orologio è in carica o torna 5 punti sopra la soglia.
- Testi in italiano, commit a nome dell'utente.

## Review Focus

- Primo avvio dopo l'aggiornamento: l'orologio salvato dalla versione precedente (un solo indirizzo) deve comparire nell'elenco (test in Task 1).
- Lo stesso orologio aggiunto due volte non deve occupare due posti (test in Task 1).
- Batteria che oscilla intorno alla soglia (15, 14, 16, 15): una sola notifica (test in Task 2).
- Orologio dimenticato mentre è collegato: il suo collegamento si chiude e non riparte da solo (verifica sul telefono, Task 3).
- Nome vuoto o solo spazi: resta il nome dell'orologio (test in Task 1).

---

### Task 1: Elenco degli orologi (`:core`)

**Files:** Create `core/src/main/kotlin/it/mauronofrio/modwatch/core/Watches.kt`; Test `core/src/test/kotlin/it/mauronofrio/modwatch/core/WatchesTest.kt`

**Interfaces – Produces:**
- `@Serializable data class WatchInfo(val address: String, val associationId: Int, val name: String, val enabled: Boolean = true)`
- `object Watches { const val MAX = 2; fun add(list: List<WatchInfo>, w: WatchInfo): List<WatchInfo>; fun remove(list, address): List<WatchInfo>; fun rename(list, address, name: String): List<WatchInfo>; fun setEnabled(list, address, on: Boolean): List<WatchInfo>; fun encode(list): String; fun decode(json: String?, legacyAddress: String?, legacyId: Int): List<WatchInfo> }`
- `add` sostituisce un orologio con lo stesso indirizzo; con la lista piena lancia `IllegalStateException`. `rename` con testo vuoto o spazi rimette il nome predefinito `"Bangle.js " + ultime 4 cifre dell'indirizzo senza ':'` in minuscolo. `decode` di JSON assente o rotto con `legacyAddress` non nullo restituisce quell'orologio.

- [ ] Test: aggiunta, sostituzione dello stesso indirizzo, terzo orologio rifiutato, rimozione, nome vuoto → `"Bangle.js 6e53"` per `CD:B5:24:15:6E:53`, attiva/disattiva, `decode(encode(x)) == x`, `decode(null, "CD:B5:24:15:6E:53", 17)` = un orologio con id 17.
- [ ] `gradlew :core:test` FAIL → implementare → PASS → commit.

### Task 2: Avviso batteria scarica (`:core`)

**Files:** Create `core/src/main/kotlin/it/mauronofrio/modwatch/core/LowBattery.kt`; Test `.../LowBatteryTest.kt`

**Interfaces – Produces:** `class LowBattery { fun update(level: Int, charging: Boolean, threshold: Int): Boolean }` – vero una sola volta quando il livello scende a `threshold` o sotto senza carica; si riarma con la carica o con `level >= threshold + 5`.

- [ ] Test: 20,16 → falso; 15 → vero; 14,16,15 → falso; in carica, poi 15 → vero; 15 → vero, 21 (riarmo), 15 → vero; soglia 10: 12 → falso.
- [ ] FAIL → implementare → PASS → commit.

### Task 3: Più collegamenti e avviso batteria (`:app`)

**Files:** Modify `WatchStore.kt` (elenco con `Watches`, migrazione dalla chiave vecchia), `link/WatchState.kt`, `link/WatchService.kt`, `pair/Pairing.kt`, `pair/PresenceService.kt`; Create `Settings.kt` (preferenze dell'app).

**Interfaces – Produces:**
- `WatchStore { fun all(ctx): List<WatchInfo>; fun update(ctx, change: (List<WatchInfo>) -> List<WatchInfo>) }`
- `WatchHub { val states: StateFlow<Map<String, WatchState>>; fun send(js: String) }` (a tutti i collegati); `WatchState` resta per orologio.
- `WatchService.refresh(ctx)`: avvia (o ferma, se non ci sono orologi attivi) il servizio, che apre un `WatchLink` per ogni orologio attivo e chiude gli altri.
- `AppSettings { lowBattery(ctx): Boolean; threshold(ctx): Int; set... }`; canale notifiche "batteria" (importanza predefinita), testo "‹nome›: batteria al 15%".
- `Pairing.start` aggiunge alla lista (rifiuta se piena); `Pairing.forget(address)` toglie un orologio e ne smette l'osservazione.

- [ ] `assembleDebug` → BUILD SUCCESSFUL; commit.

### Task 4: Schermate (`:app`)

**Files:** Modify `ui/HomeScreen.kt`; Create `ui/WatchCard.kt` (scheda + icona batteria disegnata), `ui/WatchScreen.kt` (dettagli), `ui/SettingsScreen.kt`; Modify `MainActivity.kt` (navigazione con tasto Indietro).

- Elenco: schede con nome, stato (punto colorato), icona batteria con riempimento proporzionale e fulmine in carica, rossa sotto il 15%; sotto "Collegato · firmware 2v29 · ora alle 15:22". "Aggiungi orologio" (disattivato a 2, con "Massimo 2 orologi"). Ingranaggio in alto → Impostazioni.
- Dettagli: nome (tocca per rinominare), interruttore "Collegamento attivo", righe batteria/firmware/ora, "Dimentica orologio" con conferma e proposta di aprire le impostazioni Bluetooth.
- Impostazioni: "Notifica fissa" (Mostrata/Nascosta, apre le impostazioni di Android), "Avviso batteria scarica" (interruttore + 10/15/20 %), "Informazioni" (versione dell'app).

- [ ] `:core:test :app:installDebug` → PASS e installata; prova con l'utente; commit.
