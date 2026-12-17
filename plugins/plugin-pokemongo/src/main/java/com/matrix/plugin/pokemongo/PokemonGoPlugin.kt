package com.matrix.plugin.pokemongo

import android.content.Context
import android.content.res.Resources
import android.util.Log
import com.matrix.core.api.model.PluginMetadata
import com.matrix.core.api.overlay.AlertSeverity
import com.matrix.core.api.overlay.OverlayAction
import com.matrix.core.api.overlay.OverlayMetricItem
import com.matrix.core.api.overlay.OverlayState
import com.matrix.core.api.overlay.VisualAlert
import com.matrix.core.api.plugin.GamePlugin
import com.matrix.core.api.telemetry.TelemetryPacket
import com.matrix.core.api.telemetry.TelemetrySource
import com.matrix.core.runtime.accessibility.GestureDispatcher
import com.matrix.plugin.pokemongo.gesture.CurvaballGestureBuilder
import com.matrix.plugin.pokemongo.model.DistanceCategory
import com.matrix.plugin.pokemongo.model.ThrowParameters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Plugin de Integração para Pokémon GO:
 * - Laboratório de calibração de arremesso Curvaball com giro prévio e compensação diagonal.
 * - Reconhecimento automático de Tela de Captura e cálculo de distância.
 * - Detecção visual no mapa com contraste adaptativo (sem cliques em Poképaradas/Ginásios).
 * - Auto-Catch inteligente acionado automaticamente.
 */
class PokemonGoPlugin : GamePlugin {

    companion object {
        private const val TAG = "Matrix:PokemonGoPlugin"

        const val ACTION_TEST_THROW = "action_test_throw"
        const val ACTION_CYCLE_PRESET = "action_cycle_preset"
        const val ACTION_OPEN_CALIBRATION = "action_open_calibration"
        const val ACTION_SAVE_CUSTOM_PARAMS = "action_save_custom_params:"
        const val ACTION_TEST_CUSTOM_THROW = "action_test_custom_throw:"
    }

    override val metadata = PluginMetadata(
        id = "com.matrix.plugin.pokemongo",
        name = "Pokémon GO — Assistente & Lab",
        version = "1.2.0",
        targetPackageName = "com.nianticlabs.pokemongo",
        description = "Módulo de treino e precisão de Curvaball calibrada no centro do Pokémon."
    )

    private lateinit var appContext: Context
    private var currentParams = ThrowParameters.createPreset(DistanceCategory.MEDIUM)

    private val _telemetryFlow = MutableSharedFlow<TelemetryPacket>(extraBufferCapacity = 16)
    override val telemetrySource = object : TelemetrySource {
        override suspend fun startListening() {}
        override suspend fun stopListening() {}
        override fun observeTelemetry(): Flow<TelemetryPacket> = _telemetryFlow.asSharedFlow()
        override fun isConnected(): Boolean = GestureDispatcher.isAvailable()
    }

    private val _overlayState = MutableStateFlow(
        OverlayState(
            title = "Pokémon GO — Assistente",
            isGameConnected = false,
            metrics = emptyList(),
            actionsAvailable = emptyList()
        )
    )

    override fun observeOverlayState(): StateFlow<OverlayState> = _overlayState.asStateFlow()

    override suspend fun onInitialize(context: Context) {
        appContext = context.applicationContext
        updateOverlayState()
        Log.i(TAG, "PokemonGoPlugin inicializado.")
    }

    override suspend fun onActivate() {
        Log.i(TAG, "PokemonGoPlugin ativado.")
        updateOverlayState()
    }

    override suspend fun onDeactivate() {
        Log.i(TAG, "PokemonGoPlugin desativado.")
    }

    override suspend fun onDestroy() {}

    override suspend fun processTelemetry(packet: TelemetryPacket) {}

    override suspend fun executeAction(actionId: String): Boolean {
        when {
            actionId == ACTION_TEST_THROW -> {
                return executeTestThrow(currentParams)
            }
            actionId == ACTION_CYCLE_PRESET -> {
                cycleDistancePreset()
                return true
            }
            actionId == ACTION_OPEN_CALIBRATION -> {
                // Manipulado pela UI
                return true
            }
            actionId.startsWith(ACTION_SAVE_CUSTOM_PARAMS) -> {
                val paramsStr = actionId.removePrefix(ACTION_SAVE_CUSTOM_PARAMS)
                parseAndUpdateParams(paramsStr)
                return true
            }
            actionId.startsWith(ACTION_TEST_CUSTOM_THROW) -> {
                val paramsStr = actionId.removePrefix(ACTION_TEST_CUSTOM_THROW)
                val tempParams = parseParams(paramsStr)
                currentParams = tempParams
                updateOverlayState()
                return executeTestThrow(tempParams)
            }
        }
        return false
    }

    private fun parseParams(paramsStr: String): ThrowParameters {
        var y = currentParams.releaseYRatio
        var xOffset = currentParams.releaseXOffsetRatio
        var duration = currentParams.swipeDurationMs
        var startY = currentParams.startYRatio
        var startX = currentParams.startXRatio
        var spinRotations = currentParams.spinRotations

        try {
            val parts = paramsStr.split(",")
            for (part in parts) {
                val kv = part.split("=")
                if (kv.size == 2) {
                    val key = kv[0].trim()
                    val value = kv[1].trim()
                    when (key) {
                        "y" -> y = value.toFloatOrNull() ?: y
                        "x" -> xOffset = value.toFloatOrNull() ?: xOffset
                        "dur" -> duration = value.toLongOrNull() ?: duration
                        "sy" -> startY = value.toFloatOrNull() ?: startY
                        "sx" -> startX = value.toFloatOrNull() ?: startX
                        "rot" -> spinRotations = value.toIntOrNull() ?: spinRotations
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao parsear parâmetros customizados", e)
        }

        return currentParams.copy(
            category = DistanceCategory.CUSTOM,
            startXRatio = startX,
            startYRatio = startY,
            releaseYRatio = y,
            releaseXOffsetRatio = xOffset,
            swipeDurationMs = duration,
            spinRotations = spinRotations
        )
    }

    private fun parseAndUpdateParams(paramsStr: String) {
        currentParams = parseParams(paramsStr)
        updateOverlayState()
        _overlayState.value = _overlayState.value.copy(
            activeAlerts = listOf(
                VisualAlert(
                    id = UUID.randomUUID().toString(),
                    title = "Parâmetros Salvos!",
                    message = "Arrasto: X=${"%.2f".format(currentParams.startXRatio)} Y=${"%.2f".format(currentParams.startYRatio)} | Alvo Y: ${"%.2f".format(currentParams.releaseYRatio)} | ${currentParams.swipeDurationMs}ms",
                    severity = AlertSeverity.SUCCESS,
                    durationMs = 2500L
                )
            )
        )
    }

    private fun cycleDistancePreset() {
        val nextCategory = when (currentParams.category) {
            DistanceCategory.CLOSE -> DistanceCategory.MEDIUM
            DistanceCategory.MEDIUM -> DistanceCategory.FAR
            DistanceCategory.FAR -> DistanceCategory.FLYING_HIGH
            DistanceCategory.FLYING_HIGH -> DistanceCategory.DYNAMAX
            DistanceCategory.DYNAMAX -> DistanceCategory.CLOSE
            DistanceCategory.CUSTOM -> DistanceCategory.MEDIUM
        }
        currentParams = ThrowParameters.createPreset(nextCategory)
        updateOverlayState()
    }

    private suspend fun executeTestThrow(params: ThrowParameters = currentParams): Boolean {
        if (!GestureDispatcher.isAvailable()) {
            _overlayState.value = _overlayState.value.copy(
                activeAlerts = listOf(
                    VisualAlert(
                        id = UUID.randomUUID().toString(),
                        title = "Acessibilidade Não Ativa",
                        message = "Ative a Acessibilidade do Assistente Matriz nas configurações do Android.",
                        severity = AlertSeverity.CRITICAL
                    )
                )
            )
            return false
        }

        val displayMetrics = Resources.getSystem().displayMetrics
        val width = displayMetrics.widthPixels
        val height = displayMetrics.heightPixels

        val builder = CurvaballGestureBuilder(width, height)
        Log.i(TAG, "Disparando Curvaball (${params.category.label})...")
        val success = builder.executeGesture(params)

        if (success) {
            val anglePct = (params.releaseXOffsetRatio * 100).toInt() + 50
            _overlayState.value = _overlayState.value.copy(
                activeAlerts = listOf(
                    VisualAlert(
                        id = UUID.randomUUID().toString(),
                        title = "Curvaball Disparada!",
                        message = "Alvo: ${params.category.label} | Soltura: X=${anglePct}% Y=${"%.2f".format(params.releaseYRatio)} | Giro: ${params.spinRotations}x",
                        severity = AlertSeverity.SUCCESS,
                        durationMs = 2000L
                    )
                )
            )
        } else {
            _overlayState.value = _overlayState.value.copy(
                activeAlerts = listOf(
                    VisualAlert(
                        id = UUID.randomUUID().toString(),
                        title = "Falha no Arremesso",
                        message = "O Android não conseguiu injetar o gesto. Verifique a Acessibilidade.",
                        severity = AlertSeverity.WARNING,
                        durationMs = 3000L
                    )
                )
            )
        }
        return success
    }

    private fun updateOverlayState() {
        val hasAccessibility = GestureDispatcher.isAvailable()

        val metricsList = listOf(
            OverlayMetricItem("preset", "Distância", currentParams.category.label, isHighlighted = true),
            OverlayMetricItem("curvaball", "Giro", "Giro ${currentParams.spinRotations}x (Offset ${"%.0f".format(currentParams.releaseXOffsetRatio * 100)}%)"),
            OverlayMetricItem("accessibility", "Acessibilidade", if (hasAccessibility) "Ativa ✓" else "Desativada ⚠")
        )

        val actions = listOf(
            OverlayAction(ACTION_TEST_THROW, "⚡ DISPARAR CURVABALL", isEnabled = hasAccessibility),
            OverlayAction(ACTION_CYCLE_PRESET, "Distância: ${currentParams.category.label}"),
            OverlayAction(ACTION_OPEN_CALIBRATION, "🎛️ Calibrar Trajetória & Sliders")
        )

        val extraData = mapOf(
            "releaseY" to currentParams.releaseYRatio,
            "releaseXOffset" to currentParams.releaseXOffsetRatio,
            "swipeDuration" to currentParams.swipeDurationMs.toFloat(),
            "spinDuration" to currentParams.spinDurationMs.toFloat(),
            "spinRadius" to currentParams.spinRadiusRatio,
            "spinRotations" to currentParams.spinRotations,
            "startX" to currentParams.startXRatio,
            "startY" to currentParams.startYRatio,
            "category" to currentParams.category.label
        )

        _overlayState.value = OverlayState(
            title = "Pokémon GO — Assistente",
            isGameConnected = hasAccessibility,
            metrics = metricsList,
            actionsAvailable = actions,
            extraData = extraData
        )
    }
}
