package com.pranavplayer.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val mediaType: String,
    val createdAt: Long,
    val updatedAt: Long,
    val itemCount: Int,
)

@Dao
interface PlaybackStateDao {
    @Query("SELECT * FROM video_playback_state")
    fun observeAll(): Flow<List<VideoPlaybackStateEntity>>

    @Query("SELECT * FROM video_playback_state")
    suspend fun getAllOnce(): List<VideoPlaybackStateEntity>

    @Query("SELECT * FROM video_playback_state WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): VideoPlaybackStateEntity?

    @Query("SELECT * FROM video_playback_state WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC, displayName ASC")
    fun observeFavorites(): Flow<List<VideoPlaybackStateEntity>>

    @Query("SELECT * FROM video_playback_state WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC")
    fun observeHistory(): Flow<List<VideoPlaybackStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VideoPlaybackStateEntity)

    @Query("UPDATE video_playback_state SET positionMs = :positionMs, durationMs = :durationMs, lastPlayedAt = :playedAt, isWatched = :isWatched, dismissedFromContinueWatching = 0 WHERE mediaKey = :mediaKey")
    suspend fun updateProgress(mediaKey: String, positionMs: Long, durationMs: Long, playedAt: Long, isWatched: Boolean): Int

    @Query(
        """
        UPDATE video_playback_state
        SET audioDelayMs = :audioDelayMs,
            subtitleDelayMs = :subtitleDelayMs,
            aspectRatioMode = :aspectMode,
            decoderMode = :decoderMode,
            audioTrackLang = :audioTrackLang,
            subtitleTrackLang = :subtitleTrackLang,
            externalSubtitleUri = :externalSubUri,
            playbackSpeed = :playbackSpeed,
            zoomScale = :zoomScale
        WHERE mediaKey = :mediaKey
        """
    )
    suspend fun updatePerVideoSettings(
        mediaKey: String,
        audioDelayMs: Long,
        subtitleDelayMs: Long,
        aspectMode: String?,
        decoderMode: String?,
        audioTrackLang: String?,
        subtitleTrackLang: String?,
        externalSubUri: String?,
        playbackSpeed: Float,
        zoomScale: Float,
    )

    @Query("UPDATE video_playback_state SET isWatched = :watched, positionMs = CASE WHEN :watched = 1 THEN 0 ELSE positionMs END WHERE mediaKey = :mediaKey")
    suspend fun setWatched(mediaKey: String, watched: Boolean): Int

    @Query("UPDATE video_playback_state SET isFavorite = :favorite WHERE mediaKey = :mediaKey")
    suspend fun setFavorite(mediaKey: String, favorite: Boolean): Int

    @Query("UPDATE video_playback_state SET dismissedFromContinueWatching = 1 WHERE mediaKey = :mediaKey")
    suspend fun dismissContinueWatching(mediaKey: String)

    @Query("UPDATE video_playback_state SET lastPlayedAt = 0, positionMs = 0, dismissedFromContinueWatching = 1")
    suspend fun clearHistory()

    @Query("DELETE FROM video_playback_state WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)

    @Query("SELECT * FROM video_playback_state WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 1")
    suspend fun getLatestPlayed(): VideoPlaybackStateEntity?

    @Query("UPDATE video_playback_state SET externalSubtitleUri = NULL WHERE mediaKey = :mediaKey")
    suspend fun clearExternalSubtitleUri(mediaKey: String)

    @Query("UPDATE video_playback_state SET externalSubtitleUri = :externalSubUri WHERE mediaKey = :mediaKey")
    suspend fun updateExternalSubtitleUri(mediaKey: String, externalSubUri: String?): Int

    @Query("UPDATE video_playback_state SET customTitle = :customTitle WHERE mediaKey = :mediaKey")
    suspend fun updateCustomTitle(mediaKey: String, customTitle: String?): Int

    @Query("UPDATE video_playback_state SET folderPath = :folderPath WHERE mediaKey = :mediaKey")
    suspend fun updateFolderPath(mediaKey: String, folderPath: String): Int

    @Query("SELECT mediaKey FROM video_playback_state WHERE uri LIKE 'content://media/%'")
    suspend fun getAllMediaStoreKeys(): List<String>

    @Query(
        """
        UPDATE video_playback_state
        SET volumeName = :volumeName,
            folderPath = CASE WHEN :folderPath != '' AND (folderPath = 'Local' OR folderPath = '') THEN :folderPath ELSE folderPath END
        WHERE mediaKey = :mediaKey
        """
    )
    suspend fun updateVolumeAndFolder(mediaKey: String, volumeName: String, folderPath: String)

    @Query("UPDATE video_playback_state SET playCount = playCount + 1 WHERE mediaKey = :mediaKey")
    suspend fun incrementPlayCount(mediaKey: String): Int

    @Query("DELETE FROM video_playback_state WHERE mediaKey IN (:keys)")
    suspend fun deleteByKeys(keys: List<String>)
}

@Dao
interface WatchLogDao {
    @Query("SELECT * FROM watch_log ORDER BY watchedAt DESC")
    fun observeAll(): Flow<List<WatchLogEntity>>

    @Query("SELECT * FROM watch_log WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): WatchLogEntity?

    @Query("SELECT * FROM watch_log ORDER BY watchedAt DESC")
    suspend fun getAllOnce(): List<WatchLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchLogEntity)

    @Query("DELETE FROM watch_log WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)

    @Query("DELETE FROM watch_log")
    suspend fun clearAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM video_bookmarks WHERE mediaKey = :mediaKey ORDER BY positionMs ASC")
    fun observeForVideo(mediaKey: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM video_bookmarks ORDER BY createdAt ASC")
    suspend fun getAllOnce(): List<BookmarkEntity>

    @Query("SELECT COUNT(*) FROM video_bookmarks WHERE mediaKey = :mediaKey AND positionMs = :positionMs AND label = :label")
    suspend fun countMatching(mediaKey: String, positionMs: Long, label: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BookmarkEntity): Long

    @Query("DELETE FROM video_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM video_bookmarks WHERE mediaKey = :mediaKey")
    suspend fun deleteByMediaKey(mediaKey: String)

    @Query("UPDATE video_bookmarks SET mediaKey = :newMediaKey WHERE mediaKey = :oldMediaKey")
    suspend fun rekeyMediaKey(oldMediaKey: String, newMediaKey: String)
}

@Dao
interface HiddenFolderDao {
    @Query("SELECT * FROM hidden_folders ORDER BY displayName ASC")
    fun observeAll(): Flow<List<HiddenFolderEntity>>

    @Query("SELECT * FROM hidden_folders WHERE mediaType = :mediaType ORDER BY displayName ASC")
    fun observeByType(mediaType: String): Flow<List<HiddenFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun hide(entity: HiddenFolderEntity)

    @Query("DELETE FROM hidden_folders WHERE folderPath = :folderPath")
    suspend fun unhide(folderPath: String)
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.mediaType, p.createdAt, p.updatedAt, COUNT(i.id) AS itemCount
        FROM playlists p
        LEFT JOIN playlist_items i ON p.id = i.playlistId
        WHERE p.mediaType = :mediaType
        GROUP BY p.id
        ORDER BY p.updatedAt DESC
        """
    )
    fun observePlaylistsByType(mediaType: String): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY sortOrder ASC, addedAt ASC")
    fun observeItems(playlistId: Long): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlists ORDER BY id ASC")
    suspend fun getAllPlaylistsOnce(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId ASC, sortOrder ASC")
    suspend fun getAllItemsOnce(): List<PlaylistItemEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun maxSortOrder(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: PlaylistItemEntity): Long

    @Query("DELETE FROM playlist_items WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)

    @Query("DELETE FROM playlist_items WHERE mediaKey = :mediaKey")
    suspend fun deleteByMediaKey(mediaKey: String)

    @Query("UPDATE playlist_items SET mediaKey = :newMediaKey, uri = :newUri WHERE mediaKey = :oldMediaKey")
    suspend fun rekeyMediaKey(oldMediaKey: String, newMediaKey: String, newUri: String)

    @Query("UPDATE playlist_items SET sortOrder = :sortOrder WHERE id = :itemId")
    suspend fun updateSortOrder(itemId: Long, sortOrder: Int)

    @Transaction
    suspend fun reorderItems(playlistId: Long, orderedItemIds: List<Long>) {
        orderedItemIds.forEachIndexed { index, itemId -> updateSortOrder(itemId, index) }
        touchPlaylist(playlistId)
    }
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items ORDER BY lockedAt DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items ORDER BY lockedAt DESC")
    suspend fun getAllOnce(): List<VaultItemEntity>

    @Query("SELECT * FROM vault_items WHERE mediaType = :mediaType ORDER BY lockedAt DESC")
    fun observeByType(mediaType: String): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items WHERE vaultGroup = :group ORDER BY originalDisplayName ASC")
    suspend fun getByGroup(group: String): List<VaultItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: VaultItemEntity): Long

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MusicFavoriteDao {
    @Query("SELECT * FROM music_favorites ORDER BY favoritedAt DESC")
    fun observeAll(): Flow<List<MusicFavoriteEntity>>

    @Query("SELECT * FROM music_favorites ORDER BY favoritedAt DESC")
    suspend fun getAllOnce(): List<MusicFavoriteEntity>

    @Query("SELECT mediaKey FROM music_favorites")
    fun observeKeys(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MusicFavoriteEntity)

    @Query("DELETE FROM music_favorites WHERE mediaKey = :mediaKey")
    suspend fun remove(mediaKey: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM recent_searches ORDER BY searchedAt DESC LIMIT 12")
    fun observeRecent(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun delete(query: String)
}

@Dao
interface CustomThumbnailDao {
    @Query("SELECT * FROM custom_thumbnails")
    fun observeAll(): Flow<List<CustomThumbnailEntity>>

    @Query("SELECT * FROM custom_thumbnails WHERE targetKey = :targetKey LIMIT 1")
    suspend fun getByKey(targetKey: String): CustomThumbnailEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomThumbnailEntity)

    @Query("DELETE FROM custom_thumbnails WHERE targetKey = :targetKey")
    suspend fun deleteByKey(targetKey: String)
}

@Dao
interface LongAudioResumeDao {
    @Query("SELECT * FROM long_audio_resume WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): LongAudioResumeEntity?

    @Query("SELECT * FROM long_audio_resume ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<LongAudioResumeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LongAudioResumeEntity)

    @Query("DELETE FROM long_audio_resume WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)
}

@Dao
interface AudioTagOverrideDao {
    @Query("SELECT * FROM audio_tag_overrides")
    fun observeAll(): Flow<List<AudioTagOverrideEntity>>

    @Query("SELECT * FROM audio_tag_overrides")
    suspend fun getAllOnce(): List<AudioTagOverrideEntity>

    @Query("SELECT * FROM audio_tag_overrides WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): AudioTagOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AudioTagOverrideEntity)

    @Query("DELETE FROM audio_tag_overrides WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)
}

@Dao
interface AudioPlayStatDao {
    @Query("SELECT * FROM audio_play_stats")
    fun observeAll(): Flow<List<AudioPlayStatEntity>>

    @Query("SELECT * FROM audio_play_stats")
    suspend fun getAllOnce(): List<AudioPlayStatEntity>

    @Query("SELECT * FROM audio_play_stats WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): AudioPlayStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AudioPlayStatEntity)

    @Transaction
    suspend fun recordPlay(mediaKey: String, playedAt: Long = System.currentTimeMillis()) {
        val prev = getByKey(mediaKey)
        upsert(
            AudioPlayStatEntity(
                mediaKey = mediaKey,
                playCount = (prev?.playCount ?: 0) + 1,
                lastPlayedAt = playedAt,
            )
        )
    }
}
