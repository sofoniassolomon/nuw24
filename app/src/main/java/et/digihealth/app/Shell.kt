@file:OptIn(ExperimentalMaterial3Api::class)

package et.digihealth.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Everything a layout needs, so the three layouts share one set of behaviours. */
class ShellState(
    val profile: AppProfile,
    val currentPath: String,
    val pageTitle: String,
    val unread: Int,
    val open: (MenuItem) -> Unit,
    val refresh: () -> Unit,
    val scan: () -> Unit,
    val bell: () -> Unit,
    val signOut: () -> Unit,
    val showSos: () -> Unit,
) {
    /** The menu entry whose page is showing: the most specific match wins. */
    val selected: MenuItem?
        get() = profile.menu.filter { pathUnder(currentPath, it.url) }.maxByOrNull { it.url.length }

    val title: String
        get() = selected?.label ?: cleanTitle(pageTitle).ifBlank { profile.systemName }
}

@Composable
fun ShellScreen(vm: SessionViewModel, profile: AppProfile) {
    val ctx = LocalContext.current
    val controller = remember(vm.server) { WebController(vm.server) }
    val startPath = remember { vm.pendingUrl ?: profile.home }
    var currentPath by remember { mutableStateOf(startPath) }
    var pageTitle by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var offline by remember { mutableStateOf(false) }
    var showSos by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Ask once for permission to show alerts (Android 13 and newer).
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // While the app is open: refresh the badge every 30 seconds. A server answer of "signed out" brings the sign-in screen back.
    LaunchedEffect(profile.key) {
        while (true) {
            vm.pollAlerts(profile)
            delay(30_000)
        }
    }

    // A tapped notification opens its page.
    val pending = vm.pendingUrl
    LaunchedEffect(pending) {
        if (pending != null && controller.webView != null) {
            controller.load(pending)
            vm.pendingUrl = null
        } else if (pending != null) {
            vm.pendingUrl = null
        }
    }

    // A new alert while the app is open appears as a banner with an Open button.
    val alert = vm.newAlert
    LaunchedEffect(alert) {
        if (alert != null) {
            val result = snackbar.showSnackbar(alert.message, actionLabel = ctx.getString(R.string.open), duration = SnackbarDuration.Long)
            vm.newAlert = null
            if (result == SnackbarResult.ActionPerformed) controller.load(alert.url)
        }
    }

    val events = remember {
        WebEvents(
            onUrl = { currentPath = pathOf(it) },
            onTitle = { pageTitle = it },
            onProgress = { progress = it },
            onError = { offline = it },
        )
    }

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_EAN_13, Barcode.FORMAT_DATA_MATRIX)
            .build()
        try {
            GmsBarcodeScanning.getClient(ctx, options).startScan()
                .addOnSuccessListener { barcode ->
                    val value = barcode.rawValue
                    if (value != null) {
                        controller.eval(scanScript(value)) { result ->
                            if (result == "\"no\"") scope.launch { snackbar.showSnackbar(ctx.getString(R.string.scan_no_field)) }
                        }
                    }
                }
                .addOnFailureListener { scope.launch { snackbar.showSnackbar(ctx.getString(R.string.scan_failed)) } }
        } catch (e: Exception) {
            Toast.makeText(ctx, R.string.scan_failed, Toast.LENGTH_SHORT).show()
        }
    }

    val state = ShellState(
        profile = profile,
        currentPath = currentPath,
        pageTitle = pageTitle,
        unread = vm.unread,
        open = { controller.load(it.url) },
        refresh = { offline = false; controller.reload() },
        scan = { scan() },
        bell = { profile.notificationsItem?.let { controller.load(it.url) } },
        signOut = {
            controller.wipe()
            vm.signOut(profile)
        },
        showSos = { showSos = true },
    )

    // Back goes through the page history, then to the home page, and only then leaves the app.
    val atHome = pathUnder(currentPath, profile.home) && currentPath.trimEnd('/') == profile.home.trimEnd('/')
    BackHandler(enabled = true) {
        when {
            controller.canGoBack() -> controller.goBack()
            !atHome -> controller.load(profile.home)
            else -> ctx.findActivity()?.finish()
        }
    }

    val web: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            NativeWebView(controller, startPath, events, Modifier.fillMaxSize())
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.TopCenter),
                )
            }
            if (offline) OfflinePanel(onRetry = { offline = false; controller.reload() }, onChangeServer = null)
        }
    }

    when (profile.layout) {
        Layouts.BOTTOM -> BottomLayout(state, snackbar, web)
        Layouts.FULLSCREEN -> FullLayout(state, snackbar, web)
        else -> SidebarLayout(state, snackbar, web)
    }

    if (showSos && profile.sos.isNotEmpty()) {
        SosSheet(
            profile = profile,
            onDismiss = { showSos = false },
            onRequest = {
                showSos = false
                controller.pendingAddress = null
                controller.load(profile.sos)
            },
            onWithLocation = { address ->
                showSos = false
                controller.pendingAddress = address
                controller.load(profile.sos)
            },
        )
    }
}

// ------------------------------------------------------------------------------------------------ top bar and pieces

@Composable
private fun ShellTopBar(s: ShellState, onMenu: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    TopAppBar(
        title = { Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onMenu != null) IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = stringResource(R.string.menu)) }
        },
        actions = {
            if (s.profile.canScan) {
                IconButton(onClick = s.scan) { Icon(iconFor("qr_code_scanner"), contentDescription = stringResource(R.string.scan)) }
            }
            if (s.profile.notificationsItem != null) {
                IconButton(onClick = s.bell) {
                    BadgedBox(badge = { if (s.unread > 0) Badge { Text(if (s.unread > 99) "99+" else s.unread.toString()) } }) {
                        Icon(iconFor("notifications"), contentDescription = stringResource(R.string.alerts))
                    }
                }
            }
            IconButton(onClick = s.refresh) { Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh)) }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = cs.primary,
            titleContentColor = cs.onPrimary,
            navigationIconContentColor = cs.onPrimary,
            actionIconContentColor = cs.onPrimary,
        ),
    )
}

private fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return parts.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
}

@Composable
private fun Avatar(name: String, color: Color) {
    Box(Modifier.size(56.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(initials(name), color = onColor(color), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun DrawerHeader(s: ShellState) {
    val p = s.profile.palette
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(p.dark, p.ink)))
            .statusBarsPadding()
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Avatar(s.profile.name, p.primary)
            Text(s.profile.name, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.18f)) {
                Text(
                    s.profile.systemName,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ layout 1: sidebar

@Composable
private fun SidebarLayout(s: ShellState, snackbar: SnackbarHostState, content: @Composable (Modifier) -> Unit) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                DrawerHeader(s)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    s.profile.menu.forEach { item ->
                        NavigationDrawerItem(
                            label = { Text(item.label) },
                            icon = { Icon(iconFor(item.icon), contentDescription = null) },
                            selected = item.id == s.selected?.id,
                            badge = { if (item.id == "notifications" && s.unread > 0) Text(s.unread.toString()) },
                            onClick = {
                                scope.launch { drawer.close() }
                                s.open(item)
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        )
                    }
                }
                HorizontalDivider()
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.sign_out)) },
                    icon = { Icon(SignOutIcon, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawer.close() }
                        s.signOut()
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).navigationBarsPadding(),
                )
            }
        },
    ) {
        Scaffold(
            topBar = { ShellTopBar(s, onMenu = { scope.launch { drawer.open() } }) },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding -> content(Modifier.padding(padding).fillMaxSize()) }
    }
}

// ------------------------------------------------------------------------------------------------ layout 2: floating bottom bar

@Composable
private fun BottomLayout(s: ShellState, snackbar: SnackbarHostState, content: @Composable (Modifier) -> Unit) {
    var more by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { ShellTopBar(s, onMenu = null) },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { BottomPill(s, onMore = { more = true }) },
        floatingActionButton = {
            if (s.profile.sos.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = s.showSos,
                    icon = { Icon(iconFor("emergency"), contentDescription = null) },
                    text = { Text(stringResource(R.string.sos), fontWeight = FontWeight.Bold) },
                    containerColor = SosRed,
                    contentColor = Color.White,
                )
            }
        },
    ) { padding -> content(Modifier.padding(padding).fillMaxSize()) }
    if (more) MenuSheet(s, s.profile.moreItems, onDismiss = { more = false })
}

@Composable
private fun BottomPill(s: ShellState, onMore: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(36.dp),
        color = s.profile.palette.ink,
        shadowElevation = 10.dp,
        modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(6.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            s.profile.bottomItems.forEach { item ->
                PillItem(
                    label = item.label,
                    icon = iconFor(item.icon),
                    selected = item.id == s.selected?.id,
                    primary = primary,
                    badge = item.id == "notifications" && s.unread > 0,
                    onClick = { s.open(item) },
                )
            }
            PillItem(
                label = stringResource(R.string.more),
                icon = Icons.Filled.MoreHoriz,
                selected = false,
                primary = primary,
                badge = s.unread > 0 && s.profile.bottomItems.none { it.id == "notifications" },
                onClick = onMore,
            )
        }
    }
}

@Composable
private fun PillItem(label: String, icon: ImageVector, selected: Boolean, primary: Color, badge: Boolean, onClick: () -> Unit) {
    val foreground = if (selected) onColor(primary) else Color.White.copy(alpha = 0.78f)
    Row(
        Modifier
            .clip(RoundedCornerShape(28.dp))
            .background(if (selected) primary else Color.Transparent)
            .clickable(onClickLabel = label, role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (selected) 16.dp else 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BadgedBox(badge = { if (badge) Badge() }) { Icon(icon, contentDescription = label, tint = foreground) }
        AnimatedVisibility(visible = selected) {
            Text(label, color = foreground, maxLines = 1, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

// ------------------------------------------------------------------------------------------------ layout 3: full screen

@Composable
private fun FullLayout(s: ShellState, snackbar: SnackbarHostState, content: @Composable (Modifier) -> Unit) {
    val view = LocalView.current
    var menu by remember { mutableStateOf(false) }

    // No status bar and no navigation bar; a swipe from the edge shows them briefly.
    DisposableEffect(Unit) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
        } else {
            onDispose { }
        }
    }

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
        content(Modifier.fillMaxSize())
        SmallFloatingActionButton(
            onClick = { menu = true },
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            BadgedBox(badge = { if (s.unread > 0) Badge { Text(s.unread.toString()) } }) {
                Icon(Icons.Filled.Menu, contentDescription = stringResource(R.string.menu))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (menu) MenuSheet(s, s.profile.menu, onDismiss = { menu = false }, withRefresh = true)
}

// ------------------------------------------------------------------------------------------------ shared sheet

@Composable
private fun MenuSheet(s: ShellState, items: List<MenuItem>, onDismiss: () -> Unit, withRefresh: Boolean = false) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            ListItem(
                headlineContent = { Text(s.profile.name, fontWeight = FontWeight.Bold) },
                supportingContent = { Text(s.profile.systemName) },
                leadingContent = { Avatar(s.profile.name, MaterialTheme.colorScheme.primary) },
            )
            HorizontalDivider()
            items.forEach { item ->
                ListItem(
                    headlineContent = { Text(item.label) },
                    leadingContent = { Icon(iconFor(item.icon), contentDescription = null) },
                    trailingContent = { if (item.id == "notifications" && s.unread > 0) Badge { Text(s.unread.toString()) } },
                    modifier = Modifier.clickable {
                        onDismiss()
                        s.open(item)
                    },
                )
            }
            if (withRefresh) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.refresh)) },
                    leadingContent = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    modifier = Modifier.clickable {
                        onDismiss()
                        s.refresh()
                    },
                )
            }
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.sign_out)) },
                leadingContent = { Icon(SignOutIcon, contentDescription = null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    s.signOut()
                },
            )
        }
    }
}
