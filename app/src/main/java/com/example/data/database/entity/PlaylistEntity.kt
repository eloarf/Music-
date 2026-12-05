package com.example.data.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val playlistType: String = TYPE_MANUAL,
    val smartTagQuery: String? = null,
    val smartMatchAll: Boolean = false,
    val artworkUri: String? = null,
    val sortPreference: String = SORT_CUSTOM,
    val smartRulesJson: String? = null
) {
    companion object {
        const val TYPE_MANUAL = "MANUAL"
        const val TYPE_SMART_TAG = "SMART_TAG"
        const val TYPE_SMART_RULES = "SMART_RULES"

        const val SORT_CUSTOM = "CUSTOM_ORDER"
        const val SORT_TITLE_ASC = "TITLE_ASC"
        const val SORT_ARTIST_ASC = "ARTIST_ASC"
        const val SORT_RECENTLY_ADDED = "RECENTLY_ADDED"
        const val SORT_DURATION_DESC = "DURATION_DESC"
    }
}
