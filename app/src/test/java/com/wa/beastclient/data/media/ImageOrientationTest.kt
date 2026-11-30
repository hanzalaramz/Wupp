package com.wa.beastclient.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageOrientationTest {
    @Test
    fun `normal and unknown values do nothing`() {
        assertTrue(ImageOrientation.transformFor(1).isIdentity)
        assertTrue(ImageOrientation.transformFor(0).isIdentity)
        assertTrue(ImageOrientation.transformFor(99).isIdentity)
    }

    @Test
    fun `rotation values map to degrees`() {
        assertEquals(90, ImageOrientation.transformFor(6).rotationDegrees)
        assertEquals(180, ImageOrientation.transformFor(3).rotationDegrees)
        assertEquals(270, ImageOrientation.transformFor(8).rotationDegrees)
        assertFalse(ImageOrientation.transformFor(6).flipHorizontal)
    }

    @Test
    fun `mirrored values set flip`() {
        assertTrue(ImageOrientation.transformFor(2).flipHorizontal)
        assertEquals(90, ImageOrientation.transformFor(5).rotationDegrees)
        assertTrue(ImageOrientation.transformFor(5).flipHorizontal)
        assertEquals(270, ImageOrientation.transformFor(7).rotationDegrees)
        assertTrue(ImageOrientation.transformFor(7).flipHorizontal)
    }

    @Test
    fun `oriented size swaps only for quarter turns`() {
        assertEquals(3000 to 4000, ImageOrientation.orientedSize(4000, 3000, 6))
        assertEquals(3000 to 4000, ImageOrientation.orientedSize(4000, 3000, 8))
        assertEquals(3000 to 4000, ImageOrientation.orientedSize(4000, 3000, 5))
        assertEquals(4000 to 3000, ImageOrientation.orientedSize(4000, 3000, 3))
        assertEquals(4000 to 3000, ImageOrientation.orientedSize(4000, 3000, 1))
    }
}
