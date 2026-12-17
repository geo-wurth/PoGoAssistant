package com.matrix.core.api.overlay

/**
 * Nível de severidade de alertas visuais gerados pelo plugin.
 */
enum class AlertSeverity {
    INFO,
    WARNING,
    CRITICAL,
    SUCCESS
}

/**
 * Alerta ou insight visual a ser destacado no overlay.
 */
data class VisualAlert(
    val id: String,
    val title: String,
    val message: String,
    val severity: AlertSeverity = AlertSeverity.INFO,
    val durationMs: Long = 3000L
)

/**
 * Representa um item de métrica que o plugin deseja exibir no painel flutuante.
 */
data class OverlayMetricItem(
    val key: String,
    val label: String,
    val value: String,
    val unit: String? = null,
    val isHighlighted: Boolean = false
)

/**
 * Descritor do estado e conteúdo visual que o plugin envia ao Core para desenhar no Overlay.
 */
data class OverlayState(
    val title: String,
    val isGameConnected: Boolean,
    val metrics: List<OverlayMetricItem> = emptyList(),
    val activeAlerts: List<VisualAlert> = emptyList(),
    val actionsAvailable: List<OverlayAction> = emptyList(),
    val extraData: Map<String, Any> = emptyMap()
)

/**
 * Ação executável que o jogador pode disparar diretamente pelo Overlay.
 */
data class OverlayAction(
    val actionId: String,
    val label: String,
    val isEnabled: Boolean = true
)
