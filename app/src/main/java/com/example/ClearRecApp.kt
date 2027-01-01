package com.example

import android.app.Application
import com.example.data.ClearRecDatabase
import com.example.data.MediaMetadataRepository
import com.example.data.MediaStoreRepository
import com.example.data.RecordingConfig
import com.example.data.SettingsDataStore
import com.example.data.TrashStorage
import com.example.media.NativeMediaProcessor
import com.example.update.UpdateCheckJobService

class ClearRecApp : Application() {
    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var initialConfig: RecordingConfig
        private set
    lateinit var mediaStoreRepository: MediaStoreRepository
        private set
    lateinit var trashStorage: TrashStorage
        private set
    lateinit var metadataRepository: MediaMetadataRepository
        private set
    lateinit var mediaProcessor: NativeMediaProcessor
        private set

    override fun onCreate() {
        super.onCreate()
        settingsDataStore = SettingsDataStore(this)
        initialConfig = settingsDataStore.readInitialConfigSync()
        mediaStoreRepository = MediaStoreRepository(this)
        trashStorage = TrashStorage(this, mediaStoreRepository)
        val db = ClearRecDatabase.getInstance(this)
        metadataRepository = MediaMetadataRepository(db.mediaMetadataDao())
        mediaProcessor = NativeMediaProcessor(this, mediaStoreRepository)
        UpdateCheckJobService.schedule(this)
        UpdateCheckJobService.triggerImmediateCheck(this)
    }
}
