package com.iconpackforall.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "custom_icons")
data class CustomIconEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val targetPackageName: String,
    val targetActivityName: String,
    val label: String,
    val recipeJson: String,
    val renderedPngPath: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "theme_presets")
data class ThemePresetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val configJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_overrides")
data class AppOverrideEntity(
    @PrimaryKey
    val packageName: String,
    val overrideJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "widget_bindings")
data class WidgetBindingEntity(
    @PrimaryKey
    val appWidgetId: Int,
    val targetPackageName: String,
    val targetActivityName: String,
    val label: String,
    val customIconId: Long? = null,
    val isDynamicCalendar: Boolean = false,
    val symbolId: String? = null,
    val showLabel: Boolean = true
)
