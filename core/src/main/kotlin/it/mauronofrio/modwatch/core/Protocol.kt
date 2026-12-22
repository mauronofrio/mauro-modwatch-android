package it.mauronofrio.modwatch.core

// Il canale con il Bangle.js: la "porta seriale" Bluetooth (Nordic UART).
// RX è dove scrive il telefono, TX è da dove arrivano le notifiche dell'orologio.
object Protocol {
    const val SERVICE = "6e400001-b5a3-f393-e0a9-e50e24dcca9e"
    const val RX = "6e400002-b5a3-f393-e0a9-e50e24dcca9e"
    const val TX = "6e400003-b5a3-f393-e0a9-e50e24dcca9e"
    const val CCCD = "00002902-0000-1000-8000-00805f9b34fb"

    // Pacchetti più grandi del minimo (23): invio più veloce
    const val MTU = 131

    // Controllo di flusso dell'orologio: XOFF = aspetta, XON = riprendi
    const val XON: Byte = 17
    const val XOFF: Byte = 19
}
