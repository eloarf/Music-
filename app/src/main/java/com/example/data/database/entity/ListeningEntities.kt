package com.example.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "listening_sessions",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["songId"]),
        Index(value = ["sessionStart"]),
        Index(value = ["completionStatus"])
    ]
)
data class ListeningSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val songId: Long?,
    val songTitleSnapshot: String,
    val artistSnapshot: String,
    val albumSnapshot: String,
    val genreSnapshot: String,
    val sessionStart: Long,
    val sessionEnd: Long,
    val actualListenedMs: Long,
    val completionStatus: String,
    val playbackSource: String = "LIBRARY"
) {
    companion object {
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_PARTIAL = "PARTIAL"
        const val STATUS_SKIPPED = "SKIPPED"
    }
}

@Serializable
@Entity(tableName = "daily_listening_summaries")
data class DailyListeningSummaryEntity(
    @PrimaryKey val date: String,
    val totalListenedMs: Long,
    val qualifiedPlayCount: Int,
    val uniqueSongsCount: Int,
    val uniqueArtistsCount: Int,
    val updatedAt: Long = System.currentTimeMillis()
)
