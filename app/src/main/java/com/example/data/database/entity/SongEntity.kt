package com.example.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["audioUri"], unique = true),
        Index(value = ["artist"]),
        Index(value = ["album"]),
        Index(value = ["isAvailable"])
    ]
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val audioUri: String,
    val fileName: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val trackNumber: Int,
    val durationMs: Long,
    val year: Int,
    val artworkPath: String? = null,
    val fileSizeBytes: Long,
    val dateAdded: Long,
    val lastModified: Long,
    val audioFormat: String,
    val contentHash: String? = null,
    val isAvailable: Boolean = true,
    val sourceType: String = "MEDIASTORE",
    val genresEditedByUser: Boolean = false,
    val metadataEditedByUser: Boolean = false,
    @ColumnInfo(defaultValue = "0") val rating: Int = 0,
    @ColumnInfo(defaultValue = "0") val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "''") val folderPath: String = "",
    @ColumnInfo(defaultValue = "0") val artistsEditedByUser: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isArtistCreditAmbiguous: Boolean = false
)
