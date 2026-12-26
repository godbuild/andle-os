package com.andle.core.data.repository

import androidx.room.withTransaction
import com.andle.core.common.backup.AndleBackup
import com.andle.core.common.backup.BackupCategoryCorrection
import com.andle.core.common.backup.BackupDockShortcut
import com.andle.core.common.backup.BackupFolder
import com.andle.core.common.backup.BackupItem
import com.andle.core.common.backup.BackupJson
import com.andle.core.common.backup.BackupPage
import com.andle.core.common.backup.BackupTheme
import com.andle.core.common.model.AppCategory
import com.andle.core.data.db.AndleDatabase
import com.andle.core.data.db.CategoryDao
import com.andle.core.data.db.DockDao
import com.andle.core.data.db.FolderAppEntity
import com.andle.core.data.db.FolderDao
import com.andle.core.data.db.FolderEntity
import com.andle.core.data.db.HomeDao
import com.andle.core.data.db.HomeItemEntity
import com.andle.core.data.db.HomePageEntity
import com.andle.core.data.db.SavedThemeEntity
import com.andle.core.data.db.ThemeDao
import com.andle.core.data.db.WidgetDao
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.prefs.toBackup
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class BackupImportSummary(
    val pages: Int,
    val items: Int,
    val folders: Int,
    val themes: Int,
    val corrections: Int,
    val skippedWidgets: Int,
)

@Singleton
class BackupRepository @Inject constructor(
    private val database: AndleDatabase,
    private val homeDao: HomeDao,
    private val folderDao: FolderDao,
    private val dockDao: DockDao,
    private val themeDao: ThemeDao,
    private val widgetDao: WidgetDao,
    private val categoryDao: CategoryDao,
    private val preferencesRepository: AndlePreferencesRepository,
) {
    suspend fun exportJson(appVersion: String, exportedAt: Long = System.currentTimeMillis()): String {
        val prefs = preferencesRepository.preferences.first()
        val pages = homeDao.pagesOnce()
        val items = homeDao.itemsOnce()
        val folders = folderDao.folders().first()
        val folderApps = folderDao.folderApps().first()
        val dock = dockDao.dock().first()
        val themes = themeDao.themes().first()
        val corrections = categoryDao.corrections().first()

        val pageIndexById = pages.associate { it.id to it.pageIndex }
        val folderIndexById = folders.mapIndexed { index, folder -> folder.id to index }.toMap()

        val backup = AndleBackup(
            appVersion = appVersion,
            exportedAt = exportedAt,
            preferences = prefs.toBackup(),
            pages = pages.sortedBy { it.pageIndex }.map { BackupPage(pageIndex = it.pageIndex) },
            items = items.mapNotNull { item ->
                val pageIndex = pageIndexById[item.pageId] ?: return@mapNotNull null
                val ref = if (item.type == "FOLDER") {
                    folderIndexById[item.refId?.toLongOrNull() ?: -1]?.toString()
                } else {
                    item.refId
                }
                BackupItem(
                    pageIndex = pageIndex,
                    type = item.type,
                    refId = ref,
                    position = item.position,
                    colSpan = item.colSpan,
                    rowSpan = item.rowSpan,
                )
            },
            folders = folders.map { folder ->
                BackupFolder(
                    name = folder.name,
                    style = folder.style,
                    appKeys = folderApps.filter { it.folderId == folder.id }.sortedBy { it.position }.map { it.appKey },
                )
            },
            dock = dock.map { BackupDockShortcut(position = it.position, appKey = it.appKey) },
            themes = themes.map { theme ->
                BackupTheme(
                    name = theme.name,
                    paletteId = theme.paletteId,
                    themeMode = theme.themeMode,
                    fontId = theme.fontId,
                    transparency = theme.transparency,
                    createdAt = theme.createdAt,
                )
            },
            categoryCorrections = corrections.map { BackupCategoryCorrection(it.packageName, it.category) },
        )
        return BackupJson.encode(backup)
    }

    suspend fun importJson(raw: String): Result<BackupImportSummary> = BackupJson.decode(raw).mapCatching { backup ->
        restore(backup)
    }

    private suspend fun restore(backup: AndleBackup): BackupImportSummary {
        var itemCount = 0
        var skippedWidgets = 0

        database.withTransaction {
            homeDao.clearAllItems()
            homeDao.clearPages()
            folderDao.clearFolders()
            dockDao.clear()
            widgetDao.clear()
            themeDao.clear()
            categoryDao.clearCorrections()
            categoryDao.clearCategories()

            val pageIds = backup.pages.sortedBy { it.pageIndex }.map { page ->
                homeDao.insertPage(HomePageEntity(pageIndex = page.pageIndex)).also { itemCount += 0 }
            }.ifEmpty {
                listOf(homeDao.insertPage(HomePageEntity(pageIndex = 0)))
            }
            val pageIdByIndex = backup.pages.sortedBy { it.pageIndex }.mapIndexed { index, _ -> index to pageIds[index] }.toMap()

            val folderIds = backup.folders.map { folder ->
                val id = folderDao.insertFolder(FolderEntity(name = folder.name, style = folder.style))
                folderDao.insertFolderApps(
                    folder.appKeys.distinct().mapIndexed { index, key -> FolderAppEntity(id, key, index) },
                )
                id
            }

            backup.items.sortedWith(compareBy({ it.pageIndex }, { it.position })).forEach { item ->
                val pageId = pageIdByIndex[item.pageIndex] ?: return@forEach
                when (item.type) {
                    "WIDGET" -> skippedWidgets++
                    "FOLDER" -> {
                        val folderId = folderIds.getOrNull(item.refId?.toIntOrNull() ?: -1) ?: return@forEach
                        homeDao.insertItem(
                            HomeItemEntity(
                                pageId = pageId,
                                type = item.type,
                                refId = folderId.toString(),
                                position = item.position,
                                colSpan = item.colSpan,
                                rowSpan = item.rowSpan,
                            ),
                        )
                        itemCount++
                    }
                    else -> {
                        if (item.refId.isNullOrBlank()) return@forEach
                        homeDao.insertItem(
                            HomeItemEntity(
                                pageId = pageId,
                                type = item.type,
                                refId = item.refId,
                                position = item.position,
                                colSpan = item.colSpan,
                                rowSpan = item.rowSpan,
                            ),
                        )
                        itemCount++
                    }
                }
            }

            dockDao.insertAll(
                backup.dock.sortedBy { it.position }.mapIndexed { index, shortcut ->
                    com.andle.core.data.db.DockShortcutEntity(position = index, appKey = shortcut.appKey)
                },
            )

            backup.themes.forEach { theme ->
                themeDao.insert(
                    SavedThemeEntity(
                        name = theme.name,
                        paletteId = theme.paletteId,
                        themeMode = theme.themeMode,
                        fontId = theme.fontId,
                        transparency = theme.transparency,
                        createdAt = theme.createdAt,
                        accentHex = "",
                    ),
                )
            }

            backup.categoryCorrections.forEach { correction ->
                categoryDao.upsertCorrection(
                    com.andle.core.data.db.UserCategoryCorrectionEntity(
                        packageName = correction.packageName,
                        category = AppCategory.fromKey(correction.category).key,
                        correctedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }

        preferencesRepository.restoreFromBackup(backup.preferences)

        return BackupImportSummary(
            pages = backup.pages.size.coerceAtLeast(1),
            items = itemCount,
            folders = backup.folders.size,
            themes = backup.themes.size,
            corrections = backup.categoryCorrections.size,
            skippedWidgets = skippedWidgets,
        )
    }
}
