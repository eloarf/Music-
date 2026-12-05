package com.example.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "genres",
    indices = [
        Index(value = ["normalizedName"], unique = true)
    ]
)
data class GenreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val normalizedName: String,
    val category: String,
    val colorHex: Long = 0xFF6C63FF,
    val isCustom: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "song_genres",
    primaryKeys = ["songId", "genreId"],
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = GenreEntity::class,
            parentColumns = ["id"],
            childColumns = ["genreId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["songId"]),
        Index(value = ["genreId"])
    ]
)
data class SongGenreCrossRef(
    val songId: Long,
    val genreId: Long,
    val addedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "album_default_genres",
    primaryKeys = ["albumKey", "genreId"],
    foreignKeys = [
        ForeignKey(
            entity = GenreEntity::class,
            parentColumns = ["id"],
            childColumns = ["genreId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["albumKey"]),
        Index(value = ["genreId"])
    ]
)
data class AlbumDefaultGenreEntity(
    val albumKey: String,
    val genreId: Long
)
