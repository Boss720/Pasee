package com.example.overlay

import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AgentStatus
import com.example.model.ConnectionStatus
import com.example.model.PaseoPreferences
import com.example.model.PaseoTelemetryState
import com.example.ui.components.EventPulseSparkline
import com.example.ui.components.LivePulseDot
import com.example.ui.components.MiniProgressRing
import com.example.ui.components.SegmentedProgressRail
import com.example.ui.components.agentStatusColor
import com.example.ui.components.connectionColor
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CobaltCyan
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DiffAddedGreen
import com.example.ui.theme.DiffRemovedRed
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.SignalTeal
import com.example.ui.theme.TextPrimaryDark
import com.example.ui.theme.TextSecondaryDark
import kotlin.math.hypot

/**
 * Tracks hardware screen coordinates (MotionEvent.rawX / rawY) so dragging a
 * WindowManager overlay never suffers from coordinate oscillation or frame jitter.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.rawScreenDrag(
    onDragDelta: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onTap: (() -> Unit)? = null
): Modifier = composed {
    val context = LocalContext.current
    val touchSlop = remember(context) { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }
    val state = remember {
        object {
            var downRawX = 0f
            var downRawY = 0f
            var lastRawX = 0f
            var lastRawY = 0f
            var isDragging = false
        }
    }

    pointerInteropFilter { event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                state.downRawX = event.rawX
                state.downRawY = event.rawY
                state.lastRawX = event.rawX
                state.lastRawY = event.rawY
                state.isDragging = false
                true
            }

            MotionEvent.ACTION_MOVE -> {
                val totalDist = hypot(event.rawX - state.downRawX, event.rawY - state.downRawY)
                if (!state.isDragging && totalDist > touchSlop) {
                    state.isDragging = true
                }
                if (state.isDragging) {
                    val dx = event.rawX - state.lastRawX
                    val dy = event.rawY - state.lastRawY
                    if (dx != 0f || dy != 0f) {
                        onDragDelta(dx, dy)
                    }
                }
                state.lastRawX = event.rawX
                state.lastRawY = event.rawY
                true
            }

            MotionEvent.ACTION_UP -> {
                if (state.isDragging) {
                    onDragEnd()
                } else {
                    onTap?.invoke()
                }
                state.isDragging = false
                true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (state.isDragging) {
                    onDragEnd()
                }
                state.isDragging = false
                true
            }

            else -> false
        }
    }
}

@Composable
fun PaseoFloatingOverlayHud(
    telemetry: PaseoTelemetryState,
    preferences: PaseoPreferences,
    isCompact: Boolean,
    onToggleCompact: () -> Unit,
    onDragDelta: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onReconnect: () -> Unit,
    onOpenApp: () -> Unit,
    onCloseOverlay: () -> Unit,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hudAlpha = preferences.overlayOpacity.coerceIn(0.65f, 1.0f)

    AnimatedContent(
        targetState = isCompact,
        transitionSpec = {
            fadeIn(spring(stiffness = Spring.StiffnessMedium)) togetherWith
                fadeOut(spring(stiffness = Spring.StiffnessMedium))
        },
        label = "overlay_mode_transition",
        modifier = modifier.alpha(hudAlpha)
    ) { compact ->
        if (compact) {
            CompactOverlayPill(
                telemetry = telemetry,
                targetWorkspaceHint = preferences.targetWorkspace,
                onExpand = onToggleCompact,
                onDragDelta = onDragDelta,
                onDragEnd = onDragEnd
            )
        } else {
            ExpandedOverlayCard(
                telemetry = telemetry,
                preferences = preferences,
                onMinimize = onToggleCompact,
                onDragDelta = onDragDelta,
                onDragEnd = onDragEnd,
                onReconnect = onReconnect,
                onOpenApp = onOpenApp,
                onCloseOverlay = onCloseOverlay,
                onApprove = onApprove,
                onDeny = onDeny
            )
        }
    }
}

@Composable
private fun CompactOverlayPill(
    telemetry: PaseoTelemetryState,
    targetWorkspaceHint: String,
    onExpand: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val workspace = telemetry.activeWorkspace
    val statusColor = connectionColor(telemetry.connectionStatus)
    val runningAgents = workspace?.agents?.count { it.status == AgentStatus.RUNNING } ?: 0
    val hasApprovals = telemetry.pendingApprovals.isNotEmpty()
    val title = workspace?.name ?: targetWorkspaceHint.ifBlank { "Paseo" }

    Surface(
        modifier = Modifier
            .testTag("overlay_compact_pill")
            .rawScreenDrag(
                onDragDelta = onDragDelta,
                onDragEnd = onDragEnd,
                onTap = onExpand
            ),
        shape = RoundedCornerShape(28.dp),
        color = ObsidianBg.copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    if (hasApprovals) AmberPulse else statusColor.copy(alpha = 0.85f),
                    CobaltCyan.copy(alpha = 0.55f)
                )
            )
        ),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniProgressRing(
                progress = workspace?.progress ?: 0f,
                accentColor = if (hasApprovals) AmberPulse else statusColor,
                trackColor = ObsidianOutline,
                size = 32.dp,
                strokeWidth = 3.dp
            )

            Column(modifier = Modifier.widthIn(max = 128.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LivePulseDot(
                        color = if (hasApprovals) AmberPulse else statusColor,
                        isPulsing = telemetry.connectionStatus is ConnectionStatus.Connected || hasApprovals,
                        size = 5.dp
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimaryDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = when {
                        hasApprovals -> "${telemetry.pendingApprovals.size} approval needed"
                        workspace != null -> "$runningAgents active · ${workspace.branch}"
                        else -> when (telemetry.connectionStatus) {
                            is ConnectionStatus.Connected -> "Awaiting updates"
                            is ConnectionStatus.Connecting -> "Connecting…"
                            is ConnectionStatus.Reconnecting -> "Reconnecting…"
                            is ConnectionStatus.Error -> "Link error"
                            is ConnectionStatus.Disconnected -> "Offline"
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasApprovals) AmberPulse else TextSecondaryDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = stringResource(R.string.cd_expand_overlay),
                tint = TextSecondaryDark,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ExpandedOverlayCard(
    telemetry: PaseoTelemetryState,
    preferences: PaseoPreferences,
    onMinimize: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onReconnect: () -> Unit,
    onOpenApp: () -> Unit,
    onCloseOverlay: () -> Unit,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit
) {
    val workspace = telemetry.activeWorkspace
    val statusColor = connectionColor(telemetry.connectionStatus)
    val isLive = telemetry.connectionStatus is ConnectionStatus.Connected
    val latestApproval = telemetry.pendingApprovals.firstOrNull()
    val latestEvent = telemetry.streamEvents.firstOrNull()
    val workspaceTitle = workspace?.name ?: preferences.targetWorkspace.ifBlank { "Paseo Workspace" }

    Surface(
        modifier = Modifier
            .testTag("overlay_expanded_card")
            .width(296.dp),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianBg.copy(alpha = 0.96f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(
                    statusColor.copy(alpha = 0.65f),
                    ObsidianOutline
                )
            )
        ),
        shadowElevation = 18.dp
    ) {
        Column {
            // Header Bar: Left grip/title area drags smoothly; right buttons remain crisp taps
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(ObsidianSurfaceHigh, ObsidianSurface)
                        )
                    )
                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .rawScreenDrag(
                            onDragDelta = onDragDelta,
                            onDragEnd = onDragEnd
                        )
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = stringResource(R.string.cd_drag_handle),
                        tint = TextSecondaryDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    LivePulseDot(
                        color = statusColor,
                        isPulsing = isLive || telemetry.connectionStatus is ConnectionStatus.Connecting,
                        size = 6.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = workspaceTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildConnectionSubtitle(telemetry),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HudHeaderIconAction(
                    icon = Icons.Default.ExpandLess,
                    contentDescription = stringResource(R.string.cd_collapse_overlay),
                    onClick = onMinimize,
                    testTag = "overlay_collapse_button"
                )
                HudHeaderIconAction(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = stringResource(R.string.cd_open_app),
                    onClick = onOpenApp,
                    testTag = "overlay_open_app_button"
                )
                HudHeaderIconAction(
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_close_overlay),
                    tint = CoralAlert,
                    onClick = onCloseOverlay,
                    testTag = "overlay_close_button"
                )
            }

            HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.6f))

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (workspace != null) {
                    val percent = (workspace.progress * 100).toInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f)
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
                                color = CobaltCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SignalTeal
                        )
                    }

                    SegmentedProgressRail(
                        progress = workspace.progress,
                        isActive = workspace.agents.any { it.status == AgentStatus.RUNNING },
                        height = 7.dp
                    )

                    if (workspace.activeTask.isNotBlank()) {
                        Text(
                            text = workspace.activeTask,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimaryDark.copy(alpha = 0.9f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (workspace.agents.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianSurface)
                                .border(1.dp, ObsidianOutline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            workspace.agents.take(3).forEach { agent ->
                                val agentColor = agentStatusColor(agent.status)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(agentColor)
                                    )
                                    Text(
                                        text = agent.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimaryDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${(agent.progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = agentColor
                                    )
                                }
                            }
                        }
                    }

                    if (preferences.showDiffs && (workspace.diffStats.filesChanged > 0 || workspace.diffStats.additions > 0 || workspace.diffStats.deletions > 0)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${workspace.diffStats.filesChanged} files",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondaryDark
                            )
                            Text(
                                text = "+${workspace.diffStats.additions}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DiffAddedGreen
                            )
                            Text(
                                text = "-${workspace.diffStats.deletions}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DiffRemovedRed
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurface)
                            .border(1.dp, ObsidianOutline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isLive) "Listening for workspace telemetry…" else "Daemon not connected",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimaryDark
                            )
                            Text(
                                text = preferences.daemonUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (latestApproval != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AmberPulse.copy(alpha = 0.14f))
                            .border(1.dp, AmberPulse.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = AmberPulse,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Approval: ${latestApproval.toolName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberPulse,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = latestApproval.command.ifBlank { latestApproval.summary },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimaryDark,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onDeny(latestApproval.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .testTag("overlay_deny_button"),
                                border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.deny_action),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralAlert
                                )
                            }
                            Button(
                                onClick = { onApprove(latestApproval.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .testTag("overlay_approve_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SignalTeal,
                                    contentColor = ObsidianBg
                                ),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.approve_action),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (preferences.showSparkline) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "LIVE PULSE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondaryDark
                            )
                            Text(
                                text = "${telemetry.framesReceived} frames",
                                style = MaterialTheme.typography.labelSmall,
                                color = CobaltCyan
                            )
                        }
                        EventPulseSparkline(
                            buckets = telemetry.eventPulseBuckets,
                            height = 28.dp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = latestEvent?.let { "${it.title}: ${it.detail}" } ?: "Drag header to reposition",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondaryDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ObsidianSurfaceHigh)
                            .clickable(onClick = onReconnect)
                            .testTag("overlay_reconnect_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.cd_reconnect),
                            tint = SignalTeal,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudHeaderIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = TextSecondaryDark,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

private fun buildConnectionSubtitle(telemetry: PaseoTelemetryState): String {
    val latency = telemetry.lastPingLatencyMs?.let { " · ${it}ms" }.orEmpty()
    return when (val st = telemetry.connectionStatus) {
        is ConnectionStatus.Connected -> "Live$latency"
        is ConnectionStatus.Connecting -> "Connecting…"
        is ConnectionStatus.Reconnecting -> "Retrying #${st.attempt}…"
        is ConnectionStatus.Error -> "Error: ${st.message}"
        is ConnectionStatus.Disconnected -> "Offline"
    }
}
