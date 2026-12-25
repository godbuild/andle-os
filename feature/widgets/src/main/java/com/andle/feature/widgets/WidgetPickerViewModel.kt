package com.andle.feature.widgets

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.WidgetProviderInfo
import com.andle.core.data.repository.HomeRepository
import com.andle.platform.widgets.WidgetHostManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A widget id that is waiting for its provider's configuration activity to return. */
data class PendingWidgetConfig(
    val appWidgetId: Int,
    val providerKey: String,
    val label: String,
    val pageId: Long,
    val columns: Int,
    val intent: Intent,
)

@HiltViewModel
class WidgetPickerViewModel @Inject constructor(
    private val widgetHostManager: WidgetHostManager,
    private val homeRepository: HomeRepository,
) : ViewModel() {

    private val _providers = MutableStateFlow<List<WidgetProviderInfo>>(emptyList())
    val providers: StateFlow<List<WidgetProviderInfo>> = _providers.asStateFlow()

    private val _pendingConfig = MutableStateFlow<PendingWidgetConfig?>(null)
    val pendingConfig: StateFlow<PendingWidgetConfig?> = _pendingConfig.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var configureLaunchRequestedFor: Int? = null

    init {
        widgetHostManager.startListening()
        refresh()
    }

    fun refresh() {
        _providers.value = widgetHostManager.installedProviders()
    }

    fun addWidget(providerKey: String, pageId: Long, columns: Int, onAdded: () -> Unit = {}) {
        viewModelScope.launch {
            val provider = widgetHostManager.providerInfo(providerKey)
            if (provider == null) {
                _message.value = "This widget is no longer available on this device."
                return@launch
            }
            val appWidgetId = widgetHostManager.allocateWidget()
            if (appWidgetId == null) {
                _message.value = "\"${provider.label}\" could not be added. Make sure Andle OS is your default launcher, then try again."
                return@launch
            }
            val configureIntent = widgetHostManager.configureIntent(providerKey, appWidgetId)
            if (configureIntent != null) {
                configureLaunchRequestedFor = null
                _pendingConfig.value = PendingWidgetConfig(
                    appWidgetId = appWidgetId,
                    providerKey = providerKey,
                    label = provider.label,
                    pageId = pageId,
                    columns = columns,
                    intent = configureIntent,
                )
                return@launch
            }
            if (persist(provider, appWidgetId, pageId, columns)) onAdded()
        }
    }

    /**
     * True exactly once per pending widget, so a recomposed picker never launches the same
     * configuration screen twice (for example after returning from it).
     */
    fun requestConfigureLaunch(appWidgetId: Int): Boolean {
        if (configureLaunchRequestedFor == appWidgetId) return false
        configureLaunchRequestedFor = appWidgetId
        return true
    }

    /** Called after the configuration activity returned. Cancelling removes the reserved widget id. */
    fun onConfigureResult(ok: Boolean) {
        val pending = _pendingConfig.value ?: return
        _pendingConfig.value = null
        configureLaunchRequestedFor = null
        viewModelScope.launch {
            if (!ok) {
                widgetHostManager.deleteWidget(pending.appWidgetId)
                _message.value = "\"${pending.label}\" wasn't added because its configuration was cancelled."
                return@launch
            }
            val provider = widgetHostManager.providerInfo(pending.providerKey)
            if (provider == null) {
                widgetHostManager.deleteWidget(pending.appWidgetId)
                _message.value = "This widget is no longer available on this device."
                return@launch
            }
            persist(provider, pending.appWidgetId, pending.pageId, pending.columns)
        }
    }

    /** Drops a pending configuration when the picker is dismissed without a result. */
    fun cancelPendingConfig() {
        val pending = _pendingConfig.value ?: return
        _pendingConfig.value = null
        configureLaunchRequestedFor = null
        widgetHostManager.deleteWidget(pending.appWidgetId)
    }

    fun clearMessage() {
        _message.value = null
    }

    private suspend fun persist(provider: WidgetProviderInfo, appWidgetId: Int, pageId: Long, columns: Int): Boolean {
        if (!widgetHostManager.bindAllocated(appWidgetId, provider.providerKey)) {
            widgetHostManager.deleteWidget(appWidgetId)
            _message.value = "\"${provider.label}\" could not be added. Make sure Andle OS is your default launcher, then try again."
            return false
        }
        val colSpan = spanColumns(provider.minWidthDp, columns)
        val rowSpan = if (provider.minHeightDp > 150) 2 else 1
        homeRepository.addWidget(
            pageId = pageId,
            appWidgetId = appWidgetId,
            providerKey = provider.providerKey,
            packageName = provider.packageName,
            label = provider.label,
            colSpan = colSpan,
            rowSpan = rowSpan,
        )
        _message.value = "Added \"${provider.label}\" to your home screen"
        return true
    }

    private fun spanColumns(minWidthDp: Int, columns: Int): Int = when {
        minWidthDp >= 300 -> columns
        minWidthDp >= 200 -> (columns - 1).coerceAtLeast(2)
        minWidthDp >= 110 -> 2
        else -> 1
    }.coerceIn(1, columns)
}
