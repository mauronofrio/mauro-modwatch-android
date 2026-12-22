package it.mauronofrio.modwatch.core

/**
 * Avviso di batteria scarica, una volta sola per scarica: vero quando il livello arriva alla soglia.
 * Si riarma solo con la carica o quando il livello torna 5 punti sopra la soglia,
 * così una batteria che oscilla tra 14 e 16 non avvisa di continuo.
 */
class LowBattery {
    private var armed = true

    fun update(level: Int, charging: Boolean, threshold: Int): Boolean {
        if (charging || level >= threshold + 5) {
            armed = true
            return false
        }
        if (armed && level <= threshold) {
            armed = false
            return true
        }
        return false
    }
}
