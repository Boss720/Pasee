package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ParsedPaseoFrame
import com.example.data.PaseoMessageParser
import com.example.model.AgentStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Paseo HUD", appName)
    }

    @Test
    fun `parse paseo workspace snapshot frame`() {
        val json = """
            {
              "type": "workspaces.list",
              "payload": {
                "workspaces": [
                  {
                    "id": "ws-storefront",
                    "name": "storefront",
                    "branch": "feat/checkout-v2",
                    "progress": 72,
                    "status": "Running",
                    "diff": { "filesChanged": 4, "additions": 120, "deletions": 18 }
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = PaseoMessageParser.parse(json, 1_000L)
        assertTrue(parsed is ParsedPaseoFrame.WorkspacesSnapshot)
        val snapshot = parsed as ParsedPaseoFrame.WorkspacesSnapshot
        assertEquals(1, snapshot.workspaces.size)
        val ws = snapshot.workspaces.first()
        assertEquals("ws-storefront", ws.id)
        assertEquals("feat/checkout-v2", ws.branch)
        assertEquals(0.72f, ws.progress, 0.001f)
        assertEquals(120, ws.diffStats.additions)
    }

    @Test
    fun `parse paseo approval requested frame`() {
        val json = """
            {
              "type": "approval.requested",
              "payload": {
                "approvalId": "apr-91",
                "agentId": "ag-1",
                "agentName": "claude-opus",
                "workspaceId": "ws-storefront",
                "toolName": "Bash",
                "command": "npm test -- --run"
              }
            }
        """.trimIndent()

        val parsed = PaseoMessageParser.parse(json, 2_000L)
        assertTrue(parsed is ParsedPaseoFrame.ApprovalRequested)
        val approval = (parsed as ParsedPaseoFrame.ApprovalRequested).approval
        assertEquals("apr-91", approval.id)
        assertEquals("Bash", approval.toolName)
        assertEquals("npm test -- --run", approval.command)
    }

    @Test
    fun `parse paseo agent update frame`() {
        val json = """
            {
              "type": "agent.updated",
              "payload": {
                "id": "ag-42",
                "workspaceId": "ws-storefront",
                "provider": "codex/gpt-5.5",
                "status": "running",
                "progress": 0.64,
                "currentStep": "Running integration test suite"
              }
            }
        """.trimIndent()

        val parsed = PaseoMessageParser.parse(json, 3_000L)
        assertTrue(parsed is ParsedPaseoFrame.AgentUpsert)
        val agent = (parsed as ParsedPaseoFrame.AgentUpsert).agent
        assertEquals("ag-42", agent.id)
        assertEquals(AgentStatus.RUNNING, agent.status)
        assertEquals(0.64f, agent.progress, 0.001f)
    }
}
