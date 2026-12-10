package com.example.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "artists",
    indices = [
        Index(value = ["normalizedKey"], unique = true),
        Index(value = ["name"])
    ]
)
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val normalizedKey: String,
    @ColumnInfo(defaultValue = "0") val isUnresolved: Boolean = false,
    @ColumnInfo(defaultValue = "''") val notes: String = "",
    @ColumnInfo(defaultValue = "0") val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "song_artists",
    primaryKeys = ["songId", "artistId"],
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ArtistEntity::class,
            parentColumns = ["id"],
            childColumns = ["artistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["songId", "position"]),
        Index(value = ["artistId"])
    ]
)
data class SongArtistCrossRef(
    val songId: Long,
    val artistId: Long,
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
    @ColumnInfo(defaultValue = "1") val isPrimary: Boolean = true,
    @ColumnInfo(defaultValue = "'PRIMARY'") val role: String = "PRIMARY"
)

@Serializable
@Entity(
    tableName = "artist_aliases",
    foreignKeys = [
        ForeignKey(
            entity = ArtistEntity::class,
            parentColumns = ["id"],
            childColumns = ["artistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["artistId"]),
        Index(value = ["normalizedAlias"], unique = true)
    ]
)
data class ArtistAliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val artistId: Long,
    val aliasName: String,
    val normalizedAlias: String,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "artist_exceptions",
    indices = [Index(value = ["normalizedCredit"], unique = true)]
)
data class ArtistExceptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rawCredit: String,
    val normalizedCredit: String,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = System.currentTimeMillis()
)
