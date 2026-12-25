package com.andle.core.common.notifications

/** Minimal shape needed to group notifications; implemented by the platform notification model. */
interface GroupableNotification {
    val key: String
    val groupKey: String?
    val isGroupSummary: Boolean
    val timestamp: Long
}

object NotificationGrouper {

    /**
     * Groups notifications for the Andle panel. Summaries are dropped when real children exist,
     * children are collapsed by Android group key (or by their own key when ungrouped) and both
     * groups and their items are ordered newest first. With grouping off every notification is
     * its own group, in original order.
     */
    fun <T : GroupableNotification> group(list: List<T>, grouping: Boolean): List<List<T>> {
        if (!grouping) return list.map { listOf(it) }
        val withoutSummaries = list.filter { !it.isGroupSummary }
        val base = withoutSummaries.ifEmpty { list }
        return base
            .groupBy { it.groupKey ?: it.key }
            .values
            .map { group -> group.sortedByDescending { it.timestamp } }
            .sortedByDescending { group -> group.first().timestamp }
    }
}
