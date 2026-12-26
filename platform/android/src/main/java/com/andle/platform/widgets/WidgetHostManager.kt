package com.andle.platform.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import com.andle.core.common.model.WidgetProviderInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Hosts real Android home screen widgets through AppWidgetHost. As the default launcher,
 * Andle can bind widgets; if another launcher is active the bind attempt fails gracefully.
 */
@Singleton
class WidgetHostManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)
    private val hostPrefs = context.getSharedPreferences("andle_widget_host", Context.MODE_PRIVATE)

    val hostId: Int = hostPrefs.getInt(KEY_HOST_ID, -1).takeIf { it >= 0 }
        ?: Random.nextInt(1, 90_000).also { hostPrefs.edit().putInt(KEY_HOST_ID, it).apply() }

    val host: AppWidgetHost by lazy { AppWidgetHost(context, hostId) }

    private var listening = false

    fun startListening() {
        if (listening) return
        runCatching { host.startListening() }
        listening = true
    }

    fun stopListening() {
        if (!listening) return
        runCatching { host.stopListening() }
        listening = false
    }

    fun installedProviders(): List<WidgetProviderInfo> = rawProviders().map { info ->
        WidgetProviderInfo(
            providerKey = info.provider.flattenToShortString(),
            packageName = info.provider.packageName,
            label = runCatching { info.loadLabel(context.packageManager).toString() }.getOrDefault("Widget"),
            minWidthDp = info.minWidth,
            minHeightDp = info.minHeight,
            canResizeHorizontally = (info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL) != 0,
            canResizeVertically = (info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL) != 0,
            requiresConfiguration = info.configure != null,
        )
    }.sortedBy { it.label.lowercase() }

    private fun rawProviders(): List<AppWidgetProviderInfo> =
        runCatching { appWidgetManager.installedProviders }.getOrDefault(emptyList())

    private fun rawProvider(providerKey: String): AppWidgetProviderInfo? =
        rawProviders().firstOrNull { it.provider.flattenToShortString() == providerKey }

    /** Reserves a widget id. The id must be bound or deleted by the caller. */
    fun allocateWidget(): Int? = runCatching { host.allocateAppWidgetId() }.getOrNull()

    /** Binds an allocated id. Returns false when this app is not allowed to bind (not the default launcher). */
    fun bindAllocated(appWidgetId: Int, providerKey: String): Boolean {
        val info = rawProvider(providerKey) ?: return false
        return runCatching { appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, info.provider) }
            .getOrDefault(false)
    }

    /**
     * Intent for the provider's configuration activity, or null when the widget needs no
     * configuration. The launcher starts it and only keeps the widget when the result is OK.
     */
    fun configureIntent(providerKey: String, appWidgetId: Int): Intent? {
        val info = rawProvider(providerKey) ?: return null
        val activity = info.configure ?: return null
        return Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .setComponent(activity)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
    }

    /** Allocates and binds a widget id in one step. Returns null when binding is not allowed. */
    fun bindWidget(providerKey: String): Int? {
        val widgetId = allocateWidget() ?: return null
        if (!bindAllocated(widgetId, providerKey)) {
            deleteWidget(widgetId)
            return null
        }
        return widgetId
    }

    fun createHostView(appWidgetId: Int): AppWidgetHostView? = runCatching {
        val providerInfo = appWidgetManager.getAppWidgetInfo(appWidgetId) ?: return null
        host.createView(context, appWidgetId, providerInfo)
    }.getOrNull()

    /** True when [appWidgetId] is still bound to a provider, so a host view can be created. */
    fun isAvailable(appWidgetId: Int): Boolean =
        runCatching { appWidgetManager.getAppWidgetInfo(appWidgetId) != null }.getOrDefault(false)

    fun deleteWidget(appWidgetId: Int) {
        runCatching { host.deleteAppWidgetId(appWidgetId) }
    }

    fun providerInfo(providerKey: String): WidgetProviderInfo? =
        installedProviders().firstOrNull { it.providerKey == providerKey }

    private companion object {
        const val KEY_HOST_ID = "host_id"
    }
}
