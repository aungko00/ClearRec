package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ClearRecApp
import com.example.data.AudioSourceMode
import com.example.data.FacecamShape
import com.example.data.MediaItem
import com.example.data.MediaKind
import com.example.data.MediaMetadataRepository
import com.example.data.OrientationMode
import com.example.data.QualityPreset
import com.example.data.RecordingConfig
import com.example.data.RecordingSessionState
import com.example.data.ResolutionOption
import com.example.data.SortOrder
import com.example.data.ToolJobState
import com.example.data.ToolType
import com.example.service.RecordingService
import com.example.service.RecordingStateHolder
import com.example.ui.theme.ThemeMode
import com.example.update.UpdateNotificationHelper
import com.example.util.AppUpdateManager
import com.example.util.LocaleHelper
import com.example.util.UpdateInfo
import com.example.util.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ClearRecViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ClearRecApp
    private val settingsStore = app.settingsDataStore
    private val mediaStoreRepo = app.mediaStoreRepository
    private val trashStorage = app.trashStorage
    private val metaRepo = app.metadataRepository
    val mediaProcessor = app.mediaProcessor

    val config: StateFlow<RecordingConfig> = settingsStore.configFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, app.initialConfig)

    val sessionState: StateFlow<RecordingSessionState> = RecordingStateHolder.sessionState

    private val _rawMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _trashedMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _storageFreeBytes = MutableStateFlow(0L)
    val storageFreeBytes: StateFlow<Long> = _storageFreeBytes.asStateFlow()
    private var lastMediaRefreshMs = 0L
    private var lastTrashPurgeMs = 0L

    val allMedia: StateFlow<List<MediaItem>> = combine(
        _rawMedia,
        metaRepo.metadataFlow,
        _trashedMedia
    ) { items, metaList, trashedItems ->
        val metaMap = metaList.associateBy { it.uriString }
        val activeItems = items.map { item ->
            val meta = metaMap[item.uri.toString()]
            item.copy(
                isFavorite = meta?.isFavorite ?: false,
                trashedAtMs = meta?.trashedAtMs
            )
        }
        activeItems + trashedItems
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _libraryFilter = MutableStateFlow(MediaKind.VIDEO)
    val libraryFilter: StateFlow<MediaKind> = _libraryFilter.asStateFlow()

    private val _showTrash = MutableStateFlow(false)
    val showTrash: StateFlow<Boolean> = _showTrash.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.NEWEST)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _isGridView = MutableStateFlow(false)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _toolJob = MutableStateFlow(ToolJobState())
    val toolJob: StateFlow<ToolJobState> = _toolJob.asStateFlow()
    private var activeToolCoroutine: Job? = null
    private var countdownJob: Job? = null

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()
    private val _autoPromptUpdate = MutableStateFlow(false)
    val autoPromptUpdate: StateFlow<Boolean> = _autoPromptUpdate.asStateFlow()
    private var updateJob: Job? = null
    private var lastSilentCheckMs = 0L
    private var hasShownAutoPromptForCode = 0

    init {
        refreshMedia(force = true)
        viewModelScope.launch {
            RecordingStateHolder.mediaRefreshSignal.collect {
                if (it > 0L) refreshMedia(force = true)
            }
        }
        checkForUpdates(silent = true)
    }

    fun refreshMedia(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastMediaRefreshMs < 1500L) return
        lastMediaRefreshMs = now
        viewModelScope.launch {
            val shouldPurge = now - lastTrashPurgeMs > 60_000L
            if (shouldPurge) {
                lastTrashPurgeMs = now
                purgeExpiredTrash(now)
            }
            val freeBytes = withContext(Dispatchers.IO) { mediaStoreRepo.getAvailableStorageBytes() }
            _storageFreeBytes.value = freeBytes

            val loadedRaw = mediaStoreRepo.loadAppMedia()
            // One-time auto-migration: move any legacy Room-trashed MediaStore items into private Trash vault
            // so videos trashed on older versions immediately disappear from external players too.
            val migratedUris = mutableSetOf<Uri>()
            val currentMeta = metaRepo.metadataFlow.first().associateBy { it.uriString }
            for (item in loadedRaw) {
                val meta = currentMeta[item.uri.toString()]
                if (meta?.trashedAtMs != null) {
                    if (trashStorage.moveToTrash(item)) {
                        metaRepo.removeMetadata(item.uri.toString())
                        migratedUris += item.uri
                    }
                }
            }
            _rawMedia.value = if (migratedUris.isEmpty()) loadedRaw else loadedRaw.filterNot { it.uri in migratedUris }
            _trashedMedia.value = trashStorage.loadTrashItems()
        }
    }

    private suspend fun purgeExpiredTrash(nowMs: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        runCatching {
            trashStorage.purgeExpired(nowMs)
            val cutoff = nowMs - MediaMetadataRepository.TRASH_RETENTION_MS
            val expired = metaRepo.getExpiredTrash(cutoff)
            expired.forEach { entity ->
                runCatching { mediaStoreRepo.deleteMedia(Uri.parse(entity.uriString)) }
                metaRepo.removeMetadata(entity.uriString)
            }
        }
    }

    fun setLibraryFilter(kind: MediaKind) {
        _showTrash.value = false
        _libraryFilter.value = kind
    }

    fun openTrash() {
        _showTrash.value = true
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun toggleGridView() {
        _isGridView.value = !_isGridView.value
    }

    // Settings mutators
    fun applyPreset(preset: QualityPreset) = updateConfig {
        if (it.activePresetName == preset.name) {
            // Tapping active preset toggles it off cleanly to custom mode
            it.copy(activePresetName = "")
        } else {
            it.copy(
                resolution = preset.resolution,
                fps = preset.fps,
                bitrateMbps = preset.bitrateMbps,
                activePresetName = preset.name
            )
        }
    }

    fun setResolution(res: ResolutionOption) = updateConfig { it.copy(resolution = res, activePresetName = "") }
    fun setFps(fps: Int) = updateConfig { it.copy(fps = fps, activePresetName = "") }
    fun setBitrate(mbps: Int) = updateConfig { it.copy(bitrateMbps = mbps, activePresetName = "") }
    fun setUseHevc(enabled: Boolean) = updateConfig { it.copy(useHevc = enabled) }
    fun setOrientation(mode: OrientationMode) = updateConfig { it.copy(orientation = mode) }
    fun setAudioSource(mode: AudioSourceMode) = updateConfig { it.copy(audioSource = mode) }
    fun setAudioBitrate(kbps: Int) = updateConfig { it.copy(audioBitrateKbps = kbps) }
    fun setCountdown(sec: Int) = updateConfig { it.copy(countdownSec = sec) }
    fun setFloatingEnabled(enabled: Boolean) = updateConfig { it.copy(floatingEnabled = enabled) }
    fun setHideFloating(enabled: Boolean) = updateConfig { it.copy(hideFloatingWhileRecording = enabled) }
    fun setFloatingOpacity(value: Float) = updateConfig { it.copy(floatingOpacity = value.coerceIn(0.35f, 1f)) }
    fun setFacecamEnabled(enabled: Boolean) = updateConfig { it.copy(facecamEnabled = enabled) }
    fun setFacecamShape(shape: FacecamShape) = updateConfig { it.copy(facecamShape = shape) }
    fun setBrushEnabled(enabled: Boolean) = updateConfig { it.copy(brushEnabled = enabled) }
    fun setShakeToStop(enabled: Boolean) = updateConfig { it.copy(shakeToStop = enabled) }
    fun setStopOnScreenOff(enabled: Boolean) = updateConfig { it.copy(stopOnScreenOff = enabled) }
    // Watermark is always ON and locked to "ClearRec"
    fun setWatermarkEnabled(@Suppress("UNUSED_PARAMETER") enabled: Boolean) = updateConfig { it.copy(watermarkEnabled = true, watermarkText = "ClearRec") }
    fun setWatermarkText(@Suppress("UNUSED_PARAMETER") text: String) = updateConfig { it.copy(watermarkText = "ClearRec") }
    fun setFilePrefix(prefix: String) = updateConfig { it.copy(filePrefix = prefix.filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' }.take(20).ifBlank { "ClearRec" }) }
    fun setThemeMode(mode: ThemeMode) = updateConfig { it.copy(themeMode = mode) }

    fun setLanguageTag(tag: String) {
        updateConfig { it.copy(languageTag = tag) }
        LocaleHelper.applySystemLocaleIfSupported(app, tag)
    }

    // Public GitHub Releases In-App Updater (no token required)
    fun checkForUpdates(silent: Boolean = false) {
        if (_updateState.value is UpdateState.Checking || _updateState.value is UpdateState.Downloading) return
        val now = System.currentTimeMillis()
        if (silent) {
            val current = _updateState.value
            if (current is UpdateState.UpdateAvailable) {
                viewModelScope.launch {
                    val skipped = settingsStore.configFlow.first().skippedUpdateVersionCode
                    if (current.info.versionCode != skipped && hasShownAutoPromptForCode != current.info.versionCode) {
                        hasShownAutoPromptForCode = current.info.versionCode
                        _autoPromptUpdate.value = true
                    }
                }
                return
            }
            if (now - lastSilentCheckMs < 30_000L && current !is UpdateState.Idle) return
            lastSilentCheckMs = now
        } else {
            _updateState.value = UpdateState.Checking
        }
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            var result = AppUpdateManager.checkForUpdate()
            if (silent && result is UpdateState.Error) {
                delay(2200L)
                result = AppUpdateManager.checkForUpdate()
            }
            if (silent) {
                if (result is UpdateState.UpdateAvailable) {
                    val cfg = settingsStore.configFlow.first()
                    val remoteCode = result.info.versionCode
                    if (remoteCode != cfg.skippedUpdateVersionCode) {
                        _updateState.value = result
                        hasShownAutoPromptForCode = remoteCode
                        _autoPromptUpdate.value = true
                        if (remoteCode != cfg.lastNotifiedUpdateCode) {
                            val posted = UpdateNotificationHelper.showUpdateAvailable(
                                context = app,
                                info = result.info,
                                languageTag = cfg.languageTag
                            )
                            if (posted) {
                                updateConfig { it.copy(lastNotifiedUpdateCode = remoteCode) }
                            }
                        }
                    }
                }
            } else {
                _updateState.value = result
                if (result is UpdateState.UpdateAvailable) {
                    val cfg = settingsStore.configFlow.first()
                    val remoteCode = result.info.versionCode
                    hasShownAutoPromptForCode = remoteCode
                    if (remoteCode != cfg.lastNotifiedUpdateCode) {
                        val posted = UpdateNotificationHelper.showUpdateAvailable(
                            context = app,
                            info = result.info,
                            languageTag = cfg.languageTag
                        )
                        if (posted) {
                            updateConfig { it.copy(lastNotifiedUpdateCode = remoteCode) }
                        }
                    }
                }
            }
        }
    }

    fun openUpdateFromNotification() {
        UpdateNotificationHelper.cancel(app)
        _autoPromptUpdate.value = true
        val current = _updateState.value
        if (current !is UpdateState.UpdateAvailable &&
            current !is UpdateState.Downloading &&
            current !is UpdateState.ReadyToInstall
        ) {
            checkForUpdates(silent = false)
        }
    }

    fun skipUpdateVersion(versionCode: Int) {
        updateConfig { it.copy(skippedUpdateVersionCode = versionCode) }
        UpdateNotificationHelper.cancel(app)
        _autoPromptUpdate.value = false
        _updateState.value = UpdateState.Idle
    }

    fun downloadAndInstallUpdate(info: UpdateInfo) {
        if (_updateState.value is UpdateState.Downloading) return
        UpdateNotificationHelper.cancel(app)
        updateJob?.cancel()
        _updateState.value = UpdateState.Downloading(
            info = info,
            progress = 0f,
            downloadedBytes = 0L,
            totalBytes = info.sizeBytes
        )
        updateJob = viewModelScope.launch {
            val result = AppUpdateManager.downloadApk(
                context = app,
                info = info
            ) { progress, downloaded, total ->
                _updateState.value = UpdateState.Downloading(info, progress, downloaded, total)
            }
            result.onSuccess { file ->
                val mismatch = AppUpdateManager.hasSignatureMismatch(app, file)
                _updateState.value = UpdateState.ReadyToInstall(info, file, signatureMismatch = mismatch)
                if (!mismatch) {
                    AppUpdateManager.installApk(app, file)
                }
            }.onFailure { err ->
                if (err is CancellationException) {
                    _updateState.value = UpdateState.UpdateAvailable(info)
                } else {
                    _updateState.value = UpdateState.Error(err.localizedMessage ?: "Download failed")
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        val current = _updateState.value
        if (current is UpdateState.Downloading) {
            updateJob?.cancel()
            updateJob = null
            _updateState.value = UpdateState.UpdateAvailable(current.info)
        }
    }

    fun dismissAutoUpdatePrompt() {
        _autoPromptUpdate.value = false
    }

    fun installDownloadedApk(file: File) {
        AppUpdateManager.installApk(app, file)
    }

    fun resetUpdateState() {
        if (_updateState.value !is UpdateState.Downloading) {
            _updateState.value = UpdateState.Idle
        }
    }

    private fun updateConfig(transform: (RecordingConfig) -> RecordingConfig) {
        val next = transform(config.value)
        RecordingStateHolder.activeServiceActions?.applyLiveConfig?.invoke(next)
        viewModelScope.launch { settingsStore.update(transform) }
    }

    // Recording actions
    fun startWithCountdown(resultCode: Int, data: Intent) {
        val cfg = config.value
        countdownJob?.cancel()
        if (cfg.countdownSec <= 0) {
            launchRecordingService(resultCode, data, cfg)
            return
        }
        countdownJob = viewModelScope.launch {
            for (sec in cfg.countdownSec downTo 1) {
                RecordingStateHolder.updateState(RecordingSessionState.Countdown(sec))
                delay(1000L)
            }
            launchRecordingService(resultCode, data, cfg)
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        RecordingStateHolder.updateState(RecordingSessionState.Idle)
    }

    fun clearCompletedBanner() {
        if (RecordingStateHolder.sessionState.value is RecordingSessionState.Completed ||
            RecordingStateHolder.sessionState.value is RecordingSessionState.Error
        ) {
            RecordingStateHolder.updateState(RecordingSessionState.Idle)
        }
    }

    private fun launchRecordingService(resultCode: Int, data: Intent, cfg: RecordingConfig) {
        val intent = Intent(app, RecordingService::class.java).apply {
            action = RecordingService.ACTION_START
            putExtra(RecordingService.EXTRA_RESULT_CODE, resultCode)
            putExtra(RecordingService.EXTRA_RESULT_DATA, data)
            putExtra(RecordingService.EXTRA_RESOLUTION, cfg.resolution.name)
            putExtra(RecordingService.EXTRA_FPS, cfg.fps)
            putExtra(RecordingService.EXTRA_BITRATE_MBPS, cfg.bitrateMbps)
            putExtra(RecordingService.EXTRA_USE_HEVC, cfg.useHevc)
            putExtra(RecordingService.EXTRA_ORIENTATION, cfg.orientation.name)
            putExtra(RecordingService.EXTRA_AUDIO_SOURCE, cfg.audioSource.name)
            putExtra(RecordingService.EXTRA_AUDIO_BITRATE, cfg.audioBitrateKbps)
            putExtra(RecordingService.EXTRA_FLOATING, cfg.floatingEnabled)
            putExtra(RecordingService.EXTRA_HIDE_FLOATING, cfg.hideFloatingWhileRecording)
            putExtra(RecordingService.EXTRA_FLOATING_OPACITY, cfg.floatingOpacity)
            putExtra(RecordingService.EXTRA_FACECAM, cfg.facecamEnabled)
            putExtra(RecordingService.EXTRA_FACECAM_SHAPE, cfg.facecamShape.name)
            putExtra(RecordingService.EXTRA_BRUSH, cfg.brushEnabled)
            putExtra(RecordingService.EXTRA_SHAKE_STOP, cfg.shakeToStop)
            putExtra(RecordingService.EXTRA_STOP_SCREEN_OFF, cfg.stopOnScreenOff)
            putExtra(RecordingService.EXTRA_PREFIX, cfg.filePrefix)
            putExtra(RecordingService.EXTRA_LANGUAGE_TAG, cfg.languageTag)
            putExtra(RecordingService.EXTRA_WATERMARK_ENABLED, cfg.watermarkEnabled)
            putExtra(RecordingService.EXTRA_WATERMARK_TEXT, cfg.watermarkText)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(app, intent)
        } else {
            app.startService(intent)
        }
    }

    fun sendServiceAction(action: String) {
        val active = RecordingStateHolder.activeServiceActions
        if (active != null) {
            when (action) {
                RecordingService.ACTION_PAUSE_RESUME -> {
                    active.pauseResume()
                    return
                }
                RecordingService.ACTION_STOP -> {
                    active.stop()
                    return
                }
                RecordingService.ACTION_SNAPSHOT -> {
                    active.snapshot()
                    return
                }
                RecordingService.ACTION_TOGGLE_BRUSH -> {
                    active.toggleBrush()
                    return
                }
                RecordingService.ACTION_TOGGLE_FACECAM -> {
                    active.toggleFacecam()
                    return
                }
            }
        }
        val intent = Intent(app, RecordingService::class.java).apply { this.action = action }
        runCatching { app.startService(intent) }
    }

    // Library actions
    fun toggleFavorite(item: MediaItem) {
        if (trashStorage.isTrashUri(item.uri)) return
        viewModelScope.launch {
            metaRepo.setFavorite(item.uri.toString(), !item.isFavorite, item.trashedAtMs)
        }
    }

    fun moveToTrash(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val targets = items.filterNot { trashStorage.isTrashUri(it.uri) }
        if (targets.isEmpty()) return
        val removedUris = targets.map { it.uri }.toSet()
        _rawMedia.value = _rawMedia.value.filterNot { it.uri in removedUris }
        viewModelScope.launch {
            targets.forEach { item ->
                val moved = trashStorage.moveToTrash(item)
                if (moved) {
                    metaRepo.removeMetadata(item.uri.toString())
                } else {
                    // Graceful fallback if private copy fails (e.g., low storage)
                    metaRepo.moveToTrash(item.uri.toString(), item.isFavorite)
                }
            }
            _trashedMedia.value = trashStorage.loadTrashItems()
            refreshMedia(force = true)
        }
    }

    fun restoreFromTrash(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val removedTrashUris = items.filter { trashStorage.isTrashUri(it.uri) }.map { it.uri }.toSet()
        if (removedTrashUris.isNotEmpty()) {
            _trashedMedia.value = _trashedMedia.value.filterNot { it.uri in removedTrashUris }
        }
        viewModelScope.launch {
            items.forEach { item ->
                if (trashStorage.isTrashUri(item.uri)) {
                    val restoredUri = trashStorage.restoreItem(item)
                    if (restoredUri != null && item.isFavorite) {
                        metaRepo.setFavorite(restoredUri.toString(), true, null)
                    }
                } else {
                    metaRepo.restoreFromTrash(item.uri.toString(), item.isFavorite)
                }
            }
            _trashedMedia.value = trashStorage.loadTrashItems()
            refreshMedia(force = true)
        }
    }

    fun deleteForever(items: List<MediaItem>) {
        val removedUris = items.map { it.uri }.toSet()
        _rawMedia.value = _rawMedia.value.filterNot { it.uri in removedUris }
        _trashedMedia.value = _trashedMedia.value.filterNot { it.uri in removedUris }
        viewModelScope.launch {
            items.forEach { item ->
                if (trashStorage.isTrashUri(item.uri)) {
                    trashStorage.deleteForever(item)
                } else {
                    mediaStoreRepo.deleteMedia(item.uri)
                    metaRepo.removeMetadata(item.uri.toString())
                }
            }
            refreshMedia(force = true)
        }
    }

    fun emptyTrash() {
        val legacyTrashed = allMedia.value.filter { it.trashedAtMs != null && !trashStorage.isTrashUri(it.uri) }
        val removedUris = legacyTrashed.map { it.uri }.toSet()
        _rawMedia.value = _rawMedia.value.filterNot { it.uri in removedUris }
        _trashedMedia.value = emptyList()
        viewModelScope.launch {
            trashStorage.emptyTrash()
            legacyTrashed.forEach {
                mediaStoreRepo.deleteMedia(it.uri)
                metaRepo.removeMetadata(it.uri.toString())
            }
            metaRepo.clearTrashMetadata()
            refreshMedia(force = true)
        }
    }

    fun renameItem(item: MediaItem, newBaseName: String) {
        if (trashStorage.isTrashUri(item.uri)) return
        val ext = item.displayName.substringAfterLast('.', "")
        val clean = newBaseName.trim().ifBlank { return }
        val finalName = if (ext.isNotBlank() && !clean.endsWith(".$ext", true)) "$clean.$ext" else clean
        _rawMedia.value = _rawMedia.value.map { existing ->
            if (existing.id == item.id && existing.uri == item.uri) existing.copy(displayName = finalName) else existing
        }
        viewModelScope.launch {
            mediaStoreRepo.renameMedia(item.uri, finalName)
            refreshMedia(force = true)
        }
    }

    fun shareItem(item: MediaItem, title: String) {
        mediaStoreRepo.shareMedia(item.uri, item.mimeType, title)
    }

    fun shareMultiple(items: List<MediaItem>, title: String) {
        mediaStoreRepo.shareMultiple(items, title)
    }

    // Native Tool Jobs
    fun runTrim(uri: Uri, startMs: Long, endMs: Long) {
        launchToolJob(ToolType.TRIM) { progress ->
            mediaProcessor.trimVideo(uri, startMs, endMs, progress)
        }
    }

    fun runGif(uri: Uri, startMs: Long, endMs: Long, fps: Int, width: Int) {
        launchToolJob(ToolType.GIF) { progress ->
            mediaProcessor.convertToGif(uri, startMs, endMs, fps, width, progress)
        }
    }

    fun runCompress(uri: Uri, qualityPercent: Int) {
        launchToolJob(ToolType.COMPRESS) { progress ->
            mediaProcessor.compressVideo(uri, qualityPercent, progress)
        }
    }

    fun runExtractAudio(uri: Uri) {
        launchToolJob(ToolType.EXTRACT_AUDIO) { progress ->
            mediaProcessor.extractAudio(uri, progress)
        }
    }

    fun runExtractFrame(uri: Uri, timeMs: Long) {
        launchToolJob(ToolType.EXTRACT_FRAME) { progress ->
            mediaProcessor.extractFrame(uri, timeMs, progress)
        }
    }

    private fun launchToolJob(
        tool: ToolType,
        block: suspend (onProgress: (Float) -> Unit) -> Result<Pair<Uri, String>>
    ) {
        activeToolCoroutine?.cancel()
        _toolJob.value = ToolJobState(isRunning = true, progress = 0f, activeTool = tool)
        activeToolCoroutine = viewModelScope.launch {
            val result = block { p ->
                _toolJob.value = _toolJob.value.copy(progress = p)
            }
            result.onSuccess { (outUri, outName) ->
                refreshMedia()
                _toolJob.value = ToolJobState(
                    isRunning = false,
                    progress = 1f,
                    activeTool = tool,
                    outputUri = outUri,
                    outputName = outName
                )
            }.onFailure { err ->
                _toolJob.value = ToolJobState(
                    isRunning = false,
                    progress = 0f,
                    activeTool = tool,
                    errorMessage = err.localizedMessage ?: "Export failed"
                )
            }
        }
    }

    fun cancelToolJob() {
        activeToolCoroutine?.cancel()
        _toolJob.value = ToolJobState()
    }

    fun clearToolJob() {
        _toolJob.value = ToolJobState()
    }
}
