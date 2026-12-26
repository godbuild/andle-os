package com.andle.platform.apps

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.andle.core.common.model.AppUsageStat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads Android's system usage statistics on demand to power local app suggestions.
 * Andle never stores or uploads usage information; the statistics stay inside Android's system service.
 */
@Singleton
class UsageStatsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val usageStatsManager: UsageStatsManager? =
        context.getSystemService(UsageStatsManager::class.java)

    private val _stats = MutableStateFlow<List<AppUsageStat>>(emptyList())
    val stats: StateFlow<List<AppUsageStat>> = _stats.asStateFlow()

    @Volatile
    private var lastRefreshAt = 0L

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT -> context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            else -> false
        }
    }

    suspend fun refresh(days: Int = 7, force: Boolean = false): List<AppUsageStat> {
        val now = System.currentTimeMillis()
        if (!force && now - lastRefreshAt < 60_000L) return _stats.value
        val result = withContext(Dispatchers.IO) { query(days) }
        lastRefreshAt = now
        _stats.value = result
        return result
    }

    private fun query(days: Int): List<AppUsageStat> {
        if (!hasUsageAccess()) return emptyList()
        val manager = usageStatsManager ?: return emptyList()
        val end = System.currentTimeMillis()
        val start = end - days * 24L * 60L * 60L * 1000L
        val launches = HashMap<String, Int>()
        val lastUsed = HashMap<String, Long>()
        val foregroundTime = HashMap<String, Long>()

        runCatching {
            val events = manager.queryEvents(start, end)
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    val pkg = event.packageName ?: continue
                    launches[pkg] = (launches[pkg] ?: 0) + 1
                    if (event.timeStamp > (lastUsed[pkg] ?: 0L)) lastUsed[pkg] = event.timeStamp
                }
            }
        }
        runCatching {
            manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)?.forEach { stat ->
                foregroundTime[stat.packageName] = (foregroundTime[stat.packageName] ?: 0L) + stat.totalTimeInForeground
                if (stat.lastTimeUsed > (lastUsed[stat.packageName] ?: 0L)) lastUsed[stat.packageName] = stat.lastTimeUsed
                if ((launches[stat.packageName] ?: 0) == 0 && stat.lastTimeUsed > 0) launches[stat.packageName] = 1
            }
        }

        val ownPackage = context.packageName
        return launches.keys
            .filter { it != ownPackage }
            .map { pkg ->
                val minutes = (foregroundTime[pkg] ?: 0L) / 60_000L
                AppUsageStat(
                    packageName = pkg,
                    launches = (launches[pkg] ?: 0) + minutes.toInt().coerceAtMost(30),
                    lastUsedAt = lastUsed[pkg] ?: 0L,
                )
            }
            .sortedByDescending { it.lastUsedAt }
    }

    /** Andle keeps usage data only in memory, so clearing drops the in-memory snapshot immediately. */
    fun clearLocalUsage() {
        _stats.value = emptyList()
        lastRefreshAt = 0L
    }
}
