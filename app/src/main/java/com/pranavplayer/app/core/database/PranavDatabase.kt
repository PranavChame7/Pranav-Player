package com.pranavplayer.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VideoPlaybackStateEntity::class,
        WatchLogEntity::class,
        BookmarkEntity::class,
        HiddenFolderEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        VaultItemEntity::class,
        MusicFavoriteEntity::class,
        RecentSearchEntity::class,
        CustomThumbnailEntity::class,
        LongAudioResumeEntity::class,
        AudioTagOverrideEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class PranavDatabase : RoomDatabase() {
    abstract fun playbackStateDao(): PlaybackStateDao
    abstract fun watchLogDao(): WatchLogDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun hiddenFolderDao(): HiddenFolderDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun vaultDao(): VaultDao
    abstract fun musicFavoriteDao(): MusicFavoriteDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun customThumbnailDao(): CustomThumbnailDao
    abstract fun longAudioResumeDao(): LongAudioResumeDao
    abstract fun audioTagOverrideDao(): AudioTagOverrideDao

    companion object {
        private fun safeAddColumn(db: SupportSQLiteDatabase, table: String, col: String, def: String) {
            val cursor = db.query("PRAGMA table_info(`$table`)")
            var exists = false
            cursor.use {
                val nameIdx = it.getColumnIndex("name")
                while (it.moveToNext()) {
                    if (nameIdx >= 0 && it.getString(nameIdx) == col) {
                        exists = true
                        break
                    }
                }
            }
            if (!exists) {
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$col` $def")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                safeAddColumn(db, "video_playback_state", "cleanTitle", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "video_playback_state", "showName", "TEXT")
                safeAddColumn(db, "video_playback_state", "season", "INTEGER")
                safeAddColumn(db, "video_playback_state", "episode", "INTEGER")
                safeAddColumn(db, "video_playback_state", "year", "INTEGER")
                safeAddColumn(db, "video_playback_state", "audioDelayMs", "INTEGER NOT NULL DEFAULT 0")
                safeAddColumn(db, "video_playback_state", "subtitleDelayMs", "INTEGER NOT NULL DEFAULT 0")
                safeAddColumn(db, "video_playback_state", "aspectRatioMode", "TEXT")
                safeAddColumn(db, "video_playback_state", "decoderMode", "TEXT")
                safeAddColumn(db, "hidden_folders", "mediaType", "TEXT NOT NULL DEFAULT 'VIDEO'")
                safeAddColumn(db, "playlists", "mediaType", "TEXT NOT NULL DEFAULT 'VIDEO'")
                safeAddColumn(db, "playlist_items", "artist", "TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_log` (
                        `mediaKey` TEXT NOT NULL, `uri` TEXT NOT NULL, `cleanTitle` TEXT NOT NULL,
                        `displayTitle` TEXT NOT NULL, `showName` TEXT, `season` INTEGER, `episode` INTEGER,
                        `year` INTEGER, `isSeries` INTEGER NOT NULL DEFAULT 0, `durationMs` INTEGER NOT NULL DEFAULT 0,
                        `positionMs` INTEGER NOT NULL DEFAULT 0, `completionPercent` INTEGER NOT NULL DEFAULT 0,
                        `isCompleted` INTEGER NOT NULL DEFAULT 0, `watchedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`mediaKey`)
                    )
                    """
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `video_bookmarks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `mediaKey` TEXT NOT NULL,
                        `positionMs` INTEGER NOT NULL, `label` TEXT NOT NULL, `createdAt` INTEGER NOT NULL
                    )
                    """
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_video_bookmarks_mediaKey` ON `video_bookmarks` (`mediaKey`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `mediaType` TEXT NOT NULL,
                        `originalUri` TEXT NOT NULL, `originalDisplayName` TEXT NOT NULL,
                        `originalRelativePath` TEXT NOT NULL, `vaultGroup` TEXT NOT NULL,
                        `vaultFilePath` TEXT NOT NULL, `artist` TEXT, `album` TEXT,
                        `durationMs` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL DEFAULT 0, `height` INTEGER NOT NULL DEFAULT 0,
                        `lockedAt` INTEGER NOT NULL
                    )
                    """
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_items_mediaType` ON `vault_items` (`mediaType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_items_vaultGroup` ON `vault_items` (`vaultGroup`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `music_favorites` (
                        `mediaKey` TEXT NOT NULL, `uri` TEXT NOT NULL, `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL, `album` TEXT NOT NULL, `durationMs` INTEGER NOT NULL,
                        `favoritedAt` INTEGER NOT NULL, PRIMARY KEY(`mediaKey`)
                    )
                    """
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                safeAddColumn(db, "video_playback_state", "audioTrackLang", "TEXT")
                safeAddColumn(db, "video_playback_state", "subtitleTrackLang", "TEXT")
                safeAddColumn(db, "video_playback_state", "externalSubtitleUri", "TEXT")
                safeAddColumn(db, "video_playback_state", "playbackSpeed", "REAL NOT NULL DEFAULT 1.0")
                safeAddColumn(db, "video_playback_state", "zoomScale", "REAL NOT NULL DEFAULT 1.0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_thumbnails` (
                        `targetKey` TEXT NOT NULL, `targetType` TEXT NOT NULL,
                        `imagePath` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`targetKey`)
                    )
                    """
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_thumbnails_targetType` ON `custom_thumbnails` (`targetType`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `long_audio_resume` (
                        `mediaKey` TEXT NOT NULL, `uri` TEXT NOT NULL, `title` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`mediaKey`)
                    )
                    """
                )
            }
        }

        /** Non-destructive v1.0 -> v2.0 migration: purges legacy recent_streams & adds audio_tag_overrides. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `recent_streams`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audio_tag_overrides` (
                        `mediaKey` TEXT NOT NULL, `title` TEXT, `artist` TEXT, `album` TEXT,
                        `year` INTEGER, `trackNumber` INTEGER, `genre` TEXT,
                        `customCoverPath` TEXT, `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`mediaKey`)
                    )
                    """
                )
            }
        }

        val MIGRATION_1_6 = object : Migration(1, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4.migrate(db); MIGRATION_4_5.migrate(db); MIGRATION_5_6.migrate(db)
            }
        }
        val MIGRATION_2_6 = object : Migration(2, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4.migrate(db); MIGRATION_4_5.migrate(db); MIGRATION_5_6.migrate(db)
            }
        }
        val MIGRATION_3_6 = object : Migration(3, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4.migrate(db); MIGRATION_4_5.migrate(db); MIGRATION_5_6.migrate(db)
            }
        }
        val MIGRATION_4_6 = object : Migration(4, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_5.migrate(db); MIGRATION_5_6.migrate(db)
            }
        }
    }
}
