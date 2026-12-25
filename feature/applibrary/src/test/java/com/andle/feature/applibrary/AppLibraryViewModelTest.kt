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
}
