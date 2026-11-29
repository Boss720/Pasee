package com.example.data

import com.example.model.AgentStatus
import com.example.model.ConnectionStatus
import com.example.model.EventCategory
import com.example.model.PaseoPreferences
import com.example.model.PaseoStreamEvent
import com.example.model.PaseoTelemetryState
import com.example.model.PaseoWorkspace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PaseoWebSocketRepository(
    private val preferencesRepository: PreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Required for persistent WebSocket streams
        .build()

    private val _telemetryState = MutableStateFlow(PaseoTelemetryState())
    val telemetryState: StateFlow<PaseoTelemetryState> = _telemetryState.asStateFlow()

    @Volatile
    private var activeSocket: WebSocket? = null
    @Volatile
    private var manualDisconnect: Boolean = false
    @Volatile
    private var lastPingSentAtMs: Long? = null
    @Volatile
    private var currentConfig: PaseoPreferences = PaseoPreferences()

    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var reconnectAttempts = 0
    private val currentBucketCount = AtomicInteger(0)

    init {
        startPulseTicker()
        scope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                val targetChanged = currentConfig.targetWorkspace != prefs.targetWorkspace
                currentConfig = prefs
                if (targetChanged && prefs.targetWorkspace.isNotBlank()) {
                    applyTargetWorkspaceSelection(prefs.targetWorkspace)
                }
            }
        }
    }

    private fun startPulseTicker() {
        scope.launch {
            while (isActive) {
                delay(1_500L)
                val count = currentBucketCount.getAndSet(0)
                _telemetryState.update { state ->
                    val nextBuckets = (state.eventPulseBuckets.drop(1) + count).takeLast(20)
                    state.copy(eventPulseBuckets = nextBuckets)
                }
            }
        }
    }

    fun setOverlayRunning(running: Boolean) {
        _telemetryState.update { it.copy(isOverlayRunning = running) }
    }

    fun selectWorkspace(workspaceId: String) {
        _telemetryState.update { it.copy(selectedWorkspaceId = workspaceId) }
        sendSubscriptionForWorkspace(workspaceId)
    }

    fun clearStreamEvents() {
        _telemetryState.update { it.copy(streamEvents = emptyList()) }
    }

    fun connectWithCurrentPreferences() {
        scope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            currentConfig = prefs
            connect(prefs)
        }
    }

    fun connect(config: PaseoPreferences) {
        currentConfig = config
        manualDisconnect = false
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        reconnectAttempts = 0

        val normalizedUrl = normalizeWebSocketUrl(config.daemonUrl)
        if (normalizedUrl == null) {
            _telemetryState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.Error("Invalid WebSocket URL. Use ws:// or wss://")
                )
            }
            appendSystemEvent("Invalid URL", "Expected ws:// or wss:// endpoint, got '${config.daemonUrl}'")
            return
        }

        activeSocket?.close(1000, "Reconnecting")
        activeSocket = null

        _telemetryState.update { it.copy(connectionStatus = ConnectionStatus.Connecting) }
        appendSystemEvent("Connecting", normalizedUrl)

        val requestBuilder = Request.Builder().url(normalizedUrl)
        if (config.authToken.isNotBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${config.authToken}")
        }

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempts = 0
                _telemetryState.update { it.copy(connectionStatus = ConnectionStatus.Connected) }
                appendSystemEvent("Connected", "Paseo daemon WebSocket open (${response.code})")
                sendInitialHandshake(webSocket, config.targetWorkspace)
                startHeartbeatLoop(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                currentBucketCount.incrementAndGet()
                val now = System.currentTimeMillis()
                val parsed = PaseoMessageParser.parse(text, now)
                handleParsedFrame(parsed, now)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
                if (activeSocket === webSocket) {
                    activeSocket = null
                }
                if (manualDisconnect) {
                    _telemetryState.update { it.copy(connectionStatus = ConnectionStatus.Disconnected) }
                    appendSystemEvent("Disconnected", "Closed cleanly ($code)")
                } else {
                    scheduleReconnect("Socket closed ($code ${reason.ifBlank { "no reason" }})")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                heartbeatJob?.cancel()
                if (activeSocket === webSocket) {
                    activeSocket = null
                }
                val errMsg = t.message ?: response?.message ?: "Unable to reach Paseo daemon"
                appendSystemEvent("Connection failure", errMsg)
                if (!manualDisconnect && currentConfig.autoReconnect) {
                    scheduleReconnect(errMsg)
                } else {
                    _telemetryState.update { it.copy(connectionStatus = ConnectionStatus.Error(errMsg)) }
                }
            }
        }

        activeSocket = client.newWebSocket(requestBuilder.build(), listener)
    }

    fun disconnect() {
        manualDisconnect = true
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        activeSocket?.close(1000, "User disconnected")
        activeSocket = null
        _telemetryState.update { it.copy(connectionStatus = ConnectionStatus.Disconnected) }
    }

    fun requestWorkspaceRefresh() {
        val socket = activeSocket ?: return
        sendInitialHandshake(socket, currentConfig.targetWorkspace)
        sendPingFrame(socket)
        appendSystemEvent("Refresh sent", "Requested latest workspace & agent state")
    }

    fun sendApprovalDecision(approvalId: String, approved: Boolean) {
        val socket = activeSocket
        val payload = JSONObject().apply {
            put("type", "approval.respond")
            put("approvalId", approvalId)
            put("decision", if (approved) "approve" else "deny")
            put("approved", approved)
            put("timestamp", System.currentTimeMillis())
        }.toString()

        val sent = socket?.send(payload) == true
        _telemetryState.update { state ->
            val remaining = state.pendingApprovals.filterNot { it.id == approvalId }
            val event = PaseoStreamEvent(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                category = EventCategory.APPROVAL,
                title = if (approved) "Sent approval" else "Sent denial",
                detail = if (sent) "Decision transmitted for $approvalId" else "Daemon offline; could not deliver decision for $approvalId",
                rawJson = payload
            )
            state.copy(
                pendingApprovals = remaining,
                streamEvents = (listOf(event) + state.streamEvents).take(120)
            )
        }
    }

    private fun sendInitialHandshake(socket: WebSocket, targetWorkspace: String) {
        val listWorkspaces = JSONObject().apply {
            put("type", "workspaces.list")
            put("id", UUID.randomUUID().toString())
        }.toString()
        val listAgents = JSONObject().apply {
            put("type", "agents.list")
            put("id", UUID.randomUUID().toString())
            if (targetWorkspace.isNotBlank()) {
                put("workspaceId", targetWorkspace)
            }
        }.toString()
        socket.send(listWorkspaces)
        socket.send(listAgents)
        if (targetWorkspace.isNotBlank()) {
            sendSubscriptionForWorkspace(targetWorkspace, socket)
        }
    }

    private fun sendSubscriptionForWorkspace(workspaceId: String, socket: WebSocket? = activeSocket) {
        if (socket == null || workspaceId.isBlank()) return
        val subscribe = JSONObject().apply {
            put("type", "workspace.subscribe")
            put("workspaceId", workspaceId)
            put("id", UUID.randomUUID().toString())
        }.toString()
        socket.send(subscribe)
    }

    private fun startHeartbeatLoop(socket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && activeSocket === socket) {
                sendPingFrame(socket)
                delay(15_000L)
            }
        }
    }

    private fun sendPingFrame(socket: WebSocket) {
        val now = System.currentTimeMillis()
        lastPingSentAtMs = now
        val ping = JSONObject().apply {
            put("type", "ping")
            put("timestamp", now)
        }.toString()
        socket.send(ping)
    }

    private fun scheduleReconnect(reason: String) {
        reconnectJob?.cancel()
        reconnectAttempts += 1
        val delayMs = (2_000L * (1L shl (reconnectAttempts - 1).coerceAtMost(3))).coerceAtMost(15_000L)
        _telemetryState.update {
            it.copy(connectionStatus = ConnectionStatus.Reconnecting(reconnectAttempts))
        }
        appendSystemEvent("Reconnecting (#$reconnectAttempts)", "$reason · retrying in ${delayMs / 1000}s")
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!manualDisconnect) {
                connect(currentConfig)
            }
        }
    }

    private fun handleParsedFrame(frame: ParsedPaseoFrame, nowMs: Long) {
        when (frame) {
            is ParsedPaseoFrame.Pong -> {
                val sent = lastPingSentAtMs
                val latency = if (sent != null) (nowMs - sent).coerceAtLeast(1L) else null
                _telemetryState.update {
                    it.copy(
                        framesReceived = it.framesReceived + 1,
                        lastPingLatencyMs = latency,
                        lastEventAtMs = nowMs
                    )
                }
            }

            is ParsedPaseoFrame.WorkspacesSnapshot -> {
                _telemetryState.update { state ->
                    val merged = mergeWorkspacesPreservingAgents(state.workspaces, frame.workspaces)
                    val targetId = resolvePreferredWorkspaceId(merged, state.selectedWorkspaceId, currentConfig.targetWorkspace)
                    state.copy(
                        workspaces = merged,
                        selectedWorkspaceId = targetId,
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }

            is ParsedPaseoFrame.WorkspaceUpsert -> {
                _telemetryState.update { state ->
                    val existing = state.workspaces.associateBy { it.id }.toMutableMap()
                    val prev = existing[frame.workspace.id]
                    val mergedWs = if (prev != null && frame.workspace.agents.isEmpty() && prev.agents.isNotEmpty()) {
                        frame.workspace.copy(agents = prev.agents)
                    } else {
                        frame.workspace
                    }
                    existing[mergedWs.id] = mergedWs
                    val updatedList = existing.values.sortedByDescending { it.updatedAtMs }
                    val targetId = resolvePreferredWorkspaceId(updatedList, state.selectedWorkspaceId, currentConfig.targetWorkspace)
                    state.copy(
                        workspaces = updatedList,
                        selectedWorkspaceId = targetId,
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }

            is ParsedPaseoFrame.AgentsSnapshot -> {
                _telemetryState.update { state ->
                    val byWs = state.workspaces.associateBy { it.id }.toMutableMap()
                    val grouped = frame.agents.groupBy { it.workspaceId }
                    grouped.forEach { (wsId, agents) ->
                        val prev = byWs[wsId] ?: createImplicitWorkspace(wsId, nowMs)
                        val progress = computeWorkspaceProgress(prev, agents)
                        val status = deriveWorkspaceStatus(prev.status, agents)
                        val activeTask = agents.firstOrNull { it.status == AgentStatus.RUNNING }?.currentStep
                            ?.ifBlank { prev.activeTask }
                            ?: prev.activeTask
                        byWs[wsId] = prev.copy(
                            agents = agents,
                            progress = progress,
                            status = status,
                            activeTask = activeTask,
                            updatedAtMs = nowMs
                        )
                    }
                    val updatedList = byWs.values.sortedByDescending { it.updatedAtMs }
                    val targetId = resolvePreferredWorkspaceId(updatedList, state.selectedWorkspaceId, currentConfig.targetWorkspace)
                    state.copy(
                        workspaces = updatedList,
                        selectedWorkspaceId = targetId,
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }

            is ParsedPaseoFrame.AgentUpsert -> {
                _telemetryState.update { state ->
                    val byWs = state.workspaces.associateBy { it.id }.toMutableMap()
                    val wsId = frame.agent.workspaceId
                    val prev = byWs[wsId] ?: createImplicitWorkspace(wsId, nowMs)
                    val updatedAgents = (prev.agents.filterNot { it.id == frame.agent.id } + frame.agent)
                        .sortedByDescending { it.updatedAtMs }
                    val progress = computeWorkspaceProgress(prev, updatedAgents)
                    val status = deriveWorkspaceStatus(prev.status, updatedAgents)
                    val activeTask = frame.agent.currentStep.ifBlank { frame.agent.lastMessage }.ifBlank { prev.activeTask }
                    byWs[wsId] = prev.copy(
                        agents = updatedAgents,
                        progress = progress,
                        status = status,
                        activeTask = activeTask,
                        updatedAtMs = nowMs
                    )
                    val updatedList = byWs.values.sortedByDescending { it.updatedAtMs }
                    val targetId = resolvePreferredWorkspaceId(updatedList, state.selectedWorkspaceId, currentConfig.targetWorkspace)
                    state.copy(
                        workspaces = updatedList,
                        selectedWorkspaceId = targetId,
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }

            is ParsedPaseoFrame.ApprovalRequested -> {
                _telemetryState.update { state ->
                    val updatedApprovals = (state.pendingApprovals.filterNot { it.id == frame.approval.id } + frame.approval)
                        .sortedByDescending { it.requestedAtMs }
                    state.copy(
                        pendingApprovals = updatedApprovals,
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }

            is ParsedPaseoFrame.ApprovalResolved -> {
                _telemetryState.update { state ->
                    state.copy(
                        pendingApprovals = state.pendingApprovals.filterNot { it.id == frame.approvalId },
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }

            is ParsedPaseoFrame.DiffUpdated -> {
                _telemetryState.update { state ->
                    val byWs = state.workspaces.associateBy { it.id }.toMutableMap()
                    val wsId = frame.workspaceId
                    val prev = byWs[wsId] ?: createImplicitWorkspace(wsId, nowMs)
                    byWs[wsId] = prev.copy(diffStats = frame.diffStats, updatedAtMs = nowMs)
                    val updatedList = byWs.values.sortedByDescending { it.updatedAtMs }
                    val targetId = resolvePreferredWorkspaceId(updatedList, state.selectedWorkspaceId, currentConfig.targetWorkspace)
                    state.copy(
                        workspaces = updatedList,
                        selectedWorkspaceId = targetId,
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }

            is ParsedPaseoFrame.GenericEvent -> {
                _telemetryState.update { state ->
                    state.copy(
                        framesReceived = state.framesReceived + 1,
                        lastEventAtMs = nowMs,
                        streamEvents = (listOf(frame.event) + state.streamEvents).take(120)
                    )
                }
            }
        }
    }

    private fun applyTargetWorkspaceSelection(targetFilter: String) {
        _telemetryState.update { state ->
            val match = findMatchingWorkspace(state.workspaces, targetFilter)
            if (match != null) state.copy(selectedWorkspaceId = match.id) else state
        }
    }

    private fun appendSystemEvent(title: String, detail: String) {
        val now = System.currentTimeMillis()
        val event = PaseoStreamEvent(
            id = UUID.randomUUID().toString(),
            timestampMs = now,
            category = EventCategory.SYSTEM,
            title = title,
            detail = detail
        )
        _telemetryState.update { state ->
            state.copy(streamEvents = (listOf(event) + state.streamEvents).take(120))
        }
    }

    private fun mergeWorkspacesPreservingAgents(
        previous: List<PaseoWorkspace>,
        incoming: List<PaseoWorkspace>
    ): List<PaseoWorkspace> {
        val prevMap = previous.associateBy { it.id }
        return incoming.map { ws ->
            val old = prevMap[ws.id]
            if (old != null && ws.agents.isEmpty() && old.agents.isNotEmpty()) {
                ws.copy(agents = old.agents)
            } else {
                ws
            }
        }
    }

    private fun createImplicitWorkspace(wsId: String, nowMs: Long): PaseoWorkspace {
        val display = if (wsId == "default" && currentConfig.targetWorkspace.isNotBlank()) {
            currentConfig.targetWorkspace
        } else {
            wsId
        }
        return PaseoWorkspace(
            id = wsId,
            name = display,
            branch = "main",
            cwd = "",
            status = "Active",
            progress = 0f,
            activeTask = "",
            updatedAtMs = nowMs
        )
    }

    private fun computeWorkspaceProgress(
        prev: PaseoWorkspace,
        agents: List<com.example.model.PaseoAgent>
    ): Float {
        if (agents.isEmpty()) return prev.progress
        return agents.map { it.progress }.average().toFloat().coerceIn(0f, 1f)
    }

    private fun deriveWorkspaceStatus(
        fallback: String,
        agents: List<com.example.model.PaseoAgent>
    ): String = when {
        agents.any { it.status == AgentStatus.WAITING_APPROVAL } -> "Waiting Approval"
        agents.any { it.status == AgentStatus.ERROR } -> "Attention Needed"
        agents.any { it.status == AgentStatus.RUNNING } -> "Running"
        agents.isNotEmpty() && agents.all { it.status == AgentStatus.COMPLETED } -> "Completed"
        else -> fallback
    }

    private fun resolvePreferredWorkspaceId(
        workspaces: List<PaseoWorkspace>,
        currentSelection: String?,
        targetFilter: String
    ): String? {
        if (workspaces.isEmpty()) return null
        if (targetFilter.isNotBlank()) {
            findMatchingWorkspace(workspaces, targetFilter)?.let { return it.id }
        }
        if (currentSelection != null && workspaces.any { it.id == currentSelection }) {
            return currentSelection
        }
        return workspaces.first().id
    }

    private fun findMatchingWorkspace(
        workspaces: List<PaseoWorkspace>,
        filter: String
    ): PaseoWorkspace? {
        val query = filter.trim().lowercase()
        if (query.isEmpty()) return null
        return workspaces.firstOrNull {
            it.id.equals(query, ignoreCase = true) ||
                it.name.equals(query, ignoreCase = true) ||
                it.name.lowercase().contains(query) ||
                it.cwd.lowercase().contains(query)
        }
    }

    private fun normalizeWebSocketUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val normalized = when {
            trimmed.startsWith("ws://", ignoreCase = true) -> trimmed
            trimmed.startsWith("wss://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "ws://" + trimmed.removePrefix("http://")
            trimmed.startsWith("https://", ignoreCase = true) -> "wss://" + trimmed.removePrefix("https://")
            else -> "ws://$trimmed"
        }
        return runCatching {
            val uri = java.net.URI(normalized)
            if (uri.host.isNullOrBlank()) null else normalized
        }.getOrNull()
    }
}
