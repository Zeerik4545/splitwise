package com.example.splitwise.domain.activity

import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member

data class SearchResults(val groups: List<Group>, val people: List<Member>, val events: List<ActivityEvent>) {
    val isEmpty get() = groups.isEmpty() && people.isEmpty() && events.isEmpty()
}

/**
 * One query over groups (name), people (name, email) and activity (see [matchesQuery]).
 * Only pass what the signed-in user may see. A blank query finds nothing.
 */
fun searchAll(query: String, groups: List<Group>, people: List<Member>, events: List<ActivityEvent>): SearchResults {
    val q = query.trim()
    if (q.isEmpty()) return SearchResults(emptyList(), emptyList(), emptyList())
    return SearchResults(
        groups = groups.filter { it.name.contains(q, ignoreCase = true) },
        people = people.filter { it.name.contains(q, ignoreCase = true) || it.email.contains(q, ignoreCase = true) },
        events = events.filter { it.matchesQuery(q) },
    )
}
