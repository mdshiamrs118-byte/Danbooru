package com.rs118.danbooru.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Blocklist
import com.rs118.danbooru.tagList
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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Folder
import com.rs118.danbooru.Collections
import com.rs118.danbooru.Following
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.ImageSearch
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

/** Everything the hold menu can do. [key] is what is stored in the settings. */
enum class RadialAction(val key: String, val label: String) {
    Slideshow("slideshow", "Slideshow"),
    Favorite("favorite", "Add or remove favorite"),
    SeeMore("seemore", "See more like this"),
    Share("share", "Share"),
    Download("download", "Download"),
    CopyLink("copylink", "Copy link"),
    Browser("browser", "Open in browser"),
    SearchArtist("searchartist", "Search the artist"),
    AddArtist("addartist", "Add artist to recommendations"),
    BlockArtist("blockartist", "Block the artist"),
    AddCharacter("addcharacter", "Add character to recommendations"),
    BlockCharacter("blockcharacter", "Block the character"),
    Collect("collect", "Add to collection"),
    FollowArtist("followartist", "Follow or unfollow the artist"),
    Similar("similar", "Find similar images");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
        /** The actions chosen in Settings, in order (3 to 9; falls back to the default seven). */
        fun chosen(): List<RadialAction> {
            val l = AppSettings.radialActions.split(',').mapNotNull { of(it.trim()) }.distinct().take(9)
            return if (l.size >= 3) l else listOf(Slideshow, Favorite, SeeMore, Share, Download, CopyLink, Browser)
        }
    }
}

@Composable
private fun RadialAction.icon(fav: Boolean, boosted: Boolean): ImageVector = when (this) {
    RadialAction.Slideshow -> Icons.Outlined.PlayCircle
    RadialAction.Favorite -> if (fav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder
    RadialAction.SeeMore -> if (boosted) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp
    RadialAction.Share -> Icons.Outlined.Share
    RadialAction.Download -> Icons.Outlined.Download
    RadialAction.CopyLink -> Icons.Outlined.Link
    RadialAction.Browser -> Icons.Outlined.OpenInBrowser
    RadialAction.SearchArtist -> Icons.Outlined.Search
    RadialAction.AddArtist -> Icons.Outlined.Brush
    RadialAction.BlockArtist -> Icons.Outlined.Block
    RadialAction.AddCharacter -> Icons.Outlined.Person
    RadialAction.BlockCharacter -> Icons.Outlined.PersonOff
    RadialAction.Collect -> Icons.Outlined.Folder
    RadialAction.FollowArtist -> Icons.Outlined.PersonAdd
    RadialAction.Similar -> Icons.Outlined.ImageSearch
}

/**
 * The fan menu that opens when an image is held: the chosen icons in a half circle (like an umbrella) around the finger.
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
    /** The icons of this menu (fixed while it is open). */
    var actions by mutableStateOf(RadialAction.chosen())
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
    /** Set by the main screen: opens a search. */
    var onSearch: (String) -> Unit = {}
    var onSimilar: (Post) -> Unit = {}

    /** True once the second menu (collection, phone, cloud) is open. */
    var subOpen by mutableStateOf(false)
        private set
    const val subHoldMs = 2500L
    const val subCount = 3
    val subIcons: List<ImageVector> get() = listOf(Icons.Outlined.Folder, Icons.Outlined.Download, Icons.Outlined.Cloud)
    val subNames = listOf("Add to a collection", "Download to the phone", "Download to the cloud")

    /** True while the finger is on the main Download icon. */
    fun onDownloadIcon(): Boolean = active && !subOpen && highlighted().let { it >= 0 && actions[it] == RadialAction.Download }

    fun openSub() { if (onDownloadIcon()) subOpen = true }

    private val downloadIndex: Int get() = actions.indexOf(RadialAction.Download)

    /** Where the three extra icons sit: fanned out beyond the Download icon, away from the middle. */
    fun subNode(i: Int): Offset {
        val di = downloadIndex.coerceAtLeast(0)
        val c = nodeAt(start, dir, di)
        val out = atan2(c.y - start.y, c.x - start.x).toDouble()
        val a = out + (i - 1) * 0.95
        val r = 78f * density
        var x = c.x + (r * cos(a)).toFloat()
        var y = c.y + (r * sin(a)).toFloat()
        val m = (nodeDp / 2 + 8) * density
        if (size.width > 0) { x = x.coerceIn(m, size.width - m); y = y.coerceIn(m, size.height - m) }
        return Offset(x, y)
    }

    /** The extra icon under the finger, or -1. */
    fun subHighlighted(): Int {
        if (!subOpen) return -1
        var best = -1; var bestD = Float.MAX_VALUE
        for (i in 0 until subCount) {
            val n = subNode(i)
            val d = hypot(finger.x - n.x, finger.y - n.y)
            if (d < bestD) { bestD = d; best = i }
        }
        return if (bestD < nodeDp * 0.75f * density) best else -1
    }

    val count: Int get() = actions.size
    val ringDp: Float get() = if (count <= 7) 112f else 112f + (count - 7) * 14f
    const val nodeDp = 50f
    const val deadDp = 30f
    private const val spread = PI          // the fan covers half a circle

    fun begin(p: Post, at: Offset, origin: Offset, width: Int) {
        actions = RadialAction.chosen()
        post = p; start = at; finger = at; cardOrigin = origin; cardWidth = width
        dir = bestDirection(at)
        subOpen = false
        active = true
    }
    fun move(at: Offset) { finger = at }
    fun cancel() { active = false; subOpen = false }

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
        val s = subHighlighted()
        val i = if (s >= 0) -1 else highlighted()
        active = false
        subOpen = false
        when (s) {
            0 -> { Collections.pickFor = listOf(p); return }
            1 -> { Library.save(p, "phone"); return }
            2 -> { Library.save(p, "cloud"); return }
        }
        if (i < 0) return
        when (actions[i]) {
            RadialAction.Slideshow -> onSlideshow(p)
            RadialAction.Favorite -> Favorites.toggle(p)
            RadialAction.SeeMore ->
                if (Interests.boostedTags(p.id) != null) Interests.undoSeeMore(p.id)
                else if (Interests.seeMore(p).isEmpty()) Library.toast("Nothing to learn from this post")
            RadialAction.Share -> Actions.share(ctx, p)
            RadialAction.Download -> Library.save(p)
            RadialAction.CopyLink -> Actions.copyLink(ctx, p)
            RadialAction.Browser -> Actions.openInBrowser(ctx, p)
            RadialAction.SearchArtist -> firstTag(p.artist, "artist")?.let { onSearch(it) }
            RadialAction.AddArtist -> firstTag(p.artist, "artist")?.let {
                Interests.add(it, 1); Library.toast("${it.replace('_', ' ')} added to recommendations")
            }
            RadialAction.BlockArtist -> firstTag(p.artist, "artist")?.let {
                Blocklist.add(it); Library.toast("${it.replace('_', ' ')} blocked")
            }
            RadialAction.AddCharacter -> firstTag(p.character, "character")?.let {
                Interests.add(it, 4); Library.toast("${it.replace('_', ' ')} added to recommendations")
            }
            RadialAction.Collect -> Collections.pickFor = listOf(p)
            RadialAction.Similar -> onSimilar(p)
            RadialAction.FollowArtist -> firstTag(p.artist, "artist")?.let {
                Library.toast(if (Following.toggle(it)) "Following ${it.replace('_', ' ')}" else "Unfollowed ${it.replace('_', ' ')}")
            }
            RadialAction.BlockCharacter -> firstTag(p.character, "character")?.let {
                Blocklist.add(it); Library.toast("${it.replace('_', ' ')} blocked")
            }
        }
    }

    private fun firstTag(tags: String, what: String): String? =
        tags.tagList().firstOrNull() ?: run { Library.toast("This post has no $what tag"); null }
}

/** A list to choose which icons the hold menu has and in what order. */
@Composable
fun RadialSettingsDialog(onClose: () -> Unit) {
    var order by remember { mutableStateOf(RadialAction.chosen()) }
    val rest = RadialAction.entries.filter { it !in order }
    fun save(l: List<RadialAction>) { order = l; AppSettings.changeRadialActions(l.map { it.key }) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Hold menu icons") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("3 to 9 icons. Use the arrows to change the order.", fontSize = 13.sp, color = Muted)
                order.forEachIndexed { i, a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(a.icon(false, false), null, Modifier.size(22.dp))
                        Text(a.label, Modifier.weight(1f).padding(start = 12.dp), fontSize = 15.sp)
                        IconButton(
                            onClick = { save(order.toMutableList().also { it.add(i - 1, it.removeAt(i)) }) },
                            enabled = i > 0,
                        ) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                        IconButton(
                            onClick = { save(order.toMutableList().also { it.add(i + 1, it.removeAt(i)) }) },
                            enabled = i < order.lastIndex,
                        ) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                        IconButton(onClick = { save(order - a) }, enabled = order.size > 3) { Icon(Icons.Filled.Close, "Remove") }
                    }
                }
                if (rest.isNotEmpty()) {
                    Text("Add", Modifier.padding(top = 12.dp, bottom = 4.dp), fontSize = 13.sp, color = Muted)
                    rest.forEach { a ->
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = order.size < 9) { save(order + a) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(a.icon(false, false), null, Modifier.size(22.dp))
                            Text(a.label, Modifier.weight(1f).padding(start = 12.dp), fontSize = 15.sp)
                            Icon(Icons.Filled.Add, "Add")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = { save(listOf(RadialAction.Slideshow, RadialAction.Favorite, RadialAction.SeeMore, RadialAction.Share, RadialAction.Download, RadialAction.CopyLink, RadialAction.Browser)) }) { Text("Reset") }
        },
    )
}

@Composable
fun RadialMenuOverlay(onSlideshow: (Post) -> Unit, onSearch: (String) -> Unit, onSimilar: (Post) -> Unit) {
    Radial.onSlideshow = onSlideshow
    Radial.onSearch = onSearch
    Radial.onSimilar = onSimilar
    Radial.density = LocalDensity.current.density
    // 0 -> 1 opens (a little springy), 1 -> 0 closes
    val open by animateFloatAsState(
        if (Radial.active) 1f else 0f,
        if (Radial.active) spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium) else tween(160),
        label = "radial",
    )
    // holding on the Download icon for a while opens the second menu
    val onDl = Radial.onDownloadIcon()
    androidx.compose.runtime.LaunchedEffect(onDl) {
        if (onDl) { kotlinx.coroutines.delay(Radial.subHoldMs); Radial.openSub() }
    }
    val subOpenAnim by animateFloatAsState(
        if (Radial.subOpen && Radial.active) 1f else 0f,
        if (Radial.subOpen) spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium) else tween(120),
        label = "radialSub",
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

        val subHot = if (Radial.active) Radial.subHighlighted() else -1
        val hot = if (Radial.active && subHot < 0) Radial.highlighted() else -1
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
        val acts = Radial.actions
        val icons = acts.map { it.icon(fav, boosted) }
        val names = acts.map { it.label }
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
                    tint = if (on) Color.White else if ((acts[i] == RadialAction.Favorite && fav) || (acts[i] == RadialAction.SeeMore && boosted)) PinRed else Color.Black,
                )
            }
        }
        // the second menu, fanned out from the Download icon
        if (subOpenAnim > 0.01f) {
            val di = Radial.actions.indexOf(RadialAction.Download).coerceAtLeast(0)
            val dn = Radial.node(di)
            for (k in 0 until Radial.subCount) {
                val to = Radial.subNode(k)
                val on = k == subHot
                val grow by animateFloatAsState(if (on) 1.3f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "subnode")
                val x = dn.x + (to.x - dn.x) * subOpenAnim
                val y = dn.y + (to.y - dn.y) * subOpenAnim
                Box(
                    Modifier.offset { IntOffset((x - half).toInt(), (y - half).toInt()) }
                        .size(node).scale(subOpenAnim.coerceAtLeast(0f) * grow).alpha(subOpenAnim.coerceIn(0f, 1f)).clip(CircleShape)
                        .background(if (on) PinRed else Color.White)
                        .border(2.dp, if (on) Color.White else Color.Transparent, CircleShape),
                    Alignment.Center,
                ) {
                    Icon(Radial.subIcons[k], Radial.subNames[k], Modifier.size(24.dp), tint = if (on) Color.White else Color.Black)
                }
                if (on) Text(
                    Radial.subNames[k], color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.offset { IntOffset((x - half * 2).toInt(), (y + half * 1.1f).toInt()) }.width(node * 2),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
