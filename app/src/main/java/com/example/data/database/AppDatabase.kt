package com.example.data.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.analytics.AnalyticsTimeUtils
import java.util.TimeZone
import com.example.artists.ArtistCreditParser
import com.example.data.database.dao.ArtistDao
import com.example.data.database.dao.GenreDao
import com.example.data.database.dao.JournalDao
import com.example.data.database.dao.ListeningDao
import com.example.data.database.dao.LyricsDao
import com.example.data.database.dao.PlaylistDao
import com.example.data.database.dao.SavedQueueDao
import com.example.data.database.dao.SongDao
import com.example.data.database.dao.TagDao
import com.example.data.database.entity.ActiveSessionCheckpointEntity
import com.example.data.database.entity.AlbumDefaultGenreEntity
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ArtistExceptionEntity
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SavedQueueEntity
import com.example.data.database.entity.SongArtistCrossRef
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.database.entity.SongLyricsEntity
import com.example.data.database.entity.SongTagEntity
import com.example.data.database.entity.TagEntity
import com.example.genres.GenreCatalogue
import com.example.genres.GenreCategory
import com.example.genres.GenreNormalizer

@Database(
    entities = [
        SongEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        TagEntity::class,
        SongTagEntity::class,
        GenreEntity::class,
        SongGenreCrossRef::class,
        AlbumDefaultGenreEntity::class,
        ArtistEntity::class,
        SongArtistCrossRef::class,
        ArtistAliasEntity::class,
        ArtistExceptionEntity::class,
        ListeningSessionEntity::class,
        ActiveSessionCheckpointEntity::class,
        DailyListeningSummaryEntity::class,
        PlaybackBehaviorEventEntity::class,
        SongLyricsEntity::class,
        JournalEntryEntity::class,
        SavedQueueEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun tagDao(): TagDao
    abstract fun genreDao(): GenreDao
    abstract fun artistDao(): ArtistDao
    abstract fun listeningDao(): ListeningDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun journalDao(): JournalDao
    abstract fun savedQueueDao(): SavedQueueDao

    companion object {
        private const val DB_NAME = "personal_music.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()

                // 1. Create genres, song_genres, and album_default_genres tables
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `genres` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `normalizedName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_genres_normalizedName` ON `genres` (`normalizedName`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `song_genres` (
                        `songId` INTEGER NOT NULL,
                        `genreId` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`songId`, `genreId`),
                        FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`genreId`) REFERENCES `genres`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_genres_songId` ON `song_genres` (`songId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_genres_genreId` ON `song_genres` (`genreId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `album_default_genres` (
                        `albumKey` TEXT NOT NULL,
                        `genreId` INTEGER NOT NULL,
                        PRIMARY KEY(`albumKey`, `genreId`),
                        FOREIGN KEY(`genreId`) REFERENCES `genres`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_album_default_genres_albumKey` ON `album_default_genres` (`albumKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_album_default_genres_genreId` ON `album_default_genres` (`genreId`)")

                // 2. Read existing song genre values from v1 songs table before column removal
                val pendingAssignments = mutableListOf<Pair<Long, String>>()
                db.query("SELECT id, genre FROM songs").use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val genreIdx = cursor.getColumnIndex("genre")
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || genreIdx < 0) continue
                        val songId = cursor.getLong(idIdx)
                        val rawGenre = cursor.getString(genreIdx)
                        val parsed = GenreNormalizer.parseEmbeddedGenres(rawGenre)
                        parsed.forEach { genreName ->
                            pendingAssignments.add(songId to genreName)
                        }
                    }
                }

                // 3. Upsert normalized genres into genres table
                val genreIdByNormalized = mutableMapOf<String, Long>()
                pendingAssignments.forEach { (_, displayName) ->
                    val normalized = GenreNormalizer.normalizeKey(displayName)
                    if (normalized !in genreIdByNormalized) {
                        val spec = GenreCatalogue.findByNormalized(normalized)
                        val values = ContentValues().apply {
                            put("name", spec?.name ?: displayName)
                            put("normalizedName", normalized)
                            put("category", (spec?.primaryCategory ?: GenreCategory.CUSTOM).name)
                            put("colorHex", spec?.colorHex ?: GenreCatalogue.defaultColorFor(displayName))
                            put("isCustom", if (spec == null) 1 else 0)
                            put("createdAt", now)
                        }
                        val insertedId = db.insert("genres", SQLiteDatabase.CONFLICT_IGNORE, values)
                        val resolvedId = if (insertedId > 0L) {
                            insertedId
                        } else {
                            db.query(
                                "SELECT id FROM genres WHERE normalizedName = ? LIMIT 1",
                                arrayOf(normalized)
                            ).use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
                        }
                        if (resolvedId > 0L) {
                            genreIdByNormalized[normalized] = resolvedId
                        }
                    }
                }

                // 4. Snapshot FK-dependent tables into temp tables so DROP TABLE songs never cascades away data
                db.execSQL("CREATE TEMP TABLE `_tmp_playlist_songs` AS SELECT * FROM `playlist_songs`")
                db.execSQL("CREATE TEMP TABLE `_tmp_song_tags` AS SELECT * FROM `song_tags`")
                db.execSQL("CREATE TEMP TABLE `_tmp_session_song_links` AS SELECT `id`, `songId` FROM `listening_sessions` WHERE `songId` IS NOT NULL")

                // 5. Recreate songs table without `genre` column and with edit preservation flags
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `songs_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `audioUri` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `albumArtist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `trackNumber` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `year` INTEGER NOT NULL,
                        `artworkPath` TEXT,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `dateAdded` INTEGER NOT NULL,
                        `lastModified` INTEGER NOT NULL,
                        `audioFormat` TEXT NOT NULL,
                        `contentHash` TEXT,
                        `isAvailable` INTEGER NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `genresEditedByUser` INTEGER NOT NULL,
                        `metadataEditedByUser` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `songs_new` (
                        `id`, `audioUri`, `fileName`, `title`, `artist`, `albumArtist`, `album`,
                        `trackNumber`, `durationMs`, `year`, `artworkPath`, `fileSizeBytes`,
                        `dateAdded`, `lastModified`, `audioFormat`, `contentHash`,
                        `isAvailable`, `sourceType`, `genresEditedByUser`, `metadataEditedByUser`
                    )
                    SELECT
                        `id`, `audioUri`, `fileName`, `title`, `artist`, `albumArtist`, `album`,
                        `trackNumber`, `durationMs`, `year`, `artworkPath`, `fileSizeBytes`,
                        `dateAdded`, `lastModified`, `audioFormat`, `contentHash`,
                        `isAvailable`, `sourceType`, 0, 0
                    FROM `songs`
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE `songs`")
                db.execSQL("ALTER TABLE `songs_new` RENAME TO `songs`")

                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_songs_audioUri` ON `songs` (`audioUri`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_artist` ON `songs` (`artist`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album` ON `songs` (`album`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_isAvailable` ON `songs` (`isAvailable`)")

                // 6. Restore FK-dependent rows cleanly
                db.execSQL("INSERT OR IGNORE INTO `playlist_songs` SELECT * FROM `_tmp_playlist_songs`")
                db.execSQL("INSERT OR IGNORE INTO `song_tags` SELECT * FROM `_tmp_song_tags`")
                db.execSQL(
                    """
                    UPDATE `listening_sessions`
                    SET `songId` = (
                        SELECT `_tmp_session_song_links`.`songId`
                        FROM `_tmp_session_song_links`
                        WHERE `_tmp_session_song_links`.`id` = `listening_sessions`.`id`
                    )
                    WHERE `id` IN (SELECT `id` FROM `_tmp_session_song_links`)
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS `_tmp_playlist_songs`")
                db.execSQL("DROP TABLE IF EXISTS `_tmp_song_tags`")
                db.execSQL("DROP TABLE IF EXISTS `_tmp_session_song_links`")

                // 7. Insert song_genres cross-references for valid non-placeholder v1 genres
                pendingAssignments.forEach { (songId, displayName) ->
                    val normalized = GenreNormalizer.normalizeKey(displayName)
                    val genreId = genreIdByNormalized[normalized] ?: return@forEach
                    val values = ContentValues().apply {
                        put("songId", songId)
                        put("genreId", genreId)
                        put("addedAt", now)
                    }
                    db.insert("song_genres", SQLiteDatabase.CONFLICT_IGNORE, values)
                }
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `rating` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `playlists` ADD COLUMN `smartRulesJson` TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `song_lyrics` (
                        `songId` INTEGER NOT NULL,
                        `associatedFileUri` TEXT,
                        `associatedFileName` TEXT,
                        `lyricsText` TEXT,
                        `isSynchronized` INTEGER NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `offsetMs` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`songId`),
                        FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `journal_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `mood` TEXT,
                        `tagsCsv` TEXT NOT NULL,
                        `rating` INTEGER NOT NULL,
                        `songId` INTEGER,
                        `songTitleSnapshot` TEXT,
                        `artistSnapshot` TEXT,
                        `albumSnapshot` TEXT,
                        `albumKey` TEXT,
                        FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_songId` ON `journal_entries` (`songId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_createdAt` ON `journal_entries` (`createdAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_albumKey` ON `journal_entries` (`albumKey`)")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `endReason` TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `checkpointId` TEXT")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_listening_sessions_checkpointId` ON `listening_sessions` (`checkpointId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `active_session_checkpoint` (
                        `id` INTEGER NOT NULL,
                        `checkpointId` TEXT NOT NULL,
                        `songId` INTEGER,
                        `songTitleSnapshot` TEXT NOT NULL,
                        `artistSnapshot` TEXT NOT NULL,
                        `albumSnapshot` TEXT NOT NULL,
                        `genreSnapshot` TEXT NOT NULL,
                        `songDurationMs` INTEGER NOT NULL,
                        `sessionWallStartMs` INTEGER NOT NULL,
                        `accumulatedPlayMs` INTEGER NOT NULL,
                        `lastUpdatedWallMs` INTEGER NOT NULL,
                        `playbackSource` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Schema v4 -> v5: Store captured local day key (`yyyy-MM-dd`) and UTC offset minutes on
         * `listening_sessions` and `active_session_checkpoint`.
         *
         * Backfill note: Pre-v5 rows only persisted epoch millis, so historical rows are backfilled
         * using the device's default TimeZone at migration time (estimate if the user traveled across
         * timezones prior to upgrading).
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `localDayKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `localDayKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_listening_sessions_localDayKey` ON `listening_sessions` (`localDayKey`)"
                )

                val tz = TimeZone.getDefault()

                val sessionUpdates = mutableListOf<Triple<Long, String, Int>>()
                db.query("SELECT `id`, `sessionStart` FROM `listening_sessions`").use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val startIdx = cursor.getColumnIndex("sessionStart")
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || startIdx < 0) continue
                        val id = cursor.getLong(idIdx)
                        val startMs = cursor.getLong(startIdx)
                        val offsetMin = AnalyticsTimeUtils.utcOffsetMinutesFor(startMs, tz)
                        val dayKey = AnalyticsTimeUtils.formatLocalDayKey(startMs, offsetMin)
                        sessionUpdates += Triple(id, dayKey, offsetMin)
                    }
                }
                sessionUpdates.forEach { (id, dayKey, offsetMin) ->
                    db.execSQL(
                        "UPDATE `listening_sessions` SET `localDayKey` = ?, `utcOffsetMinutes` = ? WHERE `id` = ?",
                        arrayOf<Any>(dayKey, offsetMin, id)
                    )
                }

                db.query("SELECT `id`, `sessionWallStartMs` FROM `active_session_checkpoint`").use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val startIdx = cursor.getColumnIndex("sessionWallStartMs")
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || startIdx < 0) continue
                        val id = cursor.getLong(idIdx)
                        val startMs = cursor.getLong(startIdx)
                        val offsetMin = AnalyticsTimeUtils.utcOffsetMinutesFor(startMs, tz)
                        val dayKey = AnalyticsTimeUtils.formatLocalDayKey(startMs, offsetMin)
                        db.execSQL(
                            "UPDATE `active_session_checkpoint` SET `localDayKey` = ?, `utcOffsetMinutes` = ? WHERE `id` = ?",
                            arrayOf<Any>(dayKey, offsetMin, id)
                        )
                    }
                }
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `isQualifiedPlay` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `sourceType` TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `sourcePlaylistId` INTEGER")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `durationAtPlaybackMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `localStartHour` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `weekdayMon0` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `seekCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `totalSeekDistanceMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `wasInterrupted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `isBackgroundPlayback` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `isReplayed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_listening_sessions_sourceType_sourcePlaylistId` ON `listening_sessions` (`sourceType`, `sourcePlaylistId`)"
                )

                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `sourceType` TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `sourcePlaylistId` INTEGER")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `durationAtPlaybackMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `seekCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `totalSeekDistanceMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `isBackgroundPlayback` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `isReplayed` INTEGER NOT NULL DEFAULT 0")

                val tz = TimeZone.getDefault()
                val songDurations = mutableMapOf<Long, Long>()
                db.query("SELECT `id`, `durationMs` FROM `songs`").use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val durIdx = cursor.getColumnIndex("durationMs")
                    while (cursor.moveToNext()) {
                        if (idIdx >= 0 && durIdx >= 0) {
                            songDurations[cursor.getLong(idIdx)] = cursor.getLong(durIdx)
                        }
                    }
                }

                data class BackfillRow(
                    val id: Long,
                    val qualified: Int,
                    val sourceType: String,
                    val durationAtPlaybackMs: Long,
                    val localHour: Int,
                    val weekdayMon0: Int,
                    val wasInterrupted: Int
                )

                val updates = mutableListOf<BackfillRow>()
                db.query(
                    """
                    SELECT `id`, `songId`, `sessionStart`, `completionStatus`, `playbackSource`,
                           `endReason`, `localDayKey`, `utcOffsetMinutes`
                    FROM `listening_sessions`
                    """.trimIndent()
                ).use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val songIdIdx = cursor.getColumnIndex("songId")
                    val startIdx = cursor.getColumnIndex("sessionStart")
                    val statusIdx = cursor.getColumnIndex("completionStatus")
                    val srcIdx = cursor.getColumnIndex("playbackSource")
                    val reasonIdx = cursor.getColumnIndex("endReason")
                    val dayKeyIdx = cursor.getColumnIndex("localDayKey")
                    val offsetIdx = cursor.getColumnIndex("utcOffsetMinutes")
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || startIdx < 0) continue
                        val id = cursor.getLong(idIdx)
                        val songId = if (songIdIdx >= 0 && !cursor.isNull(songIdIdx)) cursor.getLong(songIdIdx) else null
                        val startMs = cursor.getLong(startIdx)
                        val status = if (statusIdx >= 0) cursor.getString(statusIdx).orEmpty() else ""
                        val srcLabel = if (srcIdx >= 0) cursor.getString(srcIdx).orEmpty() else ""
                        val reason = if (reasonIdx >= 0) cursor.getString(reasonIdx).orEmpty() else ""
                        val dayKey = if (dayKeyIdx >= 0) cursor.getString(dayKeyIdx).orEmpty() else ""
                        val storedOffset = if (offsetIdx >= 0) cursor.getInt(offsetIdx) else 0
                        val offset = if (dayKey.isNotBlank() || storedOffset != 0) {
                            storedOffset
                        } else {
                            AnalyticsTimeUtils.utcOffsetMinutesFor(startMs, tz)
                        }

                        updates += BackfillRow(
                            id = id,
                            qualified = if (status == ListeningSessionEntity.STATUS_COMPLETED ||
                                status == ListeningSessionEntity.STATUS_PARTIAL
                            ) 1 else 0,
                            sourceType = ListeningSessionEntity.inferSourceType(srcLabel),
                            durationAtPlaybackMs = songId?.let { songDurations[it] } ?: 0L,
                            localHour = AnalyticsTimeUtils.localHourFor(startMs, offset),
                            weekdayMon0 = AnalyticsTimeUtils.weekdayMon0For(startMs, offset),
                            wasInterrupted = if (reason == ListeningSessionEntity.REASON_INTERRUPTED) 1 else 0
                        )
                    }
                }

                updates.forEach { row ->
                    db.execSQL(
                        """
                        UPDATE `listening_sessions`
                        SET `isQualifiedPlay` = ?,
                            `sourceType` = ?,
                            `durationAtPlaybackMs` = ?,
                            `localStartHour` = ?,
                            `weekdayMon0` = ?,
                            `wasInterrupted` = ?
                        WHERE `id` = ?
                        """.trimIndent(),
                        arrayOf<Any>(
                            row.qualified,
                            row.sourceType,
                            row.durationAtPlaybackMs,
                            row.localHour,
                            row.weekdayMon0,
                            row.wasInterrupted,
                            row.id
                        )
                    )
                }
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `folderPath` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_queues` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `songIdsCsv` TEXT NOT NULL,
                        `currentIndex` INTEGER NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `artistsEditedByUser` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `isArtistCreditAmbiguous` INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
                        `isUnresolved` INTEGER NOT NULL DEFAULT 0,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_artists_normalizedKey` ON `artists` (`normalizedKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_artists_name` ON `artists` (`name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `song_artists` (
                        `songId` INTEGER NOT NULL,
                        `artistId` INTEGER NOT NULL,
                        `position` INTEGER NOT NULL DEFAULT 0,
                        `isPrimary` INTEGER NOT NULL DEFAULT 1,
                        `role` TEXT NOT NULL DEFAULT 'PRIMARY',
                        PRIMARY KEY(`songId`, `artistId`),
                        FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`artistId`) REFERENCES `artists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_artists_songId_position` ON `song_artists` (`songId`, `position`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_artists_artistId` ON `song_artists` (`artistId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artist_aliases` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `artistId` INTEGER NOT NULL,
                        `aliasName` TEXT NOT NULL,
                        `normalizedAlias` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`artistId`) REFERENCES `artists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_artist_aliases_artistId` ON `artist_aliases` (`artistId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_aliases_normalizedAlias` ON `artist_aliases` (`normalizedAlias`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artist_exceptions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `rawCredit` TEXT NOT NULL,
                        `normalizedCredit` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_exceptions_normalizedCredit` ON `artist_exceptions` (`normalizedCredit`)")

                // Non-destructive backfill of individual artist credits for existing songs
                val artistCache = mutableMapOf<String, Long>()
                val songRows = mutableListOf<Pair<Long, String>>()
                db.query("SELECT id, artist FROM songs").use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val artistIdx = cursor.getColumnIndex("artist")
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || artistIdx < 0) continue
                        songRows += cursor.getLong(idIdx) to (cursor.getString(artistIdx) ?: "")
                    }
                }

                songRows.forEach { (songId, rawArtist) ->
                    val parseResult = ArtistCreditParser.parse(rawArtist)
                    if (parseResult.isAmbiguous) {
                        db.execSQL(
                            "UPDATE `songs` SET `isArtistCreditAmbiguous` = 1 WHERE `id` = ?",
                            arrayOf<Any>(songId)
                        )
                    }
                    parseResult.tokens.forEach { token ->
                        val artistId = artistCache.getOrPut(token.normalizedKey) {
                            val cv = ContentValues().apply {
                                put("name", token.name)
                                put("normalizedKey", token.normalizedKey)
                                put("isUnresolved", 0)
                                put("notes", "")
                                put("createdAt", now)
                            }
                            val inserted = db.insert("artists", SQLiteDatabase.CONFLICT_IGNORE, cv)
                            if (inserted > 0L) {
                                inserted
                            } else {
                                db.query(
                                    "SELECT id FROM artists WHERE normalizedKey = ? LIMIT 1",
                                    arrayOf(token.normalizedKey)
                                ).use { c ->
                                    if (c.moveToFirst()) c.getLong(0) else 0L
                                }
                            }
                        }
                        if (artistId > 0L) {
                            val linkCv = ContentValues().apply {
                                put("songId", songId)
                                put("artistId", artistId)
                                put("position", token.position)
                                put("isPrimary", if (token.isPrimary) 1 else 0)
                                put("role", token.role.name)
                            }
                            db.insert("song_artists", SQLiteDatabase.CONFLICT_IGNORE, linkCv)
                        }
                    }
                }
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Non-destructively extend listening_sessions with granular Wrapped Phase 1 columns.
                // Historical rows preserve trackingSchemaVersion = 1 so reports never fabricate
                // pre-v9 shuffle/repeat/speed/screen-off measurements.
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `forwardSeekCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `backwardSeekCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `forwardSeekDistanceMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `backwardSeekDistanceMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `resumeCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `replayCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `maxUninterruptedMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `endPositionMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `shuffleEnabledUsed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `repeatModeUsed` TEXT NOT NULL DEFAULT 'OFF'")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `playbackSpeedUsed` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `screenOffListenedMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `hasScreenOffMeasurement` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `listening_sessions` ADD COLUMN `trackingSchemaVersion` INTEGER NOT NULL DEFAULT 1")

                // Extend active_session_checkpoint for process-death durability of new metrics
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `forwardSeekCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `backwardSeekCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `forwardSeekDistanceMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `backwardSeekDistanceMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `resumeCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `replayCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `maxUninterruptedMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `lastKnownPositionMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `shuffleEnabledUsed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `repeatModeUsed` TEXT NOT NULL DEFAULT 'OFF'")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `playbackSpeedUsed` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `screenOffListenedMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `hasScreenOffMeasurement` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `active_session_checkpoint` ADD COLUMN `trackingSchemaVersion` INTEGER NOT NULL DEFAULT 2")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_behavior_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `songId` INTEGER,
                        `sourceType` TEXT NOT NULL DEFAULT 'OTHER',
                        `detail` TEXT NOT NULL DEFAULT '',
                        `timestampMs` INTEGER NOT NULL,
                        `localDayKey` TEXT NOT NULL DEFAULT '',
                        `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_behavior_events_timestampMs` ON `playback_behavior_events` (`timestampMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_behavior_events_localDayKey` ON `playback_behavior_events` (`localDayKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_behavior_events_eventType` ON `playback_behavior_events` (`eventType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_behavior_events_songId` ON `playback_behavior_events` (`songId`)")
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Non-destructively upgrade 0..5 star ratings to 0..10 point ratings (preserving 0 = unrated)
                db.execSQL(
                    "UPDATE `songs` SET `rating` = CASE WHEN `rating` BETWEEN 1 AND 5 THEN `rating` * 2 WHEN `rating` > 10 THEN 10 WHEN `rating` < 0 THEN 0 ELSE `rating` END"
                )
                db.execSQL(
                    "UPDATE `journal_entries` SET `rating` = CASE WHEN `rating` BETWEEN 1 AND 5 THEN `rating` * 2 WHEN `rating` > 10 THEN 10 WHEN `rating` < 0 THEN 0 ELSE `rating` END"
                )
                // Rescale any saved SMART_RULES minRating created under the 5-star scale
                val playlistUpdates = mutableListOf<Pair<Long, String>>()
                db.query(
                    "SELECT `id`, `smartRulesJson` FROM `playlists` WHERE `playlistType` = 'SMART_RULES' AND `smartRulesJson` IS NOT NULL"
                ).use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val jsonIdx = cursor.getColumnIndex("smartRulesJson")
                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || jsonIdx < 0) continue
                        val id = cursor.getLong(idIdx)
                        val raw = cursor.getString(jsonIdx) ?: continue
                        if (!raw.contains("\"ratingScale\"")) {
                            val decoded = com.example.playlists.SmartPlaylistEngine.decode(raw)
                            if (decoded != null) {
                                val rescaled = com.example.playlists.SmartPlaylistEngine.rescaleLegacyRuleSetIfNeeded(
                                    decoded,
                                    fromFivePointScale = true
                                )
                                playlistUpdates += id to com.example.playlists.SmartPlaylistEngine.encode(rescaled)
                            }
                        }
                    }
                }
                playlistUpdates.forEach { (id, updatedJson) ->
                    db.execSQL(
                        "UPDATE `playlists` SET `smartRulesJson` = ? WHERE `id` = ?",
                        arrayOf<Any>(updatedJson, id)
                    )
                }
            }
        }

        val ALL_MIGRATIONS: Array<Migration> by lazy {
            arrayOf(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10
            )
        }

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DB_NAME
            )
                .addMigrations(*ALL_MIGRATIONS)
                .build()
        }
    }
}
