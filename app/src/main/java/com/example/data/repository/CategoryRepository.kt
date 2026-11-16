package com.example.data.repository

import com.example.data.dao.CategoryDao
import com.example.model.CategoryEntity
import com.example.model.CategoryWithCount
import kotlinx.coroutines.flow.Flow

class CategoryRepository(private val categoryDao: CategoryDao) {

  val allCategoriesWithCount: Flow<List<CategoryWithCount>> =
    categoryDao.getAllCategoriesWithCount()

  val enabledCategories: Flow<List<CategoryEntity>> =
    categoryDao.getEnabledCategories()

  val allCategories: Flow<List<CategoryEntity>> =
    categoryDao.getAllCategories()

  fun getCategoryById(categoryId: Long): Flow<CategoryEntity?> =
    categoryDao.getCategoryById(categoryId)

  suspend fun insertCategory(name: String, sortOrder: Int = 0): Long {
    return categoryDao.insertCategory(
      CategoryEntity(
        name = name.trim(),
        isEnabled = true,
        sortOrder = sortOrder,
        isSystemDefault = false,
      )
    )
  }

  suspend fun updateCategory(category: CategoryEntity) {
    categoryDao.updateCategory(category)
  }

  suspend fun setCategoryEnabled(categoryId: Long, enabled: Boolean) {
    categoryDao.setCategoryEnabled(categoryId, enabled)
  }

  suspend fun deleteCategory(category: CategoryEntity) {
    categoryDao.deleteCategory(category)
  }
}
