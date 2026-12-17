package com.matrix.core.api.model

/**
 * Metadados imutáveis que identificam um Plugin de Integração de Jogo.
 *
 * @property id Identificador único do plugin (ex: "com.matrix.plugin.demo").
 * @property name Nome amigável do plugin exibido na interface do Assistente.
 * @property version Versão semântica do plugin (ex: "1.0.0").
 * @property targetPackageName Nome do pacote Android do jogo alvo (ex: "com.exemplo.jogoseducacionais").
 * @property description Breve resumo das funcionalidades que este plugin oferece.
 * @property author Autor ou equipe responsável pelo módulo.
 */
data class PluginMetadata(
    val id: String,
    val name: String,
    val version: String,
    val targetPackageName: String,
    val description: String,
    val author: String = "Matrix Core Team"
)
