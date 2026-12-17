package com.matrix.core.api.plugin

import android.content.Context
import com.matrix.core.api.model.PluginMetadata
import com.matrix.core.api.overlay.OverlayState
import com.matrix.core.api.telemetry.TelemetryPacket
import com.matrix.core.api.telemetry.TelemetrySource
import kotlinx.coroutines.flow.StateFlow

/**
 * Contrato fundamental que define um Plugin de Integração de Jogo para o Assistente Matriz.
 *
 * O Core do Assistente Matriz interage EXCLUSIVAMENTE através desta interface,
 * garantindo total desacoplamento com as particularidades de cada jogo.
 */
interface GamePlugin {
    /**
     * Retorna os metadados de identificação do plugin e do jogo alvo.
     */
    val metadata: PluginMetadata

    /**
     * Fonte de telemetria responsável por fornecer os dados brutos ou estruturados do jogo.
     */
    val telemetrySource: TelemetrySource

    /**
     * Inicializa o plugin com o contexto da aplicação e configurações iniciais.
     */
    suspend fun onInitialize(context: Context)

    /**
     * Chamado quando o plugin se torna ativo (jogo entrou em foco ou usuário selecionou o plugin).
     */
    suspend fun onActivate()

    /**
     * Chamado quando o plugin é pausado ou colocado em segundo plano.
     */
    suspend fun onDeactivate()

    /**
     * Libera completamente todos os recursos alocados pelo plugin.
     */
    suspend fun onDestroy()

    /**
     * Observa o estado visual que deve ser renderizado pelo Overlay do Core.
     */
    fun observeOverlayState(): StateFlow<OverlayState>

    /**
     * Processa um pacote de telemetria para gerar insights ou atualizar o estado visual.
     */
    suspend fun processTelemetry(packet: TelemetryPacket)

    /**
     * Executa uma ação de controle solicitada pelo usuário a partir do Overlay.
     *
     * @param actionId Identificador da ação disparada.
     * @return true se a ação foi executada com sucesso, false caso contrário.
     */
    suspend fun executeAction(actionId: String): Boolean
}
