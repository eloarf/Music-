package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.database.dao.ListeningDao
import com.example.data.database.dao.PlaylistDao
import com.example.data.database.dao.SongDao
import com.example.data.database.dao.TagDao
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongTagEntity
import com.example.data.database.entity.TagEntity

@Database(
    entities = [
        SongEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        TagEntity::class,
        SongTagEntity::class,
        ListeningSessionEntity::class,
        DailyListeningSummaryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun tagDao(): TagDao
    abstract fun listeningDao(): ListeningDao

    companion object {
        private const val DB_NAME = "personal_music.db"

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DB_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
        }
    }
}
