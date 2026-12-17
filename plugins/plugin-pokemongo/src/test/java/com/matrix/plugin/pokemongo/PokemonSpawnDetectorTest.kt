package com.matrix.plugin.pokemongo

import com.matrix.plugin.pokemongo.vision.PixelProvider
import com.matrix.plugin.pokemongo.vision.PokemonSpawnDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PokemonSpawnDetectorTest {

    private class FakePixelProvider(
        override val width: Int = 720,
        override val height: Int = 1600,
        defaultColor: Int = (0xFF shl 24) or (80 shl 16) or (160 shl 8) or 80
    ) : PixelProvider {
        private val pixels = IntArray(width * height) { defaultColor }

        fun setPixel(x: Int, y: Int, color: Int) {
            if (x in 0 until width && y in 0 until height) {
                pixels[y * width + x] = color
            }
        }

        override fun getPixel(x: Int, y: Int): Int = pixels[y * width + x]
    }

    private fun rgb(r: Int, g: Int, b: Int): Int {
        return (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }

    @Test
    fun `test empty map returns no targets and is not catch screen`() {
        val provider = FakePixelProvider()
        val detector = PokemonSpawnDetector()
        val scene = detector.analyzeScene(provider)

        assertFalse(scene.isCatchScreen)
        assertNull(scene.mapTarget)
    }

    @Test
    fun `test pokestop blue cluster is ignored on map`() {
        val provider = FakePixelProvider()

        // Desenha uma "Poképarada" azul intensa
        for (x in 200..260) {
            for (y in 400..460) {
                provider.setPixel(x, y, rgb(0, 160, 255))
            }
        }

        val detector = PokemonSpawnDetector()
        val scene = detector.analyzeScene(provider)

        assertNull("Poképaradas azuis devem ser ignoradas", scene.mapTarget)
    }
}
