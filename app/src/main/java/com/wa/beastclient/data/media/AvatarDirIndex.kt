package com.wa.beastclient.data.media

import android.content.Context
import android.os.SystemClock
import java.io.File

/**
 * The avatar folders, listed once and reused for a few seconds instead of listing them again
 * for every row on screen.
 */
internal object AvatarDirIndex {
    private const val TTL_MS = 15_000L
    private const val MISS_REFRESH_MS = 2_000L
    private var files: List<File> = emptyList()
    private var listedAt = 0L

    @Synchronized
    fun find(context: Context, rawUser: String): File? {
        val now = SystemClock.elapsedRealtime()
        if (listedAt == 0L || now - listedAt > TTL_MS) relist(context, now)
        match(rawUser)?.let { return it }
        // A picture may have just been saved: look again, but not more than every 2 seconds.
        if (now - listedAt > MISS_REFRESH_MS) {
            relist(context, now)
            return match(rawUser)
        }
        return null
    }

    private fun relist(context: Context, now: Long) {
        files = listOf(File(context.filesDir, "media/avatars"), File(context.filesDir, "vault/avatars"))
            .filter { it.isDirectory }
            .flatMap { dir -> dir.listFiles()?.filter { it.isFile }.orEmpty() }
        listedAt = now
    }

    private fun match(rawUser: String): File? = files.firstOrNull {
        it.length() > 0L && (
            it.name.startsWith("${rawUser}_") ||
                it.name.contains("_${rawUser}_") ||
                it.name.contains("_${rawUser}.")
            )
    }
}
