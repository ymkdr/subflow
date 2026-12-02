package com.subflow.app.ui.files

import android.app.Activity
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.subflow.app.data.LocalMedia
import com.subflow.app.data.MediaLibrary
import com.subflow.app.data.library.LibraryPlaylist
import com.subflow.app.data.library.LibraryVideo
import com.subflow.app.ui.components.appCard
import com.subflow.app.ui.rememberAppImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Codec/size details read on demand; null fields mean "not reported". */
data class MediaDetail(
    val width: Int? = null,
    val height: Int? = null,
    val bitrateKbps: Long? = null,
    val frameRate: String? = null,
    val mime: String? = null,
    val sampleRate: Int? = null,
)

private suspend fun readDetail(context: Context, uri: Uri): MediaDetail = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        fun string(key: Int): String? = retriever.extractMetadata(key)
        MediaDetail(
            width = string(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull(),
            height = string(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull(),
            bitrateKbps = string(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.div(1000),
            frameRate = string(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE),
            mime = string(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
            sampleRate = string(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull(),
        )
    } catch (_: Exception) {
        MediaDetail()
    } finally {
        runCatching { retriever.release() }
    }
}

private enum class KindFilter(val label: String) { ALL("全部"), VIDEO("视频"), AUDIO("音频") }
private enum class SortMode(val label: String) {
    NAME("名称"),
    DATE("日期"),
    SIZE("大小"),
    DURATION("时长"),
    TYPE("类型"),
}
private enum class BrowseMode(val label: String) { ALBUMS("相册"), FOLDERS("文件夹"), RECENT("最近") }

private data class DirNode(
    val path: String,
    val name: String,
    val subDirs: MutableSet<String> = mutableSetOf(),
    val files: MutableList<LocalMedia> = mutableListOf(),
)

private fun buildTree(items: List<LocalMedia>, allowed: (LocalMedia) -> Boolean): Map<String, DirNode> {
    val nodes = mutableMapOf<String, DirNode>()
    fun node(path: String): DirNode {
        val name = path.substringAfterLast('/').ifBlank { "全部文件夹" }
        return nodes.getOrPut(path) { DirNode(path, name) }
    }
    node("")
    items.filter(allowed).forEach { media ->
        val folder = media.folder.trim('/')
        if (folder.isBlank()) {
            node("").files += media
            return@forEach
        }
        val parts = folder.split('/')
        var current = ""
        parts.forEach { part ->
            val next = if (current.isBlank()) part else current + "/" + part
            nodes.getOrPut(current) { DirNode(current, current.substringAfterLast('/').ifBlank { "全部文件夹" }) }
                .subDirs += part
            current = next
        }
        node(current).files += media
    }
    return nodes
}

private fun totalFiles(tree: Map<String, DirNode>, path: String): Int {
    val node = tree[path] ?: return 0
    return node.files.size + node.subDirs.sumOf { child ->
        totalFiles(tree, if (path.isEmpty()) child else path + "/" + child)
    }
}

@Composable
private fun rememberThumb(uri: Uri): ImageRequest {
    val context = LocalContext.current
    return remember(uri) {
        ImageRequest.Builder(context)
            .data(uri)
            .videoFrameMillis(3000)
            .build()
    }
}

@Composable
private fun thumbOrFolder(media: LocalMedia): ImageRequest? = if (media.audioOnly) null else rememberThumb(media.uri)

/**
 * File browser (SF-B54/B55), three entry views like a mature player:
 * albums, the real folder tree, and what the user actually opened here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    onBack: () -> Unit,
    /** When true, tapping a file starts subtitle generation instead of details. */
    pickForGenerate: Boolean = false,
    /** When true, tapping a file plays it right away instead of showing details. */
    pickForPlay: Boolean = false,
    /** Rich multi-select mode used by playlists and favorites. */
    pickForCollection: Boolean = false,
    onPickMany: (List<LocalMedia>) -> Unit = {},
    favorites: Set<String>,
    playlistNames: List<LibraryPlaylist>,
    recentOpened: List<LibraryVideo>,
    onToggleFavorite: (LocalMedia) -> Unit,
    onPlay: (LocalMedia) -> Unit,
    onGenerate: (LocalMedia) -> Unit,
    onAddToPlaylist: (String, LocalMedia) -> Unit,
    onCreatePlaylist: (String, LocalMedia) -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = rememberAppImageLoader()
    var granted by remember { mutableStateOf(MediaLibrary.hasPermission(context)) }
    var items by remember { mutableStateOf<List<LocalMedia>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var browseMode by remember { mutableStateOf(BrowseMode.ALBUMS) }
    var dirPath by remember { mutableStateOf("") }
    var albumPath by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(KindFilter.ALL) }
    var sort by remember { mutableStateOf(SortMode.NAME) }
    var ascending by remember { mutableStateOf(true) }
    var gridView by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LocalMedia?>(null) }
    var detail by remember { mutableStateOf<MediaDetail?>(null) }
    var showPlaylists by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var pickMany by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun toggleChosen(media: LocalMedia) {
        val key = media.uri.toString()
        chosen = if (key in chosen) chosen - key else chosen + key
    }

    fun enterSelection(media: LocalMedia) {
        pickMany = true
        toggleChosen(media)
    }

    fun openOrPick(media: LocalMedia) {
        when {
            pickForCollection && pickMany -> toggleChosen(media)
            pickForGenerate -> onGenerate(media)
            pickForPlay -> onPlay(media)
            else -> selected = media
        }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    // Changing sort/filter used to keep the old scroll anchor, which looked
    // like jumping to the bottom of the list.
    LaunchedEffect(sort, ascending, filter, query, dirPath, browseMode, albumPath) {
        listState.scrollToItem(0)
        gridState.scrollToItem(0)
    }

    // Edge-swipe/back must go up one directory (or out of an album) first.
    BackHandler {
        if (pickMany) {
            pickMany = false
            chosen = emptySet()
            return@BackHandler
        }
        when {
            albumPath != null -> albumPath = null
            browseMode == BrowseMode.FOLDERS && dirPath.isNotBlank() ->
                dirPath = dirPath.substringBeforeLast('/', "")
            else -> onBack()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result -> granted = result.values.all { it } }

    val trashLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result -> if (result.resultCode == Activity.RESULT_OK) refreshTick++ }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result -> if (result.resultCode == Activity.RESULT_OK) refreshTick++ }

    LaunchedEffect(granted, refreshTick) {
        if (!granted) return@LaunchedEffect
        loading = true
        items = withContext(Dispatchers.IO) { MediaLibrary.query(context) }
        loading = false
    }

    LaunchedEffect(selected) {
        val media = selected
        detail = null
        if (media != null) detail = readDetail(context, media.uri)
    }

    val kindAllowed: (LocalMedia) -> Boolean = { media ->
        when (filter) {
            KindFilter.ALL -> true
            KindFilter.VIDEO -> !media.audioOnly
            KindFilter.AUDIO -> media.audioOnly
        }
    }
    val queryOk: (LocalMedia) -> Boolean = { media ->
        query.isBlank() ||
            media.name.lowercase(Locale.getDefault()).contains(query.lowercase(Locale.getDefault()))
    }

    fun sortedFiles(files: List<LocalMedia>): List<LocalMedia> {
        val filtered = files.filter { kindAllowed(it) && queryOk(it) }
        val sorted = when (sort) {
            SortMode.NAME -> filtered.sortedBy { it.name.lowercase(Locale.getDefault()) }
            SortMode.DATE -> filtered.sortedBy { it.dateAddedSec }
            SortMode.SIZE -> filtered.sortedBy { it.sizeBytes }
            SortMode.DURATION -> filtered.sortedBy { it.durationMs }
            SortMode.TYPE -> filtered.sortedBy { it.name.substringAfterLast('.', "").lowercase(Locale.getDefault()) }
        }
        return if (ascending) sorted else sorted.reversed()
    }

    // Grouping ~2000 files is heavy; keep it off the main thread so opening
    // the browser from the library does not stutter.
    var tree by remember { mutableStateOf<Map<String, DirNode>>(emptyMap()) }
    var allAlbums by remember {
        mutableStateOf<List<Triple<String, Int, Uri?>>>(emptyList())
    }
    LaunchedEffect(items) {
        val grouped = withContext(Dispatchers.IO) {
            val built = buildTree(items) { true }
            val albums = items.groupBy { it.folder.ifBlank { "根目录" } }
                .map { (path, list) ->
                    Triple(
                        path,
                        list.size,
                        list.firstOrNull { !it.audioOnly }?.uri ?: list.firstOrNull()?.uri,
                    )
                }
                .sortedBy { it.first.lowercase(Locale.getDefault()) }
            built to albums
        }
        tree = grouped.first
        allAlbums = grouped.second
    }
    val albums = remember(allAlbums, query) {
        allAlbums.filter { (path, _, _) ->
            query.isBlank() ||
                path.lowercase(Locale.getDefault()).contains(query.lowercase(Locale.getDefault()))
        }
    }

    val currentDir = tree[dirPath]
    val subDirs = currentDir?.subDirs?.map { name ->
        val childPath = if (dirPath.isBlank()) name else dirPath + "/" + name
        val child = tree[childPath]
        Triple(childPath, name, totalFiles(tree, childPath))
    }?.filter { (_, name, _) ->
        query.isBlank() ||
            name.lowercase(Locale.getDefault()).contains(query.lowercase(Locale.getDefault()))
    }?.sortedBy { it.second.lowercase(Locale.getDefault()) } ?: emptyList()
    val currentFiles = remember(currentDir, filter, query, sort, ascending) {
        sortedFiles(currentDir?.files.orEmpty())
    }

    val title = when {
        pickForGenerate -> "选择要生成字幕的文件"
        pickForPlay -> "选择要播放的文件"
        browseMode == BrowseMode.ALBUMS -> "文件"
        browseMode == BrowseMode.RECENT -> "最近打开"
        else -> if (dirPath.isBlank()) "文件" else dirPath.substringAfterLast('/')
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (pickMany) "已选 " + chosen.size + " 项" else title,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (pickMany) {
                                pickMany = false
                                chosen = emptySet()
                                return@IconButton
                            }
                            when {
                                browseMode == BrowseMode.FOLDERS && dirPath.isNotBlank() -> {
                                    dirPath = dirPath.substringBeforeLast('/', "")
                                }
                                albumPath != null -> albumPath = null
                                else -> onBack()
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (pickForCollection) {
                        if (pickMany) {
                            TextButton(
                                enabled = chosen.isNotEmpty(),
                                onClick = {
                                    val picked = items.filter {
                                        it.uri.toString() in chosen
                                    }
                                    onPickMany(picked)
                                    pickMany = false
                                    chosen = emptySet()
                                },
                            ) { Text("加入 (" + chosen.size + ")") }
                        } else {
                            TextButton(onClick = { pickMany = true }) { Text("多选") }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!granted) {
                Column(Modifier.padding(24.dp)) {
                    Text("需要读取本机视频/音频才能列文件。", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { permissionLauncher.launch(MediaLibrary.requiredPermissions()) }) {
                        Text("允许访问")
                    }
                }
                return@Scaffold
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("搜索文件或文件夹") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BrowseMode.entries.forEach { mode ->
                    FilterChip(
                        selected = browseMode == mode,
                        onClick = {
                            browseMode = mode
                            dirPath = ""
                            albumPath = null
                        },
                        label = { Text(mode.label) },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (browseMode != BrowseMode.ALBUMS || albumPath != null) {
                    IconButton(onClick = { gridView = false }) {
                        Icon(
                            Icons.Filled.ViewList,
                            contentDescription = "列表视图",
                            tint = if (!gridView) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { gridView = true }) {
                        Icon(
                            Icons.Filled.ViewModule,
                            contentDescription = "网格视图",
                            tint = if (gridView) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KindFilter.entries.forEach { entry ->
                    FilterChip(
                        selected = filter == entry,
                        onClick = { filter = entry },
                        label = { Text(entry.label) },
                    )
                }
                Spacer(Modifier.weight(1f))
                Box {
                    TextButton(onClick = { sortMenu = true }) {
                        Icon(Icons.Filled.Sort, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(sort.label)
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortMode.entries.forEach { entry ->
                            DropdownMenuItem(
                                text = { Text(entry.label) },
                                onClick = {
                                    sort = entry
                                    sortMenu = false
                                },
                            )
                        }
                    }
                }
                IconButton(onClick = { ascending = !ascending }) {
                    Icon(
                        if (ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                        contentDescription = if (ascending) "升序" else "降序",
                    )
                }
            }

            if (browseMode == BrowseMode.FOLDERS && dirPath.isNotBlank()) {
                TextButton(onClick = { dirPath = "" }) {
                    Text("全部文件夹")
                }
            }

            when {
                loading -> Text("正在扫描媒体库…", modifier = Modifier.padding(24.dp))
                browseMode == BrowseMode.RECENT -> RecentList(
                    recentOpened = recentOpened,
                    items = items,
                    onOpen = { media ->
                        selected = media
                    },
                )
                browseMode == BrowseMode.ALBUMS || albumPath != null -> {
                    if (albumPath != null) {
                        val albumItems = sortedFiles(items.filter { it.folder == albumPath })
                        if (albumItems.isEmpty()) {
                            EmptyHint("这个相册里没有匹配的文件。")
                        } else {
                            FileCollection(
                                items = albumItems,
                                gridView = gridView,
                                imageLoader = imageLoader,
                                favorites = favorites,
                                listState = listState,
                                gridState = gridState,
                                onToggleFavorite = onToggleFavorite,
                                onOpenPlaylist = { media ->
                                    selected = media
                                    showPlaylists = true
                                },
                                onClick = { openOrPick(it) },
                                selectionMode = pickMany,
                                selectedUris = chosen,
                                onLongClick = { enterSelection(it) },
                            )
                        }
                    } else if (query.isNotBlank()) {
                        val matches = sortedFiles(items)
                        if (matches.isEmpty()) {
                            EmptyHint("没有匹配的文件。")
                        } else {
                            FileCollection(
                                items = matches,
                                gridView = true,
                                imageLoader = imageLoader,
                                favorites = favorites,
                                listState = listState,
                                gridState = gridState,
                                onToggleFavorite = onToggleFavorite,
                                onOpenPlaylist = { media ->
                                    selected = media
                                    showPlaylists = true
                                },
                                onClick = { openOrPick(it) },
                                selectionMode = pickMany,
                                selectedUris = chosen,
                                onLongClick = { enterSelection(it) },
                            )
                        }
                    } else if (albums.isEmpty()) {
                        EmptyHint("还没有媒体文件。可以先用系统选择器，或把文件拷进手机。")
                    } else {
                        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                            albums.forEach { album ->
                                val preview = sortedFiles(items.filter { it.folder == album.first })
                                if (preview.isNotEmpty()) {
                                    item(key = "h:" + album.first) {
                                        AlbumHeader(
                                            name = album.first.substringAfterLast('/').ifBlank { album.first },
                                            count = preview.size,
                                            onOpenAll = { albumPath = album.first },
                                        )
                                    }
                                    item(key = "r:" + album.first) {
                                        LazyRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowItems(
                                                preview.take(20),
                                                key = { it.uri.toString() },
                                            ) { media ->
                                                AlbumThumb(
                                                    media = media,
                                                    imageLoader = imageLoader,
                                                    onClick = { openOrPick(media) },
                                                    selectionMode = pickMany,
                                                    selected = media.uri.toString() in chosen,
                                                    onLongClick = { enterSelection(media) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (subDirs.isEmpty() && currentFiles.isEmpty()) {
                        EmptyHint("这个文件夹里没有匹配的文件。")
                    } else if (gridView) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(subDirs, key = { "griddir:" + it.first }) { dir ->
                                GridFolder(
                                    name = dir.second,
                                    count = dir.third,
                                    onClick = { dirPath = dir.first },
                                )
                            }
                            items(currentFiles, key = { it.uri.toString() }) { media ->
                                GridCell(
                                    media = media,
                                    imageLoader = imageLoader,
                                    favorite = favorites.contains(media.uri.toString()),
                                    onClick = { openOrPick(media) },
                                    selectionMode = pickMany,
                                    selected = media.uri.toString() in chosen,
                                    onLongClick = { enterSelection(media) },
                                )
                            }
                        }
                    } else {
                        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                            items(subDirs, key = { "dir:" + it.first }) { dir ->
                                FolderRow(
                                    label = dir.second,
                                    countLabel = dir.third.toString() + " 个文件",
                                    cover = tree[dir.first]?.files
                                        ?.firstOrNull { !it.audioOnly }?.uri
                                        ?: tree[dir.first]?.files?.firstOrNull()?.uri,
                                    imageLoader = imageLoader,
                                    onClick = { dirPath = dir.first },
                                )
                            }
                            items(currentFiles, key = { it.uri.toString() }) { media ->
                                FileRow(
                                    media = media,
                                    imageLoader = imageLoader,
                                    favorite = favorites.contains(media.uri.toString()),
                                    onToggleFavorite = { onToggleFavorite(media) },
                                    onOpenPlaylist = {
                                        selected = media
                                        showPlaylists = true
                                    },
                                    onClick = { openOrPick(media) },
                                    selectionMode = pickMany,
                                    selected = media.uri.toString() in chosen,
                                    onLongClick = { enterSelection(media) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val media = selected
    if (media != null) {
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            DetailSheetContent(
                media = media,
                detail = detail,
                favorite = favorites.contains(media.uri.toString()),
                onToggleFavorite = { onToggleFavorite(media) },
                onShowPlaylists = { showPlaylists = true },
                onPlay = { onPlay(media); selected = null },
                onGenerate = { onGenerate(media); selected = null },
                onTrash = {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val pending = MediaStore.createTrashRequest(
                            context.contentResolver,
                            listOf(media.uri),
                            true,
                        )
                        trashLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                        selected = null
                    }
                },
                onDelete = {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val pending = MediaStore.createDeleteRequest(
                            context.contentResolver,
                            listOf(media.uri),
                        )
                        deleteLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                        selected = null
                    }
                },
                canDelete = Build.VERSION.SDK_INT >= 30,
            )
        }
    }

    if (showPlaylists && media != null) {
        PlaylistDialog(
            playlists = playlistNames,
            name = newPlaylistName,
            onNameChange = { newPlaylistName = it },
            onDismiss = { showPlaylists = false },
            onAdd = { playlist ->
                onAddToPlaylist(playlist.id, media)
                showPlaylists = false
            },
            onCreate = { name ->
                onCreatePlaylist(name, media)
                newPlaylistName = ""
                showPlaylists = false
            },
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(24.dp),
    )
}

@Composable
private fun FileCollection(
    items: List<LocalMedia>,
    gridView: Boolean,
    imageLoader: coil.ImageLoader,
    favorites: Set<String>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onToggleFavorite: (LocalMedia) -> Unit,
    onOpenPlaylist: (LocalMedia) -> Unit,
    onClick: (LocalMedia) -> Unit,
    selectionMode: Boolean = false,
    selectedUris: Set<String> = emptySet(),
    onLongClick: (LocalMedia) -> Unit = {},
) {
    if (gridView) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { it.uri.toString() }) { media ->
                GridCell(
                    media = media,
                    imageLoader = imageLoader,
                    favorite = favorites.contains(media.uri.toString()),
                    onClick = { onClick(media) },
                    selectionMode = selectionMode,
                    selected = media.uri.toString() in selectedUris,
                    onLongClick = { onLongClick(media) },
                )
            }
        }
    } else {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(items, key = { it.uri.toString() }) { media ->
                FileRow(
                    media = media,
                    imageLoader = imageLoader,
                    favorite = favorites.contains(media.uri.toString()),
                    onToggleFavorite = { onToggleFavorite(media) },
                    onOpenPlaylist = { onOpenPlaylist(media) },
                    onClick = { onClick(media) },
                    selectionMode = selectionMode,
                    selected = media.uri.toString() in selectedUris,
                    onLongClick = { onLongClick(media) },
                )
            }
        }
    }
}

@Composable
private fun RecentList(
    recentOpened: List<LibraryVideo>,
    items: List<LocalMedia>,
    onOpen: (LocalMedia) -> Unit,
) {
    if (recentOpened.isEmpty()) {
        Column(Modifier.padding(24.dp)) {
            Text(
                "这里只显示在本 App 打开过的文件，不会读取其他 App 的记录。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "播放或生成字幕后会自动记录；离开本 App 的操作不会出现在这里。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val byUri = items.associateBy { it.uri.toString() }
    LazyColumn(Modifier.fillMaxSize()) {
        items(recentOpened, key = { it.uri }) { entry ->
            val media = byUri[entry.uri]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 5.dp)
                    .defaultMinSize(minHeight = 60.dp)
                    .appCard(RoundedCornerShape(14.dp))
                    .clickable(enabled = media != null) { media?.let(onOpen) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (media == null) "文件已移动或不可访问" else "在本 App 打开过",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailSheetContent(
    media: LocalMedia,
    detail: MediaDetail?,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onShowPlaylists: () -> Unit,
    onPlay: () -> Unit,
    onGenerate: () -> Unit,
    onTrash: () -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
) {
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Text(
            media.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            (if (media.audioOnly) "音频" else "视频") + " · " +
                formatDuration(media.durationMs) + " · " + formatSize(media.sizeBytes) +
                (if (media.folder.isNotBlank()) " · " + media.folder else ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))

        if (detail == null) {
            Text(
                "读取详情…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            DetailRow(
                "编码",
                listOfNotNull(
                    detail.mime,
                    detail.width?.let { w -> detail.height?.let { h -> w.toString() + "×" + h } },
                    detail.frameRate?.toDoubleOrNull()?.let { String.format(Locale.US, "%.0f fps", it) },
                ).joinToString(" · ").ifBlank { "未报告" },
            )
            DetailRow("码率", detail.bitrateKbps?.let { it.toString() + " kbps" } ?: "未报告")
            if (media.audioOnly) {
                DetailRow("采样率", detail.sampleRate?.let { it.toString() + " Hz" } ?: "未报告")
            }
            DetailRow("大小", formatSize(media.sizeBytes))
            DetailRow("时长", formatDuration(media.durationMs))
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPlay) { Text("播放") }
            OutlinedButton(onClick = onGenerate) { Text("生成字幕") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onToggleFavorite) {
                Text(if (favorite) "取消收藏" else "收藏")
            }
            TextButton(onClick = onShowPlaylists) { Text("加入播放列表") }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = canDelete, onClick = onTrash) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("移到回收站")
            }
            TextButton(enabled = canDelete, onClick = onDelete) { Text("彻底删除") }
        }
        Text(
            "删除走系统确认：回收站保留 30 天；彻底删除不可恢复。" +
                " 移动/重命名需要先授权文件夹，下一批提供。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlaylistDialog(
    playlists: List<LibraryPlaylist>,
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (LibraryPlaylist) -> Unit,
    onCreate: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("加入播放列表") },
        text = {
            Column {
                if (playlists.isEmpty()) {
                    Text("还没有播放列表，下面新建一个。", style = MaterialTheme.typography.bodySmall)
                }
                playlists.forEach { playlist ->
                    TextButton(onClick = { onAdd(playlist) }) {
                        Text(playlist.name + "（" + playlist.uris.size + "）")
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    label = { Text("新建播放列表") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim()) }) {
                Text("新建并加入")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AlbumHeader(name: String, count: Int, onOpenAll: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                count.toString() + " 个文件",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onOpenAll) { Text("查看全部") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumThumb(
    media: LocalMedia,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .appCard(RoundedCornerShape(12.dp))
            .then(
                if (selected) {
                    Modifier.background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        RoundedCornerShape(12.dp),
                    )
                } else {
                    Modifier
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val thumb = thumbOrFolder(media)
            if (thumb == null) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            } else {
                AsyncImage(
                    model = thumb,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (selectionMode && selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "已选",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(22.dp),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(
                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                        RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    formatDuration(media.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            media.name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun FolderRow(
    label: String,
    countLabel: String,
    cover: Uri?,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .defaultMinSize(minHeight = 72.dp)
            .appCard(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                AsyncImage(
                    model = rememberThumb(cover),
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                countLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    media: LocalMedia,
    imageLoader: coil.ImageLoader,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onClick: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .defaultMinSize(minHeight = 64.dp)
            .appCard(RoundedCornerShape(14.dp))
            .then(
                if (selected) {
                    Modifier.background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        RoundedCornerShape(14.dp),
                    )
                } else {
                    Modifier
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = { onClick() })
            Spacer(Modifier.width(4.dp))
        }
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val thumb = thumbOrFolder(media)
            if (thumb == null) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            } else {
                AsyncImage(
                    model = thumb,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                media.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                formatDuration(media.durationMs) + " · " + formatSize(media.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!selectionMode) IconButton(onClick = onToggleFavorite) {
            Icon(
                if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (favorite) "取消收藏" else "收藏",
                tint = if (favorite) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!selectionMode) IconButton(onClick = onOpenPlaylist) {
            Icon(
                Icons.Filled.PlaylistAdd,
                contentDescription = "加入播放列表",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridCell(
    media: LocalMedia,
    imageLoader: coil.ImageLoader,
    favorite: Boolean,
    onClick: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .appCard(RoundedCornerShape(14.dp))
            .then(
                if (selected) {
                    Modifier.background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        RoundedCornerShape(14.dp),
                    )
                } else {
                    Modifier
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val thumb = thumbOrFolder(media)
            if (thumb == null) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            } else {
                AsyncImage(
                    model = thumb,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (selectionMode && selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "已选",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(24.dp),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(
                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                        RoundedCornerShape(6.dp),
                    )
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    formatDuration(media.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                )
                if (favorite) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            media.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GridFolder(name: String, count: Int, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .appCard(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(12.dp),
    ) {
        Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            count.toString() + " 个文件",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(70.dp),
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

internal fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

internal fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "未知大小"
    val gb = bytes / 1024.0 / 1024.0 / 1024.0
    if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
    val mb = bytes / 1024.0 / 1024.0
    if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}
