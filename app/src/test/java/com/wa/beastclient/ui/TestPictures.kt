package com.wa.beastclient.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import java.io.File

/**
 * Saves a picture for a screen under test, and reads it once on this thread.
 *
 * Robolectric sets up its picture reader the first time one is read, and the whole test process
 * aborts ("Class not found: java/nio/ShortBuffer") when two threads get there together. Coil does
 * just that when a screen opens with two pictures. After one read here, they can read at once.
 */
fun Bitmap.saveForScreen(file: File): File {
    file.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file))
    return file
}
