package com.example.danbooru

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast

object Actions {
    fun postUrl(p: Post) = "${DanbooruApi.BASE}/posts/${p.id}"

    private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    fun share(ctx: Context, p: Post) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, postUrl(p))
        }
        ctx.startActivity(Intent.createChooser(i, null))
    }

    fun copyLink(ctx: Context, p: Post) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("link", postUrl(p)))
        toast(ctx, "Link copied")
    }

    fun openInBrowser(ctx: Context, p: Post) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(postUrl(p))))
    }

    fun openUrl(ctx: Context, url: String) {
        if (url.startsWith("http")) ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun download(ctx: Context, p: Post) {
        val url = p.fileUrl ?: p.largeUrl
        if (url == null) { toast(ctx, "No file link for this post"); return }
        val name = "post-${p.id}.${p.ext.ifBlank { "jpg" }}"
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle(name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .addRequestHeader("User-Agent", "Danbooru/0.1 (Android)")
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "Danbooru/$name")
        ctx.getSystemService(DownloadManager::class.java).enqueue(req)
        toast(ctx, "Downloading…")
    }
}
