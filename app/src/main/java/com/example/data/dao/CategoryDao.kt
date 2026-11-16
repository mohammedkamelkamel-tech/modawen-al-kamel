package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.model.CategoryEntity
import com.example.model.CategoryWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
  @Query(
    """
    SELECT c.*, COUNT(a.id) AS accountCount
    FROM categories c
    LEFT JOIN accounts a ON a.categoryId = c.id
    GROUP BY c.id
    ORDER BY c.sortOrder ASC, c.id ASC
    """
  )
  fun getAllCategoriesWithCount(): Flow<List<CategoryWithCount>>

  @Query("SELECT * FROM categories WHERE isEnabled = 1 ORDER BY sortOrder ASC, id ASC")
  fun getEnabledCategories(): Flow<List<CategoryEntity>>

  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
  fun getAllCategories(): Flow<List<CategoryEntity>>

  @Query("SELECT * FROM categories WHERE id = :categoryId LIMIT 1")
  fun getCategoryById(categoryId: Long): Flow<CategoryEntity?>

  @Query("SELECT COUNT(*) FROM categories")
  suspend fun getCategoryCount(): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCategory(category: CategoryEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertCategories(categories: List<CategoryEntity>)

  @Update
  suspend fun updateCategory(category: CategoryEntity)

  @Query("UPDATE categories SET isEnabled = :enabled WHERE id = :categoryId")
  suspend fun setCategoryEnabled(categoryId: Long, enabled: Boolean)

  @Delete
  suspend fun deleteCategory(category: CategoryEntity)
}
