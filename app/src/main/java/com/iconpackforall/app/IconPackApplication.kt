package com.iconpackforall.app

import android.app.Application
import com.iconpackforall.app.data.IconPackRepository

class IconPackApplication : Application() {

    lateinit var repository: IconPackRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = IconPackRepository(this)
    }
}
