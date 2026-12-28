package com.pranavplayer.app.core.database

import android.content.ContentResolver
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.pranavDataStore: DataStore<Preferences> by preferencesDataStore(name = "pranav_preferences")

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PranavDatabase =
        Room.databaseBuilder(context, PranavDatabase::class.java, "pranav_player.db")
            .addMigrations(
                PranavDatabase.MIGRATION_1_6,
                PranavDatabase.MIGRATION_2_6,
                PranavDatabase.MIGRATION_3_4,
                PranavDatabase.MIGRATION_3_6,
                PranavDatabase.MIGRATION_4_5,
                PranavDatabase.MIGRATION_4_6,
                PranavDatabase.MIGRATION_5_6,
                PranavDatabase.MIGRATION_6_7,
                PranavDatabase.MIGRATION_1_7,
                PranavDatabase.MIGRATION_2_7,
                PranavDatabase.MIGRATION_3_7,
                PranavDatabase.MIGRATION_4_7,
                PranavDatabase.MIGRATION_5_7,
                PranavDatabase.MIGRATION_7_8,
                PranavDatabase.MIGRATION_1_8,
                PranavDatabase.MIGRATION_2_8,
                PranavDatabase.MIGRATION_3_8,
                PranavDatabase.MIGRATION_4_8,
                PranavDatabase.MIGRATION_5_8,
                PranavDatabase.MIGRATION_6_8,
                PranavDatabase.MIGRATION_8_9,
                PranavDatabase.MIGRATION_1_9,
                PranavDatabase.MIGRATION_2_9,
                PranavDatabase.MIGRATION_3_9,
                PranavDatabase.MIGRATION_4_9,
                PranavDatabase.MIGRATION_5_9,
                PranavDatabase.MIGRATION_6_9,
                PranavDatabase.MIGRATION_7_9,
            )
            .build()

    @Provides fun providePlaybackStateDao(db: PranavDatabase): PlaybackStateDao = db.playbackStateDao()
    @Provides fun provideWatchLogDao(db: PranavDatabase): WatchLogDao = db.watchLogDao()
    @Provides fun provideBookmarkDao(db: PranavDatabase): BookmarkDao = db.bookmarkDao()
    @Provides fun provideHiddenFolderDao(db: PranavDatabase): HiddenFolderDao = db.hiddenFolderDao()
    @Provides fun providePlaylistDao(db: PranavDatabase): PlaylistDao = db.playlistDao()
    @Provides fun provideVaultDao(db: PranavDatabase): VaultDao = db.vaultDao()
    @Provides fun provideMusicFavoriteDao(db: PranavDatabase): MusicFavoriteDao = db.musicFavoriteDao()
    @Provides fun provideSearchHistoryDao(db: PranavDatabase): SearchHistoryDao = db.searchHistoryDao()
    @Provides fun provideCustomThumbnailDao(db: PranavDatabase): CustomThumbnailDao = db.customThumbnailDao()
    @Provides fun provideLongAudioResumeDao(db: PranavDatabase): LongAudioResumeDao = db.longAudioResumeDao()
    @Provides fun provideAudioTagOverrideDao(db: PranavDatabase): AudioTagOverrideDao = db.audioTagOverrideDao()
    @Provides fun provideAudioPlayStatDao(db: PranavDatabase): AudioPlayStatDao = db.audioPlayStatDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.pranavDataStore

    @Provides
    @Singleton
    fun provideContentResolver(@ApplicationContext context: Context): ContentResolver =
        context.contentResolver
}
