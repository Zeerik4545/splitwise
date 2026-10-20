package com.example.splitwise.data.firebase

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The results of several listeners on one collection (e.g. "expenses I'm part of" plus one
 * "expenses of group G" per group), merged and deduplicated by id. No Firebase types: unit-testable.
 */
internal class MergedResults<T>(
    private val idOf: (T) -> String,
    private val order: Comparator<T>? = null,
    /** Applied after merging, e.g. to hide soft-deleted expenses. */
    private val keep: (T) -> Boolean = { true }
) {
    private val byListener = mutableMapOf<String, List<T>>()

    private val _items = MutableStateFlow<List<T>>(emptyList())
    val items: StateFlow<List<T>> = _items.asStateFlow()

    fun put(listener: String, items: List<T>) {
        byListener[listener] = items
        publish()
    }

    fun remove(listener: String) {
        if (byListener.remove(listener) != null) publish()
    }

    fun clear() {
        byListener.clear()
        publish()
    }

    // ---- M7 ---- items dropped by [keep] (e.g. soft-deleted expenses), for history views.
    private val _rejected = MutableStateFlow<List<T>>(emptyList())
    val rejected: StateFlow<List<T>> = _rejected.asStateFlow()
    // ---- end M7 ----

    private fun publish() {
        val all = byListener.values.flatten().distinctBy(idOf)
        _rejected.value = (if (order == null) all else all.sortedWith(order)).filterNot(keep)
        val merged = all.filter(keep)
        _items.value = if (order == null) merged else merged.sortedWith(order)
    }
}
