package com.wa.beastclient.data.media

import android.media.MediaExtractor
import android.os.Build
import java.nio.ByteBuffer

/**
 * Size of the current sample. [MediaExtractor.getSampleSize] only exists on Android 9+, so older
 * phones read the sample into [scratch] to learn its size. Returns a negative value at the end.
 */
internal fun MediaExtractor.sampleSizeCompat(scratch: Lazy<ByteBuffer>): Long =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        sampleSize
    } else {
        readSampleData(scratch.value.also { it.clear() }, 0).toLong()
    }

/** Scratch buffer big enough for any audio packet Wupp reads for waveforms. */
internal fun audioSampleScratch(): Lazy<ByteBuffer> = lazy { ByteBuffer.allocate(512 * 1024) }
