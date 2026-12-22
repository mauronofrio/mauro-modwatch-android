# Passo 3 – Chiamate: piano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** quando il telefono squilla, gli orologi con le chiamate accese mostrano la chiamata (nome dalla notifica del telefono); "Rifiuta" sull'orologio rifiuta sul telefono; risposta, rifiuto o fine sul telefono chiudono la schermata dell'orologio.

**Architecture:** lo stato della chiamata (squilla, in corso, finita) viene da `TelephonyCallback` (permesso READ_PHONE_STATE); il nome dalla notifica di chiamata, già letta da `NotifListener`. La logica che decide quali messaggi mandare è `CallRelay` in `:core`, con test. Il rifiuto usa `TelecomManager.endCall` (permesso ANSWER_PHONE_CALLS).

**Spec:** `docs/design.md`, obiettivo 3; ModWatch (`76-calls.js`): `call` con `cmd:"incoming"` mostra la chiamata, ogni altro `cmd` la chiude; l'orologio manda `{t:"call",n:"REJECT"}`.

## Global Constraints
- Chiamate per orologio (`WatchInfo.calls`, acceso di serie); non dipendono da "solo con il telefono bloccato".
- Il nome arriva dalla notifica della chiamata; senza nome l'orologio scrive "Sconosciuto".
- La notifica di chiamata che squilla non passa dall'inoltro normale (già escluso da `NotificationRelay`).

## Review Focus
- Il nome arriva dopo lo squillo: l'orologio si aggiorna con il nome (test Task 1).
- Chiamata persa senza risposta: fine chiamata mandata una volta sola (test Task 1).
- Stato "finita" senza squillo prima (per esempio chiamata in uscita): niente messaggi (test Task 1).
- Permesso Telefono negato: le chiamate non arrivano e la scheda lo dice (verifica sul telefono).
- "Rifiuta" dall'orologio senza chiamata in corso: niente errori (verifica).

### Task 1: `CallRelay` e messaggio dall'orologio (`:core`)
- `class CallRelay { fun ringing(): Map<String, Any?>?; fun name(name: String?): Map<String, Any?>?; fun answered(): Map<String, Any?>?; fun ended(): Map<String, Any?>? }` – squillo → `{t:"call",cmd:"incoming",name}`; nome durante lo squillo → di nuovo `incoming` col nome; risposta → `{cmd:"start"}`; fine → `{cmd:"end"}` solo se c'era uno squillo o una chiamata mostrata; nient'altro.
- `WatchMessage.Call(val action: String)` da `{t:"call",n:"REJECT"}`.
- Test per ogni caso della Review Focus.

### Task 2: Chiamate nell'app
- `WatchInfo.calls` + `Watches.setCalls`; `CallMonitor` (TelephonyCallback nel `WatchService`), nome da `NotifListener`, invio agli orologi con `calls`; `REJECT` → `TelecomManager.endCall()`.
- Scheda dell'orologio: voce "Chiamate" con interruttore e richiesta dei permessi.
- Prova reale: chiamata al telefono → orologio; Rifiuta → rifiutata; risposta sul telefono → schermata chiusa.
