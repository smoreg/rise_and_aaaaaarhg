package dev.smoreg.raa.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute")
    fun observeAll(): Flow<List<Alarm>>

    @Query("SELECT * FROM alarms")
    suspend fun all(): List<Alarm>

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun get(id: Long): Alarm?

    @Upsert
    suspend fun upsert(alarm: Alarm): Long

    @Delete
    suspend fun delete(alarm: Alarm)

    @Query("SELECT COUNT(*) FROM alarms WHERE enabled AND dismissMode = 'QR'")
    suspend fun enabledQrAlarms(): Int
}

@Dao
interface QrDao {
    @Query("SELECT * FROM qr_codes ORDER BY createdAt")
    fun observeAll(): Flow<List<QrCode>>

    @Query("SELECT * FROM qr_codes WHERE payload = :payload LIMIT 1")
    suspend fun find(payload: String): QrCode?

    @Insert
    suspend fun insert(code: QrCode): Long

    /** A code keeps the first place it stopped an alarm; moving it means forgetting that place first. */
    @Query("UPDATE qr_codes SET lat = :lat, lon = :lon, accuracyM = :accuracyM WHERE payload = :payload AND lat IS NULL")
    suspend fun placeIfUnknown(payload: String, lat: Double, lon: Double, accuracyM: Float)

    @Query("UPDATE qr_codes SET lat = NULL, lon = NULL, accuracyM = NULL WHERE id = :id")
    suspend fun forgetPlace(id: Long)

    @Delete
    suspend fun delete(code: QrCode)
}

@Database(entities = [Alarm::class, QrCode::class], version = 5)
abstract class RaaDatabase : RoomDatabase() {
    abstract fun alarms(): AlarmDao
    abstract fun qrCodes(): QrDao
}

/** Five dismiss modes became three (QR and spinning are always quiet now); spin seconds became a shake level. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE alarms_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, hour INTEGER NOT NULL,
            minute INTEGER NOT NULL, days INTEGER NOT NULL, label TEXT NOT NULL, enabled INTEGER NOT NULL,
            dismissMode TEXT NOT NULL, sound TEXT NOT NULL, volume INTEGER NOT NULL, rampSeconds INTEGER NOT NULL,
            vibrate INTEGER NOT NULL, light TEXT NOT NULL, sunriseMinutes INTEGER NOT NULL,
            snoozeMinutes INTEGER NOT NULL, snoozeMax INTEGER NOT NULL, shakeLevel TEXT NOT NULL,
            quietMinutes INTEGER NOT NULL, handledUntil INTEGER NOT NULL, snoozeUntil INTEGER NOT NULL,
            snoozeCount INTEGER NOT NULL)""",
        )
        db.execSQL(
            """INSERT INTO alarms_new SELECT id, hour, minute, days, label, enabled,
            CASE WHEN dismissMode LIKE 'QR%' THEN 'QR' WHEN dismissMode LIKE 'ROTATE%' THEN 'SHAKE' ELSE 'BUTTON' END,
            sound, volume, rampSeconds, vibrate, light, sunriseMinutes, snoozeMinutes, snoozeMax, 'AAAGH',
            quietMinutes, handledUntil, snoozeUntil, snoozeCount FROM alarms""",
        )
        db.execSQL("DROP TABLE alarms")
        db.execSQL("ALTER TABLE alarms_new RENAME TO alarms")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarms ADD COLUMN radio INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE alarms ADD COLUMN radioUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE alarms ADD COLUMN radioName TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarms ADD COLUMN shakeWhenAway INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE qr_codes ADD COLUMN lat REAL")
        db.execSQL("ALTER TABLE qr_codes ADD COLUMN lon REAL")
        db.execSQL("ALTER TABLE qr_codes ADD COLUMN accuracyM REAL")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE qr_codes ADD COLUMN format TEXT")
        db.execSQL("ALTER TABLE qr_codes ADD COLUMN photo TEXT")
        db.execSQL("ALTER TABLE qr_codes ADD COLUMN shots BLOB")
        db.execSQL("ALTER TABLE qr_codes ADD COLUMN line REAL")
        // Our own codes are QR; old barcodes stay unknown, so any read still counts as a wrong code for them.
        db.execSQL("UPDATE qr_codes SET format = 'QR_CODE' WHERE generated = 1")
    }
}
