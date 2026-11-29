package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AgentStatus
import com.example.model.ConnectionStatus
import com.example.model.PaseoAgent
import com.example.model.PaseoPreferences
import com.example.model.PaseoTelemetryState
import com.example.model.PaseoWorkspace
import com.example.model.PendingApproval
import com.example.ui.components.ConnectionStatusBadge
import com.example.ui.components.EventPulseSparkline
import com.example.ui.components.LivePulseDot
import com.example.ui.components.SegmentedProgressRail
import com.example.ui.components.agentStatusColor
import com.example.ui.components.formatClockTime
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CobaltCyan
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DiffAddedGreen
import com.example.ui.theme.DiffRemovedRed
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalTeal

@Composable
fun WorkspaceDashboardScreen(
    telemetry: PaseoTelemetryState,
    preferences: PaseoPreferences,
    canDrawOverlays: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onToggleOverlay: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
    onNavigateConfigure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeWorkspace = telemetry.activeWorkspace
    val isConnected = telemetry.connectionStatus is ConnectionStatus.Connected

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Atmospheric Hero Control Card
            item(key = "hero_control") {
                OverlayHeroControlCard(
                    telemetry = telemetry,
                    preferences = preferences,
                    canDrawOverlays = canDrawOverlays,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onToggleOverlay = onToggleOverlay,
                    onConnect = onConnect,
                    onDisconnect = onDisconnect,
                    onRefresh = onRefresh
                )
            }

            // 2. Overlay Permission Notice if missing
            if (!canDrawOverlays) {
                item(key = "permission_banner") {
                    OverlayPermissionCard(onGrant = onRequestOverlayPermission)
                }
            }

            // 3. Workspace selector strip (when daemon reports multiple workspaces)
            if (telemetry.workspaces.size > 1) {
                item(key = "workspace_selector") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "WORKSPACES (${telemetry.workspaces.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(telemetry.workspaces, key = { it.id }) { ws ->
                                val selected = ws.id == activeWorkspace?.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectWorkspace(ws.id) },
                                    label = {
                                        Text(
                                            text = "${ws.name} · ${(ws.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Layers,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("workspace_chip_${ws.id}")
                                )
                            }
                        }
                    }
                }
            }

            // 4. Pending Approvals (Urgent human-in-the-loop prompts)
            if (telemetry.pendingApprovals.isNotEmpty()) {
                item(key = "approvals_header") {
                    SectionLabel(
                        title = stringResource(R.string.pending_approvals_header),
                        badge = telemetry.pendingApprovals.size.toString(),
                        accent = AmberPulse
                    )
                }
                items(telemetry.pendingApprovals, key = { it.id }) { approval ->
                    ApprovalActionCard(
                        approval = approval,
                        onApprove = { onApprove(approval.id) },
                        onDeny = { onDeny(approval.id) }
                    )
                }
            }

            // 5. Active Workspace Telemetry or Empty Setup State
            if (activeWorkspace != null) {
                item(key = "workspace_telemetry") {
                    ActiveWorkspaceProgressCard(
                        workspace = activeWorkspace,
                        telemetry = telemetry
                    )
                }

                item(key = "agents_header") {
                    SectionLabel(
                        title = stringResource(R.string.active_agents_header),
                        badge = activeWorkspace.agents.size.toString(),
                        accent = SignalTeal
                    )
                }

                if (activeWorkspace.agents.isEmpty()) {
                    item(key = "no_agents") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SmartToy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.no_agents_yet),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(activeWorkspace.agents, key = { it.id }) { agent ->
                        AgentTelemetryCard(agent = agent)
                    }
                }
            } else {
                item(key = "empty_workspace") {
                    EmptyWorkspaceCard(
                        isConnected = isConnected,
                        daemonUrl = preferences.daemonUrl,
                        onConfigure = onNavigateConfigure,
                        onConnect = onConnect
                    )
                }
            }

            // 6. Live Event Pulse Card (always visible for real-time connection heartbeat)
            item(key = "pulse_card") {
                LiveEventPulseCard(telemetry = telemetry)
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun OverlayHeroControlCard(
    telemetry: PaseoTelemetryState,
    preferences: PaseoPreferences,
    canDrawOverlays: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onToggleOverlay: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit
) {
    val isConnected = telemetry.connectionStatus is ConnectionStatus.Connected
    val isConnecting = telemetry.connectionStatus is ConnectionStatus.Connecting ||
        telemetry.connectionStatus is ConnectionStatus.Reconnecting

    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        colors = CardDefaults.cardColors(containerColor = ObsidianBg),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_paseo_hud_hero_1795929345810),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBg.copy(alpha = 0.72f),
                                ObsidianBg.copy(alpha = 0.88f),
                                ObsidianBg.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConnectionStatusBadge(status = telemetry.connectionStatus)

                    val overlayBadgeColor = if (telemetry.isOverlayRunning) SignalTeal else Color(0xFF94A3B8)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(overlayBadgeColor.copy(alpha = 0.16f))
                            .border(1.dp, overlayBadgeColor.copy(alpha = 0.4f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureInPictureAlt,
                            contentDescription = null,
                            tint = overlayBadgeColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(
                                if (telemetry.isOverlayRunning) R.string.overlay_active_badge
                                else R.string.overlay_inactive_badge
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = overlayBadgeColor
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = telemetry.activeWorkspace?.name
                            ?: preferences.targetWorkspace.ifBlank { "Paseo Control HUD" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFF8FAFC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = preferences.daemonUrl,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Primary Floating Overlay Action
                Button(
                    onClick = {
                        if (canDrawOverlays) onToggleOverlay() else onRequestOverlayPermission()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("toggle_overlay_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.isOverlayRunning) CoralAlert else SignalTeal,
                        contentColor = if (telemetry.isOverlayRunning) Color.White else ObsidianBg
                    )
                ) {
                    Icon(
                        imageVector = if (telemetry.isOverlayRunning) Icons.Default.Close else Icons.Default.PictureInPictureAlt,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            !canDrawOverlays -> stringResource(R.string.overlay_permission_grant)
                            telemetry.isOverlayRunning -> stringResource(R.string.overlay_stop)
                            else -> stringResource(R.string.overlay_launch)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Secondary Daemon Link Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = { if (isConnected || isConnecting) onDisconnect() else onConnect() },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("connection_toggle_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF1E293B),
                            contentColor = Color(0xFFF1F5F9)
                        )
                    ) {
                        Icon(
                            imageVector = if (isConnected || isConnecting) Icons.Default.LinkOff else Icons.Default.Link,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isConnected || isConnecting) R.string.disconnect_now else R.string.connect_now
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onRefresh,
                        enabled = isConnected,
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("refresh_workspace_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF334155))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.send_ping),
                            tint = if (isConnected) CobaltCyan else Color(0xFF64748B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayPermissionCard(onGrant: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AmberPulse.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, AmberPulse.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = AmberPulse,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.overlay_permission_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.overlay_permission_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onGrant,
                modifier = Modifier.testTag("grant_permission_banner_button"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Enable", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ActiveWorkspaceProgressCard(
    workspace: PaseoWorkspace,
    telemetry: PaseoTelemetryState
) {
    val percent = (workspace.progress * 100).toInt()
    val runningCount = workspace.agents.count { it.status == AgentStatus.RUNNING }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_workspace_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = workspace.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountTree,
                            contentDescription = null,
                            tint = CobaltCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = workspace.branch,
                            style = MaterialTheme.typography.labelMedium,
                            color = CobaltCyan
                        )
                        if (workspace.cwd.isNotBlank()) {
                            Text(
                                text = "· ${workspace.cwd}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = JetBrainsMonoFamily
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            SegmentedProgressRail(
                progress = workspace.progress,
                isActive = runningCount > 0,
                height = 10.dp
            )

            AnimatedVisibility(visible = workspace.activeTask.isNotBlank()) {
                Text(
                    text = workspace.activeTask,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Metrics strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricChipTile(
                    label = "STATUS",
                    value = workspace.status,
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricChipTile(
                    label = "AGENTS",
                    value = "$runningCount / ${workspace.agents.size}",
                    valueColor = CobaltCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricChipTile(
                    label = "DIFF",
                    value = "+${workspace.diffStats.additions} -${workspace.diffStats.deletions}",
                    valueColor = if (workspace.diffStats.additions >= workspace.diffStats.deletions) DiffAddedGreen else DiffRemovedRed,
                    modifier = Modifier.weight(1f)
                )
            }

            telemetry.lastEventAtMs?.let { ts ->
                Text(
                    text = "Last update ${formatClockTime(ts)} · ${workspace.diffStats.filesChanged} files modified",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricChipTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ApprovalActionCard(
    approval: PendingApproval,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AmberPulse.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, AmberPulse.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("approval_card_${approval.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = AmberPulse,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = approval.toolName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${approval.agentName} · ${formatClockTime(approval.requestedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = approval.command.ifBlank { approval.summary },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDeny,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("deny_approval_${approval.id}"),
                    border = BorderStroke(1.dp, CoralAlert)
                ) {
                    Text(stringResource(R.string.deny_action), color = CoralAlert)
                }
                Button(
                    onClick = onApprove,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("approve_approval_${approval.id}"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalTeal,
                        contentColor = ObsidianBg
                    )
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.approve_action), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AgentTelemetryCard(agent: PaseoAgent) {
    val accent = agentStatusColor(agent.status)
    val percent = (agent.progress * 100).toInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_card_${agent.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    LivePulseDot(
                        color = accent,
                        isPulsing = agent.status == AgentStatus.RUNNING || agent.status == AgentStatus.WAITING_APPROVAL,
                        size = 6.dp
                    )
                    Column {
                        Text(
                            text = agent.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${agent.provider} · ${agent.status.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                    color = accent
                )
            }

            SegmentedProgressRail(
                progress = agent.progress,
                isActive = agent.status == AgentStatus.RUNNING,
                accentColor = accent,
                secondaryColor = CobaltCyan,
                height = 6.dp
            )

            val detail = agent.currentStep.ifBlank { agent.lastMessage }
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyWorkspaceCard(
    isConnected: Boolean,
    daemonUrl: String,
    onConfigure: () -> Unit,
    onConnect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_workspace_card")
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = if (isConnected) "Connected — Awaiting Workspace Events" else stringResource(R.string.empty_workspace_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (isConnected) {
                    "Listening on $daemonUrl. Once your Paseo daemon emits workspace or agent frames, live progress will populate here and inside the floating overlay."
                } else {
                    stringResource(R.string.empty_workspace_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onConfigure,
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("empty_configure_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.go_to_configure))
                }
                if (!isConnected) {
                    OutlinedButton(
                        onClick = onConnect,
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("empty_connect_button")
                    ) {
                        Text(stringResource(R.string.connect_now))
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveEventPulseCard(telemetry: PaseoTelemetryState) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.activity_throughput_header),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        append("${telemetry.framesReceived} frames")
                        telemetry.lastPingLatencyMs?.let { append(" · ${it}ms") }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = CobaltCyan
                )
            }
            EventPulseSparkline(
                buckets = telemetry.eventPulseBuckets,
                height = 52.dp
            )
        }
    }
}

@Composable
private fun SectionLabel(
    title: String,
    badge: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
