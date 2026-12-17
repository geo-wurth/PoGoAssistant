package com.matrix.assistant

import android.app.Application
import android.util.Log
import com.matrix.core.runtime.plugin.PluginRegistry
import com.matrix.plugin.pokemongo.PokemonGoPlugin

/**
 * Ponto de entrada do processo do aplicativo Assistente Matriz.
 * Registra os plugins integrados no catálogo de plugins.
 */
class MatrixApplication : Application() {

    companion object {
        private const val TAG = "Matrix:App"
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Inicializando Assistente Matriz Host Application...")

        // Registro de Plugins de Jogos disponíveis no sistema
        val registry = PluginRegistry.getInstance()
        registry.registerPlugin(PokemonGoPlugin())

        Log.i(TAG, "Registro concluído. Plugins ativos: ${registry.getAvailablePlugins().size}")
    }
}
