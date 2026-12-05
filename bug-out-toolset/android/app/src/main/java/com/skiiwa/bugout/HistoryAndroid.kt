package com.skiiwa.bugout

import android.app.KeyguardManager
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 0.6.67 travel history storage: SQLCipher DB whose random 32-byte passphrase is wrapped by an AndroidKeyStore AES-GCM key
 * (StrongBox, else TEE; setUnlockedDeviceRequired on API 28+; no per-use user-auth requirement). Nothing is readable while
 * the phone is locked; there is no unencrypted copy of anything. No logging in this file.
 */
class KeystoreBackend(private val ctx: Context) : HBackend {
    private val prefs = ctx.getSharedPreferences("history_keys", 0)
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    override var currentAlias: String?
        get() = prefs.getString("alias", null)
        set(v) { prefs.edit().putString("alias", v).commit() }

    private fun spec(alias: String, strong: Boolean) = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
        .apply { if (Build.VERSION.SDK_INT >= 28) { setUnlockedDeviceRequired(true); if (strong) setIsStrongBoxBacked(true) } }.build()

    override fun newKey(): String {
        val alias = "bugout_history_" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        try { kg.init(spec(alias, true)); kg.generateKey() } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= 28 && e !is StrongBoxUnavailableException && e.cause !is StrongBoxUnavailableException && e !is java.security.ProviderException) throw e
            kg.init(spec(alias, false)); kg.generateKey() }
        val pass = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, ks.getKey(alias, null) as SecretKey) }
        val ct = c.doFinal(pass); pass.fill(0); val b = java.util.Base64.getEncoder()
        prefs.edit().putString("$alias.iv", b.encodeToString(c.iv)).putString("$alias.ct", b.encodeToString(ct)).commit()
        return alias
    }

    private fun locked() = (ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked

    override fun passphrase(alias: String): ByteArray {
        if (locked()) throw HistoryLocked()
        val k = ks.getKey(alias, null) as? SecretKey ?: throw HistoryKeyLost()
        val d = java.util.Base64.getDecoder()
        val iv = prefs.getString("$alias.iv", null) ?: throw HistoryKeyLost(); val ct = prefs.getString("$alias.ct", null) ?: throw HistoryKeyLost()
        return try { Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, d.decode(iv))) }.doFinal(d.decode(ct)) }
        catch (e: KeyPermanentlyInvalidatedException) { throw HistoryKeyLost() }
        catch (e: javax.crypto.AEADBadTagException) { throw HistoryKeyLost() }
        catch (e: Exception) { if (locked()) throw HistoryLocked() else throw HistoryKeyLost() }
    }

    override fun destroyKey(alias: String) { runCatching { ks.deleteEntry(alias) }; prefs.edit().remove("$alias.iv").remove("$alias.ct").commit() }
    private fun file(alias: String) = ctx.getDatabasePath("history-$alias.db")
    override fun open(alias: String, pass: ByteArray): HStore {
        System.loadLibrary("sqlcipher")
        val f = file(alias); f.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(f, pass, null, null); pass.fill(0)
        return CipherStore(db, f)
    }
    override fun deleteFiles(alias: String) { val f = file(alias); listOf(f, File(f.path + "-wal"), File(f.path + "-shm"), File(f.path + "-journal")).forEach { it.delete() } }
}

class CipherStore(private val db: SQLiteDatabase, private val f: File) : HStore {
    init {
        db.rawQuery("PRAGMA cipher_memory_security = ON", emptyArray<String>()).use { it.moveToFirst() }
        db.rawQuery("PRAGMA secure_delete = ON", emptyArray<String>()).use { it.moveToFirst() }
        listOf(
            "CREATE TABLE IF NOT EXISTS place(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, address_text TEXT, lat5 INTEGER NOT NULL, lng5 INTEGER NOT NULL, label TEXT, pinned INTEGER NOT NULL DEFAULT 0, pin_order INTEGER NOT NULL DEFAULT 0)",
            "CREATE TABLE IF NOT EXISTS trip(id INTEGER PRIMARY KEY AUTOINCREMENT, place_id INTEGER NOT NULL, start_utc_ms INTEGER NOT NULL, start_zone TEXT NOT NULL, end_utc_ms INTEGER NOT NULL, distance_m INTEGER NOT NULL, took_s INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS trip_start ON trip(start_utc_ms)",
            "CREATE TABLE IF NOT EXISTS saved_route(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, stops TEXT NOT NULL, route_choice TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS suggest_snooze(place_id INTEGER PRIMARY KEY, until INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS month_count(yyyymm INTEGER PRIMARY KEY, n INTEGER NOT NULL)",
            "CREATE VIRTUAL TABLE IF NOT EXISTS place_fts USING fts4(name, address_text)",
        ).forEach { db.execSQL(it) }
    }
    private fun ym(ms: Long, zone: String) = java.time.Instant.ofEpochMilli(ms).atZone(History.zone(zone)).let { it.year * 100 + it.monthValue }
    private fun <T> q(sql: String, vararg a: String, row: (android.database.Cursor) -> T): List<T> = db.rawQuery(sql, a).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

    override fun places() = q("SELECT id,name,address_text,lat5,lng5,label,pinned,pin_order FROM place") { c ->
        HPlace(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getInt(4), c.getString(5), c.getInt(6) != 0, c.getInt(7)) }
    override fun trips() = q("SELECT id,place_id,start_utc_ms,start_zone,end_utc_ms,distance_m,took_s FROM trip ORDER BY start_utc_ms DESC") { c ->
        HTrip(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3), c.getLong(4), c.getInt(5), c.getInt(6)) }
    override fun routes() = q("SELECT id,name,stops,route_choice FROM saved_route") { c -> HRoute(c.getLong(0), c.getString(1), c.getString(2), c.getString(3)) }
    override fun putPlace(p: HPlace): Long { val v = ContentValues().apply { if (p.id > 0) put("id", p.id); put("name", p.name); put("address_text", p.address); put("lat5", p.lat5); put("lng5", p.lng5)
        put("label", p.label); put("pinned", if (p.pinned) 1 else 0); put("pin_order", p.pinOrder) }
        db.beginTransaction(); try { val id = db.insertWithOnConflict("place", null, v, 5 /* REPLACE */)
            db.execSQL("DELETE FROM place_fts WHERE docid = ?", arrayOf<Any>(id)); db.execSQL("INSERT INTO place_fts(docid,name,address_text) VALUES(?,?,?)", arrayOf<Any?>(id, p.name, p.address))
            db.setTransactionSuccessful(); return id } finally { db.endTransaction() } }
    override fun putTrip(t: HTrip): Long { val v = ContentValues().apply { if (t.id > 0) put("id", t.id); put("place_id", t.placeId); put("start_utc_ms", t.startUtcMs); put("start_zone", t.startZone)
        put("end_utc_ms", t.endUtcMs); put("distance_m", t.distanceM); put("took_s", t.tookS) }
        db.beginTransaction(); try { val id = db.insert("trip", null, v)
            db.execSQL("INSERT INTO month_count(yyyymm,n) VALUES(?,1) ON CONFLICT(yyyymm) DO UPDATE SET n = n + 1", arrayOf<Any>(ym(t.startUtcMs, t.startZone)))
            db.setTransactionSuccessful(); return id } finally { db.endTransaction() } }
    override fun putRoute(r: HRoute): Long = db.insertWithOnConflict("saved_route", null, ContentValues().apply { if (r.id > 0) put("id", r.id); put("name", r.name); put("stops", r.stopsJson); put("route_choice", r.choiceJson) }, 5)
    override fun deleteTrips(ids: Collection<Long>) { db.beginTransaction(); try { ids.chunked(500).forEach { ch -> val args = ch.joinToString(",")
            q("SELECT start_utc_ms,start_zone FROM trip WHERE id IN ($args)") { ym(it.getLong(0), it.getString(1)) }.groupingBy { it }.eachCount().forEach { (k, n) ->
                db.execSQL("UPDATE month_count SET n = MAX(0, n - ?) WHERE yyyymm = ?", arrayOf<Any>(n, k)) }
            db.execSQL("DELETE FROM trip WHERE id IN ($args)") }
        db.execSQL("DELETE FROM month_count WHERE n = 0"); db.setTransactionSuccessful() } finally { db.endTransaction() } }
    override fun deletePlace(id: Long) { db.execSQL("DELETE FROM place WHERE id = ?", arrayOf<Any>(id)); db.execSQL("DELETE FROM place_fts WHERE docid = ?", arrayOf<Any>(id)); db.execSQL("DELETE FROM suggest_snooze WHERE place_id = ?", arrayOf<Any>(id)) }
    override fun search(q: String): List<HPlace> { val term = q.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { "$it*" }
        if (term.isEmpty()) return emptyList(); val ids = q("SELECT docid FROM place_fts WHERE place_fts MATCH ? LIMIT 20", term) { it.getLong(0) }.toSet()
        return places().filter { it.id in ids } }
    override fun tripCount() = q("SELECT COUNT(*) FROM trip") { it.getLong(0) }.first()
    override fun sizeBytes() = f.length() + File(f.path + "-wal").length()
    override fun monthCounts() = q("SELECT yyyymm,n FROM month_count") { it.getInt(0) to it.getInt(1) }.toMap()
    override fun snooze(placeId: Long, untilMs: Long) = db.execSQL("INSERT OR REPLACE INTO suggest_snooze(place_id,until) VALUES(?,?)", arrayOf<Any>(placeId, untilMs))
    override fun snoozes() = q("SELECT place_id,until FROM suggest_snooze") { it.getLong(0) to it.getLong(1) }.toMap()
    override fun ftsOptimize() { runCatching { db.execSQL("INSERT INTO place_fts(place_fts) VALUES('optimize')") }.onFailure { runCatching { db.execSQL("INSERT INTO place_fts(place_fts) VALUES('rebuild')") } } }
    override fun close() = db.close()
}

/** Process-wide holder. All calls off the main thread. */
object HistoryRepo {
    @Volatile private var store: HStore? = null
    @Volatile var notice: String? = null
    private fun prefs(c: Context) = c.getSharedPreferences("history", 0)
    fun on(c: Context) = prefs(c).getBoolean("on", true)
    fun paused(c: Context) = prefs(c).getBoolean("paused", false)
    fun firstRunDone(c: Context) = prefs(c).getBoolean("asked", false)
    fun setOn(c: Context, v: Boolean) = prefs(c).edit().putBoolean("on", v).putBoolean("asked", true).apply()
    fun setPaused(c: Context, v: Boolean) = prefs(c).edit().putBoolean("paused", v).apply()
    fun nextPromptAfter(c: Context) = prefs(c).getLong("size_prompt_next_after", 0L)
    fun notNow(c: Context, now: Long) = prefs(c).edit().putLong("size_prompt_next_after", History.notNow(now)).apply()
    /** Throws HistoryLocked while the phone is locked. */
    @Synchronized fun get(c: Context): HStore { store?.let { return it }
        val o = History.open(KeystoreBackend(c.applicationContext)); o.notice?.let { notice = it }; store = o.store; return o.store }
    @Synchronized fun clearAll(c: Context, alsoPins: Boolean): History.ClearResult {
        val (r, s) = History.clearAll(KeystoreBackend(c.applicationContext), get(c), alsoPins); store = s; return r }
}
