package com.andle.core.data.repository

import androidx.room.withTransaction
import com.andle.core.common.model.AppFolder
import com.andle.core.common.model.DockShortcut
import com.andle.core.common.model.FolderStyle
import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomeLayout
import com.andle.core.common.model.HomePageItems
import com.andle.core.common.model.InstalledApp
import com.andle.core.data.db.AndleDatabase
import com.andle.core.data.db.DockDao
import com.andle.core.data.db.DockShortcutEntity
import com.andle.core.data.db.FolderAppEntity
import com.andle.core.data.db.FolderDao
import com.andle.core.data.db.FolderEntity
import com.andle.core.data.db.HomeDao
import com.andle.core.data.db.HomeItemEntity
import com.andle.core.data.db.HomePageEntity
import com.andle.core.data.db.WidgetConfigurationEntity
import com.andle.core.data.db.WidgetDao
import com.andle.core.data.db.toModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

data class HomeItemDraft(
    val type: HomeItemType,
    val refId: String? = null,
    val widgetId: Int? = null,
    val colSpan: Int = 2,
    val rowSpan: Int = 1,
)

@Singleton
class HomeRepository @Inject constructor(
    private val database: AndleDatabase,
    private val homeDao: HomeDao,
    private val folderDao: FolderDao,
    private val dockDao: DockDao,
    private val widgetDao: WidgetDao,
) {
    val layout: Flow<HomeLayout> = combine(
        homeDao.pages(),
        homeDao.items(),
        folderDao.folders(),
        folderDao.folderApps(),
        dockDao.dock(),
    ) { pages, items, folders, folderApps, dock ->
        HomeLayout(
            pages = pages.map { page ->
                HomePageItems(
                    page = page.toModel(),
                    items = items.filter { it.pageId == page.id }.sortedBy { it.position }.map { it.toModel() },
                )
            },
            folders = folders.associate { folder ->
                val id = folder.id
                id to folder.toModel(
                    appKeys = folderApps.filter { it.folderId == id }.sortedBy { it.position }.map { it.appKey },
                )
            },
            dock = dock.map { it.toModel() },
        )
    }.distinctUntilChanged()

    /**
     * Default home screen structure for a fresh install, matching the v1.2.2 main home:
     *
     * - Page 1: the main home screen — clock, weather, Smart Stack, suggestions and the first
     *   rows of application icons, exactly like the original home screen.
     * - Page 2 and Page 3: application pages that continue the grid.
     * - Further pages are created on demand when an application page is full, and the Categories
     *   page always follows the last page in the Home pager.
     *
     * Existing layouts are never touched: seeding only happens while no page exists.
     */
    suspend fun ensureInitialLayout(apps: List<InstalledApp>, columns: Int = 4, rows: Int = 5) {
        database.withTransaction {
            if (homeDao.pageCount() > 0) return@withTransaction
            val pageIds = (0..DEFAULT_APP_PAGES).map { index -> homeDao.insertPage(HomePageEntity(pageIndex = index)) }
            val candidates = apps.filter { !it.isSystem }.sortedBy { it.label.lowercase() }
                .ifEmpty { apps.sortedBy { it.label.lowercase() } }
            val columnsSafe = columns.coerceIn(3, 6)
            val capacity = (columnsSafe * rows.coerceIn(4, 7)).coerceAtLeast(12)
            val mainCapacity = (columnsSafe * MAIN_PAGE_ROWS).coerceAtLeast(8)
            var offset = 0
            // Page 1 is the original main home: icons sit below the widgets and suggestions.
            val mainSlice = candidates.take(mainCapacity)
            offset = mainSlice.size
            insertAppItems(pageIds[0], mainSlice)
            for (pageIndex in 1..DEFAULT_APP_PAGES) {
                val slice = candidates.drop(offset).take(capacity)
                offset += slice.size
                insertAppItems(pageIds[pageIndex], slice)
            }
            var nextIndex = DEFAULT_APP_PAGES + 1
            while (offset < candidates.size) {
                val slice = candidates.drop(offset).take(capacity)
                offset += slice.size
                val pageId = homeDao.insertPage(HomePageEntity(pageIndex = nextIndex++))
                insertAppItems(pageId, slice)
            }
            if (dockDao.count() == 0) {
                val dockApps = candidates.take(4)
                dockDao.insertAll(
                    dockApps.mapIndexed { index, app ->
                        DockShortcutEntity(position = index, appKey = app.appKey)
                    },
                )
            }
        }
    }

    private suspend fun insertAppItems(pageId: Long, apps: List<InstalledApp>, startPosition: Int = 0) {
        if (apps.isEmpty()) return
        homeDao.insertItems(
            apps.mapIndexed { index, app ->
                HomeItemEntity(
                    pageId = pageId,
                    type = HomeItemType.APP.name,
                    refId = app.appKey,
                    position = startPosition + index,
                )
            },
        )
    }

    /**
     * One-time repair for layouts created by 1.3.0, whose main page was left without icons:
     * moves the first rows of the next application page onto an empty Page 1 so the home screen
     * looks like v1.2.2 again. Runs only while Page 1 is completely empty.
     */
    suspend fun restoreMainPageApps(columns: Int = 4): Boolean = database.withTransaction {
        val pages = homeDao.pagesOnce().sortedBy { it.pageIndex }
        if (pages.size < 2) return@withTransaction false
        val mainPage = pages.first()
        if (homeDao.itemsForPage(mainPage.id).isNotEmpty()) return@withTransaction false
        val source = pages.drop(1).firstOrNull { page ->
            homeDao.itemsForPage(page.id).any { it.type == HomeItemType.APP.name }
        } ?: return@withTransaction false
        val wanted = (columns.coerceIn(3, 6) * MAIN_PAGE_ROWS).coerceAtLeast(8)
        val moving = homeDao.itemsForPage(source.id)
            .filter { it.type == HomeItemType.APP.name }
            .take(wanted)
        if (moving.isEmpty()) return@withTransaction false
        homeDao.insertItems(
            moving.mapIndexed { index, item ->
                HomeItemEntity(
                    pageId = mainPage.id,
                    type = item.type,
                    refId = item.refId,
                    position = index,
                )
            },
        )
        moving.forEach { homeDao.deleteItem(it.id) }
        compactPage(source.id)
        true
    }

    private companion object {
        /** Pages 2 and 3 are the default application pages; Page 1 is the Main home screen. */
        const val DEFAULT_APP_PAGES = 2

        /** Icon rows kept on the main home page, under the clock, widgets and suggestions. */
        const val MAIN_PAGE_ROWS = 3
    }

    suspend fun addPage(): Long = database.withTransaction {
        val nextIndex = (homeDao.pagesOnce().maxOfOrNull { it.pageIndex } ?: -1) + 1
        homeDao.insertPage(HomePageEntity(pageIndex = nextIndex))
    }

    suspend fun removePage(pageId: Long): Boolean = database.withTransaction {
        val pages = homeDao.pagesOnce()
        if (pages.size <= 1) return@withTransaction false
        pages.firstOrNull { it.id == pageId }?.let { homeDao.deletePage(it) }
        widgetDao.clearPage(pageId)
        reindexPages()
        true
    }

    suspend fun movePage(pageId: Long, toIndex: Int) = database.withTransaction {
        val pages = homeDao.pagesOnce().toMutableList()
        val from = pages.indexOfFirst { it.id == pageId }
        if (from == -1) return@withTransaction
        val page = pages.removeAt(from)
        pages.add(toIndex.coerceIn(0, pages.size), page)
        pages.forEachIndexed { index, item -> homeDao.updatePageIndex(item.id, index) }
    }

    private suspend fun reindexPages() {
        homeDao.pagesOnce().forEachIndexed { index, page ->
            if (page.pageIndex != index) homeDao.updatePageIndex(page.id, index)
        }
    }

    suspend fun addAppToPage(pageId: Long, appKey: String): Boolean = database.withTransaction {
        val items = homeDao.itemsForPage(pageId)
        if (items.any { it.type == HomeItemType.APP.name && it.refId == appKey }) return@withTransaction false
        val position = (items.maxOfOrNull { it.position } ?: -1) + 1
        homeDao.insertItem(
            HomeItemEntity(pageId = pageId, type = HomeItemType.APP.name, refId = appKey, position = position),
        )
        true
    }

    suspend fun removeItem(itemId: Long) = database.withTransaction {
        val item = homeDao.itemById(itemId) ?: return@withTransaction
        homeDao.deleteItem(itemId)
        compactPage(item.pageId)
    }

    suspend fun savePageItems(pageId: Long, drafts: List<HomeItemDraft>) = database.withTransaction {
        homeDao.clearPage(pageId)
        homeDao.insertItems(
            drafts.mapIndexed { index, draft ->
                HomeItemEntity(
                    pageId = pageId,
                    type = draft.type.name,
                    refId = draft.refId,
                    position = index,
                    colSpan = draft.colSpan,
                    rowSpan = draft.rowSpan,
                    widgetId = draft.widgetId,
                )
            },
        )
    }

    suspend fun moveItem(itemId: Long, targetPageId: Long, targetPosition: Int) = database.withTransaction {
        val item = homeDao.itemById(itemId) ?: return@withTransaction
        homeDao.moveItem(itemId, targetPageId, targetPosition.coerceAtLeast(0))
        compactPage(item.pageId)
        if (targetPageId != item.pageId) compactPage(targetPageId)
    }

    private suspend fun compactPage(pageId: Long) {
        homeDao.itemsForPage(pageId).forEachIndexed { index, item ->
            if (item.position != index) homeDao.updateItem(item.copy(position = index))
        }
    }

    suspend fun createFolder(name: String, style: FolderStyle, appKeys: List<String>, pageId: Long): Long =
        database.withTransaction {
            val folderId = folderDao.insertFolder(FolderEntity(name = name, style = style.name))
            folderDao.insertFolderApps(
                appKeys.distinct().mapIndexed { index, key -> FolderAppEntity(folderId, key, index) },
            )
            val position = (homeDao.itemsForPage(pageId).maxOfOrNull { it.position } ?: -1) + 1
            homeDao.insertItem(
                HomeItemEntity(
                    pageId = pageId,
                    type = HomeItemType.FOLDER.name,
                    refId = folderId.toString(),
                    position = position,
                ),
            )
            folderId
        }

    suspend fun renameFolder(folderId: Long, name: String, style: FolderStyle? = null) {
        val folder = folderDao.folder(folderId) ?: return
        folderDao.updateFolder(folder.copy(name = name, style = style?.name ?: folder.style))
    }

    suspend fun addAppToFolder(folderId: Long, appKey: String): Boolean {
        val existing = folderDao.appsInFolder(folderId)
        if (existing.any { it.appKey == appKey }) return false
        folderDao.insertFolderApps(listOf(FolderAppEntity(folderId, appKey, existing.size)))
        return true
    }

    suspend fun removeAppFromFolder(folderId: Long, appKey: String) {
        folderDao.removeApp(folderId, appKey)
        folderDao.appsInFolder(folderId).forEachIndexed { index, app ->
            if (app.position != index) {
                folderDao.insertFolderApps(listOf(app.copy(position = index)))
            }
        }
    }

    suspend fun deleteFolder(folderId: Long) = database.withTransaction {
        folderDao.folder(folderId)?.let { folderDao.deleteFolder(it) }
        homeDao.deleteFolderItems(folderId.toString())
    }

    suspend fun saveDock(appKeys: List<String>) = database.withTransaction {
        dockDao.clear()
        dockDao.insertAll(appKeys.distinct().mapIndexed { index, key -> DockShortcutEntity(position = index, appKey = key) })
    }

    suspend fun addWidget(
        pageId: Long,
        appWidgetId: Int,
        providerKey: String,
        packageName: String,
        label: String,
        colSpan: Int,
        rowSpan: Int,
    ) = database.withTransaction {
        val position = (homeDao.itemsForPage(pageId).maxOfOrNull { it.position } ?: -1) + 1
        widgetDao.insert(
            WidgetConfigurationEntity(
                pageId = pageId,
                appWidgetId = appWidgetId,
                providerKey = providerKey,
                packageName = packageName,
                label = label,
                colSpan = colSpan,
                rowSpan = rowSpan,
                position = position,
            ),
        )
        homeDao.insertItem(
            HomeItemEntity(
                pageId = pageId,
                type = HomeItemType.WIDGET.name,
                refId = providerKey,
                position = position,
                colSpan = colSpan,
                rowSpan = rowSpan,
                widgetId = appWidgetId,
            ),
        )
    }

    suspend fun removeWidget(appWidgetId: Int) = database.withTransaction {
        homeDao.itemsOnce().filter { it.widgetId == appWidgetId }.forEach { item ->
            homeDao.deleteItem(item.id)
            compactPage(item.pageId)
        }
        widgetDao.deleteByWidgetId(appWidgetId)
    }

    suspend fun resizeItem(itemId: Long, colSpan: Int, rowSpan: Int) {
        homeDao.resizeItem(itemId, colSpan.coerceIn(2, 6), rowSpan.coerceIn(1, 4))
    }

    suspend fun savePageOrdering(pageId: Long, items: List<HomeItem>) {
        savePageItems(
            pageId = pageId,
            drafts = items.map { item ->
                HomeItemDraft(
                    type = item.type,
                    refId = item.refId,
                    widgetId = item.widgetId,
                    colSpan = item.colSpan,
                    rowSpan = item.rowSpan,
                )
            },
        )
    }

    suspend fun itemCount(pageId: Long): Int = homeDao.itemCount(pageId)

    suspend fun pagesCount(): Int = homeDao.pageCount()

    suspend fun itemsOnce(): List<HomeItemEntity> = homeDao.itemsOnce()
}
