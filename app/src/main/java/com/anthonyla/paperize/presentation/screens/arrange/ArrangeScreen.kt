package com.anthonyla.paperize.presentation.screens.arrange

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.anthonyla.paperize.R
import com.anthonyla.paperize.domain.model.Wallpaper
import com.anthonyla.paperize.presentation.common.components.BackTopAppBar
import com.anthonyla.paperize.presentation.common.components.SnackbarMessageEffect
import com.anthonyla.paperize.presentation.common.displayFileName
import com.anthonyla.paperize.presentation.common.theme.AppIconSizes
import com.anthonyla.paperize.presentation.common.theme.AppThumbnails

private const val AUTOSCROLL_SPEED = 0.2f

@Composable
fun ArrangeScreen(
    onNavigateBack: () -> Unit,
    viewModel: ArrangeViewModel = hiltViewModel()
) {
    val wallpapers by viewModel.wallpapers.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessageEffect(message, snackbarHostState, viewModel::dismissMessage)

    val listState = rememberLazyListState()
    var order by remember { mutableStateOf(emptyList<Wallpaper>()) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    // A drag in progress wins over the saved order
    LaunchedEffect(wallpapers) {
        if (draggedId == null) wallpapers?.let { order = it }
    }

    fun move(from: Int, to: Int) {
        // The list otherwise scrolls along with its first visible item
        if (from == listState.firstVisibleItemIndex || to == listState.firstVisibleItemIndex) {
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun save() {
        if (order.map { it.id } != wallpapers?.map { it.id }) viewModel.arrange(order.map { it.id })
    }

    fun moveDraggedPastNeighbour() {
        val items = listState.layoutInfo.visibleItemsInfo
        val dragged = items.firstOrNull { it.key == draggedId } ?: return
        val center = dragged.offset + dragOffset + dragged.size / 2f
        val target = items.firstOrNull { it.key != draggedId && center >= it.offset && center <= it.offset + it.size }
            ?: return
        move(dragged.index, target.index)
        dragOffset += dragged.offset - target.offset
    }

    fun endDrag() {
        draggedId = null
        dragOffset = 0f
        save()
    }

    LaunchedEffect(draggedId) {
        if (draggedId == null) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val layout = listState.layoutInfo
            val dragged = layout.visibleItemsInfo.firstOrNull { it.key == draggedId } ?: continue
            val top = dragged.offset + dragOffset
            val edge = dragged.size / 2f
            val overlap = when {
                top < layout.viewportStartOffset + edge -> top - layout.viewportStartOffset - edge
                top + dragged.size > layout.viewportEndOffset - edge ->
                    top + dragged.size - layout.viewportEndOffset + edge
                else -> 0f
            }
            if (overlap == 0f) continue
            dragOffset += listState.scrollBy(overlap * AUTOSCROLL_SPEED)
            moveDraggedPastNeighbour()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { BackTopAppBar(title = stringResource(R.string.arrange), onNavigateBack = onNavigateBack) }
    ) { paddingValues ->
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            itemsIndexed(order, key = { _, wallpaper -> wallpaper.id }) { index, wallpaper ->
                val dragging = wallpaper.id == draggedId
                val moveUp = stringResource(R.string.move_up)
                val moveDown = stringResource(R.string.move_down)
                ListItem(
                    content = { Text(wallpaper.displayFileName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text((index + 1).toString()) },
                    leadingContent = {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(wallpaper.uri.toUri())
                                .size(Size(AppThumbnails.LIST_SIZE, AppThumbnails.LIST_SIZE))
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(AppIconSizes.large).clip(MaterialTheme.shapes.small)
                        )
                    },
                    trailingContent = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(AppIconSizes.large)
                                .pointerInput(wallpaper.id) {
                                    detectDragGestures(
                                        onDragStart = { draggedId = wallpaper.id },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            moveDraggedPastNeighbour()
                                        },
                                        onDragEnd = ::endDrag,
                                        onDragCancel = ::endDrag
                                    )
                                }
                        ) {
                            Icon(Icons.Default.DragHandle, contentDescription = null)
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh
                        else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction(moveUp) { move(index, index - 1); save(); true }
                                    .takeIf { index > 0 },
                                CustomAccessibilityAction(moveDown) { move(index, index + 1); save(); true }
                                    .takeIf { index < order.lastIndex }
                            )
                        }
                        .then(
                            if (dragging) {
                                Modifier.zIndex(1f).graphicsLayer {
                                    translationY = dragOffset
                                    shadowElevation = 8.dp.toPx()
                                }
                            } else {
                                Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                            }
                        )
                )
            }
        }
    }
}
