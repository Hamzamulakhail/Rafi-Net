package com.rafiullah.rafinet.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ServerProfileEntity::class, SpeedTestResultEntity::class],
    version = 5,
    exportSchema = true
)
@TypeConverters(DatabaseConverters::class)
abstract class RafiNetDatabase : RoomDatabase() {

    abstract fun serverProfileDao(): ServerProfileDao
    abstract fun speedTestDao(): SpeedTestDao

    companion object {
        @Volatile
        private var INSTANCE: RafiNetDatabase? = null

        // Add a Migration here every time the schema changes.
        // NEVER use fallbackToDestructiveMigration: it silently deletes user servers.
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN sshHostKeyFingerprint TEXT DEFAULT NULL")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN isOfficial INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayType TEXT NOT NULL DEFAULT 'VMESS'")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayUuid TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayAlterId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2raySecurity TEXT NOT NULL DEFAULT 'auto'")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayNetwork TEXT NOT NULL DEFAULT 'tcp'")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayWsPath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayHostHeader TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayFingerprint TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayPublicKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayShortId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayFlow TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayMethod TEXT NOT NULL DEFAULT 'aes-256-gcm'")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayTls INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE server_profiles ADD COLUMN v2rayReality INTEGER NOT NULL DEFAULT 0")
            }
        }
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_3_4, MIGRATION_4_5)

        fun getInstance(context: Context): RafiNetDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    RafiNetDatabase::class.java,
                    "rafinet_database.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
