package com.example.service

import com.example.data.RecordingSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight in-process bridge between RecordingService, ClearRecTileService, and ViewModels.
 */
object RecordingStateHolder {
    private val _sessionState = MutableStateFlow<RecordingSessionState>(RecordingSessionState.Idle)
    val sessionState: StateFlow<RecordingSessionState> = _sessionState.asStateFlow()

    private val _mediaRefreshSignal = MutableStateFlow(0L)
    val mediaRefreshSignal: StateFlow<Long> = _mediaRefreshSignal.asStateFlow()

    private val _snapshotSavedSignal = MutableStateFlow(0L)
    val snapshotSavedSignal: StateFlow<Long> = _snapshotSavedSignal.asStateFlow()

    fun updateState(state: RecordingSessionState) {
        _sessionState.value = state
    }

    fun notifyMediaChanged() {
        _mediaRefreshSignal.value = System.currentTimeMillis()
    }

    fun notifySnapshotSaved() {
        _snapshotSavedSignal.value = System.currentTimeMillis()
        notifyMediaChanged()
    }

    val isRecordingActive: Boolean
        get() = _sessionState.value is RecordingSessionState.Recording
}
