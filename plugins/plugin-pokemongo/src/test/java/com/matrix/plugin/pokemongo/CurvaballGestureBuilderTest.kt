package com.matrix.plugin.pokemongo

import com.matrix.plugin.pokemongo.gesture.CurvaballGestureBuilder
import com.matrix.plugin.pokemongo.model.DistanceCategory
import com.matrix.plugin.pokemongo.model.SpinDirection
import com.matrix.plugin.pokemongo.model.ThrowParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurvaballGestureBuilderTest {

    @Test
    fun `test preset configurations generate distinct release heights`() {
        val close = ThrowParameters.createPreset(DistanceCategory.CLOSE)
        val medium = ThrowParameters.createPreset(DistanceCategory.MEDIUM)
        val far = ThrowParameters.createPreset(DistanceCategory.FAR)
        val flying = ThrowParameters.createPreset(DistanceCategory.FLYING_HIGH)

        // Quanto menor o releaseYRatio, mais alto e distante o arremesso vai na tela
        assertTrue(close.releaseYRatio > medium.releaseYRatio)
        assertTrue(medium.releaseYRatio > far.releaseYRatio)
        assertTrue(far.releaseYRatio > flying.releaseYRatio)

        // Swipes para alvos distantes devem ser mais rápidos
        assertTrue(close.swipeDurationMs > far.swipeDurationMs)

        // Verificação dos valores calibrados para impulsão 3D e alcance
        assertEquals(0.52f, close.releaseYRatio, 0.001f)
        assertEquals(0.38f, medium.releaseYRatio, 0.001f)
        assertEquals(0.26f, far.releaseYRatio, 0.001f)
        assertEquals(0.20f, flying.releaseYRatio, 0.001f)

        // Verificação da posição de repouso inferior e arrasto para esquerda
        assertEquals(0.92f, medium.startYRatio, 0.001f)
        assertEquals(0.25f, medium.startXRatio, 0.001f)

        // Ângulo horizontal calibrado para retorno ao centro
        assertEquals(0.22f, medium.releaseXOffsetRatio, 0.001f)
        assertEquals(2, medium.spinRotations)
        assertEquals(0.08f, medium.spinRadiusRatio, 0.001f)
    }

    @Test
    fun `test curvaball gesture builder creates valid path with positive duration`() {
        val width = 1080
        val height = 2400
        val builder = CurvaballGestureBuilder(width, height)

        val params = ThrowParameters.createPreset(DistanceCategory.MEDIUM).copy(
            spinDirection = SpinDirection.COUNTER_CLOCKWISE,
            enableHumanJitter = false
        )

        val builtGesture = builder.build(params)

        assertNotNull(builtGesture.path)
        assertTrue(builtGesture.totalDurationMs > 0L)
        assertEquals(params.spinDurationMs + params.swipeDurationMs, builtGesture.totalDurationMs)
    }

    @Test
    fun `test buildTwoStagePaths generates valid spin and flick paths with scaled flick duration`() {
        val width = 1080
        val height = 2400
        val builder = CurvaballGestureBuilder(width, height)

        val paramsClose = ThrowParameters.createPreset(DistanceCategory.CLOSE)
        val (spinClose, flickClose, flickDurationClose) = builder.buildTwoStagePaths(paramsClose)

        assertNotNull(spinClose)
        assertNotNull(flickClose)
        assertTrue(flickDurationClose in 20L..150L)

        val paramsFar = ThrowParameters.createPreset(DistanceCategory.FAR)
        val (_, _, flickDurationFar) = builder.buildTwoStagePaths(paramsFar)
        assertTrue(flickDurationFar in 20L..150L)
        assertTrue("Alvos distantes devem ter flick mais rápido ou igual", flickDurationFar <= flickDurationClose)

        val paramsDynamax = ThrowParameters.createPreset(DistanceCategory.DYNAMAX)
        val (_, _, flickDurationDynamax) = builder.buildTwoStagePaths(paramsDynamax)
        assertTrue(flickDurationDynamax in 20L..150L)
        assertTrue(flickDurationDynamax <= flickDurationFar)
    }
}
