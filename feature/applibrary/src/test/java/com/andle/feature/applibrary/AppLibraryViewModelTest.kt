package com.andle.feature.applibrary

import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.HomeLayout
import com.andle.core.common.model.InstalledApp
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.data.repository.CategoryRepository
import com.andle.core.data.repository.HomeRepository
import com.andle.platform.apps.AppRepository
import com.andle.platform.apps.UsageStatsRepository
import com.andle.platform.system.PermissionRepository
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLibraryViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private val apps = listOf(
        InstalledApp("com.example.alpha", "com.example.alpha.Main", "Alpha Notes", AppCategory.OTHER, false),
        InstalledApp("com.example.beta", "com.example.beta.Main", "Beta Chat", AppCategory.COMMUNICATION, false),
    )

    private lateinit var appRepository: AppRepository
    private lateinit var categoryRepository: CategoryRepository
    private lateinit var usageStatsRepository: UsageStatsRepository
    private lateinit var preferencesRepository: AndlePreferencesRepository
    private lateinit var homeRepository: HomeRepository
    private lateinit var permissionRepository: PermissionRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        appRepository = mockk(relaxed = true)
        every { appRepository.installedApps } returns flowOf(apps)
        categoryRepository = mockk(relaxed = true)
        every { categoryRepository.corrections } returns flowOf(
            mapOf("com.example.alpha" to AppCategory.PRODUCTIVITY),
        )
        usageStatsRepository = mockk(relaxed = true)
        every { usageStatsRepository.hasUsageAccess() } returns false
        preferencesRepository = mockk(relaxed = true)
        every { preferencesRepository.preferences } returns flowOf(AndlePreferences())
        homeRepository = mockk(relaxed = true)
        every { homeRepository.layout } returns flowOf(HomeLayout())
        permissionRepository = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = AppLibraryViewModel(
        appRepository = appRepository,
        categoryRepository = categoryRepository,
        usageStatsRepository = usageStatsRepository,
        preferencesRepository = preferencesRepository,
        homeRepository = homeRepository,
        permissionRepository = permissionRepository,
    )

    @Test
    fun `user corrections override automatic categories`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val collectJob = launch { viewModel.state.collect { } }
        runCurrent()

        val state = viewModel.state.value
        assertTrue(state.loaded)
        val productivity = state.groups.firstOrNull { it.category == AppCategory.PRODUCTIVITY }
        assertEquals(listOf("Alpha Notes"), productivity?.apps?.map { it.label })
        assertTrue(state.groups.none { group -> group.category == AppCategory.OTHER })
        collectJob.cancel()
    }

    @Test
    fun `search query filters by label`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val collectJob = launch { viewModel.state.collect { } }
        runCurrent()

        viewModel.setQuery("beta")
        runCurrent()

        val state = viewModel.state.value
        assertEquals("beta", state.query)
        assertEquals(listOf("Beta Chat"), state.searchResults.map { it.label })
        collectJob.cancel()
    }

    @Test
    fun `setting a correction persists through the category repository`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val beta = apps.last()

        viewModel.setCorrection(beta, AppCategory.EDUCATION)
        runCurrent()

        coVerify { categoryRepository.setCorrection("com.example.beta", AppCategory.EDUCATION) }
    }

    @Test
    fun `search matches package names by default`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val collectJob = launch { viewModel.state.collect { } }
        runCurrent()

        viewModel.setQuery("com.example.beta")
        runCurrent()

        assertEquals(listOf("Beta Chat"), viewModel.state.value.searchResults.map { it.label })
        collectJob.cancel()
    }

    @Test
    fun `package name search can be turned off in preferences`() = runTest(dispatcher) {
        every { preferencesRepository.preferences } returns flowOf(AndlePreferences(searchMatchesPackages = false))
        val viewModel = createViewModel()
        val collectJob = launch { viewModel.state.collect { } }
        runCurrent()

        viewModel.setQuery("com.example.beta")
        runCurrent()
        assertTrue(viewModel.state.value.searchResults.isEmpty())

        viewModel.setQuery("beta")
        runCurrent()
        assertEquals(listOf("Beta Chat"), viewModel.state.value.searchResults.map { it.label })
        collectJob.cancel()
    }

    @Test
    fun `recents and suggestions stay empty without usage access`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val collectJob = launch { viewModel.state.collect { } }
        runCurrent()

        val state = viewModel.state.value
        assertTrue(state.recentApps.isEmpty())
        assertTrue(state.suggestions.isEmpty())
        collectJob.cancel()
    }

    @Test
    fun `recent apps appear when usage access is granted`() = runTest(dispatcher) {
        val now = System.currentTimeMillis()
        every { usageStatsRepository.hasUsageAccess() } returns true
        io.mockk.coEvery { usageStatsRepository.refresh(any(), any()) } returns listOf(
            com.andle.core.common.model.AppUsageStat("com.example.beta", 5, now - 1_000),
            com.andle.core.common.model.AppUsageStat("com.example.alpha", 1, now - 50_000),
        )
        val viewModel = createViewModel()
        val collectJob = launch { viewModel.state.collect { } }
        runCurrent()

        val state = viewModel.state.value
        assertEquals("Beta Chat", state.recentApps.first().label)
        assertTrue(state.suggestions.any { it.label == "Beta Chat" })
        collectJob.cancel()
    }
}
