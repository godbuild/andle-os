package com.andle.core.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HomeDao {
    @Query("SELECT * FROM home_pages ORDER BY pageIndex ASC")
    fun pages(): Flow<List<HomePageEntity>>

    @Query("SELECT * FROM home_items ORDER BY pageId ASC, position ASC")
    fun items(): Flow<List<HomeItemEntity>>

    @Query("SELECT * FROM home_pages ORDER BY pageIndex ASC")
    suspend fun pagesOnce(): List<HomePageEntity>

    @Query("SELECT * FROM home_items WHERE pageId = :pageId ORDER BY position ASC")
    suspend fun itemsForPage(pageId: Long): List<HomeItemEntity>

    @Query("SELECT * FROM home_items ORDER BY pageId ASC, position ASC")
    suspend fun itemsOnce(): List<HomeItemEntity>

    @Query("SELECT * FROM home_items WHERE id = :itemId")
    suspend fun itemById(itemId: Long): HomeItemEntity?

    @Query("DELETE FROM home_items")
    suspend fun clearAllItems()

    @Query("SELECT COUNT(*) FROM home_pages")
    suspend fun pageCount(): Int

    @Query("SELECT COUNT(*) FROM home_items WHERE pageId = :pageId")
    suspend fun itemCount(pageId: Long): Int

    @Insert
    suspend fun insertPage(page: HomePageEntity): Long

    @Update
    suspend fun updatePage(page: HomePageEntity)

    @Query("UPDATE home_pages SET pageIndex = :index WHERE id = :pageId")
    suspend fun updatePageIndex(pageId: Long, index: Int)

    @Delete
    suspend fun deletePage(page: HomePageEntity)

    @Insert
    suspend fun insertItem(item: HomeItemEntity): Long

    @Insert
    suspend fun insertItems(items: List<HomeItemEntity>)

    @Update
    suspend fun updateItem(item: HomeItemEntity)

    @Query("DELETE FROM home_items WHERE pageId = :pageId")
    suspend fun clearPage(pageId: Long)

    @Query("DELETE FROM home_items WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)

    @Query("DELETE FROM home_items WHERE type = 'FOLDER' AND refId = :folderId")
    suspend fun deleteFolderItems(folderId: String)

    @Query("UPDATE home_items SET pageId = :pageId, position = :position WHERE id = :itemId")
    suspend fun moveItem(itemId: Long, pageId: Long, position: Int)

    @Query("UPDATE home_items SET colSpan = :colSpan, rowSpan = :rowSpan WHERE id = :itemId")
    suspend fun resizeItem(itemId: Long, colSpan: Int, rowSpan: Int)

    @Query("DELETE FROM home_pages")
    suspend fun clearPages()
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY id ASC")
    fun folders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folder_apps ORDER BY position ASC")
    fun folderApps(): Flow<List<FolderAppEntity>>

    @Query("SELECT * FROM folder_apps WHERE folderId = :folderId ORDER BY position ASC")
    suspend fun appsInFolder(folderId: Long): List<FolderAppEntity>

    @Query("SELECT * FROM folders WHERE id = :folderId")
    suspend fun folder(folderId: Long): FolderEntity?

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    @Update
    suspend fun updateFolder(folder: FolderEntity)

    @Delete
    suspend fun deleteFolder(folder: FolderEntity)

    @Query("DELETE FROM folders")
    suspend fun clearFolders()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolderApps(apps: List<FolderAppEntity>)

    @Query("DELETE FROM folder_apps WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: Long)

    @Query("DELETE FROM folder_apps WHERE folderId = :folderId AND appKey = :appKey")
    suspend fun removeApp(folderId: Long, appKey: String)
}

@Dao
interface DockDao {
    @Query("SELECT * FROM dock_shortcuts ORDER BY position ASC")
    fun dock(): Flow<List<DockShortcutEntity>>

    @Query("SELECT COUNT(*) FROM dock_shortcuts")
    suspend fun count(): Int

    @Query("DELETE FROM dock_shortcuts")
    suspend fun clear()

    @Insert
    suspend fun insertAll(items: List<DockShortcutEntity>)
}

@Dao
interface ThemeDao {
    @Query("SELECT * FROM saved_themes ORDER BY createdAt DESC")
    fun themes(): Flow<List<SavedThemeEntity>>

    @Insert
    suspend fun insert(theme: SavedThemeEntity): Long

    @Delete
    suspend fun delete(theme: SavedThemeEntity)

    @Query("DELETE FROM saved_themes")
    suspend fun clear()
}

@Dao
interface WidgetDao {
    @Query("SELECT * FROM widget_configurations ORDER BY pageId ASC, position ASC")
    fun widgets(): Flow<List<WidgetConfigurationEntity>>

    @Insert
    suspend fun insert(config: WidgetConfigurationEntity): Long

    @Update
    suspend fun update(config: WidgetConfigurationEntity)

    @Query("DELETE FROM widget_configurations WHERE appWidgetId = :appWidgetId")
    suspend fun deleteByWidgetId(appWidgetId: Int)

    @Query("DELETE FROM widget_configurations WHERE pageId = :pageId")
    suspend fun clearPage(pageId: Long)

    @Query("DELETE FROM widget_configurations")
    suspend fun clear()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM user_category_corrections")
    fun corrections(): Flow<List<UserCategoryCorrectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCorrection(correction: UserCategoryCorrectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCorrections(corrections: List<UserCategoryCorrectionEntity>)

    @Query("DELETE FROM user_category_corrections WHERE packageName = :packageName")
    suspend fun deleteCorrection(packageName: String)

    @Query("DELETE FROM user_category_corrections")
    suspend fun clearCorrections()

    @Query("SELECT * FROM app_categories")
    fun categories(): Flow<List<ApplicationCategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(items: List<ApplicationCategoryEntity>)

    @Query("DELETE FROM app_categories")
    suspend fun clearCategories()
}
