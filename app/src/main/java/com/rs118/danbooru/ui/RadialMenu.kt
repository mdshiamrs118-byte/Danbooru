package com.rs118.danbooru.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.rs118.danbooru.Themes
import com.rs118.danbooru.gridUrl
import com.rs118.danbooru.ratio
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
 * The fan menu that opens when an image is held: seven icons in a half circle (like an umbrella) around the finger.
 * The fan points up, but turns away from any screen edge it would be cut by. Slide towards an icon and let go to run it;
 * letting go in the middle (or away from every icon) cancels. The gesture itself is read in [PinCard].
 */
object Radial {
    /** True while the finger is down on the menu. */
    var active by mutableStateOf(false)
        private set
    /** The post of the last menu; kept after letting go so the closing animation can finish. */
    var post by mutableStateOf<Post?>(null)
        private set
    private var start by mutableStateOf(Offset.Zero)
    private var finger by mutableStateOf(Offset.Zero)
    private var dir by mutableStateOf(-PI / 2)
    var cardOrigin by mutableStateOf(Offset.Zero)
        private set
    var cardWidth by mutableStateOf(0)
        private set
    var size by mutableStateOf(IntSize.Zero)
    var density by mutableStateOf(1f)
    /** Set by the main screen: plays the slideshow of the list [post] belongs to. */
    var onSlideshow: (Post) -> Unit = {}

    const val count = 7
    const val ringDp = 112f
    const val nodeDp = 50f
    const val deadDp = 30f
    private const val spread = PI          // the fan covers half a circle

    fun begin(p: Post, at: Offset, origin: Offset, width: Int) {
        post = p; start = at; finger = at; cardOrigin = origin; cardWidth = width
        dir = bestDirection(at)
        active = true
    }
    fun move(at: Offset) { finger = at }
    fun cancel() { active = false }

    val origin: Offset get() = start

    private fun nodeAt(from: Offset, d: Double, i: Int): Offset {
        val a = d - spread / 2 + i * spread / (count - 1)
        val r = ringDp * density
        return Offset(from.x + (r * cos(a)).toFloat(), from.y + (r * sin(a)).toFloat())
    }

    /** The direction the fan points: as close to straight up as possible while every icon stays on the screen. */
    private fun bestDirection(at: Offset): Double {
        if (size.width == 0) return -PI / 2
        val margin = (nodeDp / 2 + 10) * density
        fun room(d: Double): Float = (0 until count).minOf { i ->
            val p = nodeAt(at, d, i)
            minOf(p.x - margin, size.width - margin - p.x, p.y - margin, size.height - margin - p.y)
        }
        var best = -PI / 2
        var bestKey = Double.MAX_VALUE
        var roomiest = best; var roomiestRoom = -Float.MAX_VALUE
        for (k in 0 until 24) {
            val d = -PI / 2 + (if (k % 2 == 0) 1 else -1) * ((k + 1) / 2) * (PI / 12)   // up, then 15 degrees either side, ...
            val r = room(d)
            if (r > roomiestRoom) { roomiestRoom = r; roomiest = d }
            if (r >= 0f) {
                val diff = ((d + PI / 2) % (2 * PI) + 2 * PI) % (2 * PI)
                val away = minOf(diff, 2 * PI - diff)
                if (away < bestKey) { bestKey = away; best = d }
            }
        }
        return if (bestKey < Double.MAX_VALUE) best else roomiest
    }

    fun node(i: Int): Offset = nodeAt(start, dir, i)

    /** The icon the finger points at, or -1 inside the middle. */
    fun highlighted(): Int {
        val dx = finger.x - start.x; val dy = finger.y - start.y
        if (hypot(dx, dy) < deadDp * density) return -1
        val a = atan2(dy, dx).toDouble()
        var best = -1; var bestDiff = Double.MAX_VALUE
        for (i in 0 until count) {
            val target = dir - spread / 2 + i * spread / (count - 1)
            var d = Math.abs(a - target) % (2 * PI)
            if (d > PI) d = 2 * PI - d
            if (d < bestDiff) { bestDiff = d; best = i }
        }
        return if (bestDiff < spread / (count - 1) * 0.75) best else -1
    }

    /** Finger lifted: runs the highlighted action. */
    fun finish(ctx: Context) {
        val p = post ?: return
        val i = highlighted()
        active = false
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
    // 0 -> 1 opens (a little springy), 1 -> 0 closes
    val open by animateFloatAsState(
        if (Radial.active) 1f else 0f,
        if (Radial.active) spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium) else tween(160),
        label = "radial",
    )
    val dim by animateFloatAsState(if (Radial.active) 1f else 0f, tween(180), label = "radialDim")
    Box(Modifier.fillMaxSize().onSizeChanged { Radial.size = it }) {
        val p = Radial.post
        if (p == null || (open < 0.01f && dim < 0.01f && !Radial.active)) return@Box
        val d = LocalDensity.current
        val ctx = LocalContext.current
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f * dim)))

        // the held image stays visible above the dimming, lifted a little
        val corner = Themes.current.radius.dp
        val cardW = with(d) { Radial.cardWidth.toDp() }
        Box(
            Modifier.offset { IntOffset(Radial.cardOrigin.x.toInt(), Radial.cardOrigin.y.toInt()) }
                .width(cardW).aspectRatio(p.ratio)
                .graphicsLayer { val s = 1f + 0.04f * open.coerceIn(0f, 1.2f); scaleX = s; scaleY = s; shadowElevation = 24f * open }
                .clip(RoundedCornerShape(corner)).background(PinGray),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(Library.picture(p, p.gridUrl)).build(),
                contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }

        val hot = if (Radial.active) Radial.highlighted() else -1
        val from = Radial.origin
        val node = Radial.nodeDp.dp
        val half = with(d) { (Radial.nodeDp / 2).dp.toPx() }
        // the middle (releasing here cancels)
        Box(
            Modifier.offset { IntOffset((from.x - half * 0.6f).toInt(), (from.y - half * 0.6f).toInt()) }
                .size(node * 0.6f).alpha(open.coerceIn(0f, 1f)).clip(CircleShape)
                .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape),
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
            val to = Radial.node(i)
            val on = i == hot
            val grow by animateFloatAsState(if (on) 1.3f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "node")
            // icons fly out of the finger point and fold back into it
            val x = from.x + (to.x - from.x) * open
            val y = from.y + (to.y - from.y) * open
            Box(
                Modifier.offset { IntOffset((x - half).toInt(), (y - half).toInt()) }
                    .size(node).scale(open.coerceAtLeast(0f) * grow).alpha(open.coerceIn(0f, 1f)).clip(CircleShape)
                    .background(if (on) PinRed else Color.White)
                    .border(2.dp, if (on) Color.White else Color.Transparent, CircleShape),
                Alignment.Center,
            ) {
                Icon(
                    icon, names[i], Modifier.size(24.dp),
                    tint = if (on) Color.White else if ((i == 1 && fav) || (i == 2 && boosted)) PinRed else Color.Black,
                )
            }
        }
    }
}
