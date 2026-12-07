package com.example.analytics

import com.example.data.database.entity.ListeningSessionEntity

data class LegacyHistoryRepairPreview(
    val splitChainsFound: Int,
    val sessionsToDeleteCount: Int,
    val affectedPlaysCount: Int,
    val totalSessionsBefore: Int,
    val totalSessionsAfter: Int
)

data class LegacyHistoryRepairPlan(
    val preview: LegacyHistoryRepairPreview,
    val updatedHeads: List<ListeningSessionEntity>,
    val deleteIds: List<Long>
)

data class LegacyHistoryRepairResult(
    val chainsMerged: Int,
    val sessionsDeleted: Int,
    val totalSessionsBefore: Int,
    val totalSessionsAfter: Int,
    val backupFilePath: String?
)

/**
 * Pure deterministic engine that detects and merges historical playback sessions
 * that were erroneously split by the legacy `SEEK_AWAY` scrub behavior.
 *
 * Adjacent chronological rows `(prev, next)` are chained together ONLY when all of:
 * 1. `prev.songId != null && prev.songId == next.songId`
 * 2. `prev.endReason == ListeningSessionEntity.REASON_SEEK_AWAY`
 * 3. `next.isReplayed == true`
 * 4. `next.sessionStart - prev.sessionEnd <= MAX_SPLIT_GAP_MS` (and non-overlapping within clock tolerance)
 */
object LegacyHistoryRepairEngine {

    const val MAX_SPLIT_GAP_MS = 2_000L
    private const val MIN_CLOCK_SKEW_MS = -500L

    fun canMergeAdjacent(
        previous: ListeningSessionEntity,
        next: ListeningSessionEntity
    ): Boolean {
        val songId = previous.songId ?: return false
        if (next.songId != songId) return false
        if (previous.endReason != ListeningSessionEntity.REASON_SEEK_AWAY) return false
        if (!next.isReplayed) return false
        val gapMs = next.sessionStart - previous.sessionEnd
        return gapMs in MIN_CLOCK_SKEW_MS..MAX_SPLIT_GAP_MS
    }

    fun planRepair(
        sessions: List<ListeningSessionEntity>,
        songDurationsById: Map<Long, Long> = emptyMap(),
        qualifiedPlayMinSeconds: Int = 30
    ): LegacyHistoryRepairPlan {
        if (sessions.isEmpty()) {
            return LegacyHistoryRepairPlan(
                preview = LegacyHistoryRepairPreview(
                    splitChainsFound = 0,
                    sessionsToDeleteCount = 0,
                    affectedPlaysCount = 0,
                    totalSessionsBefore = 0,
                    totalSessionsAfter = 0
                ),
                updatedHeads = emptyList(),
                deleteIds = emptyList()
            )
        }

        val sorted = sessions.sortedWith(
            compareBy<ListeningSessionEntity> { it.sessionStart }
                .thenBy { it.sessionEnd }
                .thenBy { it.id }
        )

        val chains = mutableListOf<List<ListeningSessionEntity>>()
        var currentChain = mutableListOf(sorted.first())

        for (i in 1 until sorted.size) {
            val candidate = sorted[i]
            val prev = currentChain.last()
            if (canMergeAdjacent(prev, candidate)) {
                currentChain.add(candidate)
            } else {
                chains.add(currentChain)
                currentChain = mutableListOf(candidate)
            }
        }
        chains.add(currentChain)

        val mergeChains = chains.filter { it.size >= 2 }
        val updatedHeads = mutableListOf<ListeningSessionEntity>()
        val deleteIds = mutableListOf<Long>()
        val minQualifiedMs = qualifiedPlayMinSeconds.coerceAtLeast(5) * 1000L

        mergeChains.forEach { chain ->
            val first = chain.first()
            val last = chain.last()
            val songDurationMs = chain.lastOrNull { it.durationAtPlaybackMs > 0L }?.durationAtPlaybackMs
                ?: first.songId?.let { songDurationsById[it] }
                ?: 0L

            val mergedStart = first.sessionStart
            val mergedEnd = last.sessionEnd.coerceAtLeast(mergedStart)
            val mergedListenedMs = chain.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
            val mergedSeekCount = chain.sumOf { it.seekCount.coerceAtLeast(0) }
            val mergedSeekDistMs = chain.sumOf { it.totalSeekDistanceMs.coerceAtLeast(0L) }
            val mergedEndReason = last.endReason.ifBlank { ListeningSessionEntity.REASON_UNKNOWN }

            val reachedEnd = mergedEndReason == ListeningSessionEntity.REASON_NATURAL_END
            val mergedStatus = when {
                reachedEnd || (songDurationMs > 0L && mergedListenedMs >= (songDurationMs * 0.80).toLong()) ->
                    ListeningSessionEntity.STATUS_COMPLETED
                mergedListenedMs >= minQualifiedMs ->
                    ListeningSessionEntity.STATUS_PARTIAL
                else ->
                    ListeningSessionEntity.STATUS_SKIPPED
            }
            val mergedQualified = mergedStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                mergedStatus == ListeningSessionEntity.STATUS_PARTIAL

            val utcOffset = AnalyticsTimeUtils.effectiveUtcOffsetMinutes(first)
            val dayKey = AnalyticsTimeUtils.resolvedLocalDayKey(first)
            val localHour = AnalyticsTimeUtils.localHourFor(mergedStart, utcOffset)
            val weekday = AnalyticsTimeUtils.weekdayMon0For(mergedStart, utcOffset)

            val mergedHead = first.copy(
                sessionStart = mergedStart,
                sessionEnd = mergedEnd,
                actualListenedMs = mergedListenedMs,
                completionStatus = mergedStatus,
                endReason = mergedEndReason,
                localDayKey = dayKey,
                utcOffsetMinutes = utcOffset,
                isQualifiedPlay = mergedQualified,
                durationAtPlaybackMs = songDurationMs,
                localStartHour = localHour,
                weekdayMon0 = weekday,
                seekCount = mergedSeekCount,
                totalSeekDistanceMs = mergedSeekDistMs,
                wasInterrupted = last.wasInterrupted || mergedEndReason == ListeningSessionEntity.REASON_INTERRUPTED,
                isBackgroundPlayback = chain.any { it.isBackgroundPlayback },
                isReplayed = first.isReplayed
            )
            updatedHeads.add(mergedHead)
            chain.drop(1).forEach { duplicate ->
                deleteIds.add(duplicate.id)
            }
        }

        val totalBefore = sessions.size
        val totalAfter = totalBefore - deleteIds.size
        return LegacyHistoryRepairPlan(
            preview = LegacyHistoryRepairPreview(
                splitChainsFound = mergeChains.size,
                sessionsToDeleteCount = deleteIds.size,
                affectedPlaysCount = mergeChains.size,
                totalSessionsBefore = totalBefore,
                totalSessionsAfter = totalAfter
            ),
            updatedHeads = updatedHeads,
            deleteIds = deleteIds
        )
    }
}
