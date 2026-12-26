package com.andle.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.andle.core.common.model.AppFolder
import com.andle.core.common.model.DockShortcut
import com.andle.core.common.model.FolderStyle
import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomePage

@Entity(tableName = "home_pages")
data class HomePageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageIndex: Int,
)

@Entity(
    tableName = "home_items",
    indices = [Index("pageId")],
    foreignKeys = [
        ForeignKey(
            entity = HomePageEntity::class,
            parentColumns = ["id"],
            childColumns = ["pageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class HomeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageId: Long,
    val type: String,
    val refId: String?,
    val position: Int,
    val colSpan: Int = 2,
    val rowSpan: Int = 1,
    val widgetId: Int? = null,
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val style: String = "GLASS",
)

@Entity(
    tableName = "folder_apps",
    primaryKeys = ["folderId", "appKey"],
    indices = [Index("appKey")],
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class FolderAppEntity(
    val folderId: Long,
    val appKey: String,
    val position: Int,
)

@Entity(tableName = "dock_shortcuts")
data class DockShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val position: Int,
    val appKey: String,
)

@Entity(tableName = "saved_themes")
data class SavedThemeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val paletteId: String,
    val themeMode: String,
    val fontId: String,
    val transparency: Int,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "")
    val accentHex: String = "",
)

@Entity(tableName = "widget_configurations")
data class WidgetConfigurationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageId: Long,
    val appWidgetId: Int,
    val providerKey: String,
    val packageName: String,
    val label: String = "",
    val colSpan: Int = 4,
    val rowSpan: Int = 2,
    val position: Int = 0,
)

@Entity(tableName = "app_categories")
data class ApplicationCategoryEntity(
    @PrimaryKey val packageName: String,
    val category: String,
    val source: String,
    val updatedAt: Long,
)

@Entity(tableName = "user_category_corrections")
data class UserCategoryCorrectionEntity(
    @PrimaryKey val packageName: String,
    val category: String,
    val correctedAt: Long,
)

fun HomePageEntity.toModel() = HomePage(id = id, index = pageIndex)

fun HomeItemEntity.toModel() = HomeItem(
    id = id,
    pageId = pageId,
    type = runCatching { HomeItemType.valueOf(type) }.getOrDefault(HomeItemType.APP),
    refId = refId,
    position = position,
    colSpan = colSpan,
    rowSpan = rowSpan,
    widgetId = widgetId,
)

fun FolderEntity.toModel(appKeys: List<String>) = AppFolder(
    id = id,
    name = name,
    style = FolderStyle.fromKey(style),
    appKeys = appKeys,
)

fun DockShortcutEntity.toModel() = DockShortcut(id = id, position = position, appKey = appKey)
