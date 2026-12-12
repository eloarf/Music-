package com.example.data.database.entity

import androidx.room.ColumnInfo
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
        Index(value = ["localDayKey"]),
        Index(value = ["sourceType", "sourcePlaylistId"])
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
    val utcOffsetMinutes: Int = 0,
    val isQualifiedPlay: Boolean = false,
    val sourceType: String = SOURCE_OTHER,
    val sourcePlaylistId: Long? = null,
    val durationAtPlaybackMs: Long = 0L,
    val localStartHour: Int = 0,
    val weekdayMon0: Int = 0,
    val seekCount: Int = 0,
    val totalSeekDistanceMs: Long = 0L,
    val wasInterrupted: Boolean = false,
    val isBackgroundPlayback: Boolean = false,
    val isReplayed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val forwardSeekCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val backwardSeekCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val forwardSeekDistanceMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val backwardSeekDistanceMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val resumeCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val replayCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val maxUninterruptedMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val endPositionMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val shuffleEnabledUsed: Boolean = false,
    @ColumnInfo(defaultValue = "'OFF'") val repeatModeUsed: String = REPEAT_OFF,
    @ColumnInfo(defaultValue = "1.0") val playbackSpeedUsed: Float = 1.0f,
    @ColumnInfo(defaultValue = "0") val screenOffListenedMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val hasScreenOffMeasurement: Boolean = false,
    @ColumnInfo(defaultValue = "1") val trackingSchemaVersion: Int = TRACKING_VERSION_LEGACY
) {
    companion object {
        const val TRACKING_VERSION_LEGACY = 1
        const val TRACKING_VERSION_V9 = 2

        const val REPEAT_OFF = "OFF"
        const val REPEAT_ALL = "ALL"
        const val REPEAT_ONE = "ONE"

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

        const val SOURCE_PLAYLIST = "PLAYLIST"
        const val SOURCE_ALBUM = "ALBUM"
        const val SOURCE_ARTIST = "ARTIST"
        const val SOURCE_SONG = "SONG"
        const val SOURCE_LIBRARY = "LIBRARY"
        const val SOURCE_SEARCH = "SEARCH"
        const val SOURCE_QUEUE = "QUEUE"
        const val SOURCE_FAVORITES = "FAVORITES"
        const val SOURCE_TAG = "TAG"
        const val SOURCE_GENRE = "GENRE"
        const val SOURCE_HOME_SHUFFLE = "HOME_SHUFFLE"
        const val SOURCE_HOME_CONTINUE = "HOME_CONTINUE"
        const val SOURCE_HOME_RECENT = "HOME_RECENT"
        const val SOURCE_HOME_REDISCOVER = "HOME_REDISCOVER"
        const val SOURCE_DISCOVERY = "DISCOVERY"
        const val SOURCE_DUPLICATES = "DUPLICATES"
        const val SOURCE_OTHER = "OTHER"

        fun inferSourceType(sourceLabel: String): String {
            val normalized = sourceLabel.trim().uppercase()
            return when {
                normalized.startsWith("PLAYLIST") -> SOURCE_PLAYLIST
                normalized.startsWith("ALBUM") -> SOURCE_ALBUM
                normalized.startsWith("ARTIST") -> SOURCE_ARTIST
                normalized.startsWith("GENRE") -> SOURCE_GENRE
                normalized.startsWith("TAG") -> SOURCE_TAG
                normalized.startsWith("DISCOVERY") -> SOURCE_DISCOVERY
                normalized == "QUEUE" -> SOURCE_QUEUE
                normalized == "SEARCH" || normalized.startsWith("SEARCH") -> SOURCE_SEARCH
                normalized == "HOME_FAVORITES" || normalized == "FAVORITES" -> SOURCE_FAVORITES
                normalized == "HOME_SHUFFLE" -> SOURCE_HOME_SHUFFLE
                normalized == "HOME_CONTINUE" -> SOURCE_HOME_CONTINUE
                normalized == "HOME_RECENT" || normalized == "HOME_RECENTLY_PLAYED" -> SOURCE_HOME_RECENT
                normalized == "HOME_REDISCOVER" -> SOURCE_HOME_REDISCOVER
                normalized == "DUPLICATES" -> SOURCE_DUPLICATES
                normalized == "LIBRARY" || normalized.startsWith("FORMAT:") -> SOURCE_LIBRARY
                normalized == "STATS_TOP" || normalized == "SONG" -> SOURCE_SONG
                else -> SOURCE_OTHER
            }
        }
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
    val utcOffsetMinutes: Int = 0,
    val sourceType: String = ListeningSessionEntity.SOURCE_OTHER,
    val sourcePlaylistId: Long? = null,
    val durationAtPlaybackMs: Long = 0L,
    val seekCount: Int = 0,
    val totalSeekDistanceMs: Long = 0L,
    val isBackgroundPlayback: Boolean = false,
    val isReplayed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val forwardSeekCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val backwardSeekCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val forwardSeekDistanceMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val backwardSeekDistanceMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val resumeCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val replayCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val maxUninterruptedMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val lastKnownPositionMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val shuffleEnabledUsed: Boolean = false,
    @ColumnInfo(defaultValue = "'OFF'") val repeatModeUsed: String = ListeningSessionEntity.REPEAT_OFF,
    @ColumnInfo(defaultValue = "1.0") val playbackSpeedUsed: Float = 1.0f,
    @ColumnInfo(defaultValue = "0") val screenOffListenedMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val hasScreenOffMeasurement: Boolean = false,
    @ColumnInfo(defaultValue = "2") val trackingSchemaVersion: Int = ListeningSessionEntity.TRACKING_VERSION_V9
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Serializable
@Entity(
    tableName = "playback_behavior_events",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["localDayKey"]),
        Index(value = ["eventType"]),
        Index(value = ["songId"])
    ]
)
data class PlaybackBehaviorEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val eventType: String,
    val songId: Long? = null,
    @ColumnInfo(defaultValue = "'OTHER'") val sourceType: String = ListeningSessionEntity.SOURCE_OTHER,
    @ColumnInfo(defaultValue = "''") val detail: String = "",
    val timestampMs: Long,
    @ColumnInfo(defaultValue = "''") val localDayKey: String = "",
    @ColumnInfo(defaultValue = "0") val utcOffsetMinutes: Int = 0
) {
    companion object {
        const val EVENT_ADD_TO_QUEUE = "ADD_TO_QUEUE"
        const val EVENT_PLAY_NEXT = "PLAY_NEXT"
        const val EVENT_SHUFFLE_TOGGLE = "SHUFFLE_TOGGLE"
        const val EVENT_REPEAT_CYCLE = "REPEAT_CYCLE"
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
