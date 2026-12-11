package com.musicbox.app

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import com.musicbox.app.data.FavoriteTrackEntity
import com.musicbox.app.data.MusicBoxDatabase
import com.musicbox.app.data.PlayHistoryEntity
import com.musicbox.app.data.PlaylistEntity
import com.musicbox.app.data.PlaylistTrackEntity

data class LocalTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val uri: android.net.Uri
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MusicBoxApp() }
    }
}

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private suspend fun scanLocalAudio(context: Context): List<LocalTrack> =
    withContext(Dispatchers.IO) {
        val result = mutableListOf<LocalTrack>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        context.contentResolver.query(
            collection, projection, selection, null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn) ?: "未知歌曲"
                val artist = cursor.getString(artistColumn)?.takeUnless { it == "<unknown>" } ?: "未知艺术家"
                val duration = cursor.getLong(durationColumn)
                val uri = ContentUris.withAppendedId(collection, id)
                result += LocalTrack(id, title, artist, duration, uri)
            }
        }
        result
    }

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun LocalTrack.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .build()
        )
        .build()

@Composable
private fun MusicBoxApp() {
    val context = LocalContext.current
    val database = remember { MusicBoxDatabase.get(context) }
    val libraryDao = remember(database) { database.musicLibraryDao() }
    val scope = rememberCoroutineScope()
    var favoriteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var favoriteTracks by remember { mutableStateOf(emptyList<FavoriteTrackEntity>()) }
    var playlists by remember { mutableStateOf(emptyList<PlaylistEntity>()) }
    var history by remember { mutableStateOf(emptyList<PlayHistoryEntity>()) }
    var selectedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var playlistTracks by remember { mutableStateOf(emptyList<PlaylistTrackEntity>()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(libraryDao) {
        favoriteIds = withContext(Dispatchers.IO) { libraryDao.getFavoriteIds().toSet() }
        launch { libraryDao.observeFavorites().collect { favoriteTracks = it } }
        launch { libraryDao.observePlaylists().collect { playlists = it } }
        launch { libraryDao.observeHistory(50).collect { history = it } }
    }
    LaunchedEffect(libraryDao, selectedPlaylist?.id) {
        val playlistId = selectedPlaylist?.id
        if (playlistId == null) {
            playlistTracks = emptyList()
        } else {
            libraryDao.observePlaylistTracks(playlistId).collect { playlistTracks = it }
        }
    }
    var player by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            { player = runCatching { future.get() }.getOrNull() },
            ContextCompat.getMainExecutor(context)
        )
        onDispose {
            MediaController.releaseFuture(future)
            player = null
        }
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var tracks by remember { mutableStateOf(emptyList<LocalTrack>()) }
    var selectedTrack by remember { mutableStateOf<LocalTrack?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED)
    }
    var isScanning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("扫描手机中的本地音乐即可开始播放") }

    DisposableEffect(player, tracks) {
        val activePlayer = player
        isPlaying = activePlayer?.isPlaying == true
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val item = mediaItem
                val track = tracks.find { it.id.toString() == item?.mediaId }
                if (item != null) {
                    val title = track?.title ?: item.mediaMetadata.title?.toString() ?: "未知歌曲"
                    val artist = track?.artist ?: item.mediaMetadata.artist?.toString() ?: "未知艺术家"
                    val itemUri = track?.uri ?: item.localConfiguration?.uri ?: android.net.Uri.EMPTY
                    val uri = itemUri.toString()
                    val trackId = track?.id ?: item.mediaId.toLongOrNull() ?: item.mediaId.hashCode().toLong()
                    selectedTrack = LocalTrack(trackId, title, artist, track?.durationMs ?: 0L, itemUri)
                    scope.launch {
                        libraryDao.addHistory(
                            PlayHistoryEntity(
                                trackId = trackId,
                                title = title,
                                artist = artist,
                                uri = uri,
                                durationMs = track?.durationMs ?: 0L
                            )
                        )
                    }
                }
            }
        }
        activePlayer?.addListener(listener)
        onDispose { activePlayer?.removeListener(listener) }
    }

    val scan: () -> Unit = {
        isScanning = true
        message = "正在扫描音乐文件…"
    }
    val playTrack: (LocalTrack) -> Unit = { track ->
        selectedTrack = track
        player?.let { activePlayer ->
            val startIndex = tracks.indexOfFirst { it.id == track.id }
            if (startIndex >= 0) {
                activePlayer.setMediaItems(tracks.map { it.toMediaItem() }, startIndex, 0L)
            } else {
                activePlayer.setMediaItem(track.toMediaItem())
            }
            activePlayer.prepare()
            activePlayer.play()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) scan() else message = "需要允许读取音频文件，才能显示本地音乐"
    }

    LaunchedEffect(isScanning) {
        if (isScanning) {
            try {
                tracks = scanLocalAudio(context)
                message = if (tracks.isEmpty()) "没有找到本地音乐，请确认手机中已有音频文件" else "已找到 ${tracks.size} 首歌曲"
            } catch (error: Exception) {
                message = "扫描失败：${error.localizedMessage ?: "未知错误"}"
            } finally {
                isScanning = false
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "本地音乐") },
                        label = { Text("本地音乐") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.MusicNote, contentDescription = "在线音乐") },
                        label = { Text("在线音乐") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Person, contentDescription = "我的") },
                        label = { Text("我的") }
                    )
                }
            }
        ) { padding ->
            when (selectedTab) {
                0 -> LocalMusicPage(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    tracks = tracks,
                    selectedTrack = selectedTrack,
                    isPlaying = isPlaying,
                    isScanning = isScanning,
                    message = message,
                    favoriteIds = favoriteIds,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onToggleFavorite = { track ->
                        scope.launch {
                            if (track.id in favoriteIds) {
                                libraryDao.removeFavorite(track.id)
                                favoriteIds = favoriteIds - track.id
                            } else {
                                libraryDao.addFavorite(FavoriteTrackEntity(track.id, track.title, track.artist, track.uri.toString(), track.durationMs))
                                favoriteIds = favoriteIds + track.id
                            }
                        }
                    },
                    onScan = {
                        if (hasPermission) scan() else permissionLauncher.launch(audioPermission())
                    },
                    onTogglePlayback = {
                        if (player?.isPlaying == true) {
                            player?.pause()
                        } else {
                            player?.play()
                        }
                    },
                    onPrevious = { player?.seekToPreviousMediaItem() },
                    onNext = { player?.seekToNextMediaItem() },
                    onSelectTrack = playTrack
                )
                1 -> OnlineMusicPage(Modifier.fillMaxSize().padding(padding))
                else -> MyMusicPage(
                    Modifier.fillMaxSize().padding(padding), tracks.size, selectedTrack,
                    favoriteCount = favoriteIds.size, playlists = playlists, history = history,
                    favoriteTracks = favoriteTracks,
                    playlistTracks = playlistTracks,
                    selectedPlaylist = selectedPlaylist,
                    onCreatePlaylist = { name ->
                        scope.launch {
                            val newId = libraryDao.createPlaylist(PlaylistEntity(name = name))
                            selectedPlaylist = PlaylistEntity(id = newId, name = name)
                        }
                    },
                    onSelectPlaylist = { selectedPlaylist = it },
                    onDeletePlaylist = { playlist ->
                        scope.launch {
                            libraryDao.deletePlaylist(playlist.id)
                            if (selectedPlaylist?.id == playlist.id) selectedPlaylist = null
                        }
                    },
                    onAddCurrentToPlaylist = { playlistId ->
                        selectedTrack?.let { track ->
                            scope.launch {
                                libraryDao.addTrackToPlaylist(
                                    PlaylistTrackEntity(playlistId, track.id, track.title, track.artist, track.uri.toString(), track.durationMs)
                                )
                            }
                        }
                    },
                    onRemoveFromPlaylist = { playlistId, trackId ->
                        scope.launch { libraryDao.removeTrackFromPlaylist(playlistId, trackId) }
                    },
                    onClearHistory = { scope.launch { libraryDao.clearHistory() } },
                    onPlayTrack = playTrack
                )
            }
        }
    }
}

@Composable
private fun LocalMusicPage(
    modifier: Modifier,
    tracks: List<LocalTrack>,
    selectedTrack: LocalTrack?,
    isPlaying: Boolean,
    isScanning: Boolean,
    message: String,
    favoriteIds: Set<Long>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onToggleFavorite: (LocalTrack) -> Unit,
    onScan: () -> Unit,
    onTogglePlayback: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectTrack: (LocalTrack) -> Unit
) {
    val visibleTracks = tracks.filter {
        searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) || it.artist.contains(searchQuery, ignoreCase = true)
    }
    Column(
        modifier.padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("MusicBox", style = MaterialTheme.typography.headlineLarge)
        Text("把音乐留在自己的手机里", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("本地音乐", style = MaterialTheme.typography.titleLarge)
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onScan, enabled = !isScanning, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isScanning) "扫描中…" else if (tracks.isEmpty()) "扫描手机音乐" else "重新扫描")
                }
            }
        }
        selectedTrack?.let { track ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onPrevious) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "上一首")
                    }
                    IconButton(onClick = onTogglePlayback) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isPlaying) "暂停" else "播放")
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = "下一首")
                    }
                }
            }
        }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("搜索本地歌曲") }
        )
        Text("歌曲列表（${visibleTracks.size}/${tracks.size}）", style = MaterialTheme.typography.titleMedium)
        if (tracks.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("扫描后，手机中的歌曲会显示在这里", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(visibleTracks, key = { it.id }) { track ->
                    ListItem(
                        headlineContent = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${track.artist} · ${formatDuration(track.durationMs)}", maxLines = 1) },
                        leadingContent = { Icon(Icons.Default.MusicNote, contentDescription = null) },
                        trailingContent = {
                            IconButton(onClick = { onToggleFavorite(track) }) {
                                Icon(
                                    if (track.id in favoriteIds) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = if (track.id in favoriteIds) "取消收藏" else "收藏"
                                )
                            }
                        },
                        modifier = Modifier.clickable { onSelectTrack(track) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun OnlineMusicPage(modifier: Modifier = Modifier) {
    Column(
        modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("在线音乐", style = MaterialTheme.typography.headlineLarge)
        Text("音乐平台", style = MaterialTheme.typography.titleMedium)
        listOf("网易云音乐", "QQ 音乐", "酷狗音乐", "酷我音乐", "Apple Music").forEach { source ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(source, style = MaterialTheme.typography.titleMedium)
                        Text("接入开发中，当前暂不可搜索和播放", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text(
            "说明：平台接口和播放授权完成接入后，将在这里提供搜索与播放功能。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MyMusicPage(
    modifier: Modifier = Modifier,
    localTrackCount: Int,
    currentTrack: LocalTrack?,
    favoriteCount: Int,
    playlists: List<PlaylistEntity>,
    history: List<PlayHistoryEntity>,
    favoriteTracks: List<FavoriteTrackEntity>,
    playlistTracks: List<PlaylistTrackEntity>,
    selectedPlaylist: PlaylistEntity?,
    onCreatePlaylist: (String) -> Unit,
    onSelectPlaylist: (PlaylistEntity) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onAddCurrentToPlaylist: (Long) -> Unit,
    onRemoveFromPlaylist: (Long, Long) -> Unit,
    onClearHistory: () -> Unit,
    onPlayTrack: (LocalTrack) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var draftPlaylistName by remember { mutableStateOf("") }
    Column(
        modifier.padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("我的", style = MaterialTheme.typography.headlineLarge)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("音乐库", style = MaterialTheme.typography.titleMedium)
                Text("本地歌曲：${localTrackCount} 首")
                Text("已收藏：${favoriteCount} 首")
                Text("歌单：${playlists.size} 个")
                Text("播放历史：${history.size} 条")
                Text("当前播放：${currentTrack?.title ?: "暂无"}")
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("我的收藏", style = MaterialTheme.typography.titleMedium)
                if (favoriteTracks.isEmpty()) Text("还没有收藏歌曲", style = MaterialTheme.typography.bodySmall)
                favoriteTracks.take(20).forEach { track ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            onPlayTrack(LocalTrack(track.trackId, track.title, track.artist, track.durationMs, android.net.Uri.parse(track.uri)))
                        }) { Icon(Icons.Default.PlayArrow, contentDescription = "播放收藏歌曲") }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("我的歌单", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { draftPlaylistName = ""; showCreateDialog = true }) { Text("＋ 创建") }
                }
                if (playlists.isEmpty()) Text("创建歌单，整理喜欢的音乐", style = MaterialTheme.typography.bodySmall)
                playlists.forEach { playlist ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${if (selectedPlaylist?.id == playlist.id) "▶ " else "♫ "}${playlist.name}",
                            modifier = Modifier.weight(1f).clickable { onSelectPlaylist(playlist) },
                            color = if (selectedPlaylist?.id == playlist.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = { onDeletePlaylist(playlist) }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除歌单")
                        }
                    }
                }
                selectedPlaylist?.let { playlist ->
                    HorizontalDivider()
                    Text(playlist.name, style = MaterialTheme.typography.titleSmall)
                    Button(
                        onClick = { onAddCurrentToPlaylist(playlist.id) },
                        enabled = currentTrack != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (currentTrack == null) "先播放一首歌曲再添加" else "将当前播放歌曲加入歌单") }
                    if (playlistTracks.isEmpty()) Text("歌单还是空的", style = MaterialTheme.typography.bodySmall)
                    playlistTracks.forEach { track ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                onPlayTrack(LocalTrack(track.trackId, track.title, track.artist, track.durationMs, android.net.Uri.parse(track.uri)))
                            }) { Icon(Icons.Default.PlayArrow, contentDescription = "播放歌单歌曲") }
                            IconButton(onClick = { onRemoveFromPlaylist(playlist.id, track.trackId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "从歌单移除")
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("最近播放", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (history.isNotEmpty()) TextButton(onClick = onClearHistory) { Text("清空") }
                }
                history.take(20).forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(entry.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            onPlayTrack(LocalTrack(entry.trackId, entry.title, entry.artist, entry.durationMs, android.net.Uri.parse(entry.uri)))
                        }) { Icon(Icons.Default.PlayArrow, contentDescription = "重新播放") }
                    }
                }
                if (history.isEmpty()) Text("暂无播放记录", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("下载管理", style = MaterialTheme.typography.titleMedium)
                    Text("功能开发中", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("缓存与设置", style = MaterialTheme.typography.titleMedium)
                Text("智能缓存、音质选择和存储设置将在后续版本开放。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("MusicBox Android · 测试版本", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("创建歌单") },
            text = {
                OutlinedTextField(
                    value = draftPlaylistName,
                    onValueChange = { draftPlaylistName = it },
                    singleLine = true,
                    label = { Text("歌单名称") }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = draftPlaylistName.isNotBlank(),
                    onClick = {
                        onCreatePlaylist(draftPlaylistName.trim())
                        showCreateDialog = false
                    }
                ) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("取消") } }
        )
    }
}
