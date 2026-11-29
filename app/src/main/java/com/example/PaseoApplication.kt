package com.example

import android.app.Application
import com.example.data.PaseoWebSocketRepository
import com.example.data.PreferencesRepository

class PaseoApplication : Application() {

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var paseoRepository: PaseoWebSocketRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(applicationContext)
        paseoRepository = PaseoWebSocketRepository(preferencesRepository)
    }
}
