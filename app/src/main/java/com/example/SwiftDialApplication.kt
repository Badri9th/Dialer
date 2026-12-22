package com.example

import android.app.Application
import com.example.audio.AudioPlayerManager
import com.example.audio.CallRecorderManager
import com.example.data.local.AppPreferences
import com.example.data.local.SwiftDialDatabase
import com.example.data.repository.SwiftDialRepository
import com.example.shizuku.ShizukuManager
import com.example.telecom.CallNotificationHelper
import com.example.telecom.IncomingRingerManager
import com.example.update.AppUpdateManager

class SwiftDialApplication : Application() {

    lateinit var database: SwiftDialDatabase
        private set

    lateinit var repository: SwiftDialRepository
        private set

    lateinit var preferences: AppPreferences
        private set

    lateinit var recorderManager: CallRecorderManager
        private set

    lateinit var audioPlayerManager: AudioPlayerManager
        private set

    lateinit var appUpdateManager: AppUpdateManager
        private set

    lateinit var incomingRingerManager: IncomingRingerManager
        private set

    lateinit var shizukuManager: ShizukuManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = SwiftDialDatabase.getInstance(this)
        repository = SwiftDialRepository(
            context = this,
            ruleDao = database.contactRecordingRuleDao(),
            recordingDao = database.callRecordingDao(),
            blockedNumberDao = database.blockedNumberDao(),
            speedDialDao = database.speedDialDao(),
        )
        preferences = AppPreferences(this)
        shizukuManager = ShizukuManager(this).also { it.initialize() }
        recorderManager = CallRecorderManager(this, shizukuManager)
        audioPlayerManager = AudioPlayerManager()
        appUpdateManager = AppUpdateManager(this)
        incomingRingerManager = IncomingRingerManager(this)
        CallNotificationHelper.ensureChannels(this)
    }

    companion object {
        @Volatile
        lateinit var instance: SwiftDialApplication
            private set
    }
}
