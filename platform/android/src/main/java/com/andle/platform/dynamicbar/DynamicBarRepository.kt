package com.andle.platform.dynamicbar

import android.graphics.Bitmap
import com.andle.core.common.dynamicbar.BarActivity
import com.andle.core.common.dynamicbar.BarActivityKind
import com.andle.core.common.dynamicbar.DynamicBarPlanner
import com.andle.core.common.dynamicport.PortEvent
import com.andle.core.common.dynamicport.PortEventType
import com.andle.core.common.wallpaper.ThemeAccents
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.dynamicport.DynamicPortRepository
import com.andle.platform.dynamicport.MediaMeta
import com.andle.platform.dynamicport.NavigationRules
import com.andle.platform.model.AndleNotification
import com.andle.platform.notifications.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns real device state into the Dynamic Bar's activity list.
 *
 * - Notifications: grouped per application straight from the NotificationListenerService list.
 *   The count is the number of that app's live notifications, so clearing them in Android's
 *   native shade (or dismissing them here) drops the count, and nothing is re-posted.
 * - Music: MediaSession metadata, play state and album art.
 * - Hotspot: TetheringManager state plus the connected-device count when Android exposes it.
 * - Charging: charging, fully charged, low battery and battery level.
 * - Calls and navigation reuse the telephony and Maps/Waze signals.
 */
@Singleton
class DynamicBarRepository @Inject constructor(
    private val dynamicPortRepository: DynamicPortRepository,
    private val notificationRepository: NotificationRepository,
    private val appRepository: AppRepository,
    private val preferencesRepository: AndlePreferencesRepository,
) {
    /** Album art of the active media session, drawn on the opposite side of the music icon. */
    val mediaArtwork: StateFlow<Bitmap?> = dynamicPortRepository.mediaArtwork
    val mediaMeta: StateFlow<MediaMeta> = dynamicPortRepository.mediaMeta

    val activities: Flow<List<BarActivity>> = combine(
        dynamicPortRepository.events,
        notificationRepository.notifications,
    ) { events, notifications -> build(events, notifications) }
        .distinctUntilChanged()

    /** Theme-colored icons: the primary color of the active Andle palette. */
    val accentColor: Flow<Int> = preferencesRepository.preferences
        .map { ThemeAccents.primary(it.accentId).toInt() }
        .distinctUntilChanged()

    fun build(events: List<PortEvent>, notifications: List<AndleNotification>): List<BarActivity> {
        val ownPackage = appRepository.packageName
        val visible = notifications.filter { notification ->
            notification.packageName != ownPackage && !notification.isGroupSummary
        }
        val handled = visible.filter {
            NavigationRules.isNavigation(it) || NavigationRules.isCall(it) || it.isMediaStyle
        }
        val appNotifications = visible.filter { notification ->
            !notification.isGroupSummary &&
                !notification.isOngoing &&
                !notification.isMediaStyle &&
                !NavigationRules.isNavigation(notification) &&
                !NavigationRules.isCall(notification)
        }

        val notificationActivities = appNotifications
            .groupBy { it.packageName }
            .mapNotNull { (packageName, list) ->
                val sorted = list.sortedByDescending { it.timestamp }
                val latest = sorted.first()
                val label = latest.appLabel.ifBlank { appRepository.appLabel(packageName) }
                BarActivity(
                    id = "notif:$packageName",
                    kind = BarActivityKind.NOTIFICATIONS,
                    title = label,
                    subtitle = listOfNotNull(
                        latest.title.takeIf { it.isNotBlank() },
                        latest.text.takeIf { it.isNotBlank() && it != latest.title },
                    ).joinToString(" · ").ifBlank { DynamicBarPlanner.notificationSummary(sorted.size, label) },
                    detail = sorted.take(4).map { item ->
                        listOfNotNull(
                            item.title.takeIf { it.isNotBlank() },
                            item.text.takeIf { it.isNotBlank() && it != item.title },
                        ).joinToString(" — ").ifBlank { label } +
                            (if (item.timestamp > 0) "" else "")
                    },
                    count = sorted.size,
                    countLabel = sorted.size.toString(),
                    packageName = packageName,
                    notificationKey = latest.key,
                    updatedAt = latest.timestamp,
                )
            }

        val eventActivities = events.mapNotNull { event -> toActivity(event) }

        // A media notification and the media session describe the same playback; drop the
        // notification group for a package that already owns a media/call/navigation activity.
        val ownedPackages = eventActivities.mapNotNull { it.packageName }.toSet()
        val filteredNotifications = notificationActivities.filterNot { it.packageName in ownedPackages }
        val ownedCallPackages = handled.filter { NavigationRules.isCall(it) }.map { it.packageName }.toSet()
        val finalNotifications = filteredNotifications.filterNot { it.packageName in ownedCallPackages }

        return DynamicBarPlanner.ordered(eventActivities + finalNotifications)
    }

    private fun toActivity(event: PortEvent): BarActivity? = when (event.type) {
        PortEventType.CHARGING -> BarActivity(
            id = event.id,
            kind = BarActivityKind.CHARGING,
            title = event.title,
            subtitle = event.subtitle,
            detail = listOf(event.title, "Battery level ${event.subtitle}").filter { it.isNotBlank() },
            count = event.count,
            countLabel = event.subtitle,
            progress = event.progress,
            updatedAt = event.timestamp,
        )
        PortEventType.MEDIA -> BarActivity(
            id = event.id,
            kind = BarActivityKind.MUSIC,
            title = event.title,
            subtitle = event.subtitle,
            detail = listOfNotNull(
                event.title.takeIf { it.isNotBlank() },
                event.subtitle.takeIf { it.isNotBlank() },
                if (event.title == "Media playing") "Notification access is off, so playback controls are unavailable." else null,
            ),
            packageName = event.packageName,
            isPlaying = event.isPlaying,
            updatedAt = event.timestamp,
        )
        PortEventType.HOTSPOT -> {
            val hasCount = event.count >= 0
            BarActivity(
                id = event.id,
                kind = BarActivityKind.HOTSPOT,
                title = event.title,
                subtitle = event.subtitle,
                detail = listOfNotNull(
                    event.subtitle,
                    if (hasCount) {
                        if (event.count == 1) "1 device connected" else "${event.count} devices connected"
                    } else {
                        "Android does not share the connected-device count with apps on this build."
                    },
                ),
                count = if (hasCount) event.count else 0,
                countLabel = if (hasCount) event.count.toString() else "",
                updatedAt = event.timestamp,
            )
        }
        PortEventType.CALL -> BarActivity(
            id = event.id,
            kind = BarActivityKind.CALL,
            title = event.title,
            subtitle = event.subtitle,
            detail = listOf(event.title, event.subtitle).filter { it.isNotBlank() },
            packageName = event.packageName,
            notificationKey = event.sourceKey,
            countLabel = "LIVE",
            updatedAt = event.timestamp,
        )
        PortEventType.NAVIGATION -> BarActivity(
            id = event.id,
            kind = BarActivityKind.NAVIGATION,
            title = event.title,
            subtitle = event.subtitle,
            detail = listOf(event.title, event.subtitle).filter { it.isNotBlank() },
            packageName = event.packageName,
            notificationKey = event.sourceKey,
            updatedAt = event.timestamp,
        )
        PortEventType.NOTIFICATION -> null
    }
}
