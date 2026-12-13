package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM offline_tracks ORDER BY updatedAtMillis DESC")
    fun observeAllLocalTracks(): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: String): OfflineTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: OfflineTrackEntity)

    @Query("UPDATE offline_tracks SET isOfflineSaved = :saved WHERE id = :trackId")
    suspend fun setOfflineSaved(trackId: String, saved: Boolean)

    @Query("UPDATE offline_tracks SET publishedCatalogId = :catalogId WHERE id = :trackId")
    suspend fun setPublishedCatalogId(trackId: String, catalogId: String)

    @Query("DELETE FROM offline_tracks WHERE id = :trackId")
    suspend fun deleteTrack(trackId: String)

    // Popular & Social Catalog
    @Query("SELECT * FROM catalog_tracks ORDER BY likesCount DESC, createdAtMillis DESC")
    fun observeCatalogTracks(): Flow<List<CatalogTrackEntity>>

    @Query("SELECT COUNT(*) FROM catalog_tracks")
    suspend fun countCatalogTracks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogTracks(tracks: List<CatalogTrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogTrack(track: CatalogTrackEntity)

    @Query("UPDATE catalog_tracks SET isLikedByMe = :liked, likesCount = :likesCount WHERE id = :trackId")
    suspend fun updateCatalogLike(trackId: String, liked: Boolean, likesCount: Long)

    @Query("UPDATE catalog_tracks SET playsCount = playsCount + 1 WHERE id = :trackId")
    suspend fun incrementCatalogPlayCount(trackId: String)

    // Comments
    @Query("SELECT * FROM track_comments WHERE trackId = :trackId ORDER BY createdAtMillis DESC")
    fun observeCommentsForTrack(trackId: String): Flow<List<TrackCommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(comment: TrackCommentEntity)

    @Query("DELETE FROM track_comments WHERE id = :commentId")
    suspend fun deleteComment(commentId: String)
}
