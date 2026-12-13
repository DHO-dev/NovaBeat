package com.example.data.local

import com.example.audio.CatalogPresets
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class LocalMusicRepository(private val trackDao: TrackDao) {
    val allLocalTracks: Flow<List<OfflineTrackEntity>> = trackDao.observeAllLocalTracks()
    val catalogTracks: Flow<List<CatalogTrackEntity>> = trackDao.observeCatalogTracks()

    suspend fun getLocalTrack(trackId: String): OfflineTrackEntity? = trackDao.getTrackById(trackId)

    suspend fun saveLocalTrack(track: OfflineTrackEntity) {
        trackDao.upsertTrack(track)
    }

    suspend fun setOfflineSaved(trackId: String, saved: Boolean) {
        trackDao.setOfflineSaved(trackId, saved)
    }

    suspend fun deleteLocalTrack(trackId: String) {
        trackDao.deleteTrack(trackId)
    }

    suspend fun ensurePopularCatalogSeeded() {
        if (trackDao.countCatalogTracks() == 0) {
            val starterEntities = CatalogPresets.popularTracks.mapIndexed { idx, starter ->
                CatalogTrackEntity(
                    id = starter.id,
                    title = starter.title,
                    artistName = starter.artistName,
                    genre = starter.genre,
                    mood = starter.mood,
                    coverStyle = starter.coverStyle,
                    bpm = starter.blueprint.bpm,
                    musicalKey = starter.blueprint.musicalKey,
                    durationSeconds = starter.blueprint.estimatedDurationSeconds(),
                    lyrics = starter.lyrics,
                    compositionJson = starter.blueprint.toJson(),
                    likesCount = starter.likesCount.toLong(),
                    playsCount = starter.playsCount.toLong(),
                    isLikedByMe = false,
                    isUserPublished = false,
                    createdAtMillis = System.currentTimeMillis() - idx * 60_000L
                )
            }
            trackDao.upsertCatalogTracks(starterEntities)

            // Seed realistic starter social comments
            trackDao.insertComment(
                TrackCommentEntity(
                    id = "seed_c_1",
                    trackId = "catalog_nuit_cristal",
                    authorName = "Sora Synth",
                    text = "La ligne de basse analogique est incroyable au casque !",
                    createdAtMillis = System.currentTimeMillis() - 180_000L
                )
            )
            trackDao.insertComment(
                TrackCommentEntity(
                    id = "seed_c_2",
                    trackId = "catalog_soleil_abidjan",
                    authorName = "Maya Groove",
                    text = "Super ambiance solaire, j'ai remixé le beat à 114 BPM !",
                    createdAtMillis = System.currentTimeMillis() - 120_000L
                )
            )
        }
    }

    suspend fun publishTrackToCatalog(track: OfflineTrackEntity, authorName: String): String {
        val catalogId = track.publishedCatalogId ?: "pub_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val catalogEntity = CatalogTrackEntity(
            id = catalogId,
            title = track.title,
            artistName = authorName.ifBlank { track.artistName },
            genre = track.genre,
            mood = track.mood,
            coverStyle = track.coverStyle,
            bpm = track.bpm,
            musicalKey = track.musicalKey,
            durationSeconds = track.durationSeconds,
            lyrics = track.lyrics,
            compositionJson = track.compositionJson,
            likesCount = 1L,
            playsCount = 1L,
            isLikedByMe = true,
            isUserPublished = true,
            createdAtMillis = System.currentTimeMillis()
        )
        trackDao.upsertCatalogTrack(catalogEntity)
        trackDao.setPublishedCatalogId(track.id, catalogId)
        return catalogId
    }

    suspend fun toggleCatalogLike(track: CatalogTrackEntity): Boolean {
        val nextLiked = !track.isLikedByMe
        val nextCount = if (nextLiked) track.likesCount + 1L else (track.likesCount - 1L).coerceAtLeast(0L)
        trackDao.updateCatalogLike(track.id, nextLiked, nextCount)
        return nextLiked
    }

    suspend fun incrementPlayCount(trackId: String) {
        trackDao.incrementCatalogPlayCount(trackId)
    }

    fun observeComments(trackId: String): Flow<List<TrackCommentEntity>> =
        trackDao.observeCommentsForTrack(trackId)

    suspend fun addComment(trackId: String, authorName: String, text: String) {
        val cleanText = text.trim().take(300)
        if (cleanText.isEmpty()) return
        trackDao.insertComment(
            TrackCommentEntity(
                id = "c_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                trackId = trackId,
                authorName = authorName.ifBlank { "Créateur NovaBeat" },
                text = cleanText,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteComment(commentId: String) {
        trackDao.deleteComment(commentId)
    }
}
