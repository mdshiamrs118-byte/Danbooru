package com.rs118.danbooru.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rs118.danbooru.Actions
import com.rs118.danbooru.Favorites
import com.rs118.danbooru.Interests
import com.rs118.danbooru.Library
import com.rs118.danbooru.Post
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The round menu that opens when an image is held: seven icons around the finger. Slide towards one and let go to
 * run it; letting go in the middle (or away from every icon) cancels. The gesture itself is read in [PinCard].
 */
object Radial {
    var post by mutableStateOf<Post?>(null)
        private set
    private var start by mutableStateOf(Offset.Zero)
    private var finger by mutableStateOf(Offset.Zero)
    var size by mutableStateOf(IntSize.Zero)
    var density by mutableStateOf(1f)
    /** Set by the main screen: plays the slideshow of the list [post] belongs to. */
    var onSlideshow: (Post) -> Unit = {}

    val count = 7
    val ringDp = 96f
    val nodeDp = 54f
    val deadDp = 30f

    fun begin(p: Post, at: Offset) { post = p; start = at; finger = at }
    fun move(at: Offset) { finger = at }
    fun cancel() { post = null }

    /** The middle of the ring: where the finger went down, moved in so every icon stays on screen. */
    fun center(): Offset {
        val pad = (ringDp + nodeDp / 2 + 8) * density
        val w = size.width.toFloat(); val h = size.height.toFloat()
        return Offset(start.x.coerceIn(pad, maxOf(pad, w - pad)), start.y.coerceIn(pad, maxOf(pad, h - pad)))
    }

    private fun angle(i: Int) = -PI / 2 + i * 2 * PI / count

    fun node(i: Int): Offset {
        val c = center(); val r = ringDp * density
        return Offset(c.x + (r * cos(angle(i))).toFloat(), c.y + (r * sin(angle(i))).toFloat())
    }

    /** The icon the finger points at, or -1 inside the middle. */
    fun highlighted(): Int {
        val dx = finger.x - start.x; val dy = finger.y - start.y
        if (hypot(dx, dy) < deadDp * density) return -1
        val a = atan2(dy, dx).toDouble()
        var best = -1; var bestDiff = Double.MAX_VALUE
        for (i in 0 until count) {
            var d = Math.abs(a - angle(i)) % (2 * PI)
            if (d > PI) d = 2 * PI - d
            if (d < bestDiff) { bestDiff = d; best = i }
        }
        return if (bestDiff < PI / count + 0.15) best else -1
    }

    /** Finger lifted: runs the highlighted action. */
    fun finish(ctx: Context) {
        val p = post ?: return
        val i = highlighted()
        post = null
        when (i) {
            0 -> onSlideshow(p)
            1 -> Favorites.toggle(p)
            2 -> if (Interests.boostedTags(p.id) != null) Interests.undoSeeMore(p.id)
            else if (Interests.seeMore(p).isEmpty()) Library.toast("Nothing to learn from this post")
            3 -> Actions.share(ctx, p)
            4 -> Library.save(p)
            5 -> Actions.copyLink(ctx, p)
            6 -> Actions.openInBrowser(ctx, p)
        }
    }
}

@Composable
fun RadialMenuOverlay(onSlideshow: (Post) -> Unit) {
    Radial.onSlideshow = onSlideshow
    Radial.density = LocalDensity.current.density
    val p = Radial.post
    Box(Modifier.fillMaxSize().onSizeChanged { Radial.size = it }) {
        if (p == null) return@Box
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
        val hot = Radial.highlighted()
        val c = Radial.center()
        val d = LocalDensity.current
        val node = Radial.nodeDp.dp
        val half = with(d) { (Radial.nodeDp / 2).dp.toPx() }
        // the middle (releasing here cancels)
        Box(
            Modifier.offset { IntOffset((c.x - half * 0.6f).toInt(), (c.y - half * 0.6f).toInt()) }
                .size(node * 0.6f).clip(CircleShape).border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape),
        )
        val fav = Favorites.isFavorite(p.id)
        val boosted = Interests.boostedTags(p.id) != null
        val icons: List<ImageVector> = listOf(
            Icons.Outlined.PlayCircle,
            if (fav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            if (boosted) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
            Icons.Outlined.Share, Icons.Outlined.Download, Icons.Outlined.Link, Icons.Outlined.OpenInBrowser,
        )
        val names = listOf("Slideshow", "Favorite", "See more like this", "Share", "Download", "Copy link", "Open in browser")
        icons.forEachIndexed { i, icon ->
            val at = Radial.node(i)
            val on = i == hot
            Box(
                Modifier.offset { IntOffset((at.x - half).toInt(), (at.y - half).toInt()) }
                    .size(node).scale(if (on) 1.3f else 1f).clip(CircleShape)
                    .background(if (on) PinRed else Color.White)
                    .border(2.dp, if (on) Color.White else Color.Transparent, CircleShape),
                Alignment.Center,
            ) {
                Icon(
                    icon, names[i], Modifier.size(26.dp),
                    tint = if (on) Color.White else if ((i == 1 && fav) || (i == 2 && boosted)) PinRed else Color.Black,
                )
            }
        }
    }
}
