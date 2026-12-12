package com.rs118.danbooru.ui

import com.rs118.danbooru.Interests
import com.rs118.danbooru.mediaCount
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Actions
import com.rs118.danbooru.Favorites
import com.rs118.danbooru.Library
import com.rs118.danbooru.Collections
import androidx.compose.material.icons.outlined.Folder
import com.rs118.danbooru.Selection

/** Bottom bar with the batch actions. Running one keeps the selection. */
@Composable
fun SelectionBar(onSlideshow: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val seeMore = Selection.allSeeMore()
    Column(
        modifier.navigationBarsPadding().padding(10.dp).fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp)).background(PinGray)
            .clickable(enabled = true, onClick = {})          // taps on the bar do not reach the grid behind
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { Selection.clear() }) { Icon(Icons.Filled.Close, "Deselect all") }
            Text("${Selection.posts.size} selected", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Action(Icons.Outlined.FavoriteBorder, "Favorite", enabled = !Favorites.addingMany) {
                Favorites.addAll(Selection.posts.toList())
            }
            Action(Icons.Outlined.Download, "Download") { Library.saveAll(Selection.posts.toList()) }
            Action(Icons.Outlined.PlayCircle, "Slideshow") {
                Library.popup("Slideshow with ${mediaCount(Selection.posts)}")
                onSlideshow()
            }
            Action(
                if (seeMore) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "See more",
                tint = if (seeMore) PinRed else TextColor,
            ) {
                val on = Selection.toggleSeeMore()
                val n = mediaCount(Selection.posts.filter { !on || Interests.boostedTags(it.id) != null })
                Library.popup(if (on) "$n added to See More" else "$n removed from See More")
            }
            Action(Icons.Outlined.Folder, "Collect") { Collections.pickFor = Selection.posts.toList() }
            Action(Icons.Outlined.Share, "Share") {
                Library.popup("Sharing ${mediaCount(Selection.posts)}")
                Actions.shareAll(ctx, Selection.posts.toList())
            }
        }
    }
}

@Composable
private fun Action(
    icon: ImageVector, label: String, enabled: Boolean = true, tint: Color = TextColor, onClick: () -> Unit,
) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = tint)
        Text(label, Modifier.padding(top = 4.dp), fontSize = 12.sp, color = tint)
    }
}
