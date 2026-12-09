package com.rs118.danbooru

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/** Streamed videos are kept for a while, so looping or reopening one does not download it again. */
object VideoCache {
    private const val MAX_BYTES = 200L * 1024 * 1024     // the least recently watched go first
    private var cache: SimpleCache? = null

    /** Only one may exist per folder, so everything shares this one. */
    fun get(ctx: Context): SimpleCache = cache ?: SimpleCache(
        File(ctx.applicationContext.cacheDir, "video"),
        LeastRecentlyUsedCacheEvictor(MAX_BYTES),
        StandaloneDatabaseProvider(ctx.applicationContext),
    ).also { cache = it }
}
