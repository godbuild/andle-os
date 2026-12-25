package com.andle.core.common

import com.andle.core.common.backup.AndleBackup
import com.andle.core.common.backup.BackupCategoryCorrection
import com.andle.core.common.backup.BackupDockShortcut
import com.andle.core.common.backup.BackupFolder
import com.andle.core.common.backup.BackupItem
import com.andle.core.common.backup.BackupJson
import com.andle.core.common.backup.BackupPage
import com.andle.core.common.backup.BackupPreferences
import com.andle.core.common.backup.BackupTheme
import com.andle.core.common.gestures.BackAction
import com.andle.core.common.gestures.GestureContext
import com.andle.core.common.gestures.HomeGesture
import com.andle.core.common.gestures.HomeGestureInterpreter
import com.andle.core.common.layout.GridMath
import com.andle.core.common.layout.HomeLayoutOps
import com.andle.core.common.model.DockSide
import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomePage
import com.andle.core.common.model.HomePageItems
import com.andle.core.common.notifications.GroupableNotification
import com.andle.core.common.notifications.NotificationGrouper
import com.andle.core.common.setup.SetupStep
import com.andle.core.common.setup.SetupSteps
import com.andle.core.common.sidedock.SideDockDirective
import com.andle.core.common.sidedock.SideDockRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun app(id: Long, key: String, position: Int, pageId: Long = 1L) = HomeItem(
    id = id,
    pageId = pageId,
    type = HomeItemType.APP,
    refId = key,
    position = position,
)

private fun folder(id: Long, folderId: Long, position: Int, pageId: Long = 1L) = HomeItem(
    id = id,
    pageId = pageId,
    type = HomeItemType.FOLDER,
    refId = folderId.toString(),
    position = position,
)

private fun widget(id: Long, appWidgetId: Int, position: Int, pageId: Long = 1L, colSpan: Int = 2, rowSpan: Int = 1) =
    HomeItem(
        id = id,
        pageId = pageId,
        type = HomeItemType.WIDGET,
        refId = null,
        position = position,
        colSpan = colSpan,
        rowSpan = rowSpan,
        widgetId = appWidgetId,
    )

class HomeLayoutOpsTest {

    @Test
    fun `reordering tiles never swaps hosted widgets`() {
        val items = listOf(
            widget(1, 100, 0),
            app(2, "a/A", 1),
            app(3, "b/B", 2),
            app(4, "c/C", 3),
        )
        val reordered = HomeLayoutOps.reorderTiles(items, fromTile = 0, toTile = 2)

        assertEquals(HomeItemType.WIDGET, reordered.first().type)
        assertEquals(listOf("b/B", "c/C", "a/A"), HomeLayoutOps.tiles(reordered).map { it.refId })
        assertEquals(1, HomeLayoutOps.widgets(reordered).size)
    }

    @Test
    fun `reordering tiles keeps the grid stable for out of range indices`() {
        val items = listOf(app(1, "a/A", 0), app(2, "b/B", 1))
        assertEquals(items, HomeLayoutOps.reorderTiles(items, fromTile = -1, toTile = 5))
        assertEquals(items, HomeLayoutOps.reorderTiles(items, fromTile = 1, toTile = 1))
    }

    @Test
    fun `adding an app ignores duplicates and appends new tiles`() {
        val items = listOf(app(1, "a/A", 0))
        assertNull(HomeLayoutOps.addAppTile(items, "a/A", pageId = 1, newItemId = 9))

        val added = HomeLayoutOps.addAppTile(items, "b/B", pageId = 1, newItemId = 9)
        assertNotNull(added)
        assertEquals(listOf("a/A", "b/B"), added!!.map { it.refId })
        assertEquals(1, added.last().position)
    }

    @Test
    fun `folder creation removes member apps and appends a folder tile`() {
        val items = listOf(app(1, "a/A", 0), app(2, "b/B", 1), app(3, "c/C", 2))
        val remaining = HomeLayoutOps.removeApps(items, setOf("a/A", "b/B"))
        assertEquals(listOf("c/C"), remaining.map { it.refId })

        val withFolder = HomeLayoutOps.addFolderTile(remaining, folderId = 7, pageId = 1, newItemId = 11)
        assertNotNull(withFolder)
        assertEquals(HomeItemType.FOLDER, withFolder!!.last().type)
        assertEquals("7", withFolder.last().refId)
        assertEquals(3, withFolder.last().position)
    }

    @Test
    fun `folder tiles are not duplicated and can be removed`() {
        val items = listOf(app(1, "a/A", 0), folder(2, 7, 1))
        assertNull(HomeLayoutOps.addFolderTile(items, folderId = 7, pageId = 1, newItemId = 12))
        assertEquals(listOf(app(1, "a/A", 0)), HomeLayoutOps.removeFolderTile(items, 7))
    }

    @Test
    fun `folder names are trimmed with a fallback`() {
        assertEquals("Social", HomeLayoutOps.normalizeFolderName("  Social  "))
        assertEquals("Folder", HomeLayoutOps.normalizeFolderName("   "))
        assertEquals("My apps", HomeLayoutOps.normalizeFolderName("", fallback = "My apps"))
    }

    @Test
    fun `moving an app between pages appends it to the target page`() {
        val source = listOf(app(1, "a/A", 0, pageId = 1), app(2, "b/B", 1, pageId = 1))
        val target = listOf(app(3, "c/C", 0, pageId = 2))
        val result = HomeLayoutOps.moveItemToPage(source, target, itemId = 1, targetPageId = 2)
        assertNotNull(result)
        val (newSource, newTarget) = result!!
        assertEquals(listOf("b/B"), newSource.map { it.refId })
        assertEquals(listOf("c/C", "a/A"), newTarget.map { it.refId })
        assertEquals(2L, newTarget.last().pageId)
        assertEquals(1, newTarget.last().position)
        assertNull(HomeLayoutOps.moveItemToPage(source, target, itemId = 99, targetPageId = 2))
    }

    @Test
    fun `widgets can be added removed resized and reordered`() {
        val items = listOf(widget(1, 100, 0, colSpan = 4, rowSpan = 1), widget(2, 101, 1, colSpan = 2, rowSpan = 1))

        val added = HomeLayoutOps.upsertWidget(items, widget(3, 102, 2, colSpan = 2, rowSpan = 1))
        assertEquals(listOf(100, 101, 102), HomeLayoutOps.widgets(added).map { it.widgetId })

        val replaced = HomeLayoutOps.upsertWidget(added, widget(3, 101, 2, colSpan = 4, rowSpan = 2))
        assertEquals(3, HomeLayoutOps.widgets(replaced).size)
        assertEquals(1, HomeLayoutOps.widgets(replaced).count { it.widgetId == 101 })
        val updated = HomeLayoutOps.widgets(replaced).single { it.widgetId == 101 }
        assertEquals(4, updated.colSpan)
        assertEquals(2, updated.rowSpan)

        val removed = HomeLayoutOps.removeWidget(replaced, 100)
        assertEquals(listOf(102, 101), HomeLayoutOps.widgets(removed).map { it.widgetId })
    }

    @Test
    fun `widget width toggles between two columns and full width`() {
        val items = listOf(widget(1, 100, 0, colSpan = 2))
        val wide = HomeLayoutOps.toggleWidgetWidth(items, itemId = 1, columns = 4)
        assertEquals(4, wide.single().colSpan)
        val narrow = HomeLayoutOps.toggleWidgetWidth(wide, itemId = 1, columns = 4)
        assertEquals(2, narrow.single().colSpan)
        assertEquals(items, HomeLayoutOps.toggleWidgetWidth(items, itemId = 77, columns = 4))
    }

    @Test
    fun `widget height toggles between one and two rows`() {
        val items = listOf(widget(1, 100, 0, rowSpan = 1))
        val tall = HomeLayoutOps.toggleWidgetHeight(items, itemId = 1)
        assertEquals(2, tall.single().rowSpan)
        assertEquals(1, HomeLayoutOps.toggleWidgetHeight(tall, itemId = 1).single().rowSpan)
    }

    @Test
    fun `widgets move within the widget area only`() {
        val items = listOf(
            widget(1, 100, 0),
            app(2, "a/A", 1),
            widget(3, 101, 2),
        )
        val moved = HomeLayoutOps.moveWidget(items, itemId = 1, direction = 1)
        assertEquals(listOf(101, 100), HomeLayoutOps.widgets(moved).map { it.widgetId })
        assertEquals(listOf("a/A"), HomeLayoutOps.tiles(moved).map { it.refId })
        assertEquals(items, HomeLayoutOps.moveWidget(items, itemId = 1, direction = -1))
    }

    @Test
    fun `pages can be added reordered and removed but one always remains`() {
        val pages = listOf(
            HomePageItems(HomePage(1, 0), listOf(app(1, "a/A", 0, 1))),
            HomePageItems(HomePage(2, 1), listOf(app(2, "b/B", 0, 2))),
            HomePageItems(HomePage(3, 2), emptyList()),
        )
        assertEquals(3, HomeLayoutOps.nextPageIndex(pages))

        val moved = HomeLayoutOps.movePage(pages, pageId = 3, toIndex = 0)
        assertEquals(listOf(3L, 1L, 2L), moved.map { it.page.id })
        assertEquals(listOf(0, 1, 2), moved.map { it.page.index })

        val removed = HomeLayoutOps.removePage(pages, pageId = 3)
        assertEquals(listOf(1L, 2L), removed.map { it.page.id })
        assertEquals(listOf(0, 1), removed.map { it.page.index })

        val single = listOf(pages.first())
        assertTrue(HomeLayoutOps.removePage(single, pageId = 1).isEmpty())
    }
}

class HomeGestureInterpreterTest {

    private val root = GestureContext()

    @Test
    fun `quick swipe up on the home page opens the app library`() {
        assertEquals(
            HomeGesture.OPEN_APP_LIBRARY,
            HomeGestureInterpreter.onSwipeUp(root, distanceDp = 80f, heldForMillis = 90),
        )
    }

    @Test
    fun `small swipes do nothing`() {
        assertEquals(HomeGesture.NONE, HomeGestureInterpreter.onSwipeUp(root, distanceDp = 20f, heldForMillis = 500))
    }

    @Test
    fun `swipe up and hold opens recents`() {
        assertEquals(
            HomeGesture.OPEN_RECENTS,
            HomeGestureInterpreter.onSwipeUp(root, distanceDp = 90f, heldForMillis = HomeGestureInterpreter.HOLD_MILLIS + 10),
        )
    }

    @Test
    fun `swipe up returns home when a page folder or edit mode is open`() {
        assertEquals(
            HomeGesture.GO_HOME,
            HomeGestureInterpreter.onSwipeUp(root.copy(currentPage = 2), 80f, 90),
        )
        assertEquals(
            HomeGesture.GO_HOME,
            HomeGestureInterpreter.onSwipeUp(root.copy(editMode = true), 80f, 90),
        )
        assertEquals(
            HomeGesture.GO_HOME,
            HomeGestureInterpreter.onSwipeUp(root.copy(folderOpen = true), 80f, 90),
        )
    }

    @Test
    fun `swipe up closes the panel instead of opening recents`() {
        assertEquals(
            HomeGesture.GO_HOME,
            HomeGestureInterpreter.onSwipeUp(root.copy(panelOpen = true), 80f, 900),
        )
    }

    @Test
    fun `pull down opens the panel only from the top zone`() {
        assertEquals(
            HomeGesture.OPEN_PANEL,
            HomeGestureInterpreter.onSwipeDown(root, startYDp = 60f, distanceDp = 70f),
        )
        assertEquals(
            HomeGesture.NONE,
            HomeGestureInterpreter.onSwipeDown(root, startYDp = 300f, distanceDp = 70f),
        )
        assertEquals(
            HomeGesture.NONE,
            HomeGestureInterpreter.onSwipeDown(root, startYDp = 60f, distanceDp = 10f),
        )
        assertEquals(
            HomeGesture.NONE,
            HomeGestureInterpreter.onSwipeDown(root.copy(folderOpen = true), startYDp = 60f, distanceDp = 70f),
        )
    }

    @Test
    fun `edge swipe from either side triggers back`() {
        assertEquals(HomeGesture.BACK, HomeGestureInterpreter.onEdgeSwipe(root, fromLeftEdge = true, inwardDistanceDp = 60f))
        assertEquals(HomeGesture.BACK, HomeGestureInterpreter.onEdgeSwipe(root, fromLeftEdge = false, inwardDistanceDp = 60f))
        assertEquals(HomeGesture.NONE, HomeGestureInterpreter.onEdgeSwipe(root, fromLeftEdge = true, inwardDistanceDp = 12f))
    }

    @Test
    fun `edge swipe skips the edge used by the side dock`() {
        val dockRight = root.copy(sideDockEnabled = true, sideDockSide = DockSide.RIGHT)
        assertEquals(HomeGesture.NONE, HomeGestureInterpreter.onEdgeSwipe(dockRight, fromLeftEdge = false, inwardDistanceDp = 80f))
        assertEquals(HomeGesture.BACK, HomeGestureInterpreter.onEdgeSwipe(dockRight, fromLeftEdge = true, inwardDistanceDp = 80f))

        val dockLeft = root.copy(sideDockEnabled = true, sideDockSide = DockSide.LEFT)
        assertEquals(HomeGesture.NONE, HomeGestureInterpreter.onEdgeSwipe(dockLeft, fromLeftEdge = true, inwardDistanceDp = 80f))
        assertEquals(HomeGesture.BACK, HomeGestureInterpreter.onEdgeSwipe(dockLeft, fromLeftEdge = false, inwardDistanceDp = 80f))
    }

    @Test
    fun `back closes the topmost layer first`() {
        assertEquals(BackAction.NONE, HomeGestureInterpreter.backAction(root))
        assertEquals(BackAction.CLOSE_PANEL, HomeGestureInterpreter.backAction(root.copy(panelOpen = true, recentsOpen = true)))
        assertEquals(BackAction.CLOSE_RECENTS, HomeGestureInterpreter.backAction(root.copy(recentsOpen = true, folderOpen = true)))
        assertEquals(BackAction.CLOSE_FOLDER, HomeGestureInterpreter.backAction(root.copy(folderOpen = true, editMode = true)))
        assertEquals(BackAction.EXIT_EDIT, HomeGestureInterpreter.backAction(root.copy(editMode = true, currentPage = 2)))
        assertEquals(BackAction.GO_HOME_PAGE, HomeGestureInterpreter.backAction(root.copy(currentPage = 2)))
    }
}

private data class TestNotification(
    override val key: String,
    override val groupKey: String?,
    override val isGroupSummary: Boolean = false,
    override val timestamp: Long,
) : GroupableNotification

class NotificationGrouperTest {

    @Test
    fun `grouped notifications collapse per group newest first`() {
        val list = listOf(
            TestNotification("a1", groupKey = "chat", timestamp = 10),
            TestNotification("b1", groupKey = "mail", timestamp = 30),
            TestNotification("chat-summary", groupKey = "chat", isGroupSummary = true, timestamp = 40),
            TestNotification("a2", groupKey = "chat", timestamp = 50),
        )
        val groups = NotificationGrouper.group(list, grouping = true)
        assertEquals(2, groups.size)
        assertEquals(listOf("a2", "a1"), groups.first().map { it.key })
        assertEquals(listOf("b1"), groups.last().map { it.key })
    }

    @Test
    fun `ungrouped notifications keep their original order`() {
        val list = listOf(
            TestNotification("a", groupKey = null, timestamp = 1),
            TestNotification("b", groupKey = null, timestamp = 2),
            TestNotification("c", groupKey = null, timestamp = 3),
        )
        val groups = NotificationGrouper.group(list, grouping = false)
        assertEquals(listOf(listOf("a"), listOf("b"), listOf("c")), groups.map { g -> g.map { it.key } })
    }

    @Test
    fun `summary-only groups still show the summary`() {
        val list = listOf(TestNotification("summary", groupKey = "chat", isGroupSummary = true, timestamp = 5))
        val groups = NotificationGrouper.group(list, grouping = true)
        assertEquals(listOf("summary"), groups.single().map { it.key })
    }
}

class SetupStepsTest {

    @Test
    fun `setup assistant has nine ordered steps`() {
        assertEquals(9, SetupSteps.count)
        assertEquals(SetupStep.WELCOME, SetupSteps.all.first())
        assertEquals(SetupStep.COMPLETE, SetupSteps.all.last())
        assertEquals("Welcome", SetupSteps.title(0))
        assertEquals("You're set", SetupSteps.title(8))
    }

    @Test
    fun `navigation clamps to valid steps and keeps progress bounded`() {
        assertEquals(1, SetupSteps.next(0))
        assertEquals(8, SetupSteps.next(8))
        assertEquals(0, SetupSteps.previous(0))
        assertEquals(7, SetupSteps.previous(8))
        assertEquals(8, SetupSteps.clamp(42))
        assertEquals(0, SetupSteps.clamp(-3))
        assertFalse(SetupSteps.canGoBack(0))
        assertTrue(SetupSteps.canGoBack(1))
        assertTrue(SetupSteps.isFirst(0))
        assertTrue(SetupSteps.isLast(8))
        assertEquals(0f, SetupSteps.progress(0), 0.001f)
        assertEquals(1f, SetupSteps.progress(8), 0.001f)
        assertEquals(0.5f, SetupSteps.progress(4), 0.001f)
    }
}

class SideDockRulesTest {

    @Test
    fun `side dock never starts without overlay permission`() {
        assertEquals(SideDockDirective.KEEP, SideDockRules.directive(enabled = true, overlayAllowed = false, running = false))
        assertEquals(SideDockDirective.START, SideDockRules.directive(enabled = true, overlayAllowed = true, running = false))
        assertEquals(SideDockDirective.KEEP, SideDockRules.directive(enabled = true, overlayAllowed = true, running = true))
    }

    @Test
    fun `side dock stops when disabled or when permission is revoked`() {
        assertEquals(SideDockDirective.STOP, SideDockRules.directive(enabled = false, overlayAllowed = true, running = true))
        assertEquals(SideDockDirective.STOP, SideDockRules.directive(enabled = true, overlayAllowed = false, running = true))
        assertEquals(SideDockDirective.KEEP, SideDockRules.directive(enabled = false, overlayAllowed = false, running = false))
    }

    @Test
    fun `handle transparency follows visibility and auto hide`() {
        assertEquals(0f, SideDockRules.handleAlpha(handleVisible = false, autoHide = false), 0.001f)
        assertEquals(0.55f, SideDockRules.handleAlpha(handleVisible = true, autoHide = true), 0.001f)
        assertEquals(1f, SideDockRules.handleAlpha(handleVisible = true, autoHide = false), 0.001f)
    }

    @Test
    fun `shortcut capacity adapts to screen height and survives bad density`() {
        assertEquals(6, SideDockRules.maxShortcuts(screenHeightPx = 480, dockWidthDp = 64, density = 1f))
        assertEquals(8, SideDockRules.maxShortcuts(screenHeightPx = 2400, dockWidthDp = 64, density = 3f))
        assertEquals(1, SideDockRules.maxShortcuts(screenHeightPx = 480, dockWidthDp = 64, density = 0f))
    }
}

class GridMathDeviceMatrixTest {

    private val screens = listOf(
        320f to 560f, // compact phone
        360f to 640f,
        393f to 760f, // 6.1" phone
        412f to 860f,
        480f to 880f, // folded / tablet
    )

    @Test
    fun `no configuration on any screen size produces overlapping icons`() {
        for ((screenWidth, screenHeight) in screens) {
            val availableWidth = screenWidth - 24f
            val availableHeight = screenHeight - 300f
            for (columns in 3..6) {
                for (iconSize in listOf(40, 56, 76)) {
                    for (spacing in listOf(0, 6, 24)) {
                        for (labels in listOf(true, false)) {
                            val spec = GridMath.gridSpec(
                                availableWidthDp = availableWidth,
                                availableHeightDp = availableHeight,
                                columns = columns,
                                configuredRows = 0,
                                iconSizeDp = iconSize,
                                horizontalSpacingDp = spacing,
                                verticalSpacingDp = spacing,
                                showLabels = labels,
                                otherSectionsHeightDp = 0f,
                            )
                            val usedWidth = spec.columns * spec.cellWidthDp + spec.horizontalSpacingDp * (spec.columns - 1)
                            assertTrue(
                                "cols $columns on $screenWidth dp overflowed: $usedWidth",
                                usedWidth <= availableWidth + 0.5f,
                            )
                            assertTrue(
                                "icon ${spec.iconSizeDp} exceeds cell ${spec.cellWidthDp}",
                                spec.iconSizeDp <= spec.cellWidthDp,
                            )
                            assertTrue(spec.rows >= 2)
                            assertEquals(spec.columns * spec.rows, spec.itemsPerPage)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `icon resizing changes the displayed size on roomy screens`() {
        val small = GridMath.gridSpec(360f, 600f, 4, 0, 40, 6, 10, true, 0f)
        val large = GridMath.gridSpec(360f, 600f, 4, 0, 76, 6, 10, true, 0f)
        assertTrue(large.iconSizeDp > small.iconSizeDp)
        assertEquals(76f, large.iconSizeDp, 0.01f)
    }

    @Test
    fun `grid changes alter items per page`() {
        val fourColumns = GridMath.gridSpec(360f, 700f, 4, 0, 56, 6, 10, true, 0f)
        val fiveColumns = GridMath.gridSpec(360f, 700f, 5, 0, 56, 6, 10, true, 0f)
        assertTrue(fiveColumns.itemsPerPage > fourColumns.itemsPerPage)
    }

    @Test
    fun `dock capacity adapts to width`() {
        assertEquals(5, GridMath.dockCapacity(320f, 56f, 8f))
        assertEquals(6, GridMath.dockCapacity(480f, 52f, 8f))
        assertEquals(4, GridMath.dockCapacity(0f, 56f, 8f))
    }
}

class FullBackupRoundTripTest {

    @Test
    fun `home layout folders dock themes corrections and preferences survive a round trip`() {
        val backup = AndleBackup(
            appVersion = "1.1.0",
            exportedAt = 42L,
            preferences = BackupPreferences(
                themeMode = "DARK",
                accentId = "custom:112233,223344",
                iconSizeDp = 64,
                gridColumns = 5,
                showIconLabels = false,
                navigationMode = "THREE_BUTTON",
                quickSettingsOrder = "wifi,brightness,settings",
                sideDockEnabled = true,
                sideDockSide = "LEFT",
                sideDockShortcuts = "[\"a/A\",\"b/B\"]",
                smartStackOrder = "weather,clock",
                reduceMotion = true,
                searchMatchesPackages = false,
            ),
            pages = listOf(BackupPage(0), BackupPage(1)),
            items = listOf(
                BackupItem(pageIndex = 0, type = "APP", refId = "a/A", position = 0, colSpan = 1, rowSpan = 1),
                BackupItem(pageIndex = 0, type = "FOLDER", refId = "1", position = 1),
                BackupItem(pageIndex = 1, type = "APP", refId = "b/B", position = 0),
            ),
            folders = listOf(BackupFolder(name = "Social", style = "SOLID", appKeys = listOf("c/C", "d/D"))),
            dock = listOf(BackupDockShortcut(position = 0, appKey = "b/B")),
            themes = listOf(BackupTheme("Night", "andle", "DARK", "technical", 80, 7L)),
            categoryCorrections = listOf(BackupCategoryCorrection("com.example.alpha", "PRODUCTIVITY")),
        )

        val encoded = BackupJson.encode(backup)
        val decoded = BackupJson.decode(encoded).getOrThrow()

        assertEquals(backup, decoded)
        assertEquals(2, decoded.pages.size)
        assertEquals(3, decoded.items.size)
        assertEquals("Social", decoded.folders.single().name)
        assertEquals(listOf("c/C", "d/D"), decoded.folders.single().appKeys)
        assertEquals("b/B", decoded.dock.single().appKey)
        assertEquals("Night", decoded.themes.single().name)
        assertEquals("PRODUCTIVITY", decoded.categoryCorrections.single().category)
        assertTrue(decoded.preferences.reduceMotion)
        assertFalse(decoded.preferences.searchMatchesPackages)
    }

    @Test
    fun `backup never contains notification contents or usage history`() {
        val text = BackupJson.encode(AndleBackup())
        listOf("notificationText", "notificationTitle", "usageHistory", "packageUsage").forEach { forbidden ->
            assertFalse("Backup unexpectedly contains $forbidden", text.contains(forbidden, ignoreCase = true))
        }
    }

    @Test
    fun `older backups without the new preferences still load with defaults`() {
        val raw = """{"schema":1,"appVersion":"1.0.0","preferences":{"accentId":"ocean","gridColumns":5}}"""
        val decoded = BackupJson.decode(raw)
        assertTrue(decoded.isSuccess)
        assertFalse(decoded.getOrThrow().preferences.reduceMotion)
        assertTrue(decoded.getOrThrow().preferences.searchMatchesPackages)
    }
}
