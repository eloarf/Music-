package com.example.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "journal_entries",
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
        Index(value = ["createdAt"]),
        Index(value = ["albumKey"])
    ]
)
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val mood: String? = null,
    val tagsCsv: String = "",
    val rating: Int = 0,
    val songId: Long? = null,
    val songTitleSnapshot: String? = null,
    val artistSnapshot: String? = null,
    val albumSnapshot: String? = null,
    val albumKey: String? = null
)
