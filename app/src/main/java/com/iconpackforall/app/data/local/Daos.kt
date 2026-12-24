package com.iconpackforall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomIconDao {
    @Query("SELECT * FROM custom_icons ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CustomIconEntity>>

    @Query("SELECT * FROM custom_icons WHERE isFavorite = 1 ORDER BY updatedAt DESC")
    fun observeFavorites(): Flow<List<CustomIconEntity>>

    @Query("SELECT * FROM custom_icons WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CustomIconEntity?

    @Query("SELECT * FROM custom_icons ORDER BY updatedAt DESC")
    suspend fun getAllSync(): List<CustomIconEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomIconEntity): Long

    @Query("UPDATE custom_icons SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM custom_icons WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ThemePresetDao {
    @Query("SELECT * FROM theme_presets ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ThemePresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ThemePresetEntity): Long

    @Query("SELECT * FROM theme_presets ORDER BY createdAt DESC")
    suspend fun getAllSync(): List<ThemePresetEntity>

    @Query("SELECT * FROM theme_presets WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): ThemePresetEntity?

    @Query("DELETE FROM theme_presets WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AppOverrideDao {
    @Query("SELECT * FROM app_overrides ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<AppOverrideEntity>>

    @Query("SELECT * FROM app_overrides WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): AppOverrideEntity?

    @Query("SELECT * FROM app_overrides")
    suspend fun getAllSync(): List<AppOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppOverrideEntity)

    @Query("DELETE FROM app_overrides WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}

@Dao
interface WidgetBindingDao {
    @Query("SELECT * FROM widget_bindings")
    fun observeAll(): Flow<List<WidgetBindingEntity>>

    @Query("SELECT * FROM widget_bindings")
    suspend fun getAllSync(): List<WidgetBindingEntity>

    @Query("SELECT * FROM widget_bindings WHERE appWidgetId = :widgetId LIMIT 1")
    suspend fun getById(widgetId: Int): WidgetBindingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WidgetBindingEntity)

    @Query("DELETE FROM widget_bindings WHERE appWidgetId = :widgetId")
    suspend fun deleteById(widgetId: Int)
}
