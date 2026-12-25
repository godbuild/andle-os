package com.andle.core.common.model

data class HomePage(val id: Long, val index: Int)

data class HomeItem(
    val id: Long,
    val pageId: Long,
    val type: HomeItemType,
    val refId: String?,
    val position: Int,
    val colSpan: Int = 2,
    val rowSpan: Int = 1,
    val widgetId: Int? = null,
)

data class HomePageItems(val page: HomePage, val items: List<HomeItem>)

data class AppFolder(
    val id: Long,
    val name: String,
    val style: FolderStyle,
    val appKeys: List<String>,
)

data class DockShortcut(
    val id: Long,
    val position: Int,
    val appKey: String,
)

data class HomeLayout(
    val pages: List<HomePageItems> = emptyList(),
    val folders: Map<Long, AppFolder> = emptyMap(),
    val dock: List<DockShortcut> = emptyList(),
) {
    val isEmpty: Boolean get() = pages.isEmpty()
}

data class WidgetProviderInfo(
    val providerKey: String,
    val packageName: String,
    val label: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val canResizeHorizontally: Boolean,
    val canResizeVertically: Boolean,
    val requiresConfiguration: Boolean = false,
)

data class WidgetPlacement(
    val appWidgetId: Int,
    val providerKey: String,
    val packageName: String,
    val label: String,
)

data class IconPackInfo(
    val packageName: String,
    val label: String,
)

data class AppUsageStat(
    val packageName: String,
    val launches: Int,
    val lastUsedAt: Long,
)

data class PermissionState(
    val isDefaultLauncher: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val hasOverlay: Boolean = false,
    val hasUsageAccess: Boolean = false,
    val hasWriteSettings: Boolean = false,
)
