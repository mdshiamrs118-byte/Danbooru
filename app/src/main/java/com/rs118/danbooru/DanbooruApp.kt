package com.rs118.danbooru

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder

/** Sets up the image loader once for the whole app, so GIFs and animated WebP images move. */
class DanbooruApp : Application(), ImageLoaderFactory {
    /**
     * Android gives no reliable signal when an app is closed for good, so the cache (pictures and
     * streamed videos) is emptied when the app starts fresh, before anything has opened it.
     * Saved posts live in the app's files folder and are not touched.
     */
    override fun onCreate() {
        super.onCreate()
        com.rs118.danbooru.tasker.TaskerEvents.app = this
        listOfNotNull(cacheDir, externalCacheDir).forEach { dir ->
            runCatching { dir.listFiles().orEmpty().forEach { it.deleteRecursively() } }
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        }
        .build()
}
