package com.matrix.plugin.pokemongo.gesture

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.util.Log
import com.matrix.core.runtime.accessibility.GestureDispatcher
import com.matrix.plugin.pokemongo.model.SpinDirection
import com.matrix.plugin.pokemongo.model.ThrowParameters
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

/**
 * Construtor matemático que sintetiza a física real de Curvaball no Pokémon GO:
 * - Estágio 1: Giro circular na base (Spin) mantendo o toque ativo (willContinue = true).
 * - Estágio 2: Flick diagonal veloz (~95ms) com soltura no ápice, imprimindo a velocidade
 *   instantânea necessária para o motor de física da Unity lançar a bola em arco no ar sem cair.
 */
class CurvaballGestureBuilder(
    private val screenWidthPx: Int,
    private val screenHeightPx: Int
) {
    companion object {
        private const val TAG = "Matrix:CurvaballBuilder"
    }

    private val random = Random()

    /**
     * Executa o arremesso de Curvaball de forma encadeada e resiliente:
     * 1. No Android 8.0+ (API 26+), despacha o giro (willContinue = true) e, em seguida,
     *    o swipe diagonal veloz (willContinue = false).
     * 2. Se qualquer estágio falhar, aciona o fallback de caminho único.
     */
    suspend fun executeGesture(params: ThrowParameters): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val (pathSpin, pathFlick, flickDuration) = buildTwoStagePaths(params)

                val spinStroke = GestureDescription.StrokeDescription(
                    pathSpin,
                    0L,
                    params.spinDurationMs,
                    true // willContinue = true: mantém toque na tela
                )
                val gestureSpin = GestureDescription.Builder().addStroke(spinStroke).build()
                val spinOk = GestureDispatcher.dispatchGesture(gestureSpin)

                if (spinOk) {
                    val flickStroke = spinStroke.continueStroke(
                        pathFlick,
                        0L,
                        flickDuration,
                        false // willContinue = false: solta o dedo
                    )
                    val gestureFlick = GestureDescription.Builder().addStroke(flickStroke).build()
                    val flickOk = GestureDispatcher.dispatchGesture(gestureFlick)
                    if (flickOk) {
                        Log.i(TAG, "Curvaball em 2 estágios disparada com sucesso!")
                        return true
                    }
                    Log.w(TAG, "Flick falhou, acionando fallback de caminho único...")
                } else {
                    Log.w(TAG, "Spin falhou, acionando fallback de caminho único...")
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Exceção no despacho em 2 estágios, usando fallback de caminho único", e)
            }
        }

        // Fallback de caminho único seguro e compatível
        val (singlePath, duration) = buildSinglePath(params)
        return GestureDispatcher.dispatch(singlePath, duration)
    }

    /**
     * Constrói os caminhos separados para spin e flick em alta velocidade.
     */
    fun buildTwoStagePaths(params: ThrowParameters): Triple<Path, Path, Long> {
        val restX = 0.50f * screenWidthPx
        val restY = 0.89f * screenHeightPx

        val anchorCenterX = params.startXRatio * screenWidthPx
        val anchorCenterY = params.startYRatio * screenHeightPx
        val radius = params.spinRadiusRatio * screenWidthPx

        val pathSpin = Path()
        val spinStartX = anchorCenterX + radius
        val spinStartY = anchorCenterY

        // 1. Toca na Pokébola no centro e arrasta para o canto inferior esquerdo
        pathSpin.moveTo(restX, restY)
        if (kotlin.math.abs(restX - spinStartX) > 15f || kotlin.math.abs(restY - spinStartY) > 15f) {
            val dragMidX = (restX + spinStartX) / 2f
            val dragMidY = (restY + spinStartY) / 2f
            pathSpin.quadTo(dragMidX, dragMidY, spinStartX, spinStartY)
        }

        val stepsPerRotation = 16
        val totalSteps = stepsPerRotation * params.spinRotations
        val directionMultiplier = if (params.spinDirection == SpinDirection.COUNTER_CLOCKWISE) -1.0 else 1.0

        var lastX = spinStartX
        var lastY = spinStartY

        // 2. Executa o giro no canto esquerdo
        for (step in 1..totalSteps) {
            val progress = step.toDouble() / stepsPerRotation
            val angle = progress * 2.0 * Math.PI * directionMultiplier

            val jitterX = if (params.enableHumanJitter) (random.nextGaussian() * 1.5).toFloat() else 0f
            val jitterY = if (params.enableHumanJitter) (random.nextGaussian() * 1.5).toFloat() else 0f

            val x = (anchorCenterX + radius * cos(angle)).toFloat() + jitterX
            val y = (anchorCenterY + radius * sin(angle)).toFloat() + jitterY

            pathSpin.lineTo(x, y)
            lastX = x
            lastY = y
        }

        // 3. Flick diagonal veloz
        val targetReleaseXRatio = if (params.spinDirection == SpinDirection.COUNTER_CLOCKWISE) {
            0.50f + params.releaseXOffsetRatio
        } else {
            0.50f - params.releaseXOffsetRatio
        }
        val targetReleaseX = targetReleaseXRatio * screenWidthPx
        val targetReleaseY = params.releaseYRatio * screenHeightPx

        val pathFlick = Path()
        pathFlick.moveTo(lastX, lastY)

        val controlX = (lastX + targetReleaseX) / 2f
        val controlY = (lastY + targetReleaseY) / 2f
        pathFlick.quadTo(controlX, controlY, targetReleaseX, targetReleaseY)

        // Duração calibrada para que o Android injete todos os eventos de toque sem falhar o gesto
        val flickDurationMs = (params.swipeDurationMs * 0.85f).toLong().coerceIn(60L, 160L)
        return Triple(pathSpin, pathFlick, flickDurationMs)
    }

    /**
     * Fallback para dispositivos em um único path contínuo.
     */
    fun buildSinglePath(params: ThrowParameters): Pair<Path, Long> {
        val restX = 0.50f * screenWidthPx
        val restY = 0.89f * screenHeightPx

        val anchorCenterX = params.startXRatio * screenWidthPx
        val anchorCenterY = params.startYRatio * screenHeightPx
        val radius = params.spinRadiusRatio * screenWidthPx

        val path = Path()
        val spinStartX = anchorCenterX + radius
        val spinStartY = anchorCenterY

        path.moveTo(restX, restY)
        if (kotlin.math.abs(restX - spinStartX) > 15f || kotlin.math.abs(restY - spinStartY) > 15f) {
            val dragMidX = (restX + spinStartX) / 2f
            val dragMidY = (restY + spinStartY) / 2f
            path.quadTo(dragMidX, dragMidY, spinStartX, spinStartY)
        }

        val steps = 16 * params.spinRotations
        val mult = if (params.spinDirection == SpinDirection.COUNTER_CLOCKWISE) -1.0 else 1.0

        for (s in 1..steps) {
            val a = (s.toDouble() / 16) * 2.0 * Math.PI * mult
            val x = (anchorCenterX + radius * cos(a)).toFloat()
            val y = (anchorCenterY + radius * sin(a)).toFloat()
            path.lineTo(x, y)
        }

        val targetReleaseXRatio = if (params.spinDirection == SpinDirection.COUNTER_CLOCKWISE) {
            0.50f + params.releaseXOffsetRatio
        } else {
            0.50f - params.releaseXOffsetRatio
        }
        val targetReleaseX = targetReleaseXRatio * screenWidthPx
        val targetReleaseY = params.releaseYRatio * screenHeightPx

        path.lineTo(targetReleaseX, targetReleaseY)
        return Pair(path, params.spinDurationMs + params.swipeDurationMs)
    }

    /**
     * Retorna estrutura compatível com testes e fallbacks de caminho único.
     */
    fun build(params: ThrowParameters): BuiltGesture {
        val (path, duration) = buildSinglePath(params)
        return BuiltGesture(path, duration)
    }

    data class BuiltGesture(
        val path: Path,
        val totalDurationMs: Long
    )
}
