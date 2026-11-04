package com.example.splitwise.domain.activity

import kotlin.math.roundToLong

/**
 * What the Activity screen narrows the timeline to. Empty/null = no restriction.
 * [fromMillis] inclusive and [toMillis] exclusive are local-time instants (see [localDayRange]).
 */
data class ActivityFilter(
    val types: Set<ActivityType> = emptySet(),
    val groupId: String? = null,
    val personId: String? = null,
    val currency: String? = null,
    val fromMillis: Long? = null,
    val toMillis: Long? = null,
) {
    val isActive get() = this != ActivityFilter()

    fun matches(e: ActivityEvent): Boolean =
        (types.isEmpty() || e.type in types) &&
            (groupId == null || e.info.groupId == groupId) &&
            (personId == null || personId in e.info.participantIds) &&
            (currency == null || e.currency == currency) &&
            (fromMillis == null || e.timestamp >= fromMillis) &&
            (toMillis == null || e.timestamp < toMillis)
}

/** Case-insensitive "contains" over authorized metadata only: title, notes, group and people names. */
fun ActivityEvent.matchesQuery(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return (listOf(info.title, info.notes, info.groupName, info.actorName) + info.peopleNames)
        .any { it?.contains(q, ignoreCase = true) == true }
}

fun List<ActivityEvent>.filtered(filter: ActivityFilter, query: String): List<ActivityEvent> =
    filter { filter.matches(it) && it.matchesQuery(query) }

/**
 * The Material date-range picker answers in UTC midnights; turns them into the local-time span
 * covering those calendar days: start of the first day (inclusive) to start of the day after the last (exclusive).
 */
fun localDayRange(utcStartMillis: Long, utcEndMillis: Long, zone: PlatformTimeZone = systemTimeZone()): Pair<Long, Long> =
    localMidnight(utcStartMillis, 0, zone) to localMidnight(maxOf(utcStartMillis, utcEndMillis), 1, zone)

/** Events of one local calendar day; [daysAgo] is 0 for today, 1 for yesterday (the UI words these). */
data class DayGroup(val dayStartMillis: Long, val daysAgo: Int, val events: List<ActivityEvent>)

/** Groups already-sorted [events] by local day in [zone], relative to [now]. */
fun groupByDay(events: List<ActivityEvent>, now: Long, zone: PlatformTimeZone = systemTimeZone()): List<DayGroup> {
    val today = localDayStart(now, zone)
    return events.groupBy { localDayStart(it.timestamp, zone) }.map { (start, list) ->
        // Rounded so a 23/25 hour DST day still counts as one day.
        DayGroup(start, ((today - start) / 86_400_000.0).roundToLong().toInt(), list)
    }.sortedByDescending { it.dayStartMillis }
}

const val ACTIVITY_PAGE_SIZE = 50

/**
 * The first [pages] pages of a list. ponytail: windows the in-memory list; real backend cursor queries
 * (orderBy timestamp desc + startAfter(last) + limit(50) per source, merged) are the upgrade path once
 * a user's history outgrows what the listeners hold.
 */
fun <T> List<T>.pageWindow(pages: Int, pageSize: Int = ACTIVITY_PAGE_SIZE): List<T> = take(pages.coerceAtLeast(1) * pageSize)

/** java.util.TimeZone on Android; on iOS a holder of a kotlinx.datetime.TimeZone. Abstract because java.util.TimeZone is. */
expect abstract class PlatformTimeZone

/** The device's time zone. */
internal expect fun systemTimeZone(): PlatformTimeZone

/** Start of the calendar day [utcMillis] falls on in UTC, plus [plusDays], as a local midnight in [zone]. */
internal expect fun localMidnight(utcMillis: Long, plusDays: Int, zone: PlatformTimeZone): Long

/** Start of the local day in [zone] that [t] falls on. */
internal expect fun localDayStart(t: Long, zone: PlatformTimeZone): Long
