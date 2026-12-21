package com.simpleplayer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.simpleplayer.data.local.entity.ArtistEntity
import com.simpleplayer.data.local.entity.CatalogEntryEntity
import com.simpleplayer.data.local.entity.CatalogSearchEntity
import com.simpleplayer.data.local.entity.TrackEditEntity
import com.simpleplayer.data.local.entity.TrackEntity
import com.simpleplayer.data.local.entity.SyncTaskEntity

@Database(
    entities = [ArtistEntity::class, TrackEntity::class, TrackEditEntity::class,
        CatalogSearchEntity::class, CatalogEntryEntity::class, SyncTaskEntity::class],
    version = 4,
    exportSchema = true
)
internal abstract class CatalogDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao
    abstract fun syncTasks(): SyncTaskDao

    companion object {
        @Volatile private var instance: CatalogDatabase? = null

        fun get(context: Context): CatalogDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, CatalogDatabase::class.java, "catalog.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_tasks ADD COLUMN searchText TEXT")
                db.execSQL("ALTER TABLE sync_tasks ADD COLUMN ascending INTEGER")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS sync_tasks (
                        id TEXT NOT NULL PRIMARY KEY,
                        createdAt INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        progress INTEGER NOT NULL,
                        attempt INTEGER NOT NULL,
                        error TEXT,
                        retryAt INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }


        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS track_edits (
                        trackId INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL,
                        FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS catalog_searches (
                        [key] TEXT NOT NULL PRIMARY KEY, syncedAt INTEGER NOT NULL, nextOffset INTEGER
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS catalog_entries (
                        searchKey TEXT NOT NULL, trackId INTEGER NOT NULL, position INTEGER NOT NULL,
                        PRIMARY KEY(searchKey, trackId),
                        FOREIGN KEY(searchKey) REFERENCES catalog_searches([key]) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_catalog_entries_trackId ON catalog_entries(trackId)")
            }
        }
    }
}
