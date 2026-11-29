package com.example.ui

import android.app.Application
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PaseoApplication
import com.example.model.PaseoPreferences
import com.example.model.PaseoTelemetryState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PaseoViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PaseoApplication
    private val preferencesRepo = app.preferencesRepository
    private val wsRepo = app.paseoRepository

    val telemetryState: StateFlow<PaseoTelemetryState> = wsRepo.telemetryState

    val preferences: StateFlow<PaseoPreferences> = preferencesRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PaseoPreferences()
    )

    private val _canDrawOverlays = MutableStateFlow(Settings.canDrawOverlays(application))
    val canDrawOverlays: StateFlow<Boolean> = _canDrawOverlays.asStateFlow()

    fun refreshOverlayPermission() {
        _canDrawOverlays.value = Settings.canDrawOverlays(getApplication())
    }

    fun connect() {
        wsRepo.connectWithCurrentPreferences()
    }

    fun disconnect() {
        wsRepo.disconnect()
    }

    fun refreshWorkspace() {
        wsRepo.requestWorkspaceRefresh()
    }

    fun selectWorkspace(workspaceId: String) {
        wsRepo.selectWorkspace(workspaceId)
    }

    fun approveRequest(approvalId: String) {
        wsRepo.sendApprovalDecision(approvalId, approved = true)
    }

    fun denyRequest(approvalId: String) {
        wsRepo.sendApprovalDecision(approvalId, approved = false)
    }

    fun clearStream() {
        wsRepo.clearStreamEvents()
    }

    fun saveConnectionAndConnect(
        daemonUrl: String,
        targetWorkspace: String,
        authToken: String,
        autoReconnect: Boolean
    ) {
        viewModelScope.launch {
            preferencesRepo.saveConnectionConfig(
                daemonUrl = daemonUrl,
                targetWorkspace = targetWorkspace,
                authToken = authToken,
                autoReconnect = autoReconnect
            )
            val updated = PaseoPreferences(
                daemonUrl = daemonUrl.trim(),
                targetWorkspace = targetWorkspace.trim(),
                authToken = authToken.trim(),
                autoReconnect = autoReconnect,
                overlayStartCompact = preferences.value.overlayStartCompact,
                overlaySnapToEdge = preferences.value.overlaySnapToEdge,
                overlayOpacity = preferences.value.overlayOpacity,
                showSparkline = preferences.value.showSparkline,
                showDiffs = preferences.value.showDiffs
            )
            wsRepo.connect(updated)
        }
    }

    fun updateOverlayAppearance(
        startCompact: Boolean? = null,
        snapToEdge: Boolean? = null,
        opacity: Float? = null,
        showSparkline: Boolean? = null,
        showDiffs: Boolean? = null
    ) {
        viewModelScope.launch {
            preferencesRepo.updateOverlayAppearance(
                startCompact = startCompact,
                snapToEdge = snapToEdge,
                opacity = opacity,
                showSparkline = showSparkline,
                showDiffs = showDiffs
            )
        }
    }
}
