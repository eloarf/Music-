package com.example.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "song_lyrics",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SongLyricsEntity(
    @PrimaryKey val songId: Long,
    val associatedFileUri: String? = null,
    val associatedFileName: String? = null,
    val lyricsText: String? = null,
    val isSynchronized: Boolean = false,
    val sourceType: String = SOURCE_NONE,
    val offsetMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val SOURCE_USER_FILE = "USER_FILE"
        const val SOURCE_USER_EDITED = "USER_EDITED"
        const val SOURCE_AUTO_EXTERNAL = "AUTO_EXTERNAL_FILE"
        const val SOURCE_EMBEDDED_SYNCED = "EMBEDDED_SYNCED"
        const val SOURCE_EMBEDDED_PLAIN = "EMBEDDED_PLAIN"
        const val SOURCE_NONE = "NONE"
    }
}
