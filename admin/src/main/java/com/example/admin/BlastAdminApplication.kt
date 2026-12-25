package com.example.admin

import android.app.Application
import com.example.admin.data.AdminRepository
import com.example.admin.data.local.AdminDatabase
import com.example.admin.data.local.AdminSettingsStore
import com.example.admin.data.network.AdminRelayClient

class AdminAppContainer(application: Application) {
    val database = AdminDatabase.create(application)
    val settingsStore = AdminSettingsStore(application)
    val relayClient = AdminRelayClient(application)
    val repository = AdminRepository(
        dao = database.adminDao(),
        settingsStore = settingsStore,
        relayClient = relayClient,
    )
}

class BlastAdminApplication : Application() {
    lateinit var container: AdminAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AdminAppContainer(this)
        container.repository.initialize()
    }
}
