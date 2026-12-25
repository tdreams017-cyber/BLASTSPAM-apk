package com.example

import android.app.Application
import com.example.data.local.BlastDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.media.MediaHelper
import com.example.data.media.VoiceAudioManager
import com.example.data.network.MqttRelayClient
import com.example.data.repository.BlastRepository
import com.example.notifications.SpamNotificationManager

class AppContainer(application: Application) {
    val database: BlastDatabase = BlastDatabase.create(application)
    val settingsDataStore = SettingsDataStore(application)
    val relayClient = MqttRelayClient(application)
    val mediaHelper = MediaHelper(application)
    val voiceAudioManager = VoiceAudioManager(application)
    val notificationManager = SpamNotificationManager(application)
    val repository = BlastRepository(
        context = application,
        dao = database.blastDao(),
        settingsStore = settingsDataStore,
        relayClient = relayClient,
        mediaHelper = mediaHelper,
        notificationManager = notificationManager,
    )
}

class BlastSpamApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.repository.initialize()
    }
}
