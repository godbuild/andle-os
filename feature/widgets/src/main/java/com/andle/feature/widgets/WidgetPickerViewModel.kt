package com.andle.feature.widgets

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

@HiltViewModel
class WidgetPickerViewModel @Inject constructor(
    private val widgetHostManager: WidgetHostManager,
    private val homeRepository: HomeRepository,
) : ViewModel() {

    private val _providers = MutableStateFlow<List<WidgetProviderInfo>>(emptyList())
    val providers: StateFlow<List<WidgetProviderInfo>> = _providers.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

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
            val appWidgetId = widgetHostManager.bindWidget(providerKey)
            if (appWidgetId == null) {
                _message.value = "\"${provider.label}\" could not be added. Make sure Andle OS is your default launcher, then try again."
                return@launch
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
            onAdded()
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun spanColumns(minWidthDp: Int, columns: Int): Int = when {
        minWidthDp >= 300 -> columns
        minWidthDp >= 200 -> (columns - 1).coerceAtLeast(2)
        minWidthDp >= 110 -> 2
        else -> 1
    }.coerceIn(1, columns)
}
