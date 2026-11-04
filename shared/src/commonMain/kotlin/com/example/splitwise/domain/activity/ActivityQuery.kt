package com.example.splitwise.domain.activity

import java.util.Calendar
import java.util.TimeZone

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
fun localDayRange(utcStartMillis: Long, utcEndMillis: Long, zone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
    fun localMidnight(utcMillis: Long, plusDays: Int): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
        return Calendar.getInstance(zone).apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
            add(Calendar.DAY_OF_MONTH, plusDays)
        }.timeInMillis
    }
    return localMidnight(utcStartMillis, 0) to localMidnight(maxOf(utcStartMillis, utcEndMillis), 1)
}

/** Events of one local calendar day; [daysAgo] is 0 for today, 1 for yesterday (the UI words these). */
data class DayGroup(val dayStartMillis: Long, val daysAgo: Int, val events: List<ActivityEvent>)

/** Groups already-sorted [events] by local day in [zone], relative to [now]. */
fun groupByDay(events: List<ActivityEvent>, now: Long, zone: TimeZone = TimeZone.getDefault()): List<DayGroup> {
    fun dayStart(t: Long) = Calendar.getInstance(zone).apply {
        timeInMillis = t
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val today = dayStart(now)
    return events.groupBy { dayStart(it.timestamp) }.map { (start, list) ->
        // Rounded so a 23/25 hour DST day still counts as one day.
        DayGroup(start, Math.round((today - start) / 86_400_000.0).toInt(), list)
    }.sortedByDescending { it.dayStartMillis }
}

const val ACTIVITY_PAGE_SIZE = 50

/**
 * The first [pages] pages of a list. ponytail: windows the in-memory list; real backend cursor queries
 * (orderBy timestamp desc + startAfter(last) + limit(50) per source, merged) are the upgrade path once
 * a user's history outgrows what the listeners hold.
 */
fun <T> List<T>.pageWindow(pages: Int, pageSize: Int = ACTIVITY_PAGE_SIZE): List<T> = take(pages.coerceAtLeast(1) * pageSize)
