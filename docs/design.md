# App Android di ModWatch – progetto

Data: 2026-12-22. Stato: approvato (strada A, Kotlin, app separate per Android e iPhone).

## Perché

Oggi il telefono parla con l'orologio tramite Gadgetbridge, che supporta decine di dispositivi e tratta il Bangle in modo generico: riconnessione lenta (fino a 2 minuti dopo aver riacceso il Bluetooth), nessun controllo su come arrivano emoji e testi, editor dei quadranti in una pagina web a parte. Serve un'app essenziale, fatta solo per il nostro orologio.

## Obiettivi (prima versione)

1. Abbinamento con il codice a 6 cifre mostrato sull'orologio; un solo orologio; ricollegamento immediato quando è a portata.
2. Notifiche inoltrate con l'app di provenienza, scegliendo da quali app.
3. Chiamate in arrivo, con rifiuto dall'orologio.
4. Ora sincronizzata e batteria dell'orologio visibile nell'app.
5. Meteo da Open-Meteo (gratuito, senza account), posizione attuale o città fissa.
6. Musica: titolo e comandi dall'orologio.
7. Trova il telefono dall'orologio e l'orologio dal telefono.
8. Quadranti, lingua e impostazioni con l'editor web esistente.
9. Scelta del font (dopo il sistema dei font sull'orologio).

## Non obiettivi

- Altri dispositivi.
- iPhone in questa app: sarà un'app separata (vedi sotto).
- Risposte rapide: in versioni successive. (Salute e aggiornamento di ModWatch dall'app sono arrivati dopo: vedi `docs/salute.md`.)

## Vincoli

- Android 12 (API 31) o successivo; prova sul telefono dell'utente (Android 17, OnePlus con risparmio energetico aggressivo).
- L'orologio accetta un solo collegamento: con l'app attiva, Gadgetbridge va scollegato dall'orologio.
- Licenza: GPL v3 + commerciale come il resto del progetto. Gadgetbridge (AGPL v3) si usa solo come riferimento per capire il protocollo; il codice è scritto da zero.
- L'orologio accetta comandi solo da dispositivi abbinati con il codice (UART cifrato).

## iPhone, più avanti

Su iPhone un'app non può leggere le notifiche delle altre app: notifiche, chiamate, musica e ora arrivano all'orologio direttamente dall'iPhone, tramite i servizi Bluetooth di Apple (ANCS, AMS, CTS), e sarà ModWatch a leggerli. All'app per iPhone resteranno abbinamento, meteo, trova, quadranti, lingua, font e impostazioni. Gli obiettivi sono diversi, la parte condivisibile è piccola (circa un quinto: collegamento e messaggi): app separate, niente sistemi multipiattaforma. Serve un Mac con Xcode e l'account sviluppatore Apple.

## Strade considerate

- **A – App nativa Kotlin, editor web dentro l'app (scelta).** Schermate native; collegamento in un servizio in primo piano; l'editor esistente gira in una WebView con un ponte verso il collegamento dell'app. Robusta in sottofondo, aspetto da app vera.
- Multipiattaforma (Kotlin Multiplatform, Flutter): scartato, condividerebbe solo la parte più piccola e semplice, al prezzo di un progetto più complesso.
- B – Tutta l'interfaccia come pagina web, nativo solo per Bluetooth e notifiche: più veloce da scrivere, ma sembra un sito e in sottofondo è fragile.
- C – Derivare da Gadgetbridge: codice enorme e generico, licenza AGPL incompatibile con la licenza commerciale.

## Come è fatta

- **Kotlin + Jetpack Compose**, repository a sé `mauro-modwatch-android`, nome sul telefono "ModWatch", applicationId `it.mauronofrio.modwatch`.
- **Il collegamento e i messaggi** (pacchetti, controllo di flusso, escape del testo, formato dei messaggi) stanno in un pacchetto `core` in Kotlin puro, senza nulla di Android, con i suoi test: se un giorno servirà, si potrà condividere con l'app per iPhone o riscrivere in Swift seguendo questo documento.
- **Companion Device Manager**: l'orologio viene associato all'app; Android avvisa l'app quando l'orologio è a portata (ricollegamento immediato) e la tratta come app di un dispositivo associato (meno chiusure in sottofondo, servizio in primo piano consentito).
- **Servizio in primo piano** `WatchService` con notifica fissa: tiene il collegamento GATT, la coda di invio, la riconnessione.
- **NotificationListenerService**: notifiche (con filtro per app) e sessioni multimediali (musica).
- **Chiamate**: stato del telefono per le chiamate in arrivo; rifiuto con `TelecomManager.endCall` (permesso ANSWER_PHONE_CALLS).
- **Meteo**: posizione approssimativa + Open-Meteo, ogni 30 minuti e su richiesta dell'orologio.
- **Editor**: i file di `web/` del repository mauro-modwatch, copiati nell'app al momento della compilazione (un solo editor da mantenere), in una WebView; un ponte JavaScript sostituisce Web Bluetooth.

## Protocollo con l'orologio (dal lavoro di Gadgetbridge, riscritto)

- Servizio Nordic UART: `6e400001-…`; si scrive su `6e400002-…`, si ricevono notifiche da `6e400003-…`.
- Collegamento: abbinamento (bond) con codice, abilitazione delle notifiche, richiesta MTU 131 (pacchetti più grandi); se l'orologio manda pacchetti più lunghi dell'MTU noto, si alza la dimensione d'invio.
- Invio: testo latin-1 diviso in pacchetti della dimensione dell'MTU; ogni comando inizia con `\x10` (niente eco) e finisce con `\n`. Messaggi: `\x10GB({...})\n`.
- Controllo di flusso: XOFF (19) mette in pausa la coda, XON (17) la riprende; i due caratteri si tolgono dal flusso ricevuto.
- Ricezione: righe separate da `\n`; le righe JSON dell'orologio sono messaggi (`status`, `call`, `music`, `findPhone`, `weather`, `ver`, `act`…).
- Ora: `\x10setTime(secondi);E.setTimeZone(ore);` più la scrittura del fuso in `setting.json`.
- Stringhe: caratteri sotto 32, virgolette, barra, DLE e oltre 255 vanno sottoposti a escape; ciò che l'orologio non sa disegnare (emoji) sarà gestito con il lavoro sui font.
- Messaggi verso l'orologio: `notify` (id, src, title, subject, body, sender, tel), `notify-` (id), `call` (cmd incoming/end…, name, number), `musicinfo`, `musicstate`, `weather` (formato già gestito da ModWatch), `find`.

## Schermate

Principale: stato (collegato, batteria, ultima sincronizzazione), "Trova orologio"; sezioni Notifiche, Quadranti, Aspetto (font, lingua), Meteo, Chiamate e musica, Orologio (versione, abbinamento, scollega). Primo avvio guidato: ricerca, abbinamento con codice, permessi uno alla volta con il motivo, esclusione dal risparmio batteria.

## Ordine dei lavori

Ogni passo installato sul telefono (debug wireless) e provato prima del successivo:
1. base, abbinamento, collegamento stabile; 2. notifiche; 3. chiamate; 4. ora e batteria; 5. musica; 6. trova; 7. meteo; 8. editor e lingua; 9. font.
Gadgetbridge resta installato come riserva fino al passo 8.

## Lasciato a chi costruisce

Struttura interna dei pacchetti Kotlin, stile grafico (Material 3 con il colore d'accento dell'orologio), formati di salvataggio delle preferenze, test (unitari per protocollo ed escape; prova reale con l'orologio).
