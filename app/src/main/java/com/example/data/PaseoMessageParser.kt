package com.example.data

import com.example.model.AgentStatus
import com.example.model.EventCategory
import com.example.model.PaseoAgent
import com.example.model.PaseoStreamEvent
import com.example.model.PaseoWorkspace
import com.example.model.PendingApproval
import com.example.model.WorkspaceDiffStats
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed class ParsedPaseoFrame {
    data class WorkspacesSnapshot(
        val workspaces: List<PaseoWorkspace>,
        val event: PaseoStreamEvent
    ) : ParsedPaseoFrame()

    data class WorkspaceUpsert(
        val workspace: PaseoWorkspace,
        val event: PaseoStreamEvent
    ) : ParsedPaseoFrame()

    data class AgentsSnapshot(
        val agents: List<PaseoAgent>,
        val event: PaseoStreamEvent
    ) : ParsedPaseoFrame()

    data class AgentUpsert(
        val agent: PaseoAgent,
        val event: PaseoStreamEvent
    ) : ParsedPaseoFrame()

    data class ApprovalRequested(
        val approval: PendingApproval,
        val event: PaseoStreamEvent
    ) : ParsedPaseoFrame()

    data class ApprovalResolved(
        val approvalId: String,
        val event: PaseoStreamEvent
    ) : ParsedPaseoFrame()

    data class DiffUpdated(
        val workspaceId: String,
        val diffStats: WorkspaceDiffStats,
        val event: PaseoStreamEvent
    ) : ParsedPaseoFrame()

    data class Pong(val serverTimeMs: Long?) : ParsedPaseoFrame()

    data class GenericEvent(val event: PaseoStreamEvent) : ParsedPaseoFrame()
}

object PaseoMessageParser {

    fun parse(rawText: String, nowMs: Long = System.currentTimeMillis()): ParsedPaseoFrame {
        val root = runCatching { JSONObject(rawText) }.getOrNull()
            ?: return ParsedPaseoFrame.GenericEvent(
                PaseoStreamEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = nowMs,
                    category = EventCategory.SYSTEM,
                    title = "Text frame",
                    detail = rawText.take(180),
                    rawJson = rawText
                )
            )

        val type = root.optString("type").ifBlank {
            root.optString("event").ifBlank {
                root.optString("method")
            }
        }.lowercase()

        val payload = root.optJSONObject("payload")
            ?: root.optJSONObject("data")
            ?: root.optJSONObject("result")
            ?: root.optJSONObject("params")
            ?: root

        if (type == "pong" || type == "heartbeat" || root.optString("op").equals("pong", true)) {
            val ts = payload.optLong("timestamp", -1L).takeIf { it > 0L }
            return ParsedPaseoFrame.Pong(ts)
        }

        // 1. Workspaces list
        val workspacesArray = payload.optJSONArray("workspaces")
            ?: root.optJSONArray("workspaces")
        if (workspacesArray != null && (type.contains("workspace") || type.isEmpty() || type == "snapshot")) {
            val list = parseWorkspaceArray(workspacesArray, nowMs)
            return ParsedPaseoFrame.WorkspacesSnapshot(
                workspaces = list,
                event = PaseoStreamEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = nowMs,
                    category = EventCategory.WORKSPACE,
                    title = "Workspaces synced (${list.size})",
                    detail = list.joinToString(", ") { it.name }.ifBlank { "No active workspaces" },
                    rawJson = rawText
                )
            )
        }

        // 2. Approval / Permission prompt
        if (type.contains("approval") || type.contains("permission")) {
            if (type.contains("resolved") || type.contains("approved") || type.contains("denied")) {
                val approvalId = payload.optString("approvalId")
                    .ifBlank { payload.optString("requestId") }
                    .ifBlank { payload.optString("id") }
                return ParsedPaseoFrame.ApprovalResolved(
                    approvalId = approvalId,
                    event = PaseoStreamEvent(
                        id = UUID.randomUUID().toString(),
                        timestampMs = nowMs,
                        category = EventCategory.APPROVAL,
                        title = "Approval resolved",
                        detail = "Request $approvalId closed ($type)",
                        rawJson = rawText
                    )
                )
            } else {
                val approval = parseApproval(payload, nowMs)
                return ParsedPaseoFrame.ApprovalRequested(
                    approval = approval,
                    event = PaseoStreamEvent(
                        id = UUID.randomUUID().toString(),
                        timestampMs = nowMs,
                        category = EventCategory.APPROVAL,
                        title = "Approval needed: ${approval.toolName}",
                        detail = approval.command.ifBlank { approval.summary },
                        rawJson = rawText
                    )
                )
            }
        }

        // 3. Agents list
        val agentsArray = payload.optJSONArray("agents")
            ?: payload.optJSONArray("sessions")
            ?: root.optJSONArray("agents")
        if (agentsArray != null && (type.contains("agent") || type.contains("session"))) {
            val defaultWsId = payload.optString("workspaceId")
                .ifBlank { payload.optString("workspace") }
                .ifBlank { "default" }
            val agents = parseAgentsArray(agentsArray, defaultWsId, nowMs)
            return ParsedPaseoFrame.AgentsSnapshot(
                agents = agents,
                event = PaseoStreamEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = nowMs,
                    category = EventCategory.AGENT,
                    title = "Agents updated (${agents.size})",
                    detail = agents.take(3).joinToString(" · ") { "${it.name}: ${it.status.label}" }
                        .ifBlank { "No active agents" },
                    rawJson = rawText
                )
            )
        }

        // 4. Diff / Git status update
        if (type.contains("diff") || type.contains("git")) {
            val wsId = payload.optString("workspaceId")
                .ifBlank { payload.optString("workspace") }
                .ifBlank { "default" }
            val diffObj = payload.optJSONObject("diff") ?: payload.optJSONObject("stats") ?: payload
            val diff = parseDiffStats(diffObj)
            return ParsedPaseoFrame.DiffUpdated(
                workspaceId = wsId,
                diffStats = diff,
                event = PaseoStreamEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = nowMs,
                    category = EventCategory.WORKSPACE,
                    title = "Git diff updated",
                    detail = "${diff.filesChanged} files (+${diff.additions} / -${diff.deletions})",
                    rawJson = rawText
                )
            )
        }

        // 5. Single Workspace upsert
        val wsObj = payload.optJSONObject("workspace")
        if (wsObj != null || type.contains("workspace")) {
            val targetObj = wsObj ?: payload
            val ws = parseWorkspace(targetObj, nowMs)
            return ParsedPaseoFrame.WorkspaceUpsert(
                workspace = ws,
                event = PaseoStreamEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = nowMs,
                    category = EventCategory.WORKSPACE,
                    title = "${ws.name} · ${(ws.progress * 100).toInt()}%",
                    detail = ws.activeTask.ifBlank { "${ws.status} on ${ws.branch}" },
                    rawJson = rawText
                )
            )
        }

        // 6. Single Agent or timeline item update
        val agentObj = payload.optJSONObject("agent") ?: payload.optJSONObject("session")
        if (agentObj != null || type.contains("agent") || type.contains("timeline") || type.contains("progress")) {
            val targetObj = agentObj ?: payload
            val wsId = targetObj.optString("workspaceId")
                .ifBlank { payload.optString("workspaceId") }
                .ifBlank { targetObj.optString("workspace") }
                .ifBlank { "default" }
            val agent = parseAgent(targetObj, wsId, nowMs)
            return ParsedPaseoFrame.AgentUpsert(
                agent = agent,
                event = PaseoStreamEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = nowMs,
                    category = EventCategory.AGENT,
                    title = "${agent.name} (${agent.status.label})",
                    detail = agent.currentStep.ifBlank { agent.lastMessage }.ifBlank { type.ifBlank { "State update" } },
                    rawJson = rawText
                )
            )
        }

        // 7. Generic event fallback
        val summary = payload.optString("message")
            .ifBlank { payload.optString("status") }
            .ifBlank { payload.optString("summary") }
            .ifBlank { rawText.take(140) }
        return ParsedPaseoFrame.GenericEvent(
            PaseoStreamEvent(
                id = UUID.randomUUID().toString(),
                timestampMs = nowMs,
                category = EventCategory.SYSTEM,
                title = type.ifBlank { "Daemon event" },
                detail = summary,
                rawJson = rawText
            )
        )
    }

    private fun parseWorkspaceArray(array: JSONArray, nowMs: Long): List<PaseoWorkspace> {
        val result = mutableListOf<PaseoWorkspace>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result += parseWorkspace(obj, nowMs)
        }
        return result
    }

    private fun parseWorkspace(obj: JSONObject, nowMs: Long): PaseoWorkspace {
        val id = obj.optString("id")
            .ifBlank { obj.optString("workspaceId") }
            .ifBlank { obj.optString("slug") }
            .ifBlank { obj.optString("name") }
            .ifBlank { "workspace-default" }

        val cwd = obj.optString("cwd")
            .ifBlank { obj.optString("path") }
            .ifBlank { obj.optString("worktreePath") }

        val name = obj.optString("name")
            .ifBlank { obj.optString("title") }
            .ifBlank { cwd.substringAfterLast('/').ifBlank { id } }

        val branch = obj.optString("branch")
            .ifBlank { obj.optString("gitBranch") }
            .ifBlank { obj.optJSONObject("git")?.optString("branch").orEmpty() }
            .ifBlank { "main" }

        val agentsArray = obj.optJSONArray("agents") ?: obj.optJSONArray("sessions")
        val agents = if (agentsArray != null) parseAgentsArray(agentsArray, id, nowMs) else emptyList()

        val rawProgress = extractProgress(obj)
        val computedProgress = rawProgress ?: if (agents.isNotEmpty()) {
            agents.map { it.progress }.average().toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

        val status = obj.optString("status")
            .ifBlank { obj.optString("state") }
            .ifBlank {
                when {
                    agents.any { it.status == AgentStatus.WAITING_APPROVAL } -> "Waiting Approval"
                    agents.any { it.status == AgentStatus.RUNNING } -> "Running"
                    agents.isNotEmpty() && agents.all { it.status == AgentStatus.COMPLETED } -> "Completed"
                    else -> "Active"
                }
            }

        val activeTask = obj.optString("activeTask")
            .ifBlank { obj.optString("currentTask") }
            .ifBlank { obj.optString("summary") }
            .ifBlank { obj.optString("message") }
            .ifBlank { agents.firstOrNull { it.status == AgentStatus.RUNNING }?.currentStep.orEmpty() }

        val diffObj = obj.optJSONObject("diff")
            ?: obj.optJSONObject("diffStats")
            ?: obj.optJSONObject("git")
        val diffStats = if (diffObj != null) parseDiffStats(diffObj) else WorkspaceDiffStats()

        return PaseoWorkspace(
            id = id,
            name = name,
            branch = branch,
            cwd = cwd,
            status = status,
            progress = computedProgress,
            activeTask = activeTask,
            agents = agents,
            diffStats = diffStats,
            updatedAtMs = nowMs
        )
    }

    private fun parseAgentsArray(array: JSONArray, defaultWorkspaceId: String, nowMs: Long): List<PaseoAgent> {
        val result = mutableListOf<PaseoAgent>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result += parseAgent(obj, defaultWorkspaceId, nowMs)
        }
        return result
    }

    private fun parseAgent(obj: JSONObject, defaultWorkspaceId: String, nowMs: Long): PaseoAgent {
        val id = obj.optString("id")
            .ifBlank { obj.optString("agentId") }
            .ifBlank { obj.optString("sessionId") }
            .ifBlank { UUID.randomUUID().toString().take(8) }

        val wsId = obj.optString("workspaceId")
            .ifBlank { obj.optString("workspace") }
            .ifBlank { defaultWorkspaceId }

        val provider = obj.optString("provider")
            .ifBlank { obj.optJSONObject("config")?.optString("provider").orEmpty() }
            .ifBlank { obj.optString("model") }
            .ifBlank { "paseo-agent" }

        val name = obj.optString("name")
            .ifBlank { obj.optString("title") }
            .ifBlank { provider.substringAfterLast('/').ifBlank { "Agent $id" } }

        val statusRaw = obj.optString("status")
            .ifBlank { obj.optString("state") }
            .lowercase()

        val status = when {
            statusRaw.contains("approv") || statusRaw.contains("wait") || statusRaw.contains("perm") -> AgentStatus.WAITING_APPROVAL
            statusRaw.contains("run") || statusRaw.contains("work") || statusRaw.contains("exec") || statusRaw.contains("stream") || statusRaw.contains("active") -> AgentStatus.RUNNING
            statusRaw.contains("done") || statusRaw.contains("finish") || statusRaw.contains("complete") || statusRaw.contains("success") -> AgentStatus.COMPLETED
            statusRaw.contains("err") || statusRaw.contains("fail") -> AgentStatus.ERROR
            else -> AgentStatus.IDLE
        }

        val progress = extractProgress(obj) ?: when (status) {
            AgentStatus.COMPLETED -> 1f
            AgentStatus.RUNNING -> 0.5f
            AgentStatus.WAITING_APPROVAL -> 0.65f
            else -> 0f
        }

        val currentStep = obj.optString("currentStep")
            .ifBlank { obj.optString("tool") }
            .ifBlank { obj.optString("step") }
            .ifBlank { obj.optString("action") }
            .ifBlank { obj.optString("prompt").take(80) }

        val lastMessage = obj.optString("lastMessage")
            .ifBlank { obj.optString("message") }
            .ifBlank { obj.optString("output") }
            .ifBlank { obj.optString("text") }
            .take(180)

        return PaseoAgent(
            id = id,
            workspaceId = wsId,
            name = name,
            provider = provider,
            status = status,
            progress = progress,
            currentStep = currentStep,
            lastMessage = lastMessage,
            updatedAtMs = nowMs
        )
    }

    private fun parseApproval(obj: JSONObject, nowMs: Long): PendingApproval {
        val id = obj.optString("approvalId")
            .ifBlank { obj.optString("requestId") }
            .ifBlank { obj.optString("id") }
            .ifBlank { UUID.randomUUID().toString().take(8) }

        val agentId = obj.optString("agentId").ifBlank { obj.optString("sessionId") }
        val agentName = obj.optString("agentName").ifBlank { agentId.ifBlank { "Agent" } }
        val workspaceId = obj.optString("workspaceId").ifBlank { obj.optString("workspace") }.ifBlank { "default" }
        val toolName = obj.optString("toolName")
            .ifBlank { obj.optString("tool") }
            .ifBlank { obj.optString("action") }
            .ifBlank { "Shell / File Action" }
        val command = obj.optString("command")
            .ifBlank { obj.optString("input") }
            .ifBlank { obj.optString("args") }
        val summary = obj.optString("summary")
            .ifBlank { obj.optString("description") }
            .ifBlank { obj.optString("message") }
            .ifBlank { "Awaiting approval" }

        return PendingApproval(
            id = id,
            agentId = agentId,
            agentName = agentName,
            workspaceId = workspaceId,
            toolName = toolName,
            command = command,
            summary = summary,
            requestedAtMs = nowMs
        )
    }

    private fun parseDiffStats(obj: JSONObject): WorkspaceDiffStats {
        return WorkspaceDiffStats(
            filesChanged = obj.optInt("filesChanged", obj.optInt("files", 0)),
            additions = obj.optInt("additions", obj.optInt("insertions", obj.optInt("added", 0))),
            deletions = obj.optInt("deletions", obj.optInt("removed", 0))
        )
    }

    private fun extractProgress(obj: JSONObject): Float? {
        if (!obj.has("progress") && !obj.has("percent") && !obj.has("percentage")) return null
        val raw = when {
            obj.has("progress") -> obj.optDouble("progress", Double.NaN)
            obj.has("percent") -> obj.optDouble("percent", Double.NaN)
            else -> obj.optDouble("percentage", Double.NaN)
        }
        if (raw.isNaN()) return null
        return if (raw > 1.0) (raw / 100.0).toFloat().coerceIn(0f, 1f) else raw.toFloat().coerceIn(0f, 1f)
    }
}
