package com.matrix.core.runtime

import android.content.Context
import com.matrix.core.api.model.PluginMetadata
import com.matrix.core.api.overlay.OverlayState
import com.matrix.core.api.plugin.GamePlugin
import com.matrix.core.api.telemetry.TelemetryPacket
import com.matrix.core.api.telemetry.TelemetrySource
import com.matrix.core.runtime.plugin.PluginRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PluginRegistryTest {

    private lateinit var registry: PluginRegistry

    // Mock simples de GamePlugin para teste unitário
    private class FakeGamePlugin(
        override val metadata: PluginMetadata = PluginMetadata(
            id = "test.plugin.fake",
            name = "Fake Test Game",
            version = "1.0.0",
            targetPackageName = "com.fake.game",
            description = "Plugin para testes unitários"
        )
    ) : GamePlugin {
        var isActivated = false
        var isDeactivated = false

        override val telemetrySource: TelemetrySource = object : TelemetrySource {
            override suspend fun startListening() {}
            override suspend fun stopListening() {}
            override fun observeTelemetry(): Flow<TelemetryPacket> = emptyFlow()
            override fun isConnected(): Boolean = true
        }

        private val _state = MutableStateFlow(
            OverlayState(title = metadata.name, isGameConnected = true)
        )

        override fun observeOverlayState(): StateFlow<OverlayState> = _state

        override suspend fun onInitialize(context: Context) {}
        override suspend fun onActivate() { isActivated = true }
        override suspend fun onDeactivate() { isDeactivated = true }
        override suspend fun onDestroy() {}
        override suspend fun processTelemetry(packet: TelemetryPacket) {}
        override suspend fun executeAction(actionId: String): Boolean = true
    }

    @Before
    fun setup() {
        registry = PluginRegistry.getInstance()
    }

    @Test
    fun `test plugin registration and lookup`() {
        val fakePlugin = FakeGamePlugin()
        registry.registerPlugin(fakePlugin)

        val retrievedById = registry.findPluginById("test.plugin.fake")
        assertNotNull(retrievedById)
        assertEquals("Fake Test Game", retrievedById?.metadata?.name)

        val retrievedByPackage = registry.findPluginByTargetPackage("com.fake.game")
        assertNotNull(retrievedByPackage)
        assertEquals("test.plugin.fake", retrievedByPackage?.metadata?.id)
    }

    @Test
    fun `test telemetry packet helper getters`() {
        val packet = TelemetryPacket(
            sourcePluginId = "test.plugin.fake",
            metrics = mapOf("health" to 42.0, "mana" to 85.5),
            states = mapOf("status" to "CRITICAL", "phase" to "STAGE_3")
        )

        assertEquals(42.0, packet.getMetric("health"), 0.001)
        assertEquals(100.0, packet.getMetric("non_existent", 100.0), 0.001)
        assertEquals("CRITICAL", packet.getState("status"))
        assertEquals("DEFAULT_VALUE", packet.getState("non_existent", "DEFAULT_VALUE"))
    }
}
