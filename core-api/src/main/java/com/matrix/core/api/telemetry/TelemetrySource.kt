package com.matrix.core.api.telemetry

import kotlinx.coroutines.flow.Flow

/**
 * Interface que todo mecanismo de obtenção de dados de jogo (IPC, OCR, Socket) deve implementar.
 */
interface TelemetrySource {
    /**
     * Inicia a coleta de dados de telemetria.
     */
    suspend fun startListening()

    /**
     * Encerra a coleta e libera recursos associados.
     */
    suspend fun stopListening()

    /**
     * Fluxo reativo e contínuo de emissão dos pacotes de telemetria.
     */
    fun observeTelemetry(): Flow<TelemetryPacket>

    /**
     * Verifica se a fonte está ativa e conectada ao jogo.
     */
    fun isConnected(): Boolean
}
