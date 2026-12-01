package com.wa.beastclient.ui.components

import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.star
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressiveMorphTest {

    @Test
    fun clampMorphProgressBoundsValuesCleanly() {
        assertEquals(0f, clampMorphProgress(-0.5f), 0.0001f)
        assertEquals(0f, clampMorphProgress(0f), 0.0001f)
        assertEquals(0.42f, clampMorphProgress(0.42f), 0.0001f)
        assertEquals(1f, clampMorphProgress(1f), 0.0001f)
        assertEquals(1f, clampMorphProgress(2.5f), 0.0001f)
    }

    @Test
    fun graphicsShapesMorphProducesValidCubicsAcrossEndpoints() {
        val start = RoundedPolygon.circle(numVertices = 8)
        val end = RoundedPolygon.star(
            numVerticesPerRadius = 8,
            innerRadius = 0.72f,
            rounding = CornerRounding(0.2f)
        )
        val morph = Morph(start, end)
        for (p in listOf(0f, 0.5f, 1f)) {
            val cubics = morph.asCubics(p)
            assertTrue("Expected non-empty cubics at progress=$p", cubics.isNotEmpty())
        }
    }
}
