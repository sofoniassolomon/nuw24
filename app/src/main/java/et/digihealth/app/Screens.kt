package et.digihealth.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            CircularProgressIndicator()
        }
    }
}

/** Shown when the server cannot be reached. Over a page it offers a retry; at start-up it also offers to change the address. */
@Composable
fun OfflinePanel(onRetry: () -> Unit, onChangeServer: (() -> Unit)?) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(OfflineIcon, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.offline_text), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            if (onChangeServer != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onChangeServer) { Text(stringResource(R.string.server_settings)) }
            }
        }
    }
}

@Composable
fun OfflineScreen(vm: SessionViewModel) {
    var showServer by remember { mutableStateOf(false) }
    OfflinePanel(onRetry = { vm.retry() }, onChangeServer = { showServer = true })
    if (showServer) ServerDialog(vm, onDismiss = { showServer = false })
}

/** The website's own sign-in pages (password, two-factor, new password, consent) inside the app. The app moves on by itself once the server says who is signed in. */
@Composable
fun LoginScreen(vm: SessionViewModel, startPath: String) {
    val ctx = LocalContext.current
    val controller = remember(vm.server) { WebController(vm.server) }
    var showServer by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    val events = remember {
        WebEvents(
            onProgress = { progress = it },
            onError = { offline = it },
            onFinished = { vm.check() },
        )
    }
    BackHandler(enabled = true) {
        if (controller.canGoBack()) controller.goBack() else ctx.findActivity()?.finish()
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            vm.notice?.let { NoticeBanner(it) { vm.notice = null } }
            Box(Modifier.weight(1f)) {
                NativeWebView(controller, startPath, events, Modifier.fillMaxSize())
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.TopCenter),
                    )
                }
                if (offline) OfflinePanel(onRetry = { offline = false; controller.reload() }, onChangeServer = { showServer = true })
            }
        }
        IconButton(onClick = { showServer = true }, modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(4.dp)) {
            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.server_settings), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        }
    }
    if (showServer) ServerDialog(vm, onDismiss = { showServer = false })
}

@Composable
private fun NoticeBanner(text: String, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f).padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel)) }
        }
    }
}

/** Lets a person (or an installer) point the app at a different server. Only https addresses are accepted, plus the emulator's own host. */
@Composable
fun ServerDialog(vm: SessionViewModel, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(vm.server) }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_settings)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.server_label)) },
                    placeholder = { Text(stringResource(R.string.server_hint)) },
                    singleLine = true,
                    isError = invalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (invalid) {
                    Text(stringResource(R.string.server_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val normalized = Prefs.normalizeServer(text)
                if (normalized == null) {
                    invalid = true
                } else {
                    onDismiss()
                    vm.changeServer(normalized)
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onDismiss()
                    vm.changeServer(null)
                }) { Text(stringResource(R.string.use_default)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
