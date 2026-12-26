package com.andle.core.data.repository

import com.andle.core.common.model.AppCategory
import com.andle.core.data.db.ApplicationCategoryEntity
import com.andle.core.data.db.CategoryDao
import com.andle.core.data.db.SavedThemeEntity
import com.andle.core.data.db.ThemeDao
import com.andle.core.data.db.UserCategoryCorrectionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepository @Inject constructor(
    private val categoryDao: CategoryDao,
) {
    /** User corrections keyed by package name. These always win over automatic classification. */
    val corrections: Flow<Map<String, AppCategory>> = categoryDao.corrections().map { list ->
        list.associate { it.packageName to AppCategory.fromKey(it.category) }
    }

    /** Cache of automatically classified packages. */
    val autoCategories: Flow<Map<String, AppCategory>> = categoryDao.categories().map { list ->
        list.filter { it.source == "auto" }.associate { it.packageName to AppCategory.fromKey(it.category) }
    }

    suspend fun setCorrection(packageName: String, category: AppCategory) {
        val now = System.currentTimeMillis()
        categoryDao.upsertCorrection(UserCategoryCorrectionEntity(packageName, category.key, now))
        categoryDao.upsertCategories(listOf(ApplicationCategoryEntity(packageName, category.key, "user", now)))
    }

    suspend fun clearCorrection(packageName: String) {
        categoryDao.deleteCorrection(packageName)
    }

    suspend fun cacheAutoCategories(entries: List<Pair<String, AppCategory>>) {
        if (entries.isEmpty()) return
        val now = System.currentTimeMillis()
        categoryDao.upsertCategories(entries.map { ApplicationCategoryEntity(it.first, it.second.key, "auto", now) })
    }

    suspend fun replaceCorrections(entries: List<Pair<String, AppCategory>>) {
        categoryDao.clearCorrections()
        val now = System.currentTimeMillis()
        categoryDao.upsertCorrections(entries.map { UserCategoryCorrectionEntity(it.first, it.second.key, now) })
        categoryDao.upsertCategories(entries.map { ApplicationCategoryEntity(it.first, it.second.key, "user", now) })
    }
}

@Singleton
class ThemeRepository @Inject constructor(
    private val themeDao: ThemeDao,
) {
    val themes: Flow<List<SavedThemeEntity>> = themeDao.themes()

    suspend fun saveTheme(
        name: String,
        paletteId: String,
        themeMode: String,
        fontId: String,
        transparency: Int,
        accentHex: String = "",
    ): Long = themeDao.insert(
        SavedThemeEntity(
            name = name.trim().ifEmpty { "Andle theme" },
            paletteId = paletteId,
            themeMode = themeMode,
            fontId = fontId,
            transparency = transparency,
            createdAt = System.currentTimeMillis(),
            accentHex = accentHex,
        ),
    )

    suspend fun deleteTheme(theme: SavedThemeEntity) = themeDao.delete(theme)
}
