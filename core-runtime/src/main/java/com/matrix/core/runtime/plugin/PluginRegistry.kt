package com.matrix.core.runtime.plugin

import android.content.Context
import android.util.Log
import com.matrix.core.api.plugin.GamePlugin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Gerenciador e Registro Central de Plugins do Assistente Matriz.
 *
 * Responsável por catalogar plugins disponíveis, validar compatibilidade e
 * coordenar a transição de ciclo de vida do plugin ativo.
 */
class PluginRegistry private constructor() {

    private val registeredPlugins = ConcurrentHashMap<String, GamePlugin>()
    private val _activePlugin = MutableStateFlow<GamePlugin?>(null)
    val activePlugin: StateFlow<GamePlugin?> = _activePlugin.asStateFlow()

    companion object {
        private const val TAG = "Matrix:PluginRegistry"

        @Volatile
        private var instance: PluginRegistry? = null

        fun getInstance(): PluginRegistry {
            return instance ?: synchronized(this) {
                instance ?: PluginRegistry().also { instance = it }
            }
        }
    }

    /**
     * Registra um novo plugin no catálogo do Assistente.
     */
    fun registerPlugin(plugin: GamePlugin) {
        val id = plugin.metadata.id
        if (registeredPlugins.containsKey(id)) {
            Log.w(TAG, "Plugin com id '$id' já registrado. Atualizando referência.")
        }
        registeredPlugins[id] = plugin
        Log.i(TAG, "Plugin registrado com sucesso: ${plugin.metadata.name} (v${plugin.metadata.version}) para [${plugin.metadata.targetPackageName}]")
    }

    /**
     * Retorna a lista de todos os plugins registrados.
     */
    fun getAvailablePlugins(): List<GamePlugin> {
        return registeredPlugins.values.toList()
    }

    /**
     * Busca um plugin pelo seu ID único.
     */
    fun findPluginById(id: String): GamePlugin? {
        return registeredPlugins[id]
    }

    /**
     * Busca um plugin pelo nome de pacote do jogo alvo.
     */
    fun findPluginByTargetPackage(packageName: String): GamePlugin? {
        return registeredPlugins.values.firstOrNull { it.metadata.targetPackageName == packageName }
    }

    /**
     * Ativa um plugin específico por ID, desativando o anterior com segurança.
     */
    suspend fun activatePlugin(pluginId: String, context: Context): Boolean {
        val target = registeredPlugins[pluginId]
        if (target == null) {
            Log.e(TAG, "Não foi possível ativar o plugin '$pluginId': não encontrado no registro.")
            return false
        }

        // Se o plugin já estiver ativo, não reinicia desnecessariamente
        if (_activePlugin.value?.metadata?.id == pluginId) {
            Log.d(TAG, "Plugin '$pluginId' já está ativo.")
            return true
        }

        // Desativa o plugin anterior, se houver
        _activePlugin.value?.let { current ->
            Log.i(TAG, "Desativando plugin anterior: ${current.metadata.name}")
            try {
                current.onDeactivate()
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao desativar plugin anterior", e)
            }
        }

        // Inicializa e ativa o novo plugin
        try {
            Log.i(TAG, "Inicializando novo plugin: ${target.metadata.name}")
            target.onInitialize(context)
            target.onActivate()
            _activePlugin.value = target
            Log.i(TAG, "Plugin '${target.metadata.name}' ativado com sucesso!")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Falha crítica ao ativar plugin '${target.metadata.name}'", e)
            _activePlugin.value = null
            return false
        }
    }

    /**
     * Desativa o plugin atualmente ativo.
     */
    suspend fun deactivateCurrentPlugin() {
        _activePlugin.value?.let { current ->
            Log.i(TAG, "Desativando plugin: ${current.metadata.name}")
            try {
                current.onDeactivate()
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao desativar plugin", e)
            } finally {
                _activePlugin.value = null
            }
        }
    }
}
