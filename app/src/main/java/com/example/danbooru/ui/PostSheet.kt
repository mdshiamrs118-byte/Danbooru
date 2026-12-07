package com.example.danbooru.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.danbooru.Actions
import com.example.danbooru.Post
import com.example.danbooru.gridUrl
import com.example.danbooru.ratio
import com.example.danbooru.title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostSheet(post: Post, canHide: Boolean, onHide: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Box(Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = post.gridUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.Center).height(200.dp).widthIn(max = 260.dp)
                        .aspectRatio(post.ratio, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(16.dp)).background(PinGray),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart)) {
                    Icon(Icons.Filled.Close, "Close")
                }
            }
            Text(
                "${post.title} · #${post.id}",
                Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp),
                fontSize = 14.sp,
            )
            if (canHide) {
                Row(
                    Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp)
                        .clip(RoundedCornerShape(20.dp)).background(PinGray)
                        .clickable { onHide(); onDismiss() }
                        .padding(horizontal = 36.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(22.dp))
                    Text("See less", Modifier.padding(start = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            } else Spacer(Modifier.height(10.dp))
            SheetRow(Icons.Outlined.Share, "Share") { Actions.share(ctx, post); onDismiss() }
            SheetRow(Icons.Outlined.Download, "Download image") { Actions.download(ctx, post); onDismiss() }
            SheetRow(Icons.Outlined.Link, "Copy link") { Actions.copyLink(ctx, post); onDismiss() }
            SheetRow(Icons.Outlined.OpenInBrowser, "Open in browser") { Actions.openInBrowser(ctx, post); onDismiss() }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp))
        Text(label, Modifier.padding(start = 20.dp), fontSize = 18.sp)
    }
}
