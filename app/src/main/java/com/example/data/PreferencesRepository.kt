package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PaseoPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.paseoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "paseo_hud_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DAEMON_URL = stringPreferencesKey("daemon_url")
        val TARGET_WORKSPACE = stringPreferencesKey("target_workspace")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val OVERLAY_START_COMPACT = booleanPreferencesKey("overlay_start_compact")
        val OVERLAY_SNAP_TO_EDGE = booleanPreferencesKey("overlay_snap_to_edge")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val SHOW_SPARKLINE = booleanPreferencesKey("show_sparkline")
        val SHOW_DIFFS = booleanPreferencesKey("show_diffs")
    }

    val preferencesFlow: Flow<PaseoPreferences> = context.paseoDataStore.data.map { prefs ->
        PaseoPreferences(
            daemonUrl = prefs[Keys.DAEMON_URL] ?: "ws://10.0.2.2:6767/ws",
            targetWorkspace = prefs[Keys.TARGET_WORKSPACE] ?: "",
            authToken = prefs[Keys.AUTH_TOKEN] ?: "",
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            overlayStartCompact = prefs[Keys.OVERLAY_START_COMPACT] ?: false,
            overlaySnapToEdge = prefs[Keys.OVERLAY_SNAP_TO_EDGE] ?: true,
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.94f).coerceIn(0.65f, 1.0f),
            showSparkline = prefs[Keys.SHOW_SPARKLINE] ?: true,
            showDiffs = prefs[Keys.SHOW_DIFFS] ?: true
        )
    }

    suspend fun saveConnectionConfig(
        daemonUrl: String,
        targetWorkspace: String,
        authToken: String,
        autoReconnect: Boolean
    ) {
        context.paseoDataStore.edit { prefs ->
            prefs[Keys.DAEMON_URL] = daemonUrl.trim()
            prefs[Keys.TARGET_WORKSPACE] = targetWorkspace.trim()
            prefs[Keys.AUTH_TOKEN] = authToken.trim()
            prefs[Keys.AUTO_RECONNECT] = autoReconnect
        }
    }

    suspend fun updateOverlayAppearance(
        startCompact: Boolean? = null,
        snapToEdge: Boolean? = null,
        opacity: Float? = null,
        showSparkline: Boolean? = null,
        showDiffs: Boolean? = null
    ) {
        context.paseoDataStore.edit { prefs ->
            startCompact?.let { prefs[Keys.OVERLAY_START_COMPACT] = it }
            snapToEdge?.let { prefs[Keys.OVERLAY_SNAP_TO_EDGE] = it }
            opacity?.let { prefs[Keys.OVERLAY_OPACITY] = it.coerceIn(0.65f, 1.0f) }
            showSparkline?.let { prefs[Keys.SHOW_SPARKLINE] = it }
            showDiffs?.let { prefs[Keys.SHOW_DIFFS] = it }
        }
    }
}
