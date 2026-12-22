package it.mauronofrio.modwatch

import android.content.Context

/** L'orologio associato: indirizzo Bluetooth e numero dell'associazione nel Companion Device Manager. */
object WatchStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("watch", Context.MODE_PRIVATE)

    fun address(ctx: Context): String? = prefs(ctx).getString("address", null)

    fun associationId(ctx: Context): Int = prefs(ctx).getInt("association", -1)

    fun save(ctx: Context, address: String, associationId: Int) =
        prefs(ctx).edit().putString("address", address).putInt("association", associationId).apply()

    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()
}
