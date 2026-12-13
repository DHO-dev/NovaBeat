package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "offline_tracks")
data class OfflineTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artistName: String,
    val genre: String,
    val mood: String,
    val coverStyle: String,
    val bpm: Int,
    val musicalKey: String,
    val durationSeconds: Int,
    val lyrics: String,
    val prompt: String,
    val compositionJson: String,
    val wavFilePath: String,
    val waveformCsv: String,
    val isOfflineSaved: Boolean,
    val isAiCreated: Boolean,
    val isFavorite: Boolean,
    val publishedCatalogId: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "catalog_tracks")
data class CatalogTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artistName: String,
    val genre: String,
    val mood: String,
    val coverStyle: String,
    val bpm: Int,
    val musicalKey: String,
    val durationSeconds: Int,
    val lyrics: String,
    val compositionJson: String,
    val likesCount: Long,
    val playsCount: Long,
    val isLikedByMe: Boolean,
    val isUserPublished: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "track_comments")
data class TrackCommentEntity(
    @PrimaryKey val id: String,
    val trackId: String,
    val authorName: String,
    val text: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)
