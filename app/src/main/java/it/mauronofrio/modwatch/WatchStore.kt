package it.mauronofrio.modwatch

import android.content.Context
import it.mauronofrio.modwatch.core.WatchInfo
import it.mauronofrio.modwatch.core.Watches

/** Gli orologi abbinati all'app (al massimo Watches.MAX), salvati sul telefono. */
object WatchStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("watch", Context.MODE_PRIVATE)

    @Synchronized
    fun all(ctx: Context): List<WatchInfo> {
        val p = prefs(ctx)
        val list = Watches.decode(p.getString("list", null), p.getString("address", null), p.getInt("association", -1))
        // Prima versione: un solo orologio con chiavi proprie. Si porta nell'elenco una volta sola
        if (p.contains("address")) p.edit().remove("address").remove("association").putString("list", Watches.encode(list)).apply()
        return list
    }

    @Synchronized
    fun update(ctx: Context, change: (List<WatchInfo>) -> List<WatchInfo>) =
        prefs(ctx).edit().putString("list", Watches.encode(change(all(ctx)))).apply()

    fun get(ctx: Context, address: String): WatchInfo? = all(ctx).firstOrNull { it.address == address }
}
