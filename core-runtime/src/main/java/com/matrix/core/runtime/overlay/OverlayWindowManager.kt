package com.matrix.core.runtime.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.matrix.core.api.overlay.OverlayState
import com.matrix.core.runtime.overlay.ui.OverlayBubbleAndPanel
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * LifecycleOwner customizado para permitir que uma ComposeView funcione fora de uma Activity,
 * diretamente anexada à janela do WindowManager através de um Service.
 */
private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    fun start() {
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store
}

/**
 * Controlador de baixo nível para gerenciar a janela flutuante do Overlay.
 */
class OverlayWindowManager(private val context: Context) {

    private val windowManager: WindowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var overlayView: View? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var isVisible = false

    private val layoutParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        format = PixelFormat.TRANSLUCENT
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        gravity = Gravity.TOP or Gravity.START
        x = 50
        y = 200
        width = WindowManager.LayoutParams.WRAP_CONTENT
        height = WindowManager.LayoutParams.WRAP_CONTENT
    }

    private var savedBubbleX = 50
    private var savedBubbleY = 200

    fun setOverlayExpanded(isExpanded: Boolean) {
        if (!isVisible || overlayView == null) return
        val wmParams = this.layoutParams
        if (isExpanded) {
            wmParams.gravity = Gravity.CENTER
            wmParams.width = WindowManager.LayoutParams.MATCH_PARENT
            wmParams.height = WindowManager.LayoutParams.MATCH_PARENT
            wmParams.x = 0
            wmParams.y = 0
        } else {
            wmParams.gravity = Gravity.TOP or Gravity.START
            wmParams.width = WindowManager.LayoutParams.WRAP_CONTENT
            wmParams.height = WindowManager.LayoutParams.WRAP_CONTENT
            wmParams.x = savedBubbleX
            wmParams.y = savedBubbleY
        }
        try {
            windowManager.updateViewLayout(overlayView, wmParams)
        } catch (e: Exception) {
            Log.w(TAG, "Erro ao atualizar dimensões do overlay", e)
        }
    }

    companion object {
        private const val TAG = "Matrix:OverlayWindow"

        /**
         * Verifica se o app possui permissão para desenhar sobre outros aplicativos.
         */
        fun canDrawOverlays(context: Context): Boolean {
            return Settings.canDrawOverlays(context)
        }
    }

    /**
     * Exibe a janela de overlay conectada ao fluxo de estado do plugin ativo.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun showOverlay(
        stateFlow: StateFlow<OverlayState>,
        onActionTriggered: (actionId: String) -> Unit,
        onCloseRequested: () -> Unit
    ) {
        if (!canDrawOverlays(context)) {
            Log.e(TAG, "Permissão SYSTEM_ALERT_WINDOW não concedida.")
            return
        }

        if (isVisible) {
            Log.w(TAG, "Overlay já está visível.")
            return
        }

        val customLifecycleOwner = OverlayLifecycleOwner()
        lifecycleOwner = customLifecycleOwner

        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(customLifecycleOwner)
            setViewTreeSavedStateRegistryOwner(customLifecycleOwner)
            setViewTreeViewModelStoreOwner(customLifecycleOwner)
            setContent {
                OverlayBubbleAndPanel(
                    stateFlow = stateFlow,
                    onActionClick = onActionTriggered,
                    onCloseClick = onCloseRequested,
                    onExpandChange = { expanded ->
                        setOverlayExpanded(expanded)
                    },
                    onDrag = { deltaX, deltaY ->
                        savedBubbleX = (savedBubbleX + deltaX.toInt()).coerceAtLeast(0)
                        savedBubbleY = (savedBubbleY + deltaY.toInt()).coerceAtLeast(0)
                        val wmParams = this@OverlayWindowManager.layoutParams
                        wmParams.x = savedBubbleX
                        wmParams.y = savedBubbleY
                        if (isVisible && overlayView != null) {
                            try {
                                windowManager.updateViewLayout(overlayView, wmParams)
                            } catch (e: Exception) {
                                Log.w(TAG, "Erro ao atualizar posição do overlay", e)
                            }
                        }
                    }
                )
            }
        }

        try {
            windowManager.addView(composeView, layoutParams)
            customLifecycleOwner.start()
            overlayView = composeView
            isVisible = true
            Log.i(TAG, "Janela de Overlay exibida com sucesso.")
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao adicionar janela de overlay", e)
        }
    }

    /**
     * Oculta e destrói a janela de overlay.
     */
    fun hideOverlay() {
        if (!isVisible || overlayView == null) return

        try {
            lifecycleOwner?.destroy()
            lifecycleOwner = null
            windowManager.removeView(overlayView)
            overlayView = null
            isVisible = false
            Log.i(TAG, "Janela de Overlay removida com sucesso.")
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao remover visualização do overlay", e)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchListener(view: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - initialTouchX).toInt()
                    val deltaY = (event.rawY - initialTouchY).toInt()

                    if (abs(deltaX) > 8 || abs(deltaY) > 8 || isDragging) {
                        isDragging = true
                        layoutParams.x = (initialX + deltaX).coerceAtLeast(0)
                        layoutParams.y = (initialY + deltaY).coerceAtLeast(0)
                        if (isVisible && overlayView != null) {
                            try {
                                windowManager.updateViewLayout(overlayView, layoutParams)
                            } catch (e: Exception) {
                                Log.w(TAG, "Erro ao mover overlay", e)
                            }
                        }
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val wasDragging = isDragging
                    isDragging = false
                    wasDragging
                }
                else -> false
            }
        }
    }
}
