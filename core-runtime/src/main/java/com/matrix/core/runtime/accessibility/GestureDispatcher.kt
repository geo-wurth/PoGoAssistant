package com.matrix.core.runtime.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Despachante central de gestos para injeção de toques sobre o Android via AccessibilityService.
 * Suporta gestos simples e gestos encadeados em múltiplos estágios (StrokeDescription continuado).
 */
object GestureDispatcher {

    private const val TAG = "Matrix:GestureDispatcher"
    private var activeService: AccessibilityService? = null

    /**
     * Registra o AccessibilityService quando ele é conectado pelo sistema Android.
     */
    fun registerService(service: AccessibilityService) {
        activeService = service
        Log.i(TAG, "AccessibilityService registrado e pronto para despacho de gestos.")
    }

    /**
     * Desregistra o serviço quando desativado pelo usuário.
     */
    fun unregisterService() {
        activeService = null
        Log.i(TAG, "AccessibilityService desregistrado.")
    }

    /**
     * Informa se a permissão e o serviço de acessibilidade estão ativos no momento.
     */
    fun isAvailable(): Boolean = activeService != null

    /**
     * Executa um gesto simples com um único Stroke.
     */
    suspend fun dispatch(
        path: Path,
        durationMs: Long,
        startTimeMs: Long = 0L
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            Log.e(TAG, "dispatchGesture exige Android 7.0 (API 24) ou superior.")
            return false
        }

        val stroke = GestureDescription.StrokeDescription(path, startTimeMs, durationMs.coerceAtLeast(1L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture)
    }

    /**
     * Despacha um GestureDescription completo (suporta múltiplos strokes encadeados com willContinue).
     */
    suspend fun dispatchGesture(gesture: GestureDescription): Boolean {
        val service = activeService
        if (service == null) {
            Log.w(TAG, "Não é possível despachar gesto: AccessibilityService não está ativo.")
            return false
        }

        return suspendCancellableCoroutine { continuation ->
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    super.onCompleted(gestureDescription)
                    Log.d(TAG, "Gesto completado com sucesso pelo AccessibilityService.")
                    if (continuation.isActive) {
                        continuation.resume(true)
                    }
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    super.onCancelled(gestureDescription)
                    Log.w(TAG, "Gesto cancelado pelo sistema operacional.")
                    if (continuation.isActive) {
                        continuation.resume(false)
                    }
                }
            }

            val dispatched = service.dispatchGesture(gesture, callback, null)
            if (!dispatched) {
                Log.e(TAG, "Falha ao enfileirar o gesto no AccessibilityService.")
                if (continuation.isActive) {
                    continuation.resume(false)
                }
            }
        }
    }
}
