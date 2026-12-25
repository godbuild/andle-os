package com.andle.core.common.layout

import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomePageItems

/**
 * Pure home-layout transformations shared by the Home view model and JVM unit tests.
 *
 * A page stores both hosted widgets and app/folder tiles in one ordered list. Widgets are drawn
 * as full rows above the icon grid, so every operation that addresses "tile #n" works on the
 * tile subset and keeps widgets ahead of the grid.
 */
object HomeLayoutOps {

    fun isTile(item: HomeItem): Boolean = item.type == HomeItemType.APP || item.type == HomeItemType.FOLDER

    fun isWidget(item: HomeItem): Boolean = item.type == HomeItemType.WIDGET && item.widgetId != null

    /** App and folder tiles in display order, without hosted widgets. */
    fun tiles(items: List<HomeItem>): List<HomeItem> = items.filter(::isTile)

    /** Hosted widgets in display order. */
    fun widgets(items: List<HomeItem>): List<HomeItem> = items.filter(::isWidget)

    /** Reorders tiles by tile index; hosted widgets stay above the grid. */
    fun reorderTiles(items: List<HomeItem>, fromTile: Int, toTile: Int): List<HomeItem> {
        val tileList = tiles(items).toMutableList()
        if (fromTile !in tileList.indices || toTile !in tileList.indices || fromTile == toTile) return items
        val moved = tileList.removeAt(fromTile)
        tileList.add(toTile, moved)
        return widgets(items) + tileList
    }

    /** Removes the app tiles for [appKeys], for example after they were placed in a folder. */
    fun removeApps(items: List<HomeItem>, appKeys: Set<String>): List<HomeItem> =
        items.filterNot { it.type == HomeItemType.APP && it.refId in appKeys }

    /** Removes the folder tile with [folderId]. */
    fun removeFolderTile(items: List<HomeItem>, folderId: Long): List<HomeItem> =
        items.filterNot { it.type == HomeItemType.FOLDER && it.refId == folderId.toString() }

    /** Returns [items] plus a folder tile, or null when that folder is already on the page. */
    fun addFolderTile(items: List<HomeItem>, folderId: Long, pageId: Long, newItemId: Long): List<HomeItem>? {
        if (items.any { it.type == HomeItemType.FOLDER && it.refId == folderId.toString() }) return null
        return items + HomeItem(
            id = newItemId,
            pageId = pageId,
            type = HomeItemType.FOLDER,
            refId = folderId.toString(),
            position = nextPosition(items),
        )
    }

    /** Appends an app tile, or returns null when the app is already on the page. */
    fun addAppTile(items: List<HomeItem>, appKey: String, pageId: Long, newItemId: Long): List<HomeItem>? {
        if (items.any { it.type == HomeItemType.APP && it.refId == appKey }) return null
        return items + HomeItem(
            id = newItemId,
            pageId = pageId,
            type = HomeItemType.APP,
            refId = appKey,
            position = nextPosition(items),
        )
    }

    /** Moves [itemId] from the source page to the end of the target page. */
    fun moveItemToPage(
        sourceItems: List<HomeItem>,
        targetItems: List<HomeItem>,
        itemId: Long,
        targetPageId: Long,
    ): Pair<List<HomeItem>, List<HomeItem>>? {
        val moving = sourceItems.firstOrNull { it.id == itemId } ?: return null
        if (sourceItems === targetItems) return null
        val updatedSource = sourceItems.filterNot { it.id == itemId }
        val updatedTarget = targetItems + moving.copy(
            pageId = targetPageId,
            position = (targetItems.maxOfOrNull { it.position } ?: -1) + 1,
        )
        return updatedSource to updatedTarget
    }

    /** Moves a widget one slot earlier (direction < 0) or later (direction > 0) among the page's widgets. */
    fun moveWidget(items: List<HomeItem>, itemId: Long, direction: Int): List<HomeItem> {
        val widgetList = widgets(items).toMutableList()
        val from = widgetList.indexOfFirst { it.id == itemId }
        if (from < 0 || direction == 0) return items
        val to = (from + if (direction < 0) -1 else 1).coerceIn(0, widgetList.lastIndex)
        if (to == from) return items
        val moved = widgetList.removeAt(from)
        widgetList.add(to, moved)
        return widgetList + tiles(items)
    }

    /** Toggles a widget between a two-column span and the full grid width. */
    fun toggleWidgetWidth(items: List<HomeItem>, itemId: Long, columns: Int): List<HomeItem> {
        val safeColumns = columns.coerceAtLeast(1)
        return items.map { item ->
            if (item.id == itemId && isWidget(item)) {
                val isFullWidth = item.colSpan >= safeColumns
                item.copy(colSpan = if (isFullWidth) 2.coerceAtMost(safeColumns) else safeColumns)
            } else {
                item
            }
        }
    }

    /** Toggles a widget between one row high and two rows high. */
    fun toggleWidgetHeight(items: List<HomeItem>, itemId: Long): List<HomeItem> =
        items.map { item ->
            if (item.id == itemId && isWidget(item)) {
                item.copy(rowSpan = if (item.rowSpan >= 2) 1 else 2)
            } else {
                item
            }
        }

    /** Adds [item] as a widget, replacing any existing entry for the same app widget id. */
    fun upsertWidget(items: List<HomeItem>, item: HomeItem): List<HomeItem> =
        items.filterNot { isWidget(it) && it.widgetId == item.widgetId } + item

    /** Removes the hosted widget with [appWidgetId]. */
    fun removeWidget(items: List<HomeItem>, appWidgetId: Int): List<HomeItem> =
        items.filterNot { isWidget(it) && it.widgetId == appWidgetId }

    /** Next free page index. */
    fun nextPageIndex(pages: List<HomePageItems>): Int = (pages.maxOfOrNull { it.page.index } ?: -1) + 1

    /** Pages without [pageId]; returns an empty list when it is the only page left. */
    fun removePage(pages: List<HomePageItems>, pageId: Long): List<HomePageItems> =
        if (pages.size <= 1) emptyList() else renumber(pages.filterNot { it.page.id == pageId })

    /** Moves the page with [pageId] to [toIndex] and renumbers all pages. */
    fun movePage(pages: List<HomePageItems>, pageId: Long, toIndex: Int): List<HomePageItems> {
        val from = pages.indexOfFirst { it.page.id == pageId }
        if (from < 0) return pages
        val target = toIndex.coerceIn(0, pages.lastIndex)
        if (target == from) return pages
        val list = pages.toMutableList()
        val moved = list.removeAt(from)
        list.add(target, moved)
        return renumber(list)
    }

    /** Trimmed folder name with a safe fallback. */
    fun normalizeFolderName(raw: String, fallback: String = "Folder"): String =
        raw.trim().ifEmpty { fallback }

    private fun nextPosition(items: List<HomeItem>): Int = (items.maxOfOrNull { it.position } ?: -1) + 1

    private fun renumber(pages: List<HomePageItems>): List<HomePageItems> =
        pages.mapIndexed { index, page -> page.copy(page = page.page.copy(index = index)) }
}
