package id.anargya.veacontrol.data

import id.anargya.veacontrol.data.db.ProfileConfigCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ProfileConfigCodecTest {
    private val profile = ServerProfile(
        id = "p1",
        displayName = "VPS",
        host = "1.2.3.4",
        port = 2222,
        username = "root",
        credentialRef = "password:p1:x",
        hostKeyFingerprint = "SHA256:${"A".repeat(43)}",
        console = ConsoleConfig(
            transport = ConsoleTransport.VEA_JSON,
            socketPath = "/tmp/vea-console.sock",
            helperCommand = "node /opt/vea/socket-proxy.js"
        ),
        logs = TmuxConfig(sessionName = "bot", captureLines = 500, pollingIntervalSeconds = 5),
        status = StatusConfig(
            processName = "node",
            processStatusCommand = "pgrep node",
            whatsApp = WhatsAppStatus.Command("test -f /tmp/wa")
        ),
        actions = listOf(RemoteAction("a1", "Restart", "systemctl restart bot", true))
    )

    @Test
    fun `entity round-trips all fields`() {
        val restored = ProfileConfigCodec.toDomain(ProfileConfigCodec.toEntity(profile))
        assertEquals(profile.id, restored.id)
        assertEquals(profile.console.transport, restored.console.transport)
        assertEquals(profile.console.socketPath, restored.console.socketPath)
        assertEquals(profile.logs.captureLines, restored.logs.captureLines)
        assertEquals(profile.status.processStatusCommand, restored.status.processStatusCommand)
        assertEquals(profile.actions, restored.actions)
        assertEquals(profile.hostKeyFingerprint, restored.hostKeyFingerprint)
    }

    @Test
    fun `corrupt config json falls back to defaults`() {
        val entity = ProfileConfigCodec.toEntity(profile).copy(configJson = "{not valid")
        val restored = ProfileConfigCodec.toDomain(entity)
        assertNotNull(restored)
        assertEquals(profile.id, restored.id)
        assertEquals(ConsoleTransport.SSH_EXEC_SOCKET_PROXY, restored.console.transport)
    }

    @Test
    fun `legacy v1 json parses`() {
        val json = org.json.JSONObject(
            """{"id":"x","displayName":"Old","host":"h","port":22,"username":"u",
               "authMethod":"PASSWORD","hostKeyFingerprint":"SHA256:${"B".repeat(43)}",
               "console":{"transport":"VEA_JSON","socketPath":"/tmp/s.sock","helperCommand":"node x"},
               "logs":{"sessionName":"s","captureLines":300,"pollingIntervalSeconds":3},
               "status":{"processName":"node","processStatusCommand":"pgrep node","whatsAppType":"UNCONFIGURED"},
               "actions":[]}"""
        )
        val parsed = ProfileRepository.parseLegacyProfile(json, "password:x:y")
        assertNotNull(parsed)
        assertEquals("Old", parsed!!.displayName)
        assertEquals(ConsoleTransport.VEA_JSON, parsed.console.transport)
        assertEquals("password:x:y", parsed.credentialRef)
    }

    @Test
    fun `pre-rename GXID_JSON transport still maps to VEA_JSON`() {
        val json = org.json.JSONObject(
            """{"id":"x","displayName":"Old","host":"h","port":22,"username":"u",
               "authMethod":"PASSWORD","hostKeyFingerprint":"SHA256:${"B".repeat(43)}",
               "console":{"transport":"GXID_JSON","socketPath":"/tmp/s.sock","helperCommand":"node x"},
               "logs":{"sessionName":"s","captureLines":300,"pollingIntervalSeconds":3},
               "status":{"processName":"node","processStatusCommand":"pgrep node","whatsAppType":"UNCONFIGURED"},
               "actions":[]}"""
        )
        val parsed = ProfileRepository.parseLegacyProfile(json, "password:x:y")
        assertNotNull(parsed)
        assertEquals(ConsoleTransport.VEA_JSON, parsed!!.console.transport)
    }

    @Test
    fun `unknown transport falls back to the socket proxy bridge`() {
        assertEquals(ConsoleTransport.SSH_EXEC_SOCKET_PROXY, ConsoleTransport.fromStored("SOMETHING_ELSE"))
        assertEquals(ConsoleTransport.SSH_EXEC_SOCKET_PROXY, ConsoleTransport.fromStored(null))
        assertEquals(ConsoleTransport.VEA_JSON, ConsoleTransport.fromStored("VEA_JSON"))
    }
}
