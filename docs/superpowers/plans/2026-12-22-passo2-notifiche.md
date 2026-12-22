# Passo 2 – Notifiche: piano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** le notifiche del telefono arrivano su tutti gli orologi collegati, con il nome dell'app (da cui ModWatch sceglie l'icona); una schermata permette di spegnerle app per app; quelle lette o chiuse sul telefono lo comunicano all'orologio.

**Architecture:** la scelta di cosa inoltrare (filtri, doppioni, numerazione, tagli) è in `:core` (`NotificationRelay`, con test). In `:app` un `NotificationListenerService` trasforma le notifiche di Android in `PhoneNotification` e manda il risultato con `WatchHub.send(gb(...))`.

**Spec:** `docs/design.md` (obiettivo 2: "Notifiche inoltrate con l'app di provenienza, scegliendo da quali app") e il protocollo descritto lì (`notify`, `notify-`).

## Global Constraints

- Messaggi: `GB({t:"notify",id,src,title,body,sender})` e `GB({t:"notify-",id})`; `src` è il nome dell'app come lo mostra Android (ModWatch ne ricava l'icona).
- Tagli: titolo 80 caratteri, testo 400 (ModWatch taglia ulteriormente).
- Non si inoltrano: notifiche in corso (ongoing: musica, download, la nostra notifica fissa), riepiloghi di gruppo, notifiche senza titolo né testo, chiamate (categoria `call`: passo 3), quelle dell'app stessa, quelle di app spente.
- Di serie tutte le app sono accese; si spengono una per una.
- L'accesso alle notifiche lo concede l'utente nelle impostazioni di Android: l'app lo spiega e porta alla voce giusta.

## Review Focus

- Notifica aggiornata con lo stesso testo (Android la ripubblica, per esempio per l'ora): non deve arrivare due volte (test in Task 1).
- Messaggio aggiornato con testo nuovo (seconda riga di WhatsApp): deve arrivare, con lo stesso id così ModWatch sostituisce la precedente (test in Task 1).
- Notifica chiusa sul telefono che non era stata inoltrata: nessun messaggio all'orologio (test in Task 1).
- Testo con emoji e a capo: arriva come stringa valida (coperto da `jsString`, test del passo 1).
- Accesso alle notifiche tolto dall'utente: la schermata lo mostra e non promette notifiche (verifica sul telefono, Task 3).

---

### Task 1: `NotificationRelay` (`:core`)

**Files:** Create `core/src/main/kotlin/it/mauronofrio/modwatch/core/NotificationRelay.kt`; Test `core/src/test/kotlin/it/mauronofrio/modwatch/core/NotificationRelayTest.kt`

**Interfaces – Produces:**
- `data class PhoneNotification(val key: String, val pkg: String, val app: String, val title: String?, val text: String?, val sender: String? = null, val ongoing: Boolean = false, val groupSummary: Boolean = false, val category: String? = null)`
- `class NotificationRelay(private val ownPackage: String) { fun posted(n: PhoneNotification, allowed: (String) -> Boolean): Map<String, Any?>?; fun removed(key: String): Map<String, Any?>? }` – `posted` restituisce i campi di `notify` o null; `removed` i campi di `notify-` (solo per notifiche inoltrate) o null. Id: numero stabile per chiave, da 1 in su.

- [ ] Test: inoltro base (`t,id,src,title,body` con tagli 80/400); stessa chiave e stesso contenuto → null; stessa chiave e testo nuovo → stesso id; esclusi ongoing, riepilogo di gruppo, vuote, `call`, app spenta, pacchetto proprio; `removed` di una inoltrata → `{t:"notify-",id}` e poi null; `removed` di una mai inoltrata → null.
- [ ] FAIL → implementare → PASS → commit.

### Task 2: Servizio delle notifiche (`:app`)

**Files:** Create `app/src/main/java/it/mauronofrio/modwatch/notify/NotifListener.kt`; Modify `AndroidManifest.xml` (servizio con `BIND_NOTIFICATION_LISTENER_SERVICE`; `<queries>` per le app con icona nel launcher), `AppSettings.kt` (`notifications`, app spente `mutedApps`, app viste di recente `seenApps`).

**Interfaces – Produces:** `AppSettings.notifications(ctx)/setNotifications`, `mutedApps(ctx): Set<String>`, `setMuted(ctx, pkg, muted)`, `seenApps(ctx): Set<String>` (aggiornato a ogni notifica); `NotifListener.hasAccess(ctx): Boolean`.

- [ ] `onNotificationPosted` → `PhoneNotification` (titolo `EXTRA_TITLE`, testo `EXTRA_BIG_TEXT` o `EXTRA_TEXT`, `FLAG_ONGOING_EVENT`, `FLAG_GROUP_SUMMARY`, categoria, nome dell'app dal PackageManager) → `relay.posted` → `WatchHub.send(gb(it))`; `onNotificationRemoved` → `relay.removed`. `assembleDebug` → BUILD SUCCESSFUL; commit.

### Task 3: Schermata Notifiche (`:app`)

**Files:** Create `ui/NotificationsScreen.kt`; Modify `HomeScreen.kt` (sezione "Funzioni" con la voce Notifiche), `MainActivity.kt` (schermata "notifications").

- Senza accesso: riquadro "Per inoltrare le notifiche, Android chiede di concedere l'accesso a Mauro ModWatch" con pulsante "Concedi accesso" (impostazioni di Android).
- Con accesso: interruttore "Inoltra le notifiche"; elenco delle app (prima quelle viste di recente, poi le altre in ordine alfabetico), con icona, nome e interruttore; campo di ricerca.
- [ ] `:core:test :app:installDebug`; prova reale: una notifica di prova dal telefono arriva sull'orologio con il nome dell'app; spegnendo l'app non arriva più; commit.
