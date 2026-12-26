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
import com.andle.core.common.conceal.VaultCrypto
import com.andle.core.common.conceal.VaultSecretRules
import com.andle.core.common.dynamicbar.BarActivity
import com.andle.core.common.dynamicbar.BarActivityKind
import com.andle.core.common.dynamicbar.ChargingIndicator
import com.andle.core.common.dynamicbar.DynamicBarPlanner
import com.andle.core.common.dynamicport.DynamicPortPlanner
import com.andle.core.common.model.WidgetRotation
import com.andle.core.common.dynamicport.PortEvent
import com.andle.core.common.dynamicport.PortEventType
import com.andle.core.common.gestures.BackAction
import com.andle.core.common.gestures.GestureContext
import com.andle.core.common.gestures.HomeGesture
import com.andle.core.common.gestures.HomeGestureInterpreter
import com.andle.core.common.layout.GridMath
import com.andle.core.common.layout.HomeLayoutOps
import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomePage
import com.andle.core.common.model.HomePageItems
import com.andle.core.common.notifications.ClearableNotification
import com.andle.core.common.notifications.GroupableNotification
import com.andle.core.common.notifications.NotificationClearPlan
import com.andle.core.common.notifications.NotificationDismissGuard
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
    fun `swipe up on the home page opens the app drawer`() {
        assertEquals(
            HomeGesture.OPEN_APP_DRAWER,
            HomeGestureInterpreter.onSwipeUp(root, distanceDp = 80f),
        )
    }

    @Test
    fun `small swipes do nothing`() {
        assertEquals(HomeGesture.NONE, HomeGestureInterpreter.onSwipeUp(root, distanceDp = 20f))
    }

    @Test
    fun `a long swipe up has no recents behaviour because recents was removed`() {
        assertEquals(HomeGesture.OPEN_APP_DRAWER, HomeGestureInterpreter.onSwipeUp(root, distanceDp = 400f))
        assertFalse(HomeGesture.entries.any { it.name.contains("RECENTS") })
        assertFalse(BackAction.entries.any { it.name.contains("RECENTS") })
    }

    @Test
    fun `swipe up returns home when a page folder edit mode or the drawer is open`() {
        assertEquals(
            HomeGesture.GO_HOME,
            HomeGestureInterpreter.onSwipeUp(root.copy(currentPage = 2), 80f),
        )
        assertEquals(
            HomeGesture.GO_HOME,
            HomeGestureInterpreter.onSwipeUp(root.copy(editMode = true), 80f),
        )
        assertEquals(
            HomeGesture.GO_HOME,
            HomeGestureInterpreter.onSwipeUp(root.copy(folderOpen = true), 80f),
        )
        assertEquals(
            HomeGesture.NONE,
            HomeGestureInterpreter.onSwipeUp(root.copy(drawerOpen = true), 80f),
        )
    }

    @Test
    fun `an upward swipe must not be dominated by sideways travel`() {
        assertFalse(HomeGestureInterpreter.isUpwardSwipe(verticalDp = 90f, horizontalDp = 120f))
        assertTrue(HomeGestureInterpreter.isUpwardSwipe(verticalDp = 90f, horizontalDp = 60f))
        assertTrue(HomeGestureInterpreter.isUpwardSwipe(verticalDp = 90f, horizontalDp = -60f))
        assertFalse(HomeGestureInterpreter.isUpwardSwipe(verticalDp = -90f, horizontalDp = 0f))
    }

    @Test
    fun `the notification and control centres were removed from home gestures`() {
        assertEquals(listOf("NONE", "GO_HOME", "OPEN_APP_DRAWER"), HomeGesture.entries.map { it.name })
    }

    @Test
    fun `two finger swipe up opens Conceal only with two pointers and enough distance`() {
        assertTrue(HomeGestureInterpreter.isConcealSwipe(pointerCount = 2, distanceDp = 80f))
        assertFalse(HomeGestureInterpreter.isConcealSwipe(pointerCount = 1, distanceDp = 200f))
        assertFalse(HomeGestureInterpreter.isConcealSwipe(pointerCount = 2, distanceDp = 20f))
    }

    @Test
    fun `back closes the topmost layer first`() {
        assertEquals(BackAction.NONE, HomeGestureInterpreter.backAction(root))
        assertEquals(BackAction.CLOSE_DRAWER, HomeGestureInterpreter.backAction(root.copy(drawerOpen = true)))
        assertEquals(BackAction.CLOSE_PANEL, HomeGestureInterpreter.backAction(root.copy(panelOpen = true, folderOpen = true)))
        assertEquals(BackAction.CLOSE_FOLDER, HomeGestureInterpreter.backAction(root.copy(folderOpen = true, editMode = true)))
        assertEquals(BackAction.EXIT_EDIT, HomeGestureInterpreter.backAction(root.copy(editMode = true, currentPage = 2)))
        assertEquals(BackAction.GO_HOME_PAGE, HomeGestureInterpreter.backAction(root.copy(currentPage = 2)))
    }
}

private data class TestNotification(
    override val key: String,
    override val packageName: String = "com.example.chat",
    override val groupKey: String?,
    override val isGroupSummary: Boolean = false,
    override val timestamp: Long,
    override val isClearable: Boolean = true,
) : ClearableNotification

class NotificationGrouperTest {

    @Test
    fun `notifications are grouped by application newest first`() {
        val list = listOf(
            TestNotification("a1", packageName = "com.chat", groupKey = "chat", timestamp = 10),
            TestNotification("b1", packageName = "com.mail", groupKey = "mail", timestamp = 30),
            TestNotification("chat-summary", packageName = "com.chat", groupKey = "chat", isGroupSummary = true, timestamp = 40),
            TestNotification("a2", packageName = "com.chat", groupKey = "chat-2", timestamp = 50),
        )
        val groups = NotificationGrouper.group(list, grouping = true)
        assertEquals(2, groups.size)
        assertEquals(listOf("a2", "a1"), groups.first().map { it.key })
        assertEquals(listOf("b1"), groups.last().map { it.key })
        assertTrue(NotificationGrouper.group(list, grouping = true).first().all { it.packageName == "com.chat" })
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

class NotificationDismissSyncTest {

    private val items = listOf(
        TestNotification("chat:1", packageName = "com.chat", groupKey = "chat", timestamp = 10),
        TestNotification("chat:2", packageName = "com.chat", groupKey = "chat", timestamp = 20),
        TestNotification("chat:summary", packageName = "com.chat", groupKey = "chat", isGroupSummary = true, timestamp = 25),
        TestNotification("music:ongoing", packageName = "com.music", groupKey = null, timestamp = 30, isClearable = false),
    )

    @Test
    fun `dismissing one child keeps the group summary while other children remain`() {
        assertEquals(setOf("chat:1"), NotificationClearPlan.dismissKeys(items, "chat:1"))
    }

    @Test
    fun `dismissing the last child also removes the now empty summary`() {
        // chat:1 is already gone, so chat:2 is the last child of the group.
        val remaining = listOf(items[1], items[2], items[3])
        assertEquals(setOf("chat:2", "chat:summary"), NotificationClearPlan.dismissKeys(remaining, "chat:2"))
    }

    @Test
    fun `dismissing a summary cancels every clearable child`() {
        assertEquals(
            setOf("chat:1", "chat:2", "chat:summary"),
            NotificationClearPlan.dismissKeys(items, "chat:summary"),
        )
    }

    @Test
    fun `ongoing notifications are never dismissed`() {
        assertTrue(NotificationClearPlan.dismissKeys(items, "music:ongoing").isEmpty())
        assertEquals(setOf("chat:1", "chat:2", "chat:summary"), NotificationClearPlan.clearAllKeys(items))
    }

    @Test
    fun `a dismissed notification stays hidden until its app posts it again`() {
        val guard = NotificationDismissGuard()
        guard.rememberDismissed(setOf("mail:7"), mapOf("mail:7" to 1_000L))

        // A stale activeNotifications snapshot still contains the same posting.
        assertTrue(guard.isSuppressed("mail:7", 1_000L))
        assertFalse(guard.isSuppressed("mail:7", 2_000L))

        // Reposting clears the dismissal; the fresh notification is shown.
        guard.onPosted("mail:7", 2_000L)
        assertFalse(guard.isSuppressed("mail:7", 2_000L))
        assertFalse(guard.isSuppressed("other:1", 1_000L))
    }
}

class DynamicPortPlannerTest {

    private fun event(
        id: String,
        type: PortEventType,
        timestamp: Long = 0L,
        expiresAt: Long = 0L,
    ) = PortEvent(id = id, type = type, title = id, timestamp = timestamp, expiresAt = expiresAt)

    @Test
    fun `the highest priority live event owns the bar`() {
        val events = listOf(
            event("charge", PortEventType.CHARGING, timestamp = 900),
            event("maps", PortEventType.NAVIGATION, timestamp = 10),
            event("media", PortEventType.MEDIA, timestamp = 500),
            event("call", PortEventType.CALL, timestamp = 1),
        )
        assertEquals("call", DynamicPortPlanner.primary(events)?.id)
        assertEquals(3, DynamicPortPlanner.secondaryCount(events))
        assertEquals(listOf("call", "maps", "media", "charge"), DynamicPortPlanner.prioritised(events).map { it.id })
    }

    @Test
    fun `timer stopwatch and unlock event types were removed completely`() {
        val names = PortEventType.entries.map { it.name }
        assertFalse("TIMER" in names)
        assertFalse("STOPWATCH" in names)
        assertFalse("UNLOCK" in names)
        assertFalse("SCREEN_RECORDING" in names)
    }

    @Test
    fun `transient notification peeks expire while persistent ones stay`() {
        val now = 1_000L
        val events = listOf(
            event("media", PortEventType.MEDIA),
            event("peek", PortEventType.NOTIFICATION, timestamp = 900, expiresAt = 1_500),
        )
        assertTrue(DynamicPortPlanner.isPeeking(events, now))
        assertEquals(listOf("media", "peek"), DynamicPortPlanner.active(events, now).map { it.id })
        assertFalse(DynamicPortPlanner.isPeeking(events, now + 600))
        assertEquals(listOf("media"), DynamicPortPlanner.active(events, now + 600).map { it.id })
    }

    @Test
    fun `battery progress and percent are formatted for the bar`() {
        assertEquals(0.42f, DynamicPortPlanner.batteryProgress(42), 0.001f)
        assertEquals("42%", DynamicPortPlanner.percent(42))
        assertEquals("100%", DynamicPortPlanner.percent(140))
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
    fun `shortcut capacity never drops below the five visible slots and caps at fourteen`() {
        assertTrue(SideDockRules.maxShortcuts(screenHeightPx = 480, dockWidthDp = 64, density = 1f) in 5..14)
        assertEquals(11, SideDockRules.maxShortcuts(screenHeightPx = 2400, dockWidthDp = 64, density = 3f))
        assertEquals(14, SideDockRules.maxShortcuts(screenHeightPx = 100000, dockWidthDp = 64, density = 1f))
        assertEquals(5, SideDockRules.maxShortcuts(screenHeightPx = 480, dockWidthDp = 64, density = 0f))
    }

    @Test
    fun `four apps are visible and the plus button sits in the fifth slot`() {
        assertEquals(4, SideDockRules.DEFAULT_VISIBLE_APPS)
        assertEquals(5, SideDockRules.VISIBLE_SLOTS)
        assertEquals(4, SideDockRules.plusSlot(4))
        assertEquals(5, SideDockRules.slotCount(4))
        assertEquals(5, SideDockRules.visibleSlots(SideDockRules.slotCount(4)))
    }

    @Test
    fun `thirteen apps show the plus button in the remaining slot and fourteen hide it`() {
        assertTrue(SideDockRules.showsPlusButton(13))
        assertEquals(13, SideDockRules.plusSlot(13))
        assertEquals(14, SideDockRules.slotCount(13))
        assertEquals(5, SideDockRules.visibleSlots(SideDockRules.slotCount(13)))
        assertFalse(SideDockRules.showsPlusButton(14))
        assertEquals(-1, SideDockRules.plusSlot(14))
        assertEquals(14, SideDockRules.slotCount(14))
    }

    @Test
    fun `removing an app restores the plus button and capacity is fourteen`() {
        val full = (1..14).map { "app$it" }
        assertNull(SideDockRules.addApp(full, "app15"))
        assertEquals(14, SideDockRules.addApp((1..13).map { "app$it" }, "app14")?.size)
        val afterRemoval = SideDockRules.removeApp(full, "app3")
        assertEquals(13, afterRemoval.size)
        assertTrue(SideDockRules.showsPlusButton(afterRemoval.size))
        assertNull(SideDockRules.addApp(afterRemoval, "app4"))
        assertEquals("app2", SideDockRules.moveApp(listOf("app1", "app2", "app3"), 1, 0).first())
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

class DynamicBarPlannerTest {

    private fun activity(
        id: String,
        kind: BarActivityKind,
        count: Int = 0,
        countLabel: String = "",
        updatedAt: Long = 0L,
    ) = BarActivity(id = id, kind = kind, title = id, count = count, countLabel = countLabel, updatedAt = updatedAt)

    @Test
    fun `activities are ordered hotspot notifications music charging`() {
        val ordered = DynamicBarPlanner.ordered(
            listOf(
                activity("charging", BarActivityKind.CHARGING),
                activity("music", BarActivityKind.MUSIC),
                activity("notif", BarActivityKind.NOTIFICATIONS),
                activity("hotspot", BarActivityKind.HOTSPOT),
            ),
        )
        assertEquals(listOf("hotspot", "notif", "music", "charging"), ordered.map { it.id })
    }

    @Test
    fun `several live activities switch automatically and wrap around`() {
        val list = listOf(
            activity("hotspot", BarActivityKind.HOTSPOT),
            activity("music", BarActivityKind.MUSIC),
            activity("charging", BarActivityKind.CHARGING),
        )
        assertTrue(DynamicBarPlanner.hasMultiple(list))
        assertEquals("music", DynamicBarPlanner.nextId("hotspot", list))
        assertEquals("charging", DynamicBarPlanner.nextId("music", list))
        assertEquals("hotspot", DynamicBarPlanner.nextId("charging", list))
        assertNull(DynamicBarPlanner.nextId(null, emptyList()))
    }

    @Test
    fun `the right side shows a count for notifications or hotspot and nothing for music art`() {
        assertEquals("4", DynamicBarPlanner.rightLabel(activity("n", BarActivityKind.NOTIFICATIONS, count = 4)))
        assertEquals("", DynamicBarPlanner.rightLabel(activity("m", BarActivityKind.MUSIC)))
        assertEquals("3", DynamicBarPlanner.rightLabel(activity("h", BarActivityKind.HOTSPOT, count = 3, countLabel = "3")))
        assertEquals("84%", DynamicBarPlanner.rightLabel(activity("c", BarActivityKind.CHARGING, countLabel = "84%")))
    }

    @Test
    fun `charging covers charging fully charged low battery plug and unplug`() {
        assertEquals(ChargingIndicator.CHARGING, DynamicBarPlanner.chargingIndicator(52, plugged = true, charging = true))
        assertEquals(ChargingIndicator.FULL, DynamicBarPlanner.chargingIndicator(100, plugged = true, charging = false))
        assertEquals(ChargingIndicator.PLUGGED, DynamicBarPlanner.chargingIndicator(80, plugged = true, charging = false))
        assertEquals(ChargingIndicator.LOW, DynamicBarPlanner.chargingIndicator(12, plugged = false, charging = false))
        assertEquals(ChargingIndicator.NONE, DynamicBarPlanner.chargingIndicator(80, plugged = false, charging = false))
        assertEquals("Fully charged", DynamicBarPlanner.chargingTitle(ChargingIndicator.FULL))
    }
}

class SmartStackRotationTest {

    @Test
    fun `five minute rotation is offered before fifteen minutes`() {
        val names = WidgetRotation.selectable.map { it.name }
        assertTrue(names.indexOf("MINUTES_5") < names.indexOf("MINUTES_15"))
        assertEquals(300, WidgetRotation.MINUTES_5.intervalSeconds)
        assertEquals(900, WidgetRotation.MINUTES_15.intervalSeconds)
    }
}

class VaultCryptoTest {

    @Test
    fun `a secret derives a stable key and verifies without storing the secret`() {
        val salt = VaultCrypto.newSalt()
        val key = VaultCrypto.deriveKey("1234", salt, iterations = 1_000)
        val verifier = VaultCrypto.verifier(key)
        assertTrue(VaultCrypto.matches(VaultCrypto.deriveKey("1234", salt, iterations = 1_000), verifier))
        assertFalse(VaultCrypto.matches(VaultCrypto.deriveKey("4321", salt, iterations = 1_000), verifier))
        assertFalse(verifier.contains("1234"))
    }

    @Test
    fun `sealed content round trips and rejects the wrong key and tampering`() {
        val salt = VaultCrypto.newSalt()
        val key = VaultCrypto.deriveKey("123456", salt, iterations = 1_000)
        val wrong = VaultCrypto.deriveKey("654321", salt, iterations = 1_000)
        val plain = "concealed secret".toByteArray()
        val sealed = VaultCrypto.seal(plain, key)
        assertFalse(sealed.contentEquals(plain))
        assertTrue(VaultCrypto.open(sealed, key).contentEquals(plain))
        assertFalse(runCatching { VaultCrypto.open(sealed, wrong) }.isSuccess)
        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0xFF).toByte() }
        assertFalse(runCatching { VaultCrypto.open(tampered, key) }.isSuccess)
    }

    @Test
    fun `pin and pattern rules reject weak entries`() {
        assertTrue(VaultSecretRules.isValidPin("1234"))
        assertFalse(VaultSecretRules.isValidPin("12"))
        assertFalse(VaultSecretRules.isValidPin("12ab"))
        assertTrue(VaultSecretRules.isValidPattern("1235"))
        assertFalse(VaultSecretRules.isValidPattern("123"))
        assertFalse(VaultSecretRules.isValidPattern("1123"))
    }
}
