package it.mauronofrio.modwatch.health

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import it.mauronofrio.modwatch.core.HealthBlock
import it.mauronofrio.modwatch.core.merge
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * I blocchi di salute da 10 minuti, conservati solo sul telefono (l'app non va nei backup).
 * La chiave è l'ora locale dell'orologio in minuti, contata come se fosse UTC: niente salti col cambio dell'ora.
 */
class HealthDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "health.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE blocks (t INTEGER PRIMARY KEY, steps INTEGER, mn INTEGER, mx INTEGER, mov INTEGER, act INTEGER)")
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}

    private val _changes = MutableStateFlow(0L)
    /** Cambia a ogni scrittura: le schermate ricaricano. */
    val changes: StateFlow<Long> = _changes

    @Synchronized
    fun put(blocks: List<HealthBlock>) {
        if (blocks.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (b in blocks) {
                val m = merge(find(db, key(b.start)), b)
                db.insertWithOnConflict("blocks", null, ContentValues().apply {
                    put("t", key(m.start)); put("steps", m.steps); put("mn", m.bpmMin); put("mx", m.bpmMax)
                    put("mov", m.movement); put("act", m.activity)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _changes.value++
    }

    /** I blocchi da [from] (compreso) a [to] (escluso). */
    @Synchronized
    fun range(from: LocalDateTime, to: LocalDateTime): List<HealthBlock> =
        readableDatabase.rawQuery("SELECT t, steps, mn, mx, mov, act FROM blocks WHERE t >= ? AND t < ? ORDER BY t",
            arrayOf(key(from).toString(), key(to).toString())).use { c ->
            List(c.count) { c.moveToNext(); block(c.getLong(0), c.getInt(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5)) }
        }

    /** L'inizio dell'ultimo blocco conservato. */
    @Synchronized
    fun last(): LocalDateTime? = readableDatabase.rawQuery("SELECT MAX(t) FROM blocks", null).use { c ->
        if (c.moveToFirst() && !c.isNull(0)) time(c.getLong(0)) else null
    }

    @Synchronized
    fun clear() {
        writableDatabase.delete("blocks", null, null)
        _changes.value++
    }

    private fun find(db: SQLiteDatabase, t: Long): HealthBlock? =
        db.rawQuery("SELECT t, steps, mn, mx, mov, act FROM blocks WHERE t = ?", arrayOf(t.toString())).use { c ->
            if (c.moveToFirst()) block(c.getLong(0), c.getInt(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5)) else null
        }

    companion object {
        @Volatile private var instance: HealthDb? = null
        fun get(ctx: Context): HealthDb = instance ?: synchronized(this) {
            instance ?: HealthDb(ctx.applicationContext).also { instance = it }
        }
        private fun key(t: LocalDateTime) = t.toEpochSecond(ZoneOffset.UTC) / 60
        private fun time(k: Long) = LocalDateTime.ofEpochSecond(k * 60, 0, ZoneOffset.UTC)
        private fun block(t: Long, steps: Int, mn: Int, mx: Int, mov: Int, act: Int) = HealthBlock(time(t), steps, mn, mx, mov, act)
    }
}
