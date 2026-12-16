package com.simpleplayer.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.simpleplayer.data.local.entity.ArtistEntity
import com.simpleplayer.data.local.entity.CatalogEntryEntity
import com.simpleplayer.data.local.entity.CatalogSearchEntity
import com.simpleplayer.data.local.entity.TrackEditEntity
import com.simpleplayer.data.local.entity.TrackEntity

@Database(
    entities = [ArtistEntity::class, TrackEntity::class, TrackEditEntity::class,
        CatalogSearchEntity::class, CatalogEntryEntity::class],
    version = 2,
    exportSchema = true
)
internal abstract class CatalogDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao

    companion object {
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
