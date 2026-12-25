package com.andle.feature.home

import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.DockSide
import com.andle.core.common.model.DockShortcut
import com.andle.core.common.model.FolderStyle
import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomeLayout
import com.andle.core.common.model.HomePage
import com.andle.core.common.model.HomePageItems
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.PermissionState
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.repository.CategoryRepository
import com.andle.core.data.repository.HomeItemDraft
import com.andle.core.data.repository.HomeRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.apps.UsageStatsRepository
import com.andle.platform.model.SystemStatus
import com.andle.platform.sidedock.SideDockController
import com.andle.platform.system.PermissionRepository
import com.andle.platform.system.SplitScreenManager
import com.andle.platform.system.SystemStatusRepository
import com.andle.platform.weather.WeatherRepository
import com.andle.platform.widgets.WidgetHostManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private val page = HomePage(id = 1L, index = 0)
    private val widgetA = HomeItem(
        id = 10, pageId = 1L, type = HomeItemType.WIDGET, refId = null, position = 0, colSpan = 2, rowSpan = 1, widgetId = 500,
    )
    private val appA = HomeItem(id = 11, pageId = 1L, type = HomeItemType.APP, refId = "a/A", position = 1)
    private val appB = HomeItem(id = 12, pageId = 1L, type = HomeItemType.APP, refId = "b/B", position = 2)

    private lateinit var appRepository: AppRepository
    private lateinit var homeRepository: HomeRepository
    private lateinit var categoryRepository: CategoryRepository
    private lateinit var usageStatsRepository: UsageStatsRepository
    private lateinit var preferencesRepository: AndlePreferencesRepository
    private lateinit var systemStatusRepository: SystemStatusRepository
    private lateinit var weatherRepository: WeatherRepository
    private lateinit var permissionRepository: PermissionRepository
    private lateinit var widgetHostManager: WidgetHostManager
    private lateinit var sideDockController: SideDockController
    private lateinit var splitScreenManager: SplitScreenManager

    private val layoutFlow = MutableStateFlow(
        HomeLayout(
            pages = listOf(HomePageItems(page, listOf(widgetA, appA, appB))),
            folders = emptyMap(),
            dock = listOf(DockShortcut(1L, 0, "a/A")),
        ),
    )
    private val prefsFlow = MutableStateFlow(AndlePreferences())
    private val dockRunning = MutableStateFlow(false)
    private val savedPages = mutableListOf<Pair<Long, List<HomeItemDraft>>>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        appRepository = mockk(relaxed = true)
        every { appRepository.installedApps } returns MutableStateFlow(emptyList())
        every { appRepository.launchApp(any()) } returns true
        homeRepository = mockk(relaxed = true)
        every { homeRepository.layout } returns layoutFlow
        coEvery { homeRepository.savePageItems(any(), any()) } answers {
            savedPages += firstArg<Long>() to secondArg<List<HomeItemDraft>>()
        }
        categoryRepository = mockk(relaxed = true)
        every { categoryRepository.corrections } returns MutableStateFlow(emptyMap())
        usageStatsRepository = mockk(relaxed = true)
        every { usageStatsRepository.stats } returns MutableStateFlow(emptyList())
        preferencesRepository = mockk(relaxed = true)
        every { preferencesRepository.preferences } returns prefsFlow
        systemStatusRepository = mockk(relaxed = true)
        every { systemStatusRepository.statusFlow() } returns MutableStateFlow(SystemStatus())
        weatherRepository = mockk(relaxed = true)
        every { weatherRepository.weather } returns MutableStateFlow(null)
        permissionRepository = mockk(relaxed = true)
        every { permissionRepository.current() } returns PermissionState()
        widgetHostManager = mockk(relaxed = true)
        sideDockController = mockk(relaxed = true)
        every { sideDockController.canDrawOverlays() } returns false
        every { sideDockController.running } returns dockRunning
        splitScreenManager = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = HomeViewModel(
        appRepository = appRepository,
        homeRepository = homeRepository,
        categoryRepository = categoryRepository,
        usageStatsRepository = usageStatsRepository,
        preferencesRepository = preferencesRepository,
        systemStatusRepository = systemStatusRepository,
        weatherRepository = weatherRepository,
        permissionRepository = permissionRepository,
        widgetHostManager = widgetHostManager,
        sideDockController = sideDockController,
        splitScreenManager = splitScreenManager,
    )

    @Test
    fun `reordering tiles on a page with a widget keeps the widget above the grid`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.reorderPage(pageId = 1L, fromTile = 0, toTile = 1)

        assertEquals(1, savedPages.size)
        val drafts = savedPages.single().second
        assertEquals(HomeItemType.WIDGET, drafts.first().type)
        assertEquals(500, drafts.first().widgetId)
        assertEquals(listOf("b/B", "a/A"), drafts.drop(1).map { it.refId })
    }

    @Test
    fun `reordering tiles with identical indices does not persist`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.reorderPage(pageId = 1L, fromTile = 1, toTile = 1)
        assertTrue(savedPages.isEmpty())
    }

    @Test
    fun `widget width and height resizes persist`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.toggleWidgetWidth(itemId = 10L, columns = 4)
        viewModel.toggleWidgetHeight(itemId = 10L)

        assertEquals(2, savedPages.size)
        assertEquals(4, savedPages[0].second.first().colSpan)
        assertEquals(2, savedPages[1].second.first().rowSpan)
    }

    @Test
    fun `widgets move within the widget area and stay above the grid`() = runTest(dispatcher) {
        val widgetB = HomeItem(
            id = 13, pageId = 1L, type = HomeItemType.WIDGET, refId = null, position = 3, colSpan = 2, rowSpan = 1, widgetId = 501,
        )
        layoutFlow.value = layoutFlow.value.copy(
            pages = listOf(HomePageItems(page, listOf(widgetA, appA, appB, widgetB))),
        )
        val viewModel = createViewModel()

        viewModel.moveWidget(itemId = 10L, direction = 1)

        val drafts = savedPages.single().second
        assertEquals(listOf(501, 500), drafts.take(2).map { it.widgetId })
        assertEquals(listOf("a/A", "b/B"), drafts.drop(2).map { it.refId })
    }

    @Test
    fun `moving a widget that is already first does not persist`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.moveWidget(itemId = 10L, direction = -1)
        assertTrue(savedPages.isEmpty())
    }

    @Test
    fun `removing a widget persists through the repository and releases the host id`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.removeWidget(500)

        coVerify { homeRepository.removeWidget(500) }
        verify { widgetHostManager.deleteWidget(500) }
    }

    @Test
    fun `creating a folder requires two or more selected apps`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.createFolder(listOf("a/A"))
        assertTrue(savedPages.isEmpty())
        assertTrue(viewModel.uiState.value.message?.contains("at least two") == true)

        viewModel.createFolder(listOf("a/A", "b/B"))

        assertEquals(1, savedPages.size)
        assertEquals(listOf(HomeItemType.WIDGET), savedPages.single().second.map { it.type })
        coVerify {
            homeRepository.createFolder(
                name = "Folder 1",
                style = FolderStyle.GLASS,
                appKeys = listOf("a/A", "b/B"),
                pageId = 1L,
            )
        }
    }

    @Test
    fun `renaming a folder trims the name and falls back when blank`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.renameFolder(7L, "  Social  ")
        viewModel.renameFolder(7L, "   ")

        coVerify(exactly = 1) { homeRepository.renameFolder(7L, "Social") }
        coVerify(exactly = 1) { homeRepository.renameFolder(7L, "Folder") }
    }

    @Test
    fun `removing an app from home keeps it installed and updates the page`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.removeFromHome("a/A")

        val drafts = savedPages.single().second
        assertEquals(listOf(HomeItemType.WIDGET, HomeItemType.APP), drafts.map { it.type })
        assertEquals("b/B", drafts.last().refId)
        verify(exactly = 0) { appRepository.launchApp(any()) }
        assertTrue(viewModel.uiState.value.message?.contains("still installed") == true)
    }

    @Test
    fun `adding an app to home reports duplicate apps without crashing`() = runTest(dispatcher) {
        val app = InstalledApp("c.example", "c.example.Main", "Gamma", AppCategory.UTILITIES, false)
        coEvery { homeRepository.addAppToPage(1L, app.appKey) } returns true
        val viewModel = createViewModel()

        viewModel.addAppToHome(app)

        coVerify { homeRepository.addAppToPage(1L, app.appKey) }
        assertTrue(viewModel.uiState.value.message?.contains("added") == true)
    }

    @Test
    fun `launching a missing app reports a message instead of crashing`() = runTest(dispatcher) {
        every { appRepository.launchApp(any()) } returns false
        val viewModel = createViewModel()

        viewModel.launchApp("missing/app")

        assertTrue(viewModel.uiState.value.message?.contains("couldn't be opened") == true)
    }

    @Test
    fun `adding a dock shortcut is refused when the dock is full`() = runTest(dispatcher) {
        layoutFlow.value = layoutFlow.value.copy(
            dock = (0..5).map { index -> DockShortcut(index.toLong(), index, "pkg$index/Main") },
        )
        val viewModel = createViewModel()
        val app = InstalledApp("new.example", "new.example.Main", "New", AppCategory.OTHER, false)

        viewModel.addToDock(app)

        coVerify(exactly = 0) { homeRepository.saveDock(any()) }
        assertTrue(viewModel.uiState.value.message?.contains("up to 6") == true)
    }

    @Test
    fun `side dock does not start while overlay permission is denied`() = runTest(dispatcher) {
        prefsFlow.value = AndlePreferences(sideDockEnabled = true, sideDockSide = DockSide.RIGHT.name)
        every { sideDockController.canDrawOverlays() } returns false
        createViewModel()

        verify(exactly = 0) { sideDockController.start() }
    }

    @Test
    fun `side dock starts once overlay permission is granted and stops when disabled`() = runTest(dispatcher) {
        prefsFlow.value = AndlePreferences(sideDockEnabled = true)
        every { sideDockController.canDrawOverlays() } returns true
        every { sideDockController.start() } answers {
            dockRunning.value = true
            true
        }
        every { sideDockController.stop() } answers { dockRunning.value = false }
        createViewModel()

        verify(exactly = 1) { sideDockController.start() }

        prefsFlow.value = AndlePreferences(sideDockEnabled = false)
        verify(exactly = 1) { sideDockController.stop() }
        assertFalse(dockRunning.value)
    }
}
