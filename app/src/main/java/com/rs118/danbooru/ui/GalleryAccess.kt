package com.rs118.danbooru.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Library
import com.rs118.danbooru.imageCount

private val readPermissions: Array<String>
    get() = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    } else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

/**
 * Shown when saved files can't be read from the gallery. Android only lets an app read its own files
 * without asking, and after a reinstall the earlier ones no longer count as its own.
 */
@Composable
fun GalleryAccessCard() {
    val ctx = LocalContext.current
    fun allowed() = readPermissions.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    var granted by remember { mutableStateOf(allowed()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = allowed()
        Library.refresh()      // with partial access some files may be readable now
        if (!granted) Library.toast("To show all of them, allow photos and videos for Danbooru in Android settings")
    }
    val missing = Library.usage.missing
    if (granted || missing == 0) return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(16.dp))
            .background(PinGray).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)
    ) {
        Text(
            "${imageCount(missing)} can't be read from your gallery. Allow access to show them from your phone.",
            fontSize = 14.sp,
        )
        TextButton(onClick = { ask.launch(readPermissions) }) { Text("Allow access") }
    }
}
