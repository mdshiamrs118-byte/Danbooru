package com.example.danbooru.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.danbooru.Post
import com.example.danbooru.detailUrl
import com.example.danbooru.ratio
import com.example.danbooru.title

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(post: Post, onBack: () -> Unit, onTag: (String) -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) {
            AsyncImage(
                model = post.detailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(post.ratio).clip(RoundedCornerShape(28.dp)).background(PinGray),
            )
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(28.dp))
                Text("${post.score}", Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold)
            }
            Text(post.title, Modifier.padding(horizontal = 16.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            val sub = listOf(post.character, post.copyright).filter { it.isNotBlank() }
                .joinToString(" · ") { it.split(' ').take(3).joinToString(", ").replace('_', ' ') }
            if (sub.isNotBlank()) Text(sub, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = Color.Gray)
            FlowRow(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                post.general.split(' ').filter { it.isNotBlank() }.take(40).forEach { tag ->
                    Text(
                        tag.replace('_', ' '),
                        fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PinGray)
                            .clickable { onTag(tag) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(40.dp))
        }
        Box(
            Modifier.statusBarsPadding().padding(12.dp).size(44.dp).clip(RoundedCornerShape(14.dp))
                .background(Color(0xE6F2F2F2)).clickable(onClick = onBack),
            Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
    }
}
