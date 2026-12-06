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
        Index(value = ["completionStatus"]),
        Index(value = ["checkpointId"], unique = true),
        Index(value = ["localDayKey"])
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
    val playbackSource: String = "LIBRARY",
    val endReason: String = REASON_UNKNOWN,
    val checkpointId: String? = null,
    val localDayKey: String = "",
    val utcOffsetMinutes: Int = 0
) {
    companion object {
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_PARTIAL = "PARTIAL"
        const val STATUS_SKIPPED = "SKIPPED"

        const val REASON_NATURAL_END = "NATURAL_END"
        const val REASON_SKIPPED_NEXT = "SKIPPED_NEXT"
        const val REASON_SKIPPED_PREVIOUS = "SKIPPED_PREVIOUS"
        const val REASON_SEEK_AWAY = "SEEK_AWAY"
        const val REASON_STOPPED = "STOPPED"
        const val REASON_INTERRUPTED = "INTERRUPTED"
        const val REASON_QUEUE_CHANGED = "QUEUE_CHANGED"
        const val REASON_UNKNOWN = "UNKNOWN"
    }
}

@Entity(tableName = "active_session_checkpoint")
data class ActiveSessionCheckpointEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val checkpointId: String,
    val songId: Long?,
    val songTitleSnapshot: String,
    val artistSnapshot: String,
    val albumSnapshot: String,
    val genreSnapshot: String,
    val songDurationMs: Long,
    val sessionWallStartMs: Long,
    val accumulatedPlayMs: Long,
    val lastUpdatedWallMs: Long,
    val playbackSource: String = "LIBRARY",
    val localDayKey: String = "",
    val utcOffsetMinutes: Int = 0
) {
    companion object {
        const val SINGLETON_ID = 1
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
