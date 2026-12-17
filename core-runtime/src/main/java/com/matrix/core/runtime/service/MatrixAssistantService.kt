package com.matrix.core.runtime.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.matrix.core.api.plugin.GamePlugin
import com.matrix.core.runtime.overlay.OverlayWindowManager
import com.matrix.core.runtime.plugin.PluginRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground Service que ancora o Assistente Matriz, mantendo o processo protegido
 * contra o OOM killer do Android e gerenciando a janela de Overlay flutuante.
 */
class MatrixAssistantService : LifecycleService() {

    private lateinit var overlayWindowManager: OverlayWindowManager
    private val pluginRegistry = PluginRegistry.getInstance()
    private var telemetryJob: Job? = null

    companion object {
        private const val TAG = "Matrix:ForegroundService"
        private const val NOTIFICATION_ID = 9001
        private const val CHANNEL_ID = "matrix_assistant_channel"

        const val ACTION_START = "com.matrix.action.START"
        const val ACTION_STOP = "com.matrix.action.STOP"
        const val EXTRA_PLUGIN_ID = "extra_plugin_id"

        fun startService(context: Context, pluginId: String? = null) {
            val intent = Intent(context, MatrixAssistantService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PLUGIN_ID, pluginId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, MatrixAssistantService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "MatrixAssistantService inicializado.")
        overlayWindowManager = OverlayWindowManager(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        when (intent?.action) {
            ACTION_START -> {
                val notification = buildForegroundNotification("Assistente Ativo e Monitorando")
                startForeground(NOTIFICATION_ID, notification)

                val pluginId = intent.getStringExtra(EXTRA_PLUGIN_ID)
                handleStartAction(pluginId)
            }
            ACTION_STOP -> {
                handleStopAction()
            }
        }

        return START_STICKY
    }

    private fun handleStartAction(pluginId: String?) {
        lifecycleScope.launch {
            if (pluginId != null) {
                pluginRegistry.activatePlugin(pluginId, applicationContext)
            }

            // Observa alterações no plugin ativo
            pluginRegistry.activePlugin.collectLatest { activePlugin ->
                if (activePlugin != null) {
                    setupActivePlugin(activePlugin)
                } else {
                    overlayWindowManager.hideOverlay()
                    telemetryJob?.cancel()
                }
            }
        }
    }

    private fun setupActivePlugin(plugin: GamePlugin) {
        telemetryJob?.cancel()

        // 1. Conecta o Overlay ao estado visual do plugin
        overlayWindowManager.showOverlay(
            stateFlow = plugin.observeOverlayState(),
            onActionTriggered = { actionId ->
                lifecycleScope.launch {
                    plugin.executeAction(actionId)
                }
            },
            onCloseRequested = {
                handleStopAction()
            }
        )

        // 2. Conecta a TelemetrySource ao processamento do plugin
        telemetryJob = lifecycleScope.launch {
            try {
                plugin.telemetrySource.startListening()
                plugin.telemetrySource.observeTelemetry().collect { packet ->
                    plugin.processTelemetry(packet)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Erro no pipeline de telemetria do plugin ${plugin.metadata.name}", e)
            }
        }
    }

    private fun handleStopAction() {
        Log.i(TAG, "Encerrando Assistente Matriz e liberando recursos.")
        telemetryJob?.cancel()
        overlayWindowManager.hideOverlay()
        lifecycleScope.launch {
            pluginRegistry.deactivateCurrentPlugin()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        telemetryJob?.cancel()
        overlayWindowManager.hideOverlay()
        Log.i(TAG, "MatrixAssistantService destruído.")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Assistente Matriz Overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notificação de controle persistente do Assistente Matriz"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(statusText: String): Notification {
        val stopIntent = Intent(this, MatrixAssistantService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Assistente Matriz")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Encerrar", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
