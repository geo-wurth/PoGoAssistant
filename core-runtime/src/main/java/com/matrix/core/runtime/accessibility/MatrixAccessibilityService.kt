package com.matrix.core.runtime.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * Serviço de Acessibilidade oficial do Assistente Matriz.
 * Registrado no sistema Android para permitir o despacho de gestos sobrepostos (dispatchGesture).
 */
class MatrixAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "Matrix:Accessibility"
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "MatrixAccessibilityService conectado com sucesso pelo Android!")
        GestureDispatcher.registerService(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Eventos de acessibilidade do sistema
    }

    override fun onInterrupt() {
        Log.w(TAG, "MatrixAccessibilityService interrompido pelo sistema.")
        GestureDispatcher.unregisterService()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "MatrixAccessibilityService desconectado.")
        GestureDispatcher.unregisterService()
        return super.onUnbind(intent)
    }
}
