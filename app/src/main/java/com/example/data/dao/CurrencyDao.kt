package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.model.CurrencyEntity
import com.example.model.CurrencyWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface CurrencyDao {
  @Query(
    """
    SELECT cur.*, COUNT(a.id) AS accountCount
    FROM currencies cur
    LEFT JOIN accounts a ON a.currencyId = cur.id
    GROUP BY cur.id
    ORDER BY cur.isDefault DESC, cur.sortOrder ASC, cur.id ASC
    """
  )
  fun getAllCurrenciesWithCount(): Flow<List<CurrencyWithCount>>

  @Query("SELECT * FROM currencies ORDER BY isDefault DESC, sortOrder ASC, id ASC")
  fun getAllCurrencies(): Flow<List<CurrencyEntity>>

  @Query("SELECT * FROM currencies WHERE isDefault = 1 LIMIT 1")
  fun getDefaultCurrency(): Flow<CurrencyEntity?>

  @Query("SELECT * FROM currencies WHERE id = :currencyId LIMIT 1")
  fun getCurrencyById(currencyId: Long): Flow<CurrencyEntity?>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCurrency(currency: CurrencyEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertCurrencies(currencies: List<CurrencyEntity>)

  @Update
  suspend fun updateCurrency(currency: CurrencyEntity)

  @Query("UPDATE currencies SET isDefault = 0")
  suspend fun clearDefaultCurrency()

  @Query("UPDATE currencies SET isDefault = 1 WHERE id = :currencyId")
  suspend fun markCurrencyAsDefault(currencyId: Long)

  @Transaction
  suspend fun setDefaultCurrency(currencyId: Long) {
    clearDefaultCurrency()
    markCurrencyAsDefault(currencyId)
  }

  @Delete
  suspend fun deleteCurrency(currency: CurrencyEntity)
}
