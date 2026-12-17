package com.matrix.core.api.telemetry

/**
 * Representa um pacote estruturado de telemetria emitido pelo jogo e recebido pelo Assistente.
 *
 * @property sourcePluginId Identificador do plugin que originou o pacote.
 * @property timestampEpochMs Timestamp em milissegundos do momento da medição.
 * @property metrics Dicionário com dados numéricos (ex: "health" -> 85.0, "score" -> 1420.0).
 * @property states Dicionário com estados em texto (ex: "phase" -> "BOSS_FIGHT", "status" -> "ALIVE").
 * @property rawPayload Informação bruta opcional para processamentos especializados.
 */
data class TelemetryPacket(
    val sourcePluginId: String,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val metrics: Map<String, Double> = emptyMap(),
    val states: Map<String, String> = emptyMap(),
    val rawPayload: String? = null
) {
    /**
     * Helper para obter métrica com valor padrão.
     */
    fun getMetric(key: String, defaultValue: Double = 0.0): Double {
        return metrics[key] ?: defaultValue
    }

    /**
     * Helper para obter estado textual com valor padrão.
     */
    fun getState(key: String, defaultValue: String = ""): String {
        return states[key] ?: defaultValue
    }
}
