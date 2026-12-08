package com.example.danbooru.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.danbooru.Library
import kotlinx.coroutines.delay

/** Dark banner that drops in from the top and leaves by itself (or when tapped). */
@Composable
fun NoticePopup(modifier: Modifier = Modifier) {
    val notice = Library.notice
    var text by remember { mutableStateOf("") }          // kept while the banner slides away
    if (notice != null) text = notice.text

    LaunchedEffect(notice?.id) {
        if (notice != null) {
            delay(2500)
            Library.dismissPopup()
        }
    }

    AnimatedVisibility(
        visible = notice != null,
        modifier = modifier.statusBarsPadding(),
        enter = slideInVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy)) { -it * 2 } + fadeIn(),
        exit = slideOutVertically(tween(250)) { -it * 2 } + fadeOut(tween(250)),
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 10.dp).fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(14.dp))
                .background(Color(0xFF4A4A44))
                .clickable { Library.dismissPopup() }
                .padding(horizontal = 20.dp, vertical = 18.dp),
            color = Color.White,
            fontSize = 16.sp,
        )
    }
}
