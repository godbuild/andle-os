package com.andle.platform.notifications

import android.app.Notification
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.andle.platform.apps.AppRepository
import com.andle.platform.model.AndleNotification
import com.andle.platform.model.NotificationAction
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class AndleNotificationListenerService : NotificationListenerService() {

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var appRepository: AppRepository

    override fun onListenerConnected() {
        super.onListenerConnected()
        repository.attachListener(this)
        refresh()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        repository.detachListener(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) {
            // Released before refresh() so the newly posted notification is not filtered by an old dismissal.
            repository.onPosted(sbn.key, sbn.postTime)
        }
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
    }

    private fun refresh() {
        val active = runCatching { activeNotifications?.toList() ?: emptyList() }.getOrDefault(emptyList())
        val mapped = active.mapNotNull { sbn ->
            runCatching { sbn.toModel() }.getOrNull()
        }
        repository.update(mapped)
    }

    /** Cancels the given Android notification keys so Andle and the system shade stay in sync. */
    fun cancelKeys(keys: Collection<String>) {
        keys.forEach { key -> cancelByKey(key) }
    }

    fun cancelByKey(key: String) {
        runCatching { cancelNotification(key) }
        refresh()
    }

    fun cancelAllClearable(keys: Collection<String>) {
        keys.forEach { key -> cancelByKey(key) }
    }

    private fun StatusBarNotification.toModel(): AndleNotification? {
        val n = notification ?: return null
        val extras: Bundle = n.extras ?: Bundle.EMPTY
        val label = appRepository.appLabel(packageName)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.takeIf { it.isNotBlank() }
            ?: label
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val flags = n.flags
        val ongoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        val noClear = (flags and Notification.FLAG_NO_CLEAR) != 0
        val isSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val actions = n.actions?.map { action ->
            NotificationAction(
                title = action.title?.toString().orEmpty(),
                pendingIntent = action.actionIntent,
            )
        }.orEmpty()
        return AndleNotification(
            key = key,
            id = id,
            packageName = packageName,
            appLabel = label,
            title = title,
            text = text,
            bigText = bigText,
            timestamp = postTime,
            isOngoing = ongoing,
            isClearable = !ongoing && !noClear,
            groupKey = groupKey ?: n.group,
            isGroupSummary = isSummary,
            isMediaStyle = extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
                n.category == Notification.CATEGORY_TRANSPORT,
            actions = actions,
            category = n.category,
            contentIntent = n.contentIntent,
        )
    }
}
