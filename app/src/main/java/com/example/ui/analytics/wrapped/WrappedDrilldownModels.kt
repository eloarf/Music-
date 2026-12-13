package com.example.ui.analytics.wrapped

import com.example.analytics.BiggestListeningDayStat
import com.example.analytics.CalendarHeatmapDay
import com.example.analytics.WrappedAlbumDeepStat
import com.example.analytics.WrappedArtistDeepStat
import com.example.analytics.WrappedComparisonSummary
import com.example.analytics.WrappedDiscoveryReceipt
import com.example.analytics.WrappedGenreDeepStat
import com.example.analytics.WrappedMonthlyStoryStat
import com.example.analytics.WrappedSongDeepStat
import com.example.analytics.WrappedSongSkipDeepStat

enum class WrappedChapter(val shortTitle: String, val fullTitle: String) {
    OPENING("Cover", "Opening Documentary"),
    TOTALS_AND_ENDURANCE("Totals", "Volume, Endurance & Streaks"),
    TOP_SONG_SPOTLIGHT("#1 Song", "Track Obsession Spotlight"),
    TOP_SONGS_RANKING("Top Songs", "Top 25 Songs & Ties"),
    ARTIST_UNIVERSE("Artists", "Artist Universe & Collabs"),
    ALBUM_OBSESSION("Albums", "Album Depth & Runs"),
    GENRES_AND_SHIFTS("Genres", "Genres & Monthly Shifts"),
    MONTHLY_TIMELINE("Months", "Monthly Storytelling & Timeline"),
    SKIPS_AND_LOYALTY("Skips", "Skips vs Unskippables"),
    CLOCK_AND_HEATMAP("Clock", "Clock, Heatmap & Screen-Off"),
    COMPARISONS_AND_DISCOVERY("Shifts", "Comparisons & Comebacks"),
    HABITS_AND_MODES("Habits", "Modes, Seeks & Queue"),
    RECEIPTS_AND_JOURNAL("Receipts", "Receipts & Journal")
}

sealed interface WrappedDrilldownTarget {
    data class Song(val stat: WrappedSongDeepStat) : WrappedDrilldownTarget
    data class Artist(val stat: WrappedArtistDeepStat) : WrappedDrilldownTarget
    data class Album(val stat: WrappedAlbumDeepStat) : WrappedDrilldownTarget
    data class Genre(val stat: WrappedGenreDeepStat) : WrappedDrilldownTarget
    data class MonthStory(val stat: WrappedMonthlyStoryStat) : WrappedDrilldownTarget
    data class CalendarDay(
        val day: CalendarHeatmapDay,
        val biggestDay: BiggestListeningDayStat?
    ) : WrappedDrilldownTarget
    data class Comparison(val summary: WrappedComparisonSummary) : WrappedDrilldownTarget
    data class Receipt(val receipt: WrappedDiscoveryReceipt) : WrappedDrilldownTarget
    data class SkipTrack(val stat: WrappedSongSkipDeepStat) : WrappedDrilldownTarget
}
