package com.andle.feature.home

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.dynamicbar.BarActivity
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.dynamicbar.DynamicBarRepository
import com.andle.platform.dynamicport.DynamicPortRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DynamicBarViewModel @Inject constructor(
    private val dynamicBarRepository: DynamicBarRepository,
    private val dynamicPortRepository: DynamicPortRepository,
    private val appRepository: AppRepository,
    preferencesRepository: AndlePreferencesRepository,
) : ViewModel() {

    /** App icon for a notification activity, loaded from PackageManager (or the active icon pack). */
    fun iconForPackage(packageName: String): ImageBitmap? =
        runCatching { appRepository.iconForPackage(packageName, 96) }.getOrNull()

    val enabled: StateFlow<Boolean> = preferencesRepository.preferences
        .map { it.dynamicPortEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val activities: StateFlow<List<BarActivity>> = dynamicBarRepository.activities
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val mediaArtwork = dynamicBarRepository.mediaArtwork

    fun togglePlay() {
        dynamicPortRepository.toggleMediaPlayback()
    }

    fun nextTrack() {
        dynamicPortRepository.skipNext()
    }

    fun previousTrack() {
        dynamicPortRepository.skipPrevious()
    }

    fun open(activity: BarActivity): Boolean {
        activity.notificationKey?.let { key -> if (dynamicPortRepository.openNotification(key)) return true }
        return activity.packageName?.let { dynamicPortRepository.openPackage(it) } == true
    }

    fun openApp(activity: BarActivity): Boolean {
        activity.packageName?.let { if (dynamicPortRepository.openPackage(it)) return true }
        return activity.notificationKey?.let { dynamicPortRepository.openNotification(it) } == true
    }
}
