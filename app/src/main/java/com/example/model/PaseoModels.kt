package com.example.model

sealed class ConnectionStatus {
    data object Disconnected : ConnectionStatus()
    data object Connecting : ConnectionStatus()
    data object Connected : ConnectionStatus()
    data class Reconnecting(val attempt: Int) : ConnectionStatus()
    data class Error(val message: String) : ConnectionStatus()
}

enum class AgentStatus(val label: String) {
    RUNNING("Running"),
    WAITING_APPROVAL("Needs Approval"),
    IDLE("Idle"),
    COMPLETED("Done"),
    ERROR("Error")
}

data class PaseoAgent(
    val id: String,
    val workspaceId: String,
    val name: String,
    val provider: String,
    val status: AgentStatus,
    val progress: Float, // 0f..1f
    val currentStep: String,
    val lastMessage: String,
    val updatedAtMs: Long
)

data class PendingApproval(
    val id: String,
    val agentId: String,
    val agentName: String,
    val workspaceId: String,
    val toolName: String,
    val command: String,
    val summary: String,
    val requestedAtMs: Long
)

data class WorkspaceDiffStats(
    val filesChanged: Int = 0,
    val additions: Int = 0,
    val deletions: Int = 0
)

data class PaseoWorkspace(
    val id: String,
    val name: String,
    val branch: String,
    val cwd: String,
    val status: String,
    val progress: Float, // 0f..1f
    val activeTask: String,
    val agents: List<PaseoAgent> = emptyList(),
    val diffStats: WorkspaceDiffStats = WorkspaceDiffStats(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class EventCategory(val label: String) {
    WORKSPACE("Workspace"),
    AGENT("Agent"),
    APPROVAL("Approval"),
    SYSTEM("System")
}

data class PaseoStreamEvent(
    val id: String,
    val timestampMs: Long,
    val category: EventCategory,
    val title: String,
    val detail: String,
    val rawJson: String? = null
)

data class PaseoPreferences(
    val daemonUrl: String = "ws://10.0.2.2:6767/ws",
    val targetWorkspace: String = "",
    val authToken: String = "",
    val autoReconnect: Boolean = true,
    val overlayStartCompact: Boolean = false,
    val overlaySnapToEdge: Boolean = true,
    val overlayOpacity: Float = 0.94f,
    val showSparkline: Boolean = true,
    val showDiffs: Boolean = true
)

data class PaseoTelemetryState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.Disconnected,
    val workspaces: List<PaseoWorkspace> = emptyList(),
    val selectedWorkspaceId: String? = null,
    val pendingApprovals: List<PendingApproval> = emptyList(),
    val streamEvents: List<PaseoStreamEvent> = emptyList(),
    val eventPulseBuckets: List<Int> = List(20) { 0 },
    val framesReceived: Long = 0L,
    val lastPingLatencyMs: Long? = null,
    val lastEventAtMs: Long? = null,
    val isOverlayRunning: Boolean = false
) {
    val activeWorkspace: PaseoWorkspace?
        get() = workspaces.firstOrNull { it.id == selectedWorkspaceId } ?: workspaces.firstOrNull()
}
