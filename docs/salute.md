# Salute nell'app – progetto

Data: 2026-12-23. Stato: approvato e realizzato.
Riguarda l'app Android (mauro-modwatch-android) e l'orologio (mauro-modwatch).

## Perché

Lo schermo dell'orologio è piccolo: lo storico di passi, battito e sonno si legge male e occupa memoria. L'orologio resta il raccoglitore dei dati; il riepilogo, con giorni, mesi e anni, si guarda nell'app del telefono.

## Obiettivi

1. L'app riceve dall'orologio i blocchi di salute da 10 minuti e li conserva sul telefono, senza limite di tempo.
2. Una sezione "Salute" nell'app, aperta dalla schermata dell'orologio, con tre tab: Battito, Sonno, Passi. In ogni tab si sceglie Giorno, Mese o Anno e ci si sposta nel tempo con le frecce.
3. La misura del battito (attiva o no, ogni quanti minuti) si sceglie dall'app.
4. Sull'orologio restano solo le pagine del momento: passi di oggi, battito attuale, notte appena passata.

## Non obiettivi

- Health Connect: in una versione successiva, come opzione.
- Allenamenti con il GPS e i loro tracciati: lavoro a parte, dopo.
- Grafici con zoom o scorrimento con le dita.

## Antiobiettivi

- Perdere dati quando l'orologio resta scollegato per qualche ora, anche a cavallo della mezzanotte.
- Consumare più batteria di oggi sull'orologio.
- Dati di salute che escono dal telefono (cloud, backup, altre app) senza una scelta esplicita.

## Approcci considerati

| Strada | Pro | Contro | Scelta |
|---|---|---|---|
| **1. Database SQLite incluso in Android, grafici disegnati con Canvas di Compose** | Nessuna libreria nuova, interrogazioni facili per giorno/mese/anno, stile identico al resto dell'app | Più codice per i grafici | **Scelta dall'utente** |
| 2. Room e una libreria di grafici | Meno codice per i grafici | Dipendenze e passaggio di compilazione in più, grafici da adattare allo stile | Scartata |
| 3. Un file per mese | Semplice da scrivere | La vista Anno apre 12 file; cancellare o correggere è scomodo | Scartata |

## Decisioni

### Dati sull'orologio

- I blocchi da 10 minuti li scrive il sistema del Bangle (libreria `health`, file `health-AAAA-M.raw`, formato `HEALTH2`): ModWatch non li cambia.
- L'orologio **non invia più nulla da solo** (oggi manda un messaggio `act` a ogni blocco): è il telefono che chiede.
- Il telefono può recuperare **fino a 7 giorni** indietro (scelta dell'utente).
- Pulizia (mia scelta): all'avvio di ModWatch si cancellano i file `health-*.raw` più vecchi del mese precedente. Tanto il telefono non li chiederebbe più (oltre i 7 giorni).
- Si eliminano lo storico di ModWatch (`modwatch.days.json`, `lastWeek`, `daySum`, `saveDays`, il riepilogo calcolato in sottofondo) e il file stesso, all'avvio.

### Recupero dal telefono

- Il telefono chiede i blocchi **ogni 20 minuti** mentre è collegato, e subito dopo ogni collegamento. Lo fa appena arriva lo stato dell'orologio (ogni 20 minuti), così la radio si sveglia una volta sola.
- Domanda: "tutti i blocchi da questo istante in poi" (l'inizio dell'ultimo blocco ricevuto, o 7 giorni fa se non ha niente).
- Risposta (mia scelta, il formato preciso lo decide chi costruisce): un messaggio per giorno con i byte grezzi del giorno a partire dal primo blocco chiesto, in base64 (un giorno pieno sono 1440 byte, circa 1920 caratteri: sta sotto il limite di 4096 per riga del telefono), più un messaggio finale che chiude la risposta. Si leggono i file direttamente, come fa oggi `eachBlock`, non con `require("health")`, che crea un oggetto per blocco ed è lento.
- Il telefono interpreta il formato `HEALTH2` nel modulo `core` (Kotlin puro, con test): passi, battito minimo e massimo, movimento, attività (sveglio, leggero, profondo). Blocchi vuoti (`FF`) ignorati; battito sotto 31 = non misurato, come sull'orologio.
- Il blocco in corso non è ancora scritto: arriva alla richiesta successiva.
- I messaggi `act`, `actfetch` e degli allenamenti per Gadgetbridge restano, per chi usa ancora Gadgetbridge; sparisce solo l'invio spontaneo.
- L'impostazione "Dati al telefono" dell'orologio (`cfg.sync`) vale anche per la nuova domanda: se è spenta l'orologio non risponde con dati.

### Dati sul telefono

- Un database SQLite dell'app, una riga per blocco: inizio del blocco (istante, chiave), passi, battito minimo e massimo, movimento, attività.
- Ora locale (mia scelta): l'orologio scrive i blocchi nell'ora locale, che il telefono stesso gli imposta; il telefono li converte in istanti col fuso attuale al momento della ricezione.
- Più orologi: uno storico per orologio (scelta dell'utente, come la sezione Salute dentro ogni orologio). Lo stesso blocco ricevuto due volte: si tiene quello con più passi.
- Il database non va nei backup (l'app ha già `allowBackup="false"`).
- Nella sezione Salute un'azione "Cancella i dati di salute", con conferma.

### Sezione Salute nell'app

- Si apre dalla sezione Salute in cima alla schermata dell'orologio (scelta dell'utente: tutto dentro il dispositivo): tre righe, Passi, Battito e Sonno, con l'icona e il valore di oggi; il tocco apre la scheda corrispondente. Funziona anche con l'orologio scollegato (mostra i dati salvati).
- Tre tab: **Battito**, **Sonno**, **Passi** (scelta dell'utente). Nella tab Passi anche l'obiettivo, modificabile con − e +. In ognuno **Giorno | Mese | Anno** e le frecce ‹ › per spostarsi; la freccia avanti si ferma a oggi.

| Tab | Giorno | Mese | Anno |
|---|---|---|---|
| Passi | Totale e una barra per ora | Una barra per giorno, linea dell'obiettivo | Una barra per mese (media giornaliera), totale dell'anno |
| Battito | Media, minimo e massimo; valore per ora | Media di ogni giorno | Media di ogni mese |
| Sonno | La notte con le fasi (profondo, leggero, sveglio), orario di inizio e fine | Ore dormite per notte | Media per notte di ogni mese |

- Il sonno si calcola sul telefono con le stesse regole dell'orologio (`night()` in `58-history.js`): notte dalle 18 a mezzogiorno, tratto più lungo, risvegli fino a un'ora non lo interrompono, sotto le due ore non è una notte. Va portato in `core` con test sugli stessi casi.
- L'obiettivo dei passi è quello dell'orologio (`cfg.goal`, di serie 8000): l'app lo legge quando è collegato e lo ricorda; si cambia anche dall'app (riga "Obiettivo passi" nella sezione Salute, da 1.000 a 30.000 a passi di 500, con `goalSet`).
- Grafici disegnati con Canvas, nei colori dell'app. Giorno senza dati: un messaggio che dice di indossare l'orologio e tenerlo collegato, non un grafico vuoto.
- Tutti i testi nelle 9 lingue dell'app.

### Battito dall'app

- Nella schermata dell'orologio, sezione Funzioni, una voce "Misura del battito": spenta, oppure ogni 5, 10, 20, 30 o 60 minuti (gli stessi valori del menu dell'orologio).
- L'app legge il valore attuale dall'orologio e lo cambia con una funzione dell'orologio che accetta solo quei valori e richiama `applyCardio()`.

### Pagine sull'orologio

- **Passi**: solo oggi (totale e barre per ora). Il tocco non passa più ai 7 giorni.
- **Battito**: solo il valore attuale, con la misura in diretta come oggi. Niente grafico della giornata né 7 giorni.
- **Sonno**: solo la notte appena passata, con durata e fasi. Niente 7 giorni.
- Testi tolti dalle pagine ("Tocca: 7 giorni", "Media di 7 giorni"...) da togliere anche da `web/lang.js` se non servono altrove.

## Vincoli

- Orologio: Espruino 2v29, poca RAM. La risposta va mandata a pezzi rispettando il controllo di flusso (XON/XOFF) che l'app già gestisce.
- App: Android 12 o successivo, nessuna dipendenza nuova.
- Commit in inglese, a nome dell'utente.

## Lasciato a chi costruisce

- Formato esatto della domanda e della risposta, e nome dei messaggi.
- Disegno preciso dei grafici e dei controlli Giorno/Mese/Anno, nello stile dell'app.
- Dove mettere il lavoro dei 20 minuti (dentro il collegamento o nel servizio), purché si fermi quando l'orologio si scollega.

## Da aggiornare alla fine

- `docs/design.md` dell'app: la salute non è più un non obiettivo.
- `docs/decisioni.md` di mauro-modwatch: le decisioni di questo documento.
- README dei due progetti.
