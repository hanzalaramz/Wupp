package com.wa.beastclient.data.media

/** How to turn the stored pixels of a JPEG into the upright picture (EXIF orientation 1..8). */
data class OrientationTransform(
    val rotationDegrees: Int,
    val flipHorizontal: Boolean
) {
    val swapsDimensions: Boolean get() = rotationDegrees == 90 || rotationDegrees == 270
    val isIdentity: Boolean get() = rotationDegrees == 0 && !flipHorizontal
}

/**
 * Pure mapping from the EXIF orientation tag to a pixel transform.
 * The flip (when set) is applied after the rotation, matching how Android's Matrix is built.
 */
object ImageOrientation {
    fun transformFor(exifOrientation: Int): OrientationTransform = when (exifOrientation) {
        2 -> OrientationTransform(0, true)
        3 -> OrientationTransform(180, false)
        4 -> OrientationTransform(180, true)
        5 -> OrientationTransform(90, true)
        6 -> OrientationTransform(90, false)
        7 -> OrientationTransform(270, true)
        8 -> OrientationTransform(270, false)
        else -> OrientationTransform(0, false)
    }

    /** Width/height of the upright image given the stored (raw) pixel size. */
    fun orientedSize(rawWidth: Int, rawHeight: Int, exifOrientation: Int): Pair<Int, Int> =
        if (transformFor(exifOrientation).swapsDimensions) rawHeight to rawWidth else rawWidth to rawHeight
}
