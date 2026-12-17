package app.familycloud.ui.viewer

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.familycloud.R
import app.familycloud.ui.formatByteSize
import app.familycloud.ui.formatEpoch
import app.familycloud.ui.theme.Dimens
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import kotlin.math.abs

@Composable
fun ImageRoute(
    viewModel: ImageViewModel,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
) {
    val images by viewModel.images.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    ImageScreen(
        path = viewModel.path,
        images = images,
        ready = ready,
        busy = busy,
        message = message,
        fileName = viewModel::fileName,
        urlOf = viewModel::urlOf,
        onBack = onBack,
        onDownload = viewModel::download,
        onShare = { target ->
            viewModel.share(target) { uri, mime -> trySharePhoto(context, uri, mime) }
        },
        onDelete = { viewModel.delete(it, onDeleted, onBack) },
        onMessageShown = viewModel::consumeMessage,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageScreen(
    path: String,
    images: List<ViewerPhoto>,
    ready: Boolean,
    busy: Boolean,
    message: String?,
    fileName: (String) -> String,
    urlOf: (String) -> String?,
    onBack: () -> Unit,
    onDownload: (String) -> Unit,
    onShare: (String) -> Unit,
    onDelete: (String) -> Unit,
    onMessageShown: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { images.size.coerceAtLeast(1) })
    var zoomed by remember { mutableStateOf(false) }
    var atEdge by remember { mutableStateOf(true) }
    var chrome by rememberSaveable { mutableStateOf(true) }
    var details by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var activePath by rememberSaveable { mutableStateOf(path) }
    var initialScrolled by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ready, images) {
        if (!ready || images.isEmpty() || initialScrolled) return@LaunchedEffect
        val index = images.indexOfFirst { it.path == activePath }.coerceAtLeast(0).coerceAtMost(images.lastIndex)
        pagerState.scrollToPage(index)
        initialScrolled = true
    }
    LaunchedEffect(pagerState.currentPage, images, initialScrolled) {
        if (initialScrolled) {
            val item = images.getOrNull(pagerState.currentPage)
            if (item != null) activePath = item.path
        }
        zoomed = false
        atEdge = true
    }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbar.showSnackbar(text)
        onMessageShown()
    }
    val safePage = pagerState.currentPage.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    val current = images.getOrNull(safePage) ?: images.firstOrNull()
    ViewerSystemBars(chrome)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (current == null || current.path.isEmpty()) {
            Text(stringResource(R.string.error_bad_path), color = Color.White, modifier = Modifier.padding(Dimens.xl))
        } else {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !zoomed || atEdge,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = images.getOrNull(page) ?: return@HorizontalPager
                val url = urlOf(item.path)
                if (url == null) {
                    Text(stringResource(R.string.error_bad_path), color = Color.White, modifier = Modifier.padding(Dimens.xl))
                } else {
                    ZoomableImage(
                        url = url,
                        name = fileName(item.path),
                        onTap = { chrome = !chrome },
                        onDismiss = onBack,
                    ) { zoomedNow, edge ->
                        if (page == pagerState.currentPage) {
                            zoomed = zoomedNow
                            atEdge = edge
                        }
                    }
                }
            }
        }
        AnimatedVisibility(visible = chrome, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            ViewerChrome(
                title = current?.let { fileName(it.path) }.orEmpty(),
                index = safePage + 1,
                total = images.size,
                busy = busy,
                onBack = onBack,
                onDownload = { current?.let { onDownload(it.path) } },
                onShare = { current?.let { onShare(it.path) } },
                onDetails = { details = true },
                onDelete = { confirmDelete = true },
            )
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (details && current != null) {
        ModalBottomSheet(onDismissRequest = { details = false }) {
            Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(stringResource(R.string.viewer_details), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.viewer_size, formatByteSize(current.size)))
                Text(stringResource(R.string.viewer_date, current.modified?.let { formatEpoch(it) } ?: stringResource(R.string.sync_never)))
                Text(stringResource(R.string.viewer_path, current.path))
            }
        }
    }
    if (confirmDelete && current != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title_one, fileName(current.path))) },
            text = { Text(stringResource(R.string.delete_irreversible)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(current.path)
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
internal fun ViewerSystemBars(chrome: Boolean) {
    val view = LocalView.current
    val darkTheme = isSystemInDarkTheme()
    DisposableEffect(chrome, darkTheme) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            if (chrome) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        onDispose {
            (view.context as? Activity)?.window?.let { window ->
                val controller = WindowInsetsControllerCompat(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
}

@Composable
private fun ViewerChrome(
    title: String,
    index: Int,
    total: Int,
    busy: Boolean,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onDetails: () -> Unit,
    onDelete: () -> Unit,
) {
    val scrim = Color.Black.copy(alpha = 0.5f)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.fillMaxWidth().background(scrim).statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = Color.White)
                }
                Text(
                    title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (total > 0) {
                    Text(stringResource(R.string.viewer_count, index, total), color = Color.White)
                }
            }
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        Row(
            Modifier.fillMaxWidth().background(scrim).navigationBarsPadding(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = onDownload, enabled = !busy) {
                Icon(Icons.Filled.Download, stringResource(R.string.download), tint = Color.White)
            }
            IconButton(onClick = onShare, enabled = !busy) {
                Icon(Icons.Filled.Share, stringResource(R.string.share), tint = Color.White)
            }
            IconButton(onClick = onDetails) {
                Icon(Icons.Filled.Info, stringResource(R.string.viewer_details), tint = Color.White)
            }
            IconButton(onClick = onDelete, enabled = !busy) {
                Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = Color.White)
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    url: String,
    name: String,
    onTap: () -> Unit,
    onDismiss: () -> Unit,
    onZoomed: (Boolean, Boolean) -> Unit,
) {
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    var dismissOffsetY by remember(url) { mutableFloatStateOf(0f) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 140.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxX = (constraints.maxWidth * (scale - 1f) / 2f).coerceAtLeast(0f)
        val maxY = (constraints.maxHeight * (scale - 1f) / 2f).coerceAtLeast(0f)
        val context = LocalContext.current
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context).data(url).memoryCacheKey("$url#$attempt").build(),
            contentDescription = name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(url) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { tapOffset ->
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                                onZoomed(false, true)
                            } else {
                                val next = 2.5f
                                val limitX = (constraints.maxWidth * (next - 1f) / 2f).coerceAtLeast(0f)
                                val limitY = (constraints.maxHeight * (next - 1f) / 2f).coerceAtLeast(0f)
                                val targetX = ((constraints.maxWidth / 2f) - tapOffset.x) * (next - 1f)
                                val targetY = ((constraints.maxHeight / 2f) - tapOffset.y) * (next - 1f)
                                val nextOffset = Offset(
                                    targetX.coerceIn(-limitX, limitX),
                                    targetY.coerceIn(-limitY, limitY),
                                )
                                scale = next
                                offset = nextOffset
                                onZoomed(true, abs(nextOffset.x) >= limitX - 1f)
                            }
                        },
                    )
                }
                .pointerInput(url) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var panning = false
                        var draggingDown = false
                        var totalDx = 0f
                        var totalDy = 0f
                        val touchSlop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break
                            if (pressed >= 2) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val next = (scale * zoom).coerceIn(1f, 5f)
                                val limitX = (constraints.maxWidth * (next - 1f) / 2f).coerceAtLeast(0f)
                                val limitY = (constraints.maxHeight * (next - 1f) / 2f).coerceAtLeast(0f)
                                scale = next
                                offset = if (next == 1f) {
                                    Offset.Zero
                                } else {
                                    Offset(
                                        (offset.x + pan.x).coerceIn(-limitX, limitX),
                                        (offset.y + pan.y).coerceIn(-limitY, limitY),
                                    )
                                }
                                dismissOffsetY = 0f
                                draggingDown = false
                                panning = false
                                onZoomed(next > 1f, next == 1f || abs(offset.x) >= limitX - 1f)
                                event.changes.forEach { it.consume() }
                            } else {
                                val pan = event.calculatePan()
                                totalDx += pan.x
                                totalDy += pan.y
                                if (scale > 1f) {
                                    if (!panning && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                                        panning = true
                                    }
                                    if (panning) {
                                        val limitX = (constraints.maxWidth * (scale - 1f) / 2f).coerceAtLeast(0f)
                                        val limitY = (constraints.maxHeight * (scale - 1f) / 2f).coerceAtLeast(0f)
                                        val atLeftEdge = offset.x >= limitX - 1f && pan.x > 0f
                                        val atRightEdge = offset.x <= -limitX + 1f && pan.x < 0f
                                        val horizontalEdgeSwipe = abs(pan.x) > abs(pan.y) && (atLeftEdge || atRightEdge)
                                        if (!horizontalEdgeSwipe) {
                                            val nextOffset = Offset(
                                                (offset.x + pan.x).coerceIn(-limitX, limitX),
                                                (offset.y + pan.y).coerceIn(-limitY, limitY),
                                            )
                                            offset = nextOffset
                                            onZoomed(true, abs(nextOffset.x) >= limitX - 1f)
                                            event.changes.forEach { it.consume() }
                                        } else {
                                            onZoomed(true, true)
                                        }
                                    }
                                } else {
                                    if (!draggingDown && totalDy > touchSlop && totalDy > abs(totalDx) * 1.2f) {
                                        draggingDown = true
                                    }
                                    if (draggingDown) {
                                        dismissOffsetY = (dismissOffsetY + pan.y).coerceAtLeast(0f)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        if (draggingDown) {
                            if (dismissOffsetY >= dismissThresholdPx) {
                                onDismiss()
                            } else {
                                dismissOffsetY = 0f
                            }
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x.coerceIn(-maxX, maxX)
                    translationY = offset.y.coerceIn(-maxY, maxY) + dismissOffsetY
                    alpha = if (dismissOffsetY > 0f) {
                        1f - (dismissOffsetY / (constraints.maxHeight * 0.6f)).coerceIn(0f, 0.5f)
                    } else {
                        1f
                    }
                },
            loading = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            },
            error = {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Filled.BrokenImage, contentDescription = null, tint = Color.White)
                    TextButton(onClick = { attempt += 1 }) { Text(stringResource(R.string.retry)) }
                }
            },
        )
    }
}

private fun trySharePhoto(context: Context, uri: Uri, mime: String) {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        Unit
    }
}
