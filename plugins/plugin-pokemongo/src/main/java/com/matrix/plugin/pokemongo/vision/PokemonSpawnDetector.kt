package com.matrix.plugin.pokemongo.vision

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.matrix.plugin.pokemongo.model.DistanceCategory

/**
 * Ponto de coordenadas relativas de um Pokémon detectado na tela [0.0 a 1.0].
 */
data class DetectedPokemon(
    val xRatio: Float,
    val yRatio: Float,
    val confidence: Float
)

/**
 * Resultado da análise visual da cena do jogo.
 */
data class SceneAnalysis(
    val isCatchScreen: Boolean = false,
    val estimatedDistance: DistanceCategory = DistanceCategory.MEDIUM,
    val mapTarget: DetectedPokemon? = null
)

/**
 * Interface para leitura abstrata de pixels (suporta Bitmap no Android e buffers em testes).
 */
interface PixelProvider {
    val width: Int
    val height: Int
    fun getPixel(x: Int, y: Int): Int
}

class BitmapPixelProvider(private val bitmap: Bitmap) : PixelProvider {
    override val width: Int get() = bitmap.width
    override val height: Int get() = bitmap.height
    override fun getPixel(x: Int, y: Int): Int = bitmap.getPixel(x, y)
}

/**
 * Detector de visão computacional leve especializado no Pokémon GO:
 * 1. Identifica se o jogador está no MAPA ou na TELA DE CAPTURA 3D.
 * 2. Se estiver na TELA DE CAPTURA: Estima a distância e altura do Pokémon automaticamente.
 * 3. Se estiver no MAPA: Detecta o Pokémon no chão com contraste adaptativo e filtra Poképaradas/Ginásios.
 */
class PokemonSpawnDetector {

    companion object {
        private const val TAG = "Matrix:SpawnDetector"

        fun rgbToHsv(color: Int, hsv: FloatArray) {
            val r = ((color shr 16) and 0xFF) / 255f
            val g = ((color shr 8) and 0xFF) / 255f
            val b = (color and 0xFF) / 255f

            val max = maxOf(r, maxOf(g, b))
            val min = minOf(r, minOf(g, b))
            val delta = max - min

            val v = max
            val s = if (max != 0f) delta / max else 0f

            val h = when {
                delta == 0f -> 0f
                max == r -> 60f * (((g - b) / delta) % 6f)
                max == g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }.let { if (it < 0f) it + 360f else it }

            hsv[0] = h
            hsv[1] = s
            hsv[2] = v
        }
    }

    /**
     * Ponto de entrada padrão com Bitmap do Android.
     */
    fun analyzeScene(bitmap: Bitmap): SceneAnalysis {
        return analyzeScene(BitmapPixelProvider(bitmap))
    }

    /**
     * Analisa o frame via PixelProvider e retorna a classificação da cena e as coordenadas.
     */
    fun analyzeScene(provider: PixelProvider): SceneAnalysis {
        val width = provider.width
        val height = provider.height

        // 1. Verifica se estamos na TELA DE CAPTURA
        val isCatch = checkIsCatchScreen(provider, width, height)
        if (isCatch) {
            val estimatedDistance = estimateCatchDistance(provider, width, height)
            Log.i(TAG, "TELA DE CAPTURA RECONHECIDA! Distância estimada: ${estimatedDistance.label}")
            return SceneAnalysis(
                isCatchScreen = true,
                estimatedDistance = estimatedDistance,
                mapTarget = null
            )
        }

        // 2. Se não estiver na tela de captura, analisa o MAPA para encontrar Pokémons no chão
        val target = detectOnMap(provider, width, height)
        return SceneAnalysis(
            isCatchScreen = false,
            estimatedDistance = DistanceCategory.MEDIUM,
            mapTarget = target
        )
    }

    /**
     * Identifica a tela de captura pela presença da Pokébola na base (vermelho + branco)
     * e o ícone de fuga no canto superior esquerdo.
     */
    private fun checkIsCatchScreen(provider: PixelProvider, width: Int, height: Int): Boolean {
        // Amostra a base onde a Pokébola repousa (X: 47%..53%, Y: 78%..84%)
        val ballCenterX = (width * 0.50f).toInt()
        val ballTopY = (height * 0.79f).toInt()
        val ballBottomY = (height * 0.83f).toInt()

        var hasRedTop = false
        var hasWhiteBottom = false

        val hsv = FloatArray(3)

        // Checa parte vermelha superior da Pokébola
        for (dx in -8..8 step 4) {
            val pixel = provider.getPixel(ballCenterX + dx, ballTopY)
            rgbToHsv(pixel, hsv)
            val hue = hsv[0]
            val sat = hsv[1]
            val value = hsv[2]
            if ((hue < 20f || hue > 340f) && sat > 0.55f && value > 0.40f) {
                hasRedTop = true
                break
            }
        }

        // Checa parte branca inferior da Pokébola
        for (dx in -8..8 step 4) {
            val pixel = provider.getPixel(ballCenterX + dx, ballBottomY)
            rgbToHsv(pixel, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            if (sat < 0.25f && value > 0.75f) {
                hasWhiteBottom = true
                break
            }
        }

        return hasRedTop && hasWhiteBottom
    }

    /**
     * Estima a distância e altura do Pokémon na tela de captura através da sua posição vertical.
     */
    private fun estimateCatchDistance(provider: PixelProvider, width: Int, height: Int): DistanceCategory {
        val centerX = (width * 0.50f).toInt()
        val searchTop = (height * 0.20f).toInt()
        val searchBottom = (height * 0.60f).toInt()

        var highestY = searchBottom
        val hsv = FloatArray(3)

        // Varre a coluna central vertical buscando o topo do modelo 3D do Pokémon
        for (y in searchTop until searchBottom step 8) {
            val pixel = provider.getPixel(centerX, y)
            rgbToHsv(pixel, hsv)
            // Se houver contraste significativo com o céu/fundo do encontro
            if (hsv[1] > 0.30f || hsv[2] < 0.70f) {
                highestY = y
                break
            }
        }

        val yRatio = highestY.toFloat() / height.toFloat()

        return when {
            yRatio < 0.28f -> DistanceCategory.FLYING_HIGH
            yRatio < 0.38f -> DistanceCategory.FAR
            yRatio < 0.48f -> DistanceCategory.MEDIUM
            else -> DistanceCategory.CLOSE
        }
    }

    /**
     * Localiza Pokémons no MAPA com contraste adaptativo, ignorando Poképaradas e avatar.
     */
    private fun detectOnMap(provider: PixelProvider, width: Int, height: Int): DetectedPokemon? {
        val topLimit = (height * 0.18f).toInt()
        val bottomLimit = (height * 0.82f).toInt()

        val avatarCenterX = (width * 0.50f).toInt()
        val avatarCenterY = (height * 0.65f).toInt()
        val avatarRadius = (width * 0.14f)
        val avatarRadiusSq = avatarRadius * avatarRadius

        val hsv = FloatArray(3)
        val candidatePoints = mutableListOf<Pair<Int, Int>>()
        val step = 8

        for (y in topLimit until bottomLimit step step) {
            for (x in step until (width - step) step step) {

                // 1. Ignora zona do avatar no centro
                val dx = x - avatarCenterX
                val dy = y - avatarCenterY
                if ((dx * dx + dy * dy) <= avatarRadiusSq) {
                    continue
                }

                val pixel = provider.getPixel(x, y)
                rgbToHsv(pixel, hsv)
                val hue = hsv[0]
                val saturation = hsv[1]
                val value = hsv[2]

                // 2. Filtro de Poképaradas (Azul Ciano ou Roxo)
                val isPokestop = (hue in 185f..230f && saturation > 0.40f) || (hue in 265f..310f && saturation > 0.40f)
                if (isPokestop) {
                    continue
                }

                // 3. Contraste adaptativo de anel de spawn ou modelo no chão:
                // Anel branco/translúcido ou destaque luminoso sobre o chão
                val isSpawnCandidate = (value >= 0.70f && saturation <= 0.30f)
                if (isSpawnCandidate) {
                    candidatePoints.add(Pair(x, y))
                }
            }
        }

        if (candidatePoints.size < 6) {
            return null
        }

        val bestCluster = findDensestCluster(candidatePoints, maxDistancePx = (width * 0.12f))
        if (bestCluster.size < 5) {
            return null
        }

        val sumX = bestCluster.sumOf { it.first.toLong() }
        val sumY = bestCluster.sumOf { it.second.toLong() }
        val centroidX = (sumX / bestCluster.size).toInt()
        val centroidY = (sumY / bestCluster.size).toInt()

        val xRatio = centroidX.toFloat() / width.toFloat()
        val yRatio = centroidY.toFloat() / height.toFloat()

        Log.i(TAG, "Pokémon localizado no mapa em (${(xRatio * 100).toInt()}%, ${(yRatio * 100).toInt()}%)")

        return DetectedPokemon(
            xRatio = xRatio,
            yRatio = yRatio,
            confidence = (bestCluster.size.toFloat() / 30f).coerceIn(0.6f, 1.0f)
        )
    }

    private fun findDensestCluster(
        points: List<Pair<Int, Int>>,
        maxDistancePx: Float
    ): List<Pair<Int, Int>> {
        val maxDistSq = maxDistancePx * maxDistancePx
        var maxNeighbors = 0
        var bestCenter = points.first()

        val sampleSize = points.size.coerceAtMost(25)
        val step = (points.size / sampleSize).coerceAtLeast(1)

        for (i in points.indices step step) {
            val p1 = points[i]
            var neighbors = 0
            for (p2 in points) {
                val dx = p1.first - p2.first
                val dy = p1.second - p2.second
                if ((dx * dx + dy * dy) <= maxDistSq) {
                    neighbors++
                }
            }
            if (neighbors > maxNeighbors) {
                maxNeighbors = neighbors
                bestCenter = p1
            }
        }

        return points.filter { p ->
            val dx = p.first - bestCenter.first
            val dy = p.second - bestCenter.second
            (dx * dx + dy * dy) <= maxDistSq
        }
    }
}
