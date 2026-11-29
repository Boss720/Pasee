package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PaseoPreferences
import com.example.model.PaseoTelemetryState
import com.example.overlay.PaseoFloatingOverlayHud
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SignalTeal
import kotlin.math.roundToInt

@Composable
fun ConfigureScreen(
    telemetry: PaseoTelemetryState,
    preferences: PaseoPreferences,
    onSaveConnection: (url: String, workspace: String, token: String, autoReconnect: Boolean) -> Unit,
    onUpdateOverlayAppearance: (
        startCompact: Boolean?,
        snapToEdge: Boolean?,
        opacity: Float?,
        showSparkline: Boolean?,
        showDiffs: Boolean?
    ) -> Unit,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var urlInput by rememberSaveable { mutableStateOf(preferences.daemonUrl) }
    var workspaceInput by rememberSaveable { mutableStateOf(preferences.targetWorkspace) }
    var tokenInput by rememberSaveable { mutableStateOf(preferences.authToken) }
    var autoReconnectInput by rememberSaveable { mutableStateOf(preferences.autoReconnect) }

    LaunchedEffect(preferences.daemonUrl, preferences.targetWorkspace, preferences.authToken, preferences.autoReconnect) {
        if (urlInput.isBlank()) urlInput = preferences.daemonUrl
    }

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
            // 1. Paseo Daemon Connection Card
            item(key = "daemon_connection_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.config_daemon_section),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text(stringResource(R.string.config_url_label)) },
                            placeholder = { Text(stringResource(R.string.config_url_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("daemon_url_input")
                        )

                        OutlinedTextField(
                            value = workspaceInput,
                            onValueChange = { workspaceInput = it },
                            label = { Text(stringResource(R.string.config_workspace_label)) },
                            placeholder = { Text(stringResource(R.string.config_workspace_hint)) },
                            leadingIcon = {
                                Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("target_workspace_input")
                        )

                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text(stringResource(R.string.config_token_label)) },
                            placeholder = { Text(stringResource(R.string.config_token_hint)) },
                            leadingIcon = {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_token_input")
                        )

                        PreferenceSwitchRow(
                            label = stringResource(R.string.config_auto_reconnect),
                            checked = autoReconnectInput,
                            onCheckedChange = { autoReconnectInput = it },
                            testTag = "auto_reconnect_switch"
                        )

                        Button(
                            onClick = {
                                onSaveConnection(urlInput, workspaceInput, tokenInput, autoReconnectInput)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_connect_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalTeal,
                                contentColor = ObsidianBg
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.config_save_connect),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 2. Floating HUD Appearance Settings
            item(key = "hud_appearance_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = stringResource(R.string.config_hud_section),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        PreferenceSwitchRow(
                            label = stringResource(R.string.config_start_compact),
                            checked = preferences.overlayStartCompact,
                            onCheckedChange = { onUpdateOverlayAppearance(it, null, null, null, null) },
                            testTag = "start_compact_switch"
                        )

                        PreferenceSwitchRow(
                            label = stringResource(R.string.config_snap_edge),
                            checked = preferences.overlaySnapToEdge,
                            onCheckedChange = { onUpdateOverlayAppearance(null, it, null, null, null) },
                            testTag = "snap_edge_switch"
                        )

                        PreferenceSwitchRow(
                            label = stringResource(R.string.config_show_sparkline),
                            checked = preferences.showSparkline,
                            onCheckedChange = { onUpdateOverlayAppearance(null, null, null, it, null) },
                            testTag = "show_sparkline_switch"
                        )

                        PreferenceSwitchRow(
                            label = stringResource(R.string.config_show_diffs),
                            checked = preferences.showDiffs,
                            onCheckedChange = { onUpdateOverlayAppearance(null, null, null, null, it) },
                            testTag = "show_diffs_switch"
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.config_opacity_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${(preferences.overlayOpacity * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = preferences.overlayOpacity,
                                onValueChange = { value ->
                                    onUpdateOverlayAppearance(null, null, value, null, null)
                                },
                                valueRange = 0.65f..1.0f,
                                modifier = Modifier.testTag("overlay_opacity_slider")
                            )
                        }
                    }
                }
            }

            // 3. Interactive Draggable HUD Preview Sandbox
            item(key = "hud_preview_sandbox") {
                InteractiveHudPreviewCard(
                    telemetry = telemetry,
                    preferences = preferences,
                    onApprove = onApprove,
                    onDeny = onDeny,
                    onReconnect = onReconnect
                )
            }

            item(key = "bottom_pad") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun InteractiveHudPreviewCard(
    telemetry: PaseoTelemetryState,
    preferences: PaseoPreferences,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
    onReconnect: () -> Unit
) {
    var previewCompact by rememberSaveable(preferences.overlayStartCompact) {
        mutableStateOf(preferences.overlayStartCompact)
    }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PictureInPictureAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = stringResource(R.string.config_preview_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Drag the floating HUD or toggle compact pill mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(ObsidianBg, ObsidianSurface, ObsidianBg)
                        )
                    )
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val maxHorizontalPx = with(density) { (maxWidth - 24.dp).toPx() / 2f }.coerceAtLeast(30f)
                val maxVerticalPx = with(density) { (maxHeight - 24.dp).toPx() / 2f }.coerceAtLeast(30f)

                PaseoFloatingOverlayHud(
                    telemetry = telemetry,
                    preferences = preferences,
                    isCompact = previewCompact,
                    onToggleCompact = {
                        previewCompact = !previewCompact
                        offsetX = 0f
                        offsetY = 0f
                    },
                    onDragDelta = { dx, dy ->
                        offsetX = (offsetX + dx).coerceIn(-maxHorizontalPx * 0.45f, maxHorizontalPx * 0.45f)
                        offsetY = (offsetY + dy).coerceIn(-maxVerticalPx * 0.45f, maxVerticalPx * 0.45f)
                    },
                    onDragEnd = {
                        if (previewCompact && preferences.overlaySnapToEdge) {
                            offsetX = if (offsetX >= 0f) maxHorizontalPx * 0.42f else -maxHorizontalPx * 0.42f
                        }
                    },
                    onReconnect = onReconnect,
                    onOpenApp = {},
                    onCloseOverlay = { previewCompact = true },
                    onApprove = onApprove,
                    onDeny = onDeny,
                    modifier = Modifier.offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                )
            }
        }
    }
}
