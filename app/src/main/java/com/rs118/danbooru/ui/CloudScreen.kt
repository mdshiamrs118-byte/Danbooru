package com.rs118.danbooru.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rs118.danbooru.Cloud
import com.rs118.danbooru.Library
import kotlinx.coroutines.launch

private class Field(val key: String, val label: String, val secret: Boolean = false, val required: Boolean = true, val default: String = "", val hint: String = "")

private class CloudType(val type: String, val title: String, val signIn: Boolean, val fields: List<Field> = emptyList(), val note: String = "")

private val cloudTypes = listOf(
    CloudType("drive", "Google Drive", true, note = "A browser opens so you can sign in to Google."),
    CloudType("dropbox", "Dropbox", true, note = "A browser opens so you can sign in to Dropbox."),
    CloudType("onedrive", "OneDrive", true, note = "A browser opens so you can sign in to Microsoft."),
    CloudType("pcloud", "pCloud", true, note = "A browser opens so you can sign in to pCloud."),
    CloudType("box", "Box", true, note = "A browser opens so you can sign in to Box."),
    CloudType(
        "webdav", "WebDAV (Nextcloud, ownCloud, others)", false,
        listOf(
            Field("url", "Address", hint = "https://example.com/remote.php/dav/files/you"),
            Field("vendor", "Type", required = false, default = "other", hint = "nextcloud, owncloud or other"),
            Field("user", "User name", required = false),
            Field("pass", "Password", secret = true, required = false),
        ),
    ),
    CloudType(
        "sftp", "SFTP (your own server)", false,
        listOf(
            Field("host", "Server"), Field("port", "Port", required = false, default = "22"),
            Field("user", "User name"), Field("pass", "Password", secret = true, required = false),
        ),
    ),
    CloudType(
        "ftp", "FTP", false,
        listOf(
            Field("host", "Server"), Field("port", "Port", required = false, default = "21"),
            Field("user", "User name"), Field("pass", "Password", secret = true),
        ),
    ),
    CloudType(
        "s3", "S3 storage (AWS, Cloudflare R2, Wasabi, others)", false,
        listOf(
            Field("provider", "Service", default = "AWS", hint = "AWS, Cloudflare, Wasabi, Minio or Other"),
            Field("access_key_id", "Access key"), Field("secret_access_key", "Secret key", secret = true),
            Field("region", "Region", required = false), Field("endpoint", "Address", required = false, hint = "needed for everything but AWS"),
        ),
    ),
    CloudType("b2", "Backblaze B2", false, listOf(Field("account", "Key ID"), Field("key", "Application key", secret = true))),
    CloudType("mega", "MEGA", false, listOf(Field("user", "Email"), Field("pass", "Password", secret = true))),
)

/** Settings for uploading downloads to a cloud account. */
@Composable
fun CloudScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var remotes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var engineError by remember { mutableStateOf<String?>(null) }
    var showAddress by remember { mutableStateOf(false) }
    var addressText by remember { mutableStateOf(Cloud.engineUrl) }
    var engineVersion by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    fun reload() { scope.launch { remotes = Cloud.remotes() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true; engineError = null
            scope.launch {
                engineError = Cloud.installEngine(uri)
                busy = false
                if (engineError == null) reload()
            }
        }
    }
    LaunchedEffect(Cloud.installed) { engineVersion = Cloud.engineVersion() }
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text("Remove the engine?") },
        text = { Text("Uploading stops and about 30 MB is freed. Your accounts stay set up; download the engine again to use them.") },
        confirmButton = { TextButton({ Cloud.removeEngine(); confirmRemove = false }) { Text("Remove") } },
        dismissButton = { TextButton({ confirmRemove = false }) { Text("Cancel") } },
    )
    LaunchedEffect(Unit) { if (Cloud.available) remotes = Cloud.remotes() }

    Column(Modifier.fillMaxSize().background(AppBackground).statusBarsPadding()) {
        TitleBar("Cloud storage", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (!Cloud.available) {
                Card {
                    Text("Cloud engine not installed", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "Cloud storage is optional. It needs a helper program (rclone, about 30 MB) that isn't part of the app. " +
                            "Download it once to turn cloud storage on. You can remove it again at any time.",
                        Modifier.padding(top = 6.dp), color = Muted, fontSize = 14.sp,
                    )
                    val p = Cloud.engineProgress
                    if (busy) {
                        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (p > 0f) CircularProgressIndicator(progress = { p }, Modifier.size(22.dp), strokeWidth = 2.dp)
                            else CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text(if (p > 0f) "  Downloading ${(p * 100).toInt()}%" else "  Working…", Modifier.padding(start = 8.dp), fontSize = 14.sp)
                        }
                    } else {
                        TextButton({
                            busy = true; engineError = null
                            scope.launch {
                                engineError = Cloud.downloadEngine()
                                busy = false
                                if (engineError == null) reload()
                            }
                        }) { Text("Download the engine") }
                        TextButton({ picker.launch(arrayOf("*/*")) }) { Text("Install from a file") }
                        TextButton({ showAddress = !showAddress }) { Text("Download address") }
                    }
                    if (showAddress && !busy) {
                        OutlinedTextField(
                            addressText, { addressText = it; Cloud.engineUrl = it },
                            Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text("Folder with ${Cloud.engineName}") },
                            singleLine = true,
                        )
                    }
                    engineError?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                }
                return@Column
            }
            Card {
                Text("Cloud engine", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(engineVersion ?: "rclone installed", color = Muted, fontSize = 13.sp)
                TextButton({ confirmRemove = true }) { Text("Remove the engine") }
            }

            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Upload downloads to the cloud", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            "Each picture or video you save is also sent to your cloud account, in the background.",
                            color = Muted, fontSize = 13.sp,
                        )
                    }
                    Switch(Cloud.enabled, { on ->
                        if (on && Cloud.remote.isBlank()) Library.toast("Add an account and choose it first") else Cloud.changeEnabled(on)
                    })
                }
            }

            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Also keep a copy on this phone", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            if (Cloud.keepLocal) "Downloads are saved here and sent to the cloud."
                            else "Downloads go only to the cloud. If an upload fails, the image is saved here instead.",
                            color = Muted, fontSize = 13.sp,
                        )
                    }
                    Switch(Cloud.keepLocal, { Cloud.changeKeepLocal(it) })
                }
            }

            Title("Accounts")
            Card {
                if (remotes.isEmpty()) Text("No accounts yet.", color = Muted, fontSize = 14.sp)
                remotes.forEach { (name, type) ->
                    Row(Modifier.fillMaxWidth().clickable { Cloud.changeRemote(name) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(Cloud.remote == name, { Cloud.changeRemote(name) })
                        Column(Modifier.weight(1f)) {
                            Text(name, fontSize = 16.sp)
                            Text(cloudTypes.firstOrNull { it.type == type }?.title ?: type, color = Muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { deleting = name }) { Icon(Icons.Filled.Delete, "Remove account") }
                    }
                }
                TextButton(onClick = { adding = true }) { Text("Add an account") }
            }

            Title("Folders")
            Card {
                Text("Where files go inside the account. The top of the account is the root.", color = Muted, fontSize = 13.sp)
                var pics by remember(Cloud.pictures) { mutableStateOf(Cloud.pictures) }
                var movs by remember(Cloud.movies) { mutableStateOf(Cloud.movies) }
                OutlinedTextField(
                    pics, { pics = it; Cloud.changePictures(it) }, singleLine = true, label = { Text("Pictures folder") },
                    supportingText = { Text(if (Cloud.remote.isBlank()) "Choose an account first" else Cloud.target(false)) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                OutlinedTextField(
                    movs, { movs = it; Cloud.changeMovies(it) }, singleLine = true, label = { Text("Videos folder") },
                    supportingText = { Text(if (Cloud.remote.isBlank()) "Choose an account first" else Cloud.target(true)) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton(onClick = { Cloud.changePictures(Cloud.DEFAULT_PICTURES); Cloud.changeMovies(Cloud.DEFAULT_MOVIES) }) {
                    Text("Use ${Cloud.DEFAULT_PICTURES} and ${Cloud.DEFAULT_MOVIES}")
                }
                Text("Collections get their own folder inside these.", color = Muted, fontSize = 12.sp)
            }

            Title("Uploading")
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Only on Wi-Fi", Modifier.weight(1f), fontSize = 16.sp)
                    Switch(Cloud.wifiOnly, { Cloud.changeWifiOnly(it) })
                }
                Text(
                    if (Cloud.pending == 0) "Nothing waiting." else "${Cloud.pending} waiting to upload",
                    Modifier.padding(top = 8.dp), fontSize = 15.sp,
                )
                if (Cloud.lastOk.isNotBlank()) Text("Last sent: ${Cloud.lastOk}", color = Muted, fontSize = 12.sp)
                if (Cloud.lastError.isNotBlank()) Text("Last problem: ${Cloud.lastError}", color = PinRed, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { Cloud.kick(); Library.toast("Uploading") }, enabled = Cloud.ready && Cloud.pending > 0) { Text("Upload now") }
                    TextButton(onClick = { Cloud.clearQueue() }, enabled = Cloud.pending > 0) { Text("Clear waiting") }
                }
                TextButton(
                    onClick = {
                        testing = true
                        scope.launch {
                            val a = Cloud.test(false)
                            val b = Cloud.test(true)
                            testResult = if (a == null && b == null) "Both folders work." else listOfNotNull(a, b).distinct().joinToString("\n")
                            testing = false
                        }
                    },
                    enabled = Cloud.remote.isNotBlank() && !testing,
                ) { Text(if (testing) "Testing…" else "Test the folders") }
            }
        }
    }

    testResult?.let {
        AlertDialog(onDismissRequest = { testResult = null }, text = { Text(it) }, confirmButton = { TextButton(onClick = { testResult = null }) { Text("OK") } })
    }
    deleting?.let { name ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Remove \"$name\"?") },
            text = { Text("Only the link to the account is removed. Files already in the cloud stay there.") },
            confirmButton = { TextButton(onClick = { scope.launch { Cloud.deleteRemote(name); reload() }; deleting = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    if (adding) AddAccountDialog(taken = remotes.keys, onClose = { adding = false }, onDone = { name ->
        adding = false
        reload()
        if (Cloud.remote.isBlank()) Cloud.changeRemote(name)
    })
}

@Composable
private fun Title(text: String) {
    Text(text, Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Muted)
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PinGray).padding(16.dp)) { content() }
}

@Composable
private fun AddAccountDialog(taken: Set<String>, onClose: () -> Unit, onDone: (String) -> Unit) {
    var type by remember { mutableStateOf<CloudType?>(null) }
    val t = type
    if (t == null) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Add an account") },
            text = {
                LazyColumn {
                    items(cloudTypes, key = { it.type }) { c ->
                        Text(c.title, Modifier.fillMaxWidth().clickable { type = c }.padding(vertical = 12.dp), fontSize = 16.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        )
        return
    }
    val scope = rememberCoroutineScope()
    var name by remember(t) { mutableStateOf(t.type) }
    val values = remember(t) { mutableStateOf(t.fields.associate { it.key to it.default }) }
    var busy by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val nameOk = name.matches(Regex("[A-Za-z0-9_-]+")) && name !in taken
    val missing = t.fields.any { it.required && values.value[it.key].isNullOrBlank() }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(t.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(end = 12.dp), strokeWidth = 2.dp)
                        Text(if (waiting) "Waiting for you to sign in in the browser. Come back here when it says it's done." else "Connecting…")
                    }
                } else {
                    if (t.note.isNotBlank()) Text(t.note, color = Muted, fontSize = 13.sp)
                    OutlinedTextField(
                        name, { name = it }, singleLine = true, label = { Text("Name for this account") }, isError = !nameOk,
                        supportingText = { if (!nameOk) Text("Letters, digits, - and _ only, and not used already") },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    t.fields.forEach { f ->
                        OutlinedTextField(
                            values.value[f.key].orEmpty(), { v -> values.value = values.value + (f.key to v) }, singleLine = true,
                            label = { Text(if (f.required) f.label else f.label + " (optional)") },
                            placeholder = { if (f.hint.isNotBlank()) Text(f.hint) },
                            visualTransformation = if (f.secret) PasswordVisualTransformation() else VisualTransformation.None,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    error?.let { Text(it, Modifier.padding(top = 8.dp), color = PinRed, fontSize = 13.sp) }
                }
            }
        },
        confirmButton = {
            if (!busy) TextButton(
                enabled = nameOk && !missing,
                onClick = {
                    busy = true; error = null; waiting = false
                    val opts = t.fields.mapNotNull { f -> values.value[f.key]?.takeIf { it.isNotBlank() }?.let { f.key to it } }
                    scope.launch {
                        val err = Cloud.createRemote(name, t.type, opts) { waiting = true }
                        busy = false
                        if (err == null) onDone(name) else error = err
                    }
                },
            ) { Text(if (t.signIn) "Sign in" else "Add") }
        },
        dismissButton = {
            TextButton(onClick = { if (busy) Cloud.cancelSignIn() else type = null }) {
                Text(if (busy) "Cancel" else "Back")
            }
        },
    )
}
