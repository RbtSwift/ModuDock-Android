package com.modudock.app

import android.app.Application
import com.modudock.app.data.ModuDockRepository

class ModuDockApp : Application() {
    lateinit var repository: ModuDockRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = ModuDockRepository(this)
    }
}
