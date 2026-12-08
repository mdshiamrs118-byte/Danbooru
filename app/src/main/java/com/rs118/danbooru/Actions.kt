package com.rs118.danbooru

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

object Actions {
    fun postUrl(p: Post) = "${DanbooruApi.BASE}/posts/${p.id}"

    fun share(ctx: Context, p: Post) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, postUrl(p))
        }
        ctx.startActivity(Intent.createChooser(i, null))
    }

    fun shareAll(ctx: Context, posts: List<Post>) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, posts.joinToString("\n") { postUrl(it) })
        }
        ctx.startActivity(Intent.createChooser(i, null))
    }

    fun copyLink(ctx: Context, p: Post) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("link", postUrl(p)))
        Library.toast("Link copied")
    }

    fun copyTag(ctx: Context, tag: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("tag", tag))
        Library.toast("Tag copied")
    }

    fun copyId(ctx: Context, p: Post) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("id", p.id.toString()))
        Library.toast("ID ${p.id} copied")
    }

    fun openInBrowser(ctx: Context, p: Post) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(postUrl(p))))
    }

    fun openUrl(ctx: Context, url: String) {
        if (url.startsWith("http")) ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    /** Saves the image to the Saved page (kept in the gallery or inside the app). */
    @Suppress("UNUSED_PARAMETER")
    fun download(ctx: Context, p: Post) = Library.save(p)
}
