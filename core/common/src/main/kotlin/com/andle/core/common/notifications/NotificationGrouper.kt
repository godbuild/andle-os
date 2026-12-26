package com.andle.core.common.notifications

/** Minimal shape needed to group notifications; implemented by the platform notification model. */
interface GroupableNotification {
    val key: String
    val packageName: String
    val groupKey: String?
    val isGroupSummary: Boolean
    val timestamp: Long
}

/** Shape needed to plan dismissals so Andle and Android stay in sync. */
interface ClearableNotification : GroupableNotification {
    val isClearable: Boolean
}

object NotificationGrouper {

    /**
     * Groups notifications for the Notification Centre by application, which is how Android's own
     * shade presents them. Group summaries are dropped when real children exist, the apps are
     * ordered by their newest notification and each app's items are newest first. With grouping
     * off every notification is its own group, in original order.
     */
    fun <T : GroupableNotification> group(list: List<T>, grouping: Boolean): List<List<T>> {
        if (!grouping) return list.map { listOf(it) }
        val withoutSummaries = list.filter { !it.isGroupSummary }
        val base = withoutSummaries.ifEmpty { list }
        return base
            .groupBy { it.packageName }
            .values
            .map { group -> group.sortedByDescending { it.timestamp } }
            .sortedByDescending { group -> group.first().timestamp }
    }
}

/**
 * Decides which Android notification keys must be cancelled for a dismissal so that a dismissed
 * notification (or app group) is removed both from Andle and from Android's own list.
 */
object NotificationClearPlan {

    /** Dismissing a group summary cancels every clearable child of that group. */
    fun dismissKeys(items: List<ClearableNotification>, targetKey: String): Set<String> {
        val target = items.firstOrNull { it.key == targetKey } ?: return emptySet()
        if (!target.isClearable) return emptySet()
        if (target.isGroupSummary && target.groupKey != null) {
            return items
                .filter { it.isClearable && it.groupKey == target.groupKey }
                .map { it.key }
                .toSet()
                .ifEmpty { setOf(target.key) }
        }
        val keys = mutableSetOf(target.key)
        val groupKey = target.groupKey
        if (groupKey != null) {
            val survivingChildren = items.count {
                it.groupKey == groupKey && !it.isGroupSummary && it.isClearable && it.key != target.key
            }
            if (survivingChildren == 0) {
                items.filter { it.isGroupSummary && it.groupKey == groupKey && it.isClearable }
                    .forEach { keys += it.key }
            }
        }
        return keys
    }

    /** Clear-all cancels every clearable notification; ongoing and pinned ones stay. */
    fun clearAllKeys(items: List<ClearableNotification>): Set<String> =
        items.filter { it.isClearable }.map { it.key }.toSet()
}

/**
 * Guards against dismissed notifications reappearing from a stale `activeNotifications` snapshot.
 * Android removes a cancelled notification asynchronously, so the listener can briefly still see
 * it. A dismissal is remembered per key and per posting timestamp: the same posting stays hidden
 * until the originating app posts it again (which carries a new timestamp).
 */
class NotificationDismissGuard(private val maxEntries: Int = 128) {

    private val dismissed = LinkedHashMap<String, Long>()

    @Synchronized
    fun rememberDismissed(keys: Collection<String>, postTimes: Map<String, Long>) {
        keys.forEach { key ->
            val postTime = postTimes[key] ?: return@forEach
            dismissed.remove(key)
            dismissed[key] = postTime
        }
        while (dismissed.size > maxEntries) {
            val oldest = dismissed.keys.firstOrNull() ?: break
            dismissed.remove(oldest)
        }
    }

    /** Called when the system reports a fresh post; a new timestamp releases the old dismissal. */
    @Synchronized
    fun onPosted(key: String, postTime: Long) {
        val dismissedAt = dismissed[key] ?: return
        if (postTime > dismissedAt) dismissed.remove(key)
    }

    @Synchronized
    fun isSuppressed(key: String, postTime: Long): Boolean = dismissed[key] == postTime

    @Synchronized
    fun clear() = dismissed.clear()
}
