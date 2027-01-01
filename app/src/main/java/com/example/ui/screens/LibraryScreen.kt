package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.BurstMode
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.FormatUtils
import com.example.data.MediaItem
import com.example.data.MediaKind
import com.example.data.MediaMetadataRepository
import com.example.data.SortOrder
import com.example.data.ToolType
import com.example.ui.components.TextureVideoPlayer
import com.example.ui.components.VideoFrameThumbnail
import com.example.ui.components.hoverInteractive
import com.example.ui.theme.LocalClearRecColors

@Composable
fun LibraryScreen(
    allMedia: List<MediaItem>,
    filter: MediaKind,
    showTrash: Boolean,
    searchQuery: String,
    sortOrder: SortOrder,
    isGridView: Boolean,
    onFilterSelected: (MediaKind) -> Unit,
    onOpenTrash: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onSortChanged: (SortOrder) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onMoveToTrash: (List<MediaItem>) -> Unit,
    onRestore: (List<MediaItem>) -> Unit,
    onDeleteForever: (List<MediaItem>) -> Unit,
    onEmptyTrash: () -> Unit,
    onRename: (MediaItem, String) -> Unit,
    onShare: (MediaItem) -> Unit,
    onShareMultiple: (List<MediaItem>) -> Unit,
    onOpenInTool: (MediaItem, ToolType) -> Unit,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val selectedIds = remember { mutableStateListOf<Long>() }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }
    var renameTarget by remember { mutableStateOf<MediaItem?>(null) }
    var renameText by remember { mutableStateOf("") }

    val filtered = remember(allMedia, filter, showTrash, searchQuery, sortOrder) {
        val base = allMedia.filter { item ->
            val inBucket = if (showTrash) item.trashedAtMs != null else (item.trashedAtMs == null && item.kind == filter)
            val matchesQuery = searchQuery.isBlank() || item.displayName.contains(searchQuery, ignoreCase = true)
            inBucket && matchesQuery
        }
        when (sortOrder) {
            SortOrder.NEWEST -> base.sortedByDescending { it.dateAddedSec }
            SortOrder.LARGEST -> base.sortedByDescending { it.sizeBytes }
            SortOrder.DURATION -> base.sortedByDescending { it.durationMs }
            SortOrder.NAME -> base.sortedBy { it.displayName.lowercase() }
        }
    }

    val allSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }

    LaunchedEffect(isActive) {
        if (!isActive) {
            previewItem = null
        }
    }

    BackHandler(enabled = isActive && selectedIds.isNotEmpty() && previewItem == null) {
        selectedIds.clear()
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (showTrash) stringResource(R.string.library_trash) else stringResource(R.string.nav_library),
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showTrash && filtered.isNotEmpty()) {
                        TextButton(onClick = onEmptyTrash) {
                            Text(stringResource(R.string.library_clear_trash), color = cs.error)
                        }
                    }
                    Box {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = cs.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                            SortOrder.entries.forEach { order ->
                                val labelRes = when (order) {
                                    SortOrder.NEWEST -> R.string.library_sort_newest
                                    SortOrder.LARGEST -> R.string.library_sort_largest
                                    SortOrder.DURATION -> R.string.library_sort_duration
                                    SortOrder.NAME -> R.string.library_sort_name
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(labelRes)) },
                                    onClick = {
                                        onSortChanged(order)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = onToggleGrid, modifier = Modifier.testTag("library_grid_toggle")) {
                        Icon(
                            if (isGridView) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                            contentDescription = "Layout toggle",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // Contextual Multi-select Bar (with Select All + direct Tools actions)
            if (selectedIds.isNotEmpty()) {
                val chosen = filtered.filter { it.id in selectedIds }
                val firstVideo = chosen.firstOrNull { it.kind == MediaKind.VIDEO }
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.secondaryContainer,
                    border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { selectedIds.clear() }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                            }
                            Text(
                                stringResource(R.string.library_selected_count, chosen.size),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    if (allSelected) {
                                        selectedIds.clear()
                                    } else {
                                        selectedIds.clear()
                                        selectedIds.addAll(filtered.map { it.id })
                                    }
                                },
                                modifier = Modifier.testTag("library_selection_select_all_button")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (allSelected) R.string.library_deselect_all else R.string.library_select_all
                                    ),
                                    color = cs.onSecondaryContainer,
                                    maxLines = 1
                                )
                            }
                            if (showTrash) {
                                IconButton(onClick = {
                                    onRestore(chosen)
                                    selectedIds.clear()
                                }) {
                                    Icon(Icons.Outlined.RestoreFromTrash, contentDescription = stringResource(R.string.library_restore))
                                }
                                IconButton(onClick = {
                                    onDeleteForever(chosen)
                                    selectedIds.clear()
                                }) {
                                    Icon(Icons.Outlined.DeleteForever, contentDescription = stringResource(R.string.library_delete_forever), tint = cs.error)
                                }
                            } else {
                                val canRenameSingle = chosen.size == 1
                                IconButton(
                                    enabled = canRenameSingle,
                                    onClick = {
                                        val single = chosen.firstOrNull() ?: return@IconButton
                                        renameText = single.displayName.substringBeforeLast('.')
                                        renameTarget = single
                                        selectedIds.clear()
                                    },
                                    modifier = Modifier.testTag("library_selection_rename_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.library_rename),
                                        tint = if (canRenameSingle) cs.onSecondaryContainer else cs.onSecondaryContainer.copy(alpha = 0.30f)
                                    )
                                }
                                IconButton(onClick = {
                                    onShareMultiple(chosen)
                                    selectedIds.clear()
                                }) {
                                    Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.library_share))
                                }
                                IconButton(onClick = {
                                    onMoveToTrash(chosen)
                                    selectedIds.clear()
                                }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.library_delete), tint = cs.error)
                                }
                            }
                        }

                        if (!showTrash && firstVideo != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SelectionToolChip(
                                    icon = Icons.Outlined.ContentCut,
                                    label = stringResource(R.string.tool_trim_title),
                                    onClick = {
                                        selectedIds.clear()
                                        onOpenInTool(firstVideo, ToolType.TRIM)
                                    },
                                    testTag = "selection_tool_trim"
                                )
                                SelectionToolChip(
                                    icon = Icons.Outlined.BurstMode,
                                    label = stringResource(R.string.tool_gif_title),
                                    onClick = {
                                        selectedIds.clear()
                                        onOpenInTool(firstVideo, ToolType.GIF)
                                    },
                                    testTag = "selection_tool_gif"
                                )
                                SelectionToolChip(
                                    icon = Icons.Outlined.Compress,
                                    label = stringResource(R.string.tool_compress_title),
                                    onClick = {
                                        selectedIds.clear()
                                        onOpenInTool(firstVideo, ToolType.COMPRESS)
                                    },
                                    testTag = "selection_tool_compress"
                                )
                                SelectionToolChip(
                                    icon = Icons.Outlined.GraphicEq,
                                    label = stringResource(R.string.tool_audio_title),
                                    onClick = {
                                        selectedIds.clear()
                                        onOpenInTool(firstVideo, ToolType.EXTRACT_AUDIO)
                                    },
                                    testTag = "selection_tool_audio"
                                )
                                SelectionToolChip(
                                    icon = Icons.Outlined.PhotoFilter,
                                    label = stringResource(R.string.tool_frame_title),
                                    onClick = {
                                        selectedIds.clear()
                                        onOpenInTool(firstVideo, ToolType.EXTRACT_FRAME)
                                    },
                                    testTag = "selection_tool_frame"
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Filter Pills — fit all 5 tabs evenly across phone width with zero horizontal scrolling
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                FilterChipPill(
                    label = stringResource(R.string.library_videos),
                    selected = !showTrash && filter == MediaKind.VIDEO,
                    modifier = Modifier.weight(1f)
                ) {
                    selectedIds.clear(); onFilterSelected(MediaKind.VIDEO)
                }
                FilterChipPill(
                    label = stringResource(R.string.library_screenshots),
                    selected = !showTrash && filter == MediaKind.SCREENSHOT,
                    modifier = Modifier.weight(1f)
                ) {
                    selectedIds.clear(); onFilterSelected(MediaKind.SCREENSHOT)
                }
                FilterChipPill(
                    label = stringResource(R.string.library_gifs),
                    selected = !showTrash && filter == MediaKind.GIF,
                    modifier = Modifier.weight(1f)
                ) {
                    selectedIds.clear(); onFilterSelected(MediaKind.GIF)
                }
                FilterChipPill(
                    label = stringResource(R.string.library_audio),
                    selected = !showTrash && filter == MediaKind.AUDIO,
                    modifier = Modifier.weight(1f)
                ) {
                    selectedIds.clear(); onFilterSelected(MediaKind.AUDIO)
                }
                FilterChipPill(
                    label = stringResource(R.string.library_trash),
                    selected = showTrash,
                    modifier = Modifier.weight(1f)
                ) {
                    selectedIds.clear(); onOpenTrash()
                }
            }

            if (showTrash) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.library_trash_auto_delete),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onSearchChanged("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            Spacer(Modifier.height(6.dp))

            if (filtered.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (selectedIds.isNotEmpty()) {
                            stringResource(R.string.library_selected_count, filtered.count { it.id in selectedIds })
                        } else {
                            "${filtered.size}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    TextButton(
                        onClick = {
                            if (allSelected) {
                                selectedIds.clear()
                            } else {
                                selectedIds.clear()
                                selectedIds.addAll(filtered.map { it.id })
                            }
                        },
                        modifier = Modifier.testTag("library_select_all_button")
                    ) {
                        Text(
                            text = stringResource(
                                if (allSelected) R.string.library_deselect_all else R.string.library_select_all
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                LibraryEmptyState(isTrash = showTrash)
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(152.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }, contentType = { it.kind }) { item ->
                        MediaGridCard(
                            item = item,
                            showTrash = showTrash,
                            selected = item.id in selectedIds,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    if (item.id in selectedIds) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                } else previewItem = item
                            },
                            onLongClick = {
                                if (item.id in selectedIds) selectedIds.remove(item.id) else selectedIds.add(item.id)
                            },
                            onDelete = { if (showTrash) onDeleteForever(listOf(item)) else onMoveToTrash(listOf(item)) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }, contentType = { it.kind }) { item ->
                        MediaListRow(
                            item = item,
                            showTrash = showTrash,
                            selected = item.id in selectedIds,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    if (item.id in selectedIds) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                } else previewItem = item
                            },
                            onLongClick = {
                                if (item.id in selectedIds) selectedIds.remove(item.id) else selectedIds.add(item.id)
                            },
                            onFavorite = { onToggleFavorite(item) },
                            onShare = { onShare(item) },
                            onDelete = { if (showTrash) onDeleteForever(listOf(item)) else onMoveToTrash(listOf(item)) },
                            onRestore = { onRestore(listOf(item)) }
                        )
                    }
                }
            }
        }
    }

    // In-window Media Preview Overlay (avoids separate Dialog window Surface/Texture black screen on MIUI/HyperOS)
    previewItem?.let { item ->
        BackHandler(enabled = isActive) { previewItem = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { previewItem = null }
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(16.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(16.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, extra.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { onToggleFavorite(item) }) {
                            Icon(
                                if (item.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = stringResource(R.string.library_favorite),
                                tint = if (item.isFavorite) cs.primary else cs.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { previewItem = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    if (item.kind == MediaKind.VIDEO || item.kind == MediaKind.AUDIO) {
                        TextureVideoPlayer(
                            uri = item.uri,
                            isAudioOnly = item.kind == MediaKind.AUDIO,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = item.uri,
                                contentDescription = item.displayName,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = listOfNotNull(
                            FormatUtils.formatBytes(item.sizeBytes),
                            if (item.durationMs > 0) FormatUtils.formatDuration(item.durationMs) else null,
                            FormatUtils.formatDimensions(item.width, item.height).ifBlank { null }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        if (item.kind == MediaKind.VIDEO) {
                            ActionChipBtn(Icons.Outlined.ContentCut, stringResource(R.string.tool_trim_title)) {
                                previewItem = null
                                onOpenInTool(item, ToolType.TRIM)
                            }
                            ActionChipBtn(Icons.Outlined.GifBox, "GIF") {
                                previewItem = null
                                onOpenInTool(item, ToolType.GIF)
                            }
                        }
                        ActionChipBtn(Icons.Outlined.Edit, stringResource(R.string.library_rename)) {
                            renameText = item.displayName.substringBeforeLast('.')
                            renameTarget = item
                        }
                        ActionChipBtn(Icons.Outlined.Share, stringResource(R.string.library_share)) {
                            onShare(item)
                        }
                        ActionChipBtn(Icons.Outlined.Delete, stringResource(R.string.library_delete)) {
                            if (showTrash) onDeleteForever(listOf(item)) else onMoveToTrash(listOf(item))
                            previewItem = null
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.library_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(target, renameText)
                    renameTarget = null
                    previewItem = null
                }) {
                    Text(stringResource(R.string.library_save_changes))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.studio_cancel))
                }
            }
        )
    }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) cs.primary else cs.surface,
        border = BorderStroke(1.dp, if (selected) cs.primary else extra.borderSubtle),
        modifier = modifier
            .height(48.dp)
            .hoverInteractive(interaction, cornerRadius = 10.dp, hoverBorderColor = cs.primary)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 3.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) cs.onPrimary else cs.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LibraryEmptyState(isTrash: Boolean) {
    val cs = MaterialTheme.colorScheme
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_studio_1798633336202)
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 36.dp, start = 20.dp, end = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = R.drawable.img_empty_studio_1798633336202,
            contentDescription = stringResource(R.string.library_empty_title),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(220.dp)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(22.dp))
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = if (isTrash) stringResource(R.string.library_empty_trash) else stringResource(R.string.library_empty_title),
            style = MaterialTheme.typography.titleLarge,
            color = cs.onBackground
        )
        if (!isTrash) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.library_empty_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MediaListRow(
    item: MediaItem,
    showTrash: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) cs.secondaryContainer else cs.surface,
        border = BorderStroke(1.dp, if (selected) cs.secondary else extra.borderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .hoverInteractive(interaction, cornerRadius = 16.dp, hoverBorderColor = cs.primary, hoverScale = 1.008f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                when (item.kind) {
                    MediaKind.AUDIO -> Icon(Icons.Outlined.AudioFile, contentDescription = null, tint = cs.secondary)
                    MediaKind.SCREENSHOT, MediaKind.GIF -> AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    MediaKind.VIDEO -> VideoFrameThumbnail(
                        uri = item.uri,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = cs.primary, modifier = Modifier.size(28.dp))
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = cs.secondary)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val daysLeftLabel = if (showTrash && item.trashedAtMs != null) {
                    val elapsed = (System.currentTimeMillis() - item.trashedAtMs).coerceAtLeast(0L)
                    val remaining = ((MediaMetadataRepository.TRASH_RETENTION_MS - elapsed) / (24L * 60L * 60L * 1000L))
                        .toInt().coerceIn(0, MediaMetadataRepository.TRASH_RETENTION_DAYS)
                    stringResource(R.string.library_trash_days_left, remaining)
                } else null
                Text(
                    text = listOfNotNull(
                        if (item.durationMs > 0) FormatUtils.formatDuration(item.durationMs) else null,
                        FormatUtils.formatBytes(item.sizeBytes),
                        daysLeftLabel
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showTrash) {
                IconButton(onClick = onRestore) {
                    Icon(Icons.Outlined.RestoreFromTrash, contentDescription = stringResource(R.string.library_restore), tint = cs.secondary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = stringResource(R.string.library_delete_forever), tint = cs.error)
                }
            } else {
                IconButton(onClick = onFavorite) {
                    Icon(
                        if (item.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.library_favorite),
                        tint = if (item.isFavorite) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.library_share), tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("library_item_delete_button")
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.library_delete),
                        tint = cs.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaGridCard(
    item: MediaItem,
    showTrash: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) cs.secondaryContainer else cs.surface,
        border = BorderStroke(1.dp, if (selected) cs.secondary else extra.borderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .hoverInteractive(interaction, cornerRadius = 16.dp, hoverBorderColor = cs.primary, hoverScale = 1.015f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 11f)
                    .background(cs.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                when (item.kind) {
                    MediaKind.SCREENSHOT, MediaKind.GIF -> AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    MediaKind.VIDEO -> VideoFrameThumbnail(
                        uri = item.uri,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    MediaKind.AUDIO -> Icon(
                        imageVector = Icons.Outlined.AudioFile,
                        contentDescription = null,
                        tint = cs.secondary,
                        modifier = Modifier.size(34.dp)
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = cs.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                if (item.durationMs > 0) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            FormatUtils.formatDuration(item.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        FormatUtils.formatBytes(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("library_grid_delete_button")
                ) {
                    Icon(
                        imageVector = if (showTrash) Icons.Outlined.DeleteForever else Icons.Outlined.Delete,
                        contentDescription = stringResource(
                            if (showTrash) R.string.library_delete_forever else R.string.library_delete
                        ),
                        tint = cs.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(10.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extra.borderSubtle),
        modifier = Modifier
            .height(48.dp)
            .hoverInteractive(interaction, cornerRadius = 10.dp, hoverBorderColor = cs.primary)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = cs.primary, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ActionChipBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val interaction = remember { MutableInteractionSource() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            interactionSource = interaction,
            shape = RoundedCornerShape(12.dp),
            color = cs.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, extra.borderSubtle),
            modifier = Modifier
                .size(48.dp)
                .hoverInteractive(interaction, cornerRadius = 12.dp, hoverBorderColor = cs.primary)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = cs.onSurface, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
    }
}
