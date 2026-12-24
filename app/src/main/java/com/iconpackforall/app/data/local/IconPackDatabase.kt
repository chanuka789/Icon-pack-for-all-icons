package com.iconpackforall.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CustomIconEntity::class,
        ThemePresetEntity::class,
        AppOverrideEntity::class,
        WidgetBindingEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class IconPackDatabase : RoomDatabase() {
    abstract fun customIconDao(): CustomIconDao
    abstract fun themePresetDao(): ThemePresetDao
    abstract fun appOverrideDao(): AppOverrideDao
    abstract fun widgetBindingDao(): WidgetBindingDao

    companion object {
        @Volatile
        private var instance: IconPackDatabase? = null

        fun getInstance(context: Context): IconPackDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    IconPackDatabase::class.java,
                    "icon_pack_for_all.db"
                )
                    // Never silently wipe a person's library: a future schema change must ship a migration
                    .fallbackToDestructiveMigrationOnDowngrade().build().also { instance = it }
            }
        }
    }
}
