package app.familycloud.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.familycloud.FamilyCloudApp
import app.familycloud.R
import app.familycloud.ui.browser.BrowserRoute
import app.familycloud.ui.browser.BrowserViewModel
import app.familycloud.ui.browser.FolderPickerRoute
import app.familycloud.ui.browser.PickMode
import app.familycloud.ui.browser.parsePickMode
import app.familycloud.ui.settings.ConnectionRoute
import app.familycloud.ui.settings.ConnectionViewModel
import app.familycloud.ui.sync.SyncRoute
import app.familycloud.ui.sync.SyncViewModel
import app.familycloud.ui.viewer.ImageRoute
import app.familycloud.ui.viewer.ImageViewModel
import app.familycloud.ui.viewer.VideoRoute
import app.familycloud.ui.viewer.VideoViewModel

@Composable
fun FamilyCloudNav(
    app: FamilyCloudApp,
    open: String? = null,
    sharedUris: List<Uri> = emptyList(),
    onConsumeShared: () -> Unit = {},
) {
    val factory = remember { AppViewModelFactory(app) }
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentRouteState = rememberUpdatedState(currentRoute)
    val showTabs = currentRoute == "browser" || currentRoute == "sync"
    var pendingShareUris by rememberSaveable(stateSaver = uriListSaver) { mutableStateOf(emptyList()) }
    val selectTab: (String) -> Unit = { route ->
        nav.navigate(route) {
            popUpTo("browser") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    LaunchedEffect(open) {
        val route = open ?: return@LaunchedEffect
        snapshotFlow { currentRouteState.value }
            .filterNotNull()
            .first { it != "boot" }
        if (route == "sync" && currentRouteState.value != "sync") selectTab("sync")
    }
    LaunchedEffect(sharedUris) {
        if (sharedUris.isEmpty()) return@LaunchedEffect
        snapshotFlow { currentRouteState.value }
            .filterNotNull()
            .first { it != "boot" && !it.startsWith("connection") }
        pendingShareUris = sharedUris
        onConsumeShared()
        if (currentRouteState.value != "browser") selectTab("browser")
        nav.navigate("picker?mode=upload&from=&blocked=&album=")
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = maxWidth >= 600.dp
        val hasBottomBar = showTabs && !rail
        val navContent: @Composable (Modifier) -> Unit = { hostModifier ->
            NavHost(navController = nav, startDestination = "boot", modifier = hostModifier) {
                composable("boot") {
                    BootScreen(app) { destination ->
                        nav.navigate(destination) { popUpTo("boot") { inclusive = true } }
                    }
                }
                composable(
                    route = "connection?standalone={standalone}",
                    arguments = listOf(
                        navArgument("standalone") { type = NavType.BoolType; defaultValue = false },
                    ),
                ) { entry ->
                    val model: ConnectionViewModel = viewModel(factory = factory)
                    val standalone = entry.arguments?.getBoolean("standalone") == true
                    ConnectionRoute(
                        viewModel = model,
                        showBack = !standalone,
                        onBack = { nav.popBackStack() },
                        onConnected = {
                            if (standalone) {
                                nav.navigate("browser") {
                                    popUpTo(entry.destination.id) { inclusive = true }
                                }
                                nav.getBackStackEntry("browser").savedStateHandle["justConnected"] = true
                            } else {
                                nav.previousBackStackEntry?.savedStateHandle?.set("refreshAfterConnect", true)
                                nav.previousBackStackEntry?.savedStateHandle?.set("justConnected", true)
                                nav.popBackStack()
                            }
                        },
                    )
                }
                composable("browser") { entry ->
                    val model: BrowserViewModel = viewModel(factory = factory)
                    LaunchedEffect(entry) {
                        entry.savedStateHandle.getStateFlow<String?>("pickedFolder", null).collect { folder ->
                            if (folder != null) {
                                entry.savedStateHandle["pickedFolder"] = null
                                model.onFolderPicked(folder)
                            }
                        }
                    }
                    LaunchedEffect(entry) {
                        entry.savedStateHandle.getStateFlow<String?>("openFolder", null).collect { folder ->
                            if (folder != null) {
                                entry.savedStateHandle["openFolder"] = null
                                model.open(folder)
                            }
                        }
                    }
                    LaunchedEffect(entry) {
                        entry.savedStateHandle.getStateFlow<String?>("uploadFolder", null).collect { folder ->
                            if (folder != null) {
                                entry.savedStateHandle["uploadFolder"] = null
                                val uris = pendingShareUris
                                pendingShareUris = emptyList()
                                model.open(folder)
                                if (uris.isNotEmpty()) model.upload(uris, folder)
                            }
                        }
                    }
                    LaunchedEffect(entry) {
                        entry.savedStateHandle.getStateFlow("refreshAfterConnect", false).collect { refresh ->
                            if (refresh) {
                                entry.savedStateHandle["refreshAfterConnect"] = false
                                model.refresh()
                            }
                        }
                    }
                    LaunchedEffect(entry) {
                        entry.savedStateHandle.getStateFlow("justConnected", false).collect { connected ->
                            if (connected) {
                                entry.savedStateHandle["justConnected"] = false
                                model.notifyConnected()
                            }
                        }
                    }
                    LaunchedEffect(entry) {
                        entry.savedStateHandle.getStateFlow("refreshAfterDelete", false).collect { deleted ->
                            if (deleted) {
                                entry.savedStateHandle["refreshAfterDelete"] = false
                                model.refresh()
                            }
                        }
                    }
                    BrowserRoute(
                        viewModel = model,
                        hasBottomBar = hasBottomBar,
                        showSyncAction = false,
                        onConnection = { nav.navigate("connection?standalone=false") },
                        onSync = { selectTab("sync") },
                        onChooseDestination = {
                            val mode = if (model.pendingCopy) "copy" else "move"
                            val from = encodeNav(model.path.value)
                            val blocked = encodeNav(
                                model.pendingEntries.filter { it.isFolder }.joinToString("\n") { it.relativePath },
                            )
                            nav.navigate("picker?mode=$mode&from=$from&blocked=$blocked&album=")
                        },
                        onOpenImage = { encoded ->
                            val order = model.sort.value
                            nav.navigate("image/$encoded?field=${order.field.name}&asc=${order.ascending}")
                        },
                        onOpenVideo = { encoded -> nav.navigate("video/$encoded") },
                    )
                }
                composable(
                    route = "picker?mode={mode}&album={album}&from={from}&blocked={blocked}",
                    arguments = listOf(
                        navArgument("mode") { type = NavType.StringType; defaultValue = "move" },
                        navArgument("album") { type = NavType.StringType; defaultValue = "" },
                        navArgument("from") { type = NavType.StringType; defaultValue = "" },
                        navArgument("blocked") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val model: BrowserViewModel = viewModel(factory = factory)
                    val album = decodeNav(entry.arguments?.getString("album").orEmpty())
                    val source = decodeNav(entry.arguments?.getString("from").orEmpty())
                    val blockedRaw = decodeNav(entry.arguments?.getString("blocked").orEmpty())
                    val blocked = if (blockedRaw.isEmpty()) emptyList() else blockedRaw.split('\n')
                    val mode = parsePickMode(entry.arguments?.getString("mode").orEmpty())
                    FolderPickerRoute(
                        viewModel = model,
                        mode = mode,
                        albumName = album,
                        source = source,
                        blocked = blocked,
                        onCancel = {
                            if (mode == PickMode.Upload) pendingShareUris = emptyList()
                            nav.popBackStack()
                        },
                        onConfirm = { folder ->
                            if (mode == PickMode.Upload) {
                                runCatching { nav.getBackStackEntry("browser") }
                                    .getOrNull()?.savedStateHandle?.set("uploadFolder", folder)
                            } else {
                                nav.previousBackStackEntry?.savedStateHandle?.set("pickedFolder", folder)
                            }
                            nav.popBackStack()
                        },
                    )
                }
                composable("sync") { entry ->
                    val model: SyncViewModel = viewModel(factory = factory)
                    LaunchedEffect(entry) {
                        entry.savedStateHandle.getStateFlow<String?>("pickedFolder", null).collect { folder ->
                            if (folder != null) {
                                entry.savedStateHandle["pickedFolder"] = null
                                model.onFolderPicked(folder)
                            }
                        }
                    }
                    SyncRoute(
                        viewModel = model,
                        hasBottomBar = hasBottomBar,
                        showBack = false,
                        onBack = { nav.popBackStack() },
                        onPickFolder = {
                            val album = encodeNav(model.pickLabel())
                            nav.navigate("picker?mode=album&album=$album&from=&blocked=")
                        },
                        onOpenRemoteFolder = { folder ->
                            val normalized = if (folder.isEmpty() || folder.endsWith("/")) folder else "$folder/"
                            selectTab("browser")
                            runCatching { nav.getBackStackEntry("browser") }
                                .getOrNull()?.savedStateHandle?.set("openFolder", normalized)
                        },
                    )
                }
                composable(
                    route = "image/{path}?field={field}&asc={asc}",
                    arguments = listOf(
                        navArgument("field") { type = NavType.StringType; defaultValue = "Name" },
                        navArgument("asc") { type = NavType.StringType; defaultValue = "true" },
                    ),
                ) {
                    val model: ImageViewModel = viewModel(factory = factory)
                    ImageRoute(
                        viewModel = model,
                        onDeleted = { nav.previousBackStackEntry?.savedStateHandle?.set("refreshAfterDelete", true) },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("video/{path}") {
                    val model: VideoViewModel = viewModel(factory = factory)
                    VideoRoute(model) { nav.popBackStack() }
                }
            }
        }
        if (rail) {
            Row(Modifier.fillMaxSize()) {
                if (showTabs) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = currentRoute == "browser",
                            onClick = { selectTab("browser") },
                            icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                            label = { Text(stringResource(R.string.files_title)) },
                        )
                        NavigationRailItem(
                            selected = currentRoute == "sync",
                            onClick = { selectTab("sync") },
                            icon = { Icon(Icons.Filled.CloudSync, contentDescription = null) },
                            label = { Text(stringResource(R.string.sync_title)) },
                        )
                    }
                }
                navContent(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                navContent(Modifier.weight(1f))
                if (showTabs) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = currentRoute == "browser",
                            onClick = { selectTab("browser") },
                            icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                            label = { Text(stringResource(R.string.files_title)) },
                        )
                        NavigationBarItem(
                            selected = currentRoute == "sync",
                            onClick = { selectTab("sync") },
                            icon = { Icon(Icons.Filled.CloudSync, contentDescription = null) },
                            label = { Text(stringResource(R.string.sync_title)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BootScreen(app: FamilyCloudApp, onReady: (String) -> Unit) {
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        app.container.settings.load()
        loaded = true
    }
    LaunchedEffect(loaded) {
        if (loaded) {
            val destination = if (app.container.settings.snapshot() == null) {
                "connection?standalone=true"
            } else {
                "browser"
            }
            onReady(destination)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.app_name))
    }
}

private val uriListSaver = listSaver<List<Uri>, String>(
    save = { list -> list.map { it.toString() } },
    restore = { list -> list.map { Uri.parse(it) } },
)
