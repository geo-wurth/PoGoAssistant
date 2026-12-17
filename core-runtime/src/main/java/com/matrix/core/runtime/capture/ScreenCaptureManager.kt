package com.matrix.core.runtime.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Gerenciador de captura de tela de baixo overhead baseado em MediaProjection e ImageReader.
 * Otimizado para amostragem periódica sob demanda (1 frame a cada ~2 segundos).
 */
object ScreenCaptureManager {

    private const val TAG = "Matrix:ScreenCapture"

    private var mediaProjectionManager: MediaProjectionManager? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var targetWidth: Int = 720
    private var targetHeight: Int = 1600
    private var screenDensityDpi: Int = 320

    private var savedResultCode: Int? = null
    private var savedResultData: Intent? = null

    /**
     * Salva as credenciais do token de captura concedidas na Activity.
     */
    fun setProjectionToken(resultCode: Int, data: Intent) {
        savedResultCode = resultCode
        savedResultData = data
        Log.i(TAG, "Token de MediaProjection registrado com sucesso.")
    }

    /**
     * Verifica se o token de captura de tela já foi concedido.
     */
    fun hasPermission(): Boolean = savedResultCode != null && savedResultData != null

    /**
     * Inicializa a projeção virtual na resolução otimizada.
     */
    fun initialize(context: Context, displayWidth: Int, displayHeight: Int, densityDpi: Int) {
        val code = savedResultCode
        val data = savedResultData
        if (code == null || data == null) {
            Log.w(TAG, "Não é possível inicializar: token de MediaProjection não configurado.")
            return
        }

        // Calcula resolução reduzida mantendo a proporção original (ex: largura normalizada para 720px)
        val scale = 720f / displayWidth.toFloat()
        targetWidth = 720
        targetHeight = (displayHeight * scale).toInt()
        screenDensityDpi = densityDpi

        try {
            stop()

            mediaProjectionManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = mediaProjectionManager?.getMediaProjection(code, data.clone() as Intent)

            imageReader = ImageReader.newInstance(targetWidth, targetHeight, PixelFormat.RGBA_8888, 2)

            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "MatrixAssistant-Display",
                targetWidth,
                targetHeight,
                screenDensityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                null
            )
            Log.i(TAG, "VirtualDisplay criado com sucesso ($targetWidth x $targetHeight @ ${screenDensityDpi}dpi).")
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao inicializar ScreenCaptureManager", e)
        }
    }

    /**
     * Captura um único frame sob demanda de forma assíncrona.
     * Retorna o Bitmap ou null se não houver novo frame pronto.
     */
    suspend fun captureFrame(): Bitmap? = withContext(Dispatchers.Default) {
        val reader = imageReader ?: return@withContext null

        try {
            val image = reader.acquireLatestImage() ?: return@withContext null
            val planes = image.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * targetWidth

            val bitmap = Bitmap.createBitmap(
                targetWidth + rowPadding / pixelStride,
                targetHeight,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)
            image.close()

            // Retorna cortado no tamanho exato caso haja rowPadding
            if (rowPadding == 0) {
                bitmap
            } else {
                Bitmap.createBitmap(bitmap, 0, 0, targetWidth, targetHeight).also {
                    if (it != bitmap) bitmap.recycle()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao capturar frame", e)
            null
        }
    }

    /**
     * Encerra a captura e libera recursos do sistema.
     */
    fun stop() {
        try {
            virtualDisplay?.release()
            virtualDisplay = null
            imageReader?.close()
            imageReader = null
            mediaProjection?.stop()
            mediaProjection = null
            Log.i(TAG, "ScreenCaptureManager liberado.")
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao liberar ScreenCaptureManager", e)
        }
    }
}
