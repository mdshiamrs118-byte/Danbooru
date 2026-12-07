package com.example.danbooru

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.danbooru.ui.BottomNav
import com.example.danbooru.ui.DetailScreen
import com.example.danbooru.ui.HomeScreen
import com.example.danbooru.ui.PinTheme
import com.example.danbooru.ui.SearchScreen
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val light = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = light, navigationBarStyle = light)
        setContent { PinTheme { App() } }
    }
}

@Composable
fun App() {
    val vm: FeedViewModel = viewModel()
    var tab by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Post?>(null) }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        when (tab) {
            0 -> HomeScreen(vm, onOpen = { open = it })
            1 -> SearchScreen(onSearch = { vm.setTags(it); tab = 0 })
            else -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Saved - coming soon") }
        }
        BottomNav(tab, onSelect = { tab = it }, modifier = Modifier.align(Alignment.BottomCenter))

        open?.let { post ->
            BackHandler { open = null }
            DetailScreen(post, onBack = { open = null }, onTag = { vm.setTags(it); open = null; tab = 0 })
        }
    }
}
