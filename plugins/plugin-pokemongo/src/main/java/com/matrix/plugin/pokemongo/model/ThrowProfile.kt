package com.matrix.plugin.pokemongo.model

/**
 * Categoria de distância e posicionamento do Pokémon na cena 3D.
 */
enum class DistanceCategory(val label: String) {
    CLOSE("Perto (Pidgey/Weedle)"),
    MEDIUM("Médio (Padrão)"),
    FAR("Longe (Snorlax/Ponyta)"),
    FLYING_HIGH("Voador/Alto (Zubat/Golbat)"),
    DYNAMAX("Dynamax / Gigamax"),
    CUSTOM("Personalizado (Sliders)")
}

/**
 * Sentido da rotação inicial da Pokébola (Curvaball).
 */
enum class SpinDirection {
    COUNTER_CLOCKWISE, // Giro para esquerda (bola curva para a direita no ar)
    CLOCKWISE          // Giro para direita (bola curva para a esquerda no ar)
}

/**
 * Conjunto de parâmetros físicos e temporais para o arremesso de Curvaball.
 *
 * Todas as coordenadas de posição utilizam proporções relativas [0.0 a 1.0]
 * para garantir responsividade perfeita em qualquer resolução de tela.
 */
data class ThrowParameters(
    val category: DistanceCategory = DistanceCategory.MEDIUM,
    val spinDirection: SpinDirection = SpinDirection.COUNTER_CLOCKWISE,
    val spinDurationMs: Long = 650L,
    val spinRotations: Int = 2,
    val spinRadiusRatio: Float = 0.08f, // 8% da largura da tela (ativação garantida do giro no jogo)
    val startXRatio: Float = 0.25f,     // Posição à esquerda para onde a Pokébola é arrastada
    val startYRatio: Float = 0.92f,     // Base inferior (descida) onde a Pokébola gira
    val releaseYRatio: Float = 0.38f,   // Altura de soltura (terço superior/médio para impulsão 3D)
    val releaseXOffsetRatio: Float = 0.22f, // Offset calibrado para retorno suave ao centro
    val swipeDurationMs: Long = 110L,   // Duração rápida do deslize de lançamento (75 a 140ms)
    val enableHumanJitter: Boolean = true
) {
    companion object {
        fun createPreset(category: DistanceCategory): ThrowParameters {
            return when (category) {
                DistanceCategory.CLOSE -> ThrowParameters(
                    category = category,
                    spinDurationMs = 600L,
                    spinRotations = 2,
                    spinRadiusRatio = 0.08f,
                    startXRatio = 0.25f,
                    startYRatio = 0.92f,
                    releaseYRatio = 0.52f, // Perto (arco mais baixo)
                    releaseXOffsetRatio = 0.20f,
                    swipeDurationMs = 130L
                )
                DistanceCategory.MEDIUM -> ThrowParameters(
                    category = category,
                    spinDurationMs = 650L,
                    spinRotations = 2,
                    spinRadiusRatio = 0.08f,
                    startXRatio = 0.25f,
                    startYRatio = 0.92f,
                    releaseYRatio = 0.38f, // Padrão médio com boa impulsão vertical
                    releaseXOffsetRatio = 0.22f,
                    swipeDurationMs = 110L
                )
                DistanceCategory.FAR -> ThrowParameters(
                    category = category,
                    spinDurationMs = 700L,
                    spinRotations = 2,
                    spinRadiusRatio = 0.08f,
                    startXRatio = 0.25f,
                    startYRatio = 0.92f,
                    releaseYRatio = 0.26f, // Longe (sobe até o terço superior)
                    releaseXOffsetRatio = 0.25f,
                    swipeDurationMs = 95L
                )
                DistanceCategory.FLYING_HIGH -> ThrowParameters(
                    category = category,
                    spinDurationMs = 750L,
                    spinRotations = 2,
                    spinRadiusRatio = 0.08f,
                    startXRatio = 0.25f,
                    startYRatio = 0.92f,
                    releaseYRatio = 0.20f, // Voadores altos (swipe longo e veloz)
                    releaseXOffsetRatio = 0.26f,
                    swipeDurationMs = 85L
                )
                DistanceCategory.DYNAMAX -> ThrowParameters(
                    category = category,
                    spinDurationMs = 800L,
                    spinRotations = 2,
                    spinRadiusRatio = 0.08f,
                    startXRatio = 0.25f,
                    startYRatio = 0.92f,
                    releaseYRatio = 0.14f, // Dynamax (sobe quase no topo da tela com força máxima)
                    releaseXOffsetRatio = 0.28f,
                    swipeDurationMs = 78L
                )
                DistanceCategory.CUSTOM -> ThrowParameters(
                    category = category,
                    spinDurationMs = 650L,
                    spinRotations = 2,
                    spinRadiusRatio = 0.08f,
                    startXRatio = 0.25f,
                    startYRatio = 0.92f,
                    releaseYRatio = 0.38f,
                    releaseXOffsetRatio = 0.22f,
                    swipeDurationMs = 110L
                )
            }
        }
    }
}
