package com.baratovfk.pixeltune

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Color as AndroidColor
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val uri: Uri,
    val dateAdded: Long,
    val folder: String,
    val albumId: Long? = null
)

private enum class AppView { PLAYER, LIBRARY }

class MainActivity : ComponentActivity() {
    private var songs by mutableStateOf<List<Song>>(emptyList())
    private var permissionGranted by mutableStateOf(false)
    private var isPlayingState by mutableStateOf(false)
    private var currentIndexState by mutableStateOf(0)
    private lateinit var player: MediaController
    private lateinit var audioPlayer: ExoPlayer
    private lateinit var prefs: SharedPreferences
    private var equalizer: Equalizer? = null

    private var isShuffleEnabled by mutableStateOf(false)
    private var repeatModeState by mutableStateOf(Player.REPEAT_MODE_OFF)
    private var favorites = mutableStateOf(setOf<Long>())
    private var sleepTimer: CountDownTimer? = null
    private var sleepTimerMinutesLeft by mutableStateOf(0)

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == FavoritesStore.KEY_FAVORITES) {
            favorites.value = FavoritesStore.getFavorites(this)
        }
    }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) loadSongs()
        requestNotificationPermissionIfNeeded()
    }

    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        // System handles notification permission result.
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        prefs = FavoritesStore.prefs(this)
        favorites.value = FavoritesStore.getFavorites(this)
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)

        // Connect to the MediaSessionService instead of controlling its player directly.
        // The controller binding keeps the service/session alive and lets Media3 publish controls.
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture.addListener({
            try {
                player = controllerFuture.get()
                audioPlayer = PlaybackService.sharedPlayer
                    ?: throw IllegalStateException("PlaybackService player was not created")
                isPlayingState = player.isPlaying
                currentIndexState = player.currentMediaItemIndex.coerceAtLeast(0)
                isShuffleEnabled = player.shuffleModeEnabled
                repeatModeState = player.repeatMode

                player.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        isPlayingState = isPlaying
                        notifyWidgetUpdate(
                            PixelTuneWidget.buildState(this@MainActivity, player.currentMediaItem, isPlaying)
                        )
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        currentIndexState = player.currentMediaItemIndex.coerceAtLeast(0)
                        saveCurrentTrackForWidget()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        currentIndexState = player.currentMediaItemIndex.coerceAtLeast(0)
                        isPlayingState = player.isPlaying
                        saveCurrentTrackForWidget()
                    }
                })
                setupPlayerUi()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun saveCurrentTrackForWidget() {
        val current = songs.getOrNull(currentIndexState) ?: return
        FavoritesStore.saveLastTrack(this, current.id, current.title, current.artist)
        notifyWidgetUpdate(
            WidgetState(
                trackId = current.id,
                title = current.title,
                artist = current.artist,
                isPlaying = player.isPlaying,
                isFavorite = current.id in favorites.value
            )
        )
    }

    private fun notifyWidgetUpdate(state: WidgetState? = null) {
        val targetState = state ?: if (::player.isInitialized) {
            PixelTuneWidget.buildState(this, player.currentMediaItem, player.isPlaying)
        } else {
            null
        }
        lifecycleScope.launch {
            try {
                PixelTuneWidget.syncAll(this@MainActivity, targetState)
            } catch (_: Exception) {
            }
        }
    }

    private fun setupPlayerUi() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        permissionGranted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        if (permissionGranted) {
            loadSongs()
            requestNotificationPermissionIfNeeded()
        } else {
            permissionLauncher.launch(permission)
        }

        setContent {
            PixelTuneApp(
                songs = songs,
                player = player,
                currentIndex = currentIndexState,
                isPlaying = isPlayingState,
                favorites = favorites.value,
                isShuffle = isShuffleEnabled,
                repeatMode = repeatModeState,
                sleepTimerMinutes = sleepTimerMinutesLeft,
                onPlay = { index ->
                    if (index in songs.indices) {
                        player.seekTo(index, 0)
                        player.prepare()
                        player.play()
                        initEqualizer()
                        val s = songs[index]
                        FavoritesStore.saveLastTrack(this, s.id, s.title, s.artist)
                        notifyWidgetUpdate(
                            WidgetState(
                                trackId = s.id,
                                title = s.title,
                                artist = s.artist,
                                isPlaying = true,
                                isFavorite = s.id in favorites.value
                            )
                        )
                    }
                },
                onToggle = {
                    if (songs.isNotEmpty()) {
                        if (player.isPlaying) player.pause() else {
                            if (player.playbackState == Player.STATE_IDLE) player.prepare()
                            player.play()
                            initEqualizer()
                        }
                    }
                },
                onNext = {
                    if (songs.isNotEmpty()) {
                        if (player.hasNextMediaItem()) {
                            player.seekToNextMediaItem()
                        } else {
                            player.seekTo(0, 0)
                        }
                        if (!player.isPlaying) player.play()
                        initEqualizer()
                    }
                },
                onPrevious = {
                    if (songs.isNotEmpty()) {
                        if (player.currentPosition > 3_000L) {
                            player.seekTo(0, 0)
                        } else if (player.hasPreviousMediaItem()) {
                            player.seekToPreviousMediaItem()
                        } else {
                            player.seekTo(songs.lastIndex, 0)
                        }
                        if (!player.isPlaying) player.play()
                        initEqualizer()
                    }
                },
                onToggleFavorite = { id -> toggleFavorite(id) },
                onToggleShuffle = {
                    isShuffleEnabled = !isShuffleEnabled
                    player.shuffleModeEnabled = isShuffleEnabled
                },
                onToggleRepeat = {
                    repeatModeState = when (repeatModeState) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    player.repeatMode = repeatModeState
                },
                onSetSleepTimer = { minutes -> startSleepTimer(minutes) },
                equalizer = equalizer,
                onRequestPermission = {
                    if (!permissionGranted) permissionLauncher.launch(permission)
                    else {
                        ArtworkLoader.clearMissing()
                        loadSongs()
                    }
                }
            )
        }
    }

    private fun toggleFavorite(id: Long) {
        favorites.value = FavoritesStore.toggleFavorite(this, id)
        notifyWidgetUpdate()
    }

    private fun initEqualizer() {
        try {
            if (equalizer == null && audioPlayer.audioSessionId != AudioEffect.ERROR_BAD_VALUE) {
                equalizer = Equalizer(0, audioPlayer.audioSessionId).apply {
                    enabled = true
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun startSleepTimer(minutes: Int) {
        sleepTimer?.cancel()
        if (minutes <= 0) {
            sleepTimerMinutesLeft = 0
            return
        }
        sleepTimerMinutesLeft = minutes
        sleepTimer = object : CountDownTimer((minutes * 60 * 1000).toLong(), 60_000L) {
            override fun onTick(millisUntilFinished: Long) {
                sleepTimerMinutesLeft = (millisUntilFinished / 60_000L).toInt() + 1
            }

            override fun onFinish() {
                player.pause()
                sleepTimerMinutesLeft = 0
            }
        }.start()
    }

    private fun loadSongs() {
        val found = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.RELATIVE_PATH,
                MediaStore.Audio.Media.ALBUM_ID
            )
        } else {
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.ALBUM_ID
            )
        }
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sort = "${MediaStore.Audio.Media.TITLE} ASC"
        val cursor: Cursor? = contentResolver.query(collection, projection, selection, null, sort)
        cursor?.use {
            val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val dateAddedCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val albumIdCol = it.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
            val folderCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                it.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }
            while (it.moveToNext()) {
                val id = it.getLong(idCol)
                val title = it.getString(titleCol)?.takeIf { t -> t.isNotBlank() } ?: "Без названия"
                val artist = it.getString(artistCol)?.takeIf { a -> a.isNotBlank() && a != "<unknown>" }
                    ?: "Неизвестный исполнитель"
                val folder = if (folderCol >= 0) {
                    (it.getString(folderCol) ?: "Музыка").trimEnd('/').ifBlank { "Корень хранилища" }
                } else {
                    "Музыка"
                }
                val albumId = if (albumIdCol >= 0 && !it.isNull(albumIdCol)) it.getLong(albumIdCol) else null
                found += Song(
                    id = id,
                    title = title,
                    artist = artist,
                    uri = ContentUris.withAppendedId(collection, id),
                    dateAdded = it.getLong(dateAddedCol),
                    folder = folder,
                    albumId = albumId
                )
            }
        }
        songs = found

        // Replace the playlist as one operation so MediaController and MediaSession
        // always share the complete queue for automatic track transitions.
        val mediaItems = found.map { song ->
            val metadata = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .build()
            MediaItem.Builder()
                .setMediaId(song.id.toString())
                .setUri(song.uri)
                .setMediaMetadata(metadata)
                .build()
        }

        val currentMediaId = player.currentMediaItem?.mediaId
        val wasPlaying = player.isPlaying
        val keepPosition = player.currentPosition
        player.setMediaItems(mediaItems)
        if (mediaItems.isNotEmpty()) {
            val existingIdx = if (currentMediaId != null) {
                found.indexOfFirst { it.id.toString() == currentMediaId }
            } else {
                -1
            }
            if (existingIdx >= 0) {
                player.seekTo(existingIdx, keepPosition)
                currentIndexState = existingIdx
            } else {
                currentIndexState = 0
                val first = found.first()
                FavoritesStore.saveLastTrack(this, first.id, first.title, first.artist)
            }
            player.prepare()
            if (wasPlaying) player.play()
        }
        notifyWidgetUpdate()
    }

    override fun onDestroy() {
        if (::prefs.isInitialized) {
            prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        }
        sleepTimer?.cancel()
        equalizer?.release()
        // Release only the controller. PlaybackService owns the ExoPlayer.
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }
}

@Composable
private fun PixelTuneApp(
    songs: List<Song>,
    player: Player,
    currentIndex: Int,
    isPlaying: Boolean,
    favorites: Set<Long>,
    isShuffle: Boolean,
    repeatMode: Int,
    sleepTimerMinutes: Int,
    onPlay: (Int) -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    equalizer: Equalizer?,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    var viewMode by remember { mutableStateOf(AppView.PLAYER) }
    var tab by remember { mutableStateOf("Музыка") }
    var searchQuery by remember { mutableStateOf("") }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf("Название") }
    var showSortMenu by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val folders = remember(songs) { songs.map { it.folder }.distinct().sorted() }

    LaunchedEffect(player, isPlaying, currentIndex) {
        while (true) {
            val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            val pos = player.currentPosition.coerceAtLeast(0L)
            durationMs = dur
            if (!isScrubbing) {
                positionMs = pos
                progress = if (dur > 0L) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
            }
            delay(300)
        }
    }

    val filteredSongs = remember(songs, searchQuery, selectedFolder, sortOrder) {
        songs.filter {
            (it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                it.folder.contains(searchQuery, ignoreCase = true)) &&
                (selectedFolder == null || it.folder == selectedFolder)
        }.let { list ->
            when (sortOrder) {
                "Исполнитель" -> list.sortedWith(compareBy<Song> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
                "Недавно добавленные" -> list.sortedByDescending { it.dateAdded }
                else -> list.sortedWith(compareBy<Song> { it.title.lowercase() })
            }
        }
    }
    val visibleSongs = if (tab == "Избранное") filteredSongs.filter { it.id in favorites } else filteredSongs
    val currentSong = songs.getOrNull(currentIndex)
    val currentArtwork = rememberSongArtwork(context = context, song = currentSong, sizePx = 640)

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = PtColors.TextPrimary,
            secondary = PtColors.LedGreen,
            background = PtColors.BackgroundMid,
            surface = PtColors.Surface,
            onPrimary = PtColors.BackgroundBottom,
            onBackground = PtColors.TextPrimary,
            onSurface = PtColors.TextPrimary
        )
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = Color(0xFF232427),
                    drawerContentColor = PtColors.TextPrimary
                ) {
                    Spacer(Modifier.height(28.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isPlaying) PtColors.LedGreen else PtColors.LedOff)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "PIXELTUNE",
                            color = PtColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 3.sp
                        )
                    }
                    Text(
                        text = "БИБЛИОТЕКА",
                        color = PtColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                    )
                    val drawerColors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = Color.White.copy(alpha = 0.09f),
                        unselectedContainerColor = Color.Transparent,
                        selectedTextColor = PtColors.TextPrimary,
                        unselectedTextColor = PtColors.TextSecondary,
                        selectedIconColor = PtColors.LedGreen,
                        unselectedIconColor = PtColors.TextSecondary
                    )
                    NavigationDrawerItem(
                        label = { Text("Проигрыватель") },
                        selected = viewMode == AppView.PLAYER,
                        onClick = {
                            viewMode = AppView.PLAYER
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(Icons.Default.Album, null) },
                        colors = drawerColors,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Вся музыка") },
                        selected = viewMode == AppView.LIBRARY && tab == "Музыка" && selectedFolder == null,
                        onClick = {
                            tab = "Музыка"
                            selectedFolder = null
                            viewMode = AppView.LIBRARY
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(Icons.Default.LibraryMusic, null) },
                        badge = { Text(songs.size.toString(), color = PtColors.TextMuted, fontSize = 11.sp) },
                        colors = drawerColors,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Избранное") },
                        selected = viewMode == AppView.LIBRARY && tab == "Избранное",
                        onClick = {
                            tab = "Избранное"
                            selectedFolder = null
                            viewMode = AppView.LIBRARY
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(Icons.Default.Favorite, null) },
                        badge = { Text(favorites.size.toString(), color = PtColors.TextMuted, fontSize = 11.sp) },
                        colors = drawerColors,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Очередь воспроизведения") },
                        selected = false,
                        onClick = {
                            tab = "Музыка"
                            selectedFolder = null
                            viewMode = AppView.LIBRARY
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(Icons.Default.QueueMusic, null) },
                        colors = drawerColors,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        color = PtColors.Divider
                    )
                    Text(
                        text = "ПАПКИ УСТРОЙСТВА",
                        color = PtColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        itemsIndexed(folders, key = { _, folder -> folder }) { _, folder ->
                            NavigationDrawerItem(
                                label = {
                                    Text(
                                        folder.substringAfterLast('/').ifBlank { folder },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                selected = selectedFolder == folder,
                                onClick = {
                                    tab = "Музыка"
                                    selectedFolder = folder
                                    viewMode = AppView.LIBRARY
                                    scope.launch { drawerState.close() }
                                },
                                icon = { Icon(Icons.Default.Folder, null) },
                                badge = {
                                    Text(
                                        songs.count { it.folder == folder }.toString(),
                                        color = PtColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = drawerColors,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        ) {
            MatteGraphiteBackground {
                AnimatedContent(
                    targetState = viewMode,
                    transitionSpec = {
                        if (targetState == AppView.LIBRARY) {
                            (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut()
                        } else {
                            fadeIn() togetherWith (fadeOut() + slideOutVertically { it / 12 })
                        }
                    },
                    label = "screenTransition"
                ) { mode ->
                    when (mode) {
                        AppView.PLAYER -> NowPlayingTurntableScreen(
                            song = currentSong,
                            artwork = currentArtwork,
                            isPlaying = isPlaying,
                            isFavorite = currentSong != null && currentSong.id in favorites,
                            isShuffle = isShuffle,
                            repeatMode = repeatMode,
                            sleepTimerMinutes = sleepTimerMinutes,
                            progress = progress,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            onScrubChange = { newProgress ->
                                isScrubbing = true
                                progress = newProgress
                                if (durationMs > 0L) positionMs = (newProgress * durationMs).toLong()
                            },
                            onScrubFinished = {
                                isScrubbing = false
                                if (durationMs > 0L) player.seekTo((progress * durationMs).toLong())
                            },
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onOpenLibrary = { viewMode = AppView.LIBRARY },
                            onOpenEqualizer = { showEqualizerDialog = true },
                            onOpenSleepTimer = { showSleepTimerDialog = true },
                            onToggle = onToggle,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onToggleFavorite = { currentSong?.let { onToggleFavorite(it.id) } },
                            onToggleShuffle = onToggleShuffle,
                            onToggleRepeat = onToggleRepeat
                        )

                        AppView.LIBRARY -> LibraryScreen(
                            context = context,
                            songs = songs,
                            visibleSongs = visibleSongs,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            tab = tab,
                            selectedFolder = selectedFolder,
                            searchQuery = searchQuery,
                            sortOrder = sortOrder,
                            showSortMenu = showSortMenu,
                            favorites = favorites,
                            sleepTimerMinutes = sleepTimerMinutes,
                            progress = progress,
                            onTabChange = { tab = it },
                            onSearchChange = { searchQuery = it },
                            onToggleSortMenu = { showSortMenu = it },
                            onSortOrderChange = {
                                sortOrder = it
                                showSortMenu = false
                            },
                            onClearFolder = { selectedFolder = null },
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onBackToPlayer = { viewMode = AppView.PLAYER },
                            onOpenEqualizer = { showEqualizerDialog = true },
                            onOpenSleepTimer = { showSleepTimerDialog = true },
                            onRefresh = onRequestPermission,
                            onPlaySong = { realIndex ->
                                onPlay(realIndex)
                                viewMode = AppView.PLAYER
                            },
                            onToggle = onToggle,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onToggleFavorite = onToggleFavorite
                        )
                    }
                }
            }
        }

        if (showEqualizerDialog) {
            EqualizerDialog(
                equalizer = equalizer,
                onDismiss = { showEqualizerDialog = false }
            )
        }

        if (showSleepTimerDialog) {
            SleepTimerDialog(
                sleepTimerMinutes = sleepTimerMinutes,
                onSelect = { mins ->
                    onSetSleepTimer(mins)
                    showSleepTimerDialog = false
                },
                onDismiss = { showSleepTimerDialog = false }
            )
        }
    }
}

@Composable
private fun NowPlayingTurntableScreen(
    song: Song?,
    artwork: android.graphics.Bitmap?,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isShuffle: Boolean,
    repeatMode: Int,
    sleepTimerMinutes: Int,
    progress: Float,
    positionMs: Long,
    durationMs: Long,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimal translucent top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Меню",
                        tint = PtColors.TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onOpenLibrary) {
                    Icon(
                        imageVector = Icons.Default.LibraryMusic,
                        contentDescription = "Библиотека",
                        tint = PtColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sleepTimerMinutes > 0) {
                    Text(
                        text = "${sleepTimerMinutes}м",
                        color = PtColors.LedGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                }
                IconButton(onClick = onOpenSleepTimer) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Таймер сна",
                        tint = if (sleepTimerMinutes > 0) PtColors.LedGreen else PtColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onOpenEqualizer) {
                    Icon(
                        imageVector = Icons.Default.Equalizer,
                        contentDescription = "Эквалайзер",
                        tint = PtColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Hero Vinyl Turntable (dominant visual, cropped off left edge like the reference)
        VinylTurntable(
            artwork = artwork,
            songTitle = song?.title ?: "PixelTune",
            isPlaying = isPlaying,
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable(onClick = onToggle)
        )

        // Track title, artist, subtle utility icons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song?.title ?: "Выберите трек",
                        color = PtColors.TextPrimary,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = song?.artist ?: "Нажмите на библиотеку",
                        color = PtColors.TextSecondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (song != null) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Избранное",
                            tint = if (isFavorite) PtColors.FavoriteRed else PtColors.TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Subtle hairline progress scrubber
            Slider(
                value = progress,
                onValueChange = onScrubChange,
                onValueChangeFinished = onScrubFinished,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = PtColors.TextPrimary,
                    activeTrackColor = PtColors.TextPrimary.copy(alpha = 0.85f),
                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTime(positionMs),
                    color = PtColors.TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Перемешать",
                            tint = if (isShuffle) PtColors.LedGreen else PtColors.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleRepeat,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Default.RepeatOne
                            } else {
                                Icons.Default.Repeat
                            },
                            contentDescription = "Повтор",
                            tint = if (repeatMode != Player.REPEAT_MODE_OFF) PtColors.LedGreen else PtColors.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = formatTime(durationMs),
                    color = PtColors.TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp
                )
            }

            Spacer(Modifier.height(20.dp))

            // Tactile hardware pill buttons matching the reference photo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 26.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                HardwarePillButton(
                    onClick = if (song != null) onToggle else onOpenLibrary,
                    buttonWidth = 74.dp,
                    buttonHeight = 30.dp,
                    label = if (isPlaying) "PAUSE" else "PLAY",
                    showLed = true,
                    ledActive = isPlaying,
                    ledColor = PtColors.LedGreen
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    HardwarePillButton(
                        onClick = onPrevious,
                        buttonWidth = 60.dp,
                        buttonHeight = 30.dp,
                        icon = Icons.Default.SkipPrevious,
                        contentDescription = "Предыдущий трек"
                    )
                    HardwarePillButton(
                        onClick = onNext,
                        buttonWidth = 60.dp,
                        buttonHeight = 30.dp,
                        icon = Icons.Default.SkipNext,
                        contentDescription = "Следующий трек"
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    context: android.content.Context,
    songs: List<Song>,
    visibleSongs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    tab: String,
    selectedFolder: String?,
    searchQuery: String,
    sortOrder: String,
    showSortMenu: Boolean,
    favorites: Set<Long>,
    sleepTimerMinutes: Int,
    progress: Float,
    onTabChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleSortMenu: (Boolean) -> Unit,
    onSortOrderChange: (String) -> Unit,
    onClearFolder: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackToPlayer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onRefresh: () -> Unit,
    onPlaySong: (Int) -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(Icons.Default.Menu, contentDescription = "Меню", tint = PtColors.TextPrimary)
                }
                Column {
                    Text(
                        text = "PIXELTUNE",
                        color = PtColors.TextMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.4.sp
                    )
                    Text(
                        text = selectedFolder?.substringAfterLast('/')
                            ?: if (tab == "Избранное") "Избранное" else "Библиотека",
                        color = PtColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenEqualizer) {
                    Icon(Icons.Default.Equalizer, contentDescription = "Эквалайзер", tint = PtColors.TextSecondary)
                }
                IconButton(onClick = onOpenSleepTimer) {
                    Icon(
                        Icons.Default.Timer,
                        contentDescription = "Таймер сна",
                        tint = if (sleepTimerMinutes > 0) PtColors.LedGreen else PtColors.TextSecondary
                    )
                }
                IconButton(onClick = onBackToPlayer) {
                    Icon(Icons.Default.Album, contentDescription = "К проигрывателю", tint = PtColors.TextPrimary)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 18.dp)
        ) {
            // Segmented control pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(PtColors.SurfaceRecessed)
                    .border(0.75.dp, PtColors.Divider, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Музыка" to "Все треки (${songs.size})", "Избранное" to "Избранное (${favorites.size})")
                    .forEach { (key, label) ->
                        val selected = tab == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) PtColors.SurfaceElevated else Color.Transparent
                                )
                                .then(
                                    if (selected) Modifier.border(
                                        0.75.dp,
                                        PtColors.BorderLight.copy(alpha = 0.6f),
                                        RoundedCornerShape(10.dp)
                                    ) else Modifier
                                )
                                .clickable { onTabChange(key) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) PtColors.TextPrimary else PtColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
            }

            if (selectedFolder != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PtColors.Surface)
                        .border(0.75.dp, PtColors.Divider, RoundedCornerShape(50))
                        .clickable(onClick = onClearFolder)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Folder, null, tint = PtColors.LedGreen, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = selectedFolder.substringAfterLast('/'),
                        color = PtColors.TextPrimary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Default.Close, "Сбросить папку", tint = PtColors.TextSecondary, modifier = Modifier.size(14.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Поиск треков...", color = PtColors.TextMuted, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = PtColors.TextMuted, modifier = Modifier.size(20.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, "Очистить", tint = PtColors.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                textStyle = TextStyle(fontSize = 15.sp, color = PtColors.TextPrimary),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PtColors.BorderLight,
                    unfocusedBorderColor = PtColors.Divider,
                    focusedContainerColor = PtColors.SurfaceRecessed,
                    unfocusedContainerColor = PtColors.SurfaceRecessed,
                    focusedTextColor = PtColors.TextPrimary,
                    unfocusedTextColor = PtColors.TextPrimary,
                    cursorColor = PtColors.TextPrimary
                ),
                singleLine = true
            )

            Spacer(Modifier.height(8.dp))

            // Sort + Refresh row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    TextButton(onClick = { onToggleSortMenu(true) }) {
                        Icon(Icons.Default.Sort, contentDescription = null, tint = PtColors.TextSecondary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(sortOrder, color = PtColors.TextSecondary, fontSize = 12.sp)
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { onToggleSortMenu(false) },
                        containerColor = PtColors.SurfaceElevated
                    ) {
                        listOf("Название", "Исполнитель", "Недавно добавленные").forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        option,
                                        color = if (option == sortOrder) PtColors.LedGreen else PtColors.TextPrimary
                                    )
                                },
                                onClick = { onSortOrderChange(option) }
                            )
                        }
                    }
                }
                TextButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = PtColors.TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Обновить", color = PtColors.TextSecondary, fontSize = 12.sp)
                }
            }

            if (visibleSongs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (tab == "Избранное") Icons.Default.FavoriteBorder else Icons.Default.Album,
                            contentDescription = null,
                            tint = PtColors.TextMuted,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (tab == "Избранное") "Пока нет избранных" else "Музыка не найдена",
                            color = PtColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Проверьте аудиофайлы на устройстве",
                            color = PtColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(visibleSongs, key = { _, song -> song.id }) { _, song ->
                        val realIndex = songs.indexOfFirst { it.id == song.id }
                        val isCurrent = currentSong?.id == song.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isCurrent) Color.White.copy(alpha = 0.06f) else Color.Transparent
                                )
                                .clickable {
                                    if (realIndex != -1) onPlaySong(realIndex)
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkThumbnail(
                                song = song,
                                context = context,
                                size = 46.dp,
                                cornerRadius = 11.dp,
                                isActive = isCurrent
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (isPlaying) PtColors.LedGreen else PtColors.TextMuted)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = song.title,
                                        color = if (isCurrent) PtColors.TextPrimary else PtColors.TextPrimary.copy(alpha = 0.90f),
                                        fontSize = 15.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = song.artist,
                                    color = PtColors.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onToggleFavorite(song.id) }) {
                                Icon(
                                    imageVector = if (song.id in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Избранное",
                                    tint = if (song.id in favorites) PtColors.FavoriteRed else PtColors.TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Matte hardware mini-player bar (tap to open vinyl turntable)
        if (currentSong != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF303135), Color(0xFF212225))
                        )
                    )
                    .border(0.75.dp, PtColors.BorderLight.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    .clickable(onClick = onBackToPlayer)
            ) {
                // Hairline top progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(2.dp)
                            .background(PtColors.LedGreen)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkThumbnail(
                        song = currentSong,
                        context = context,
                        size = 42.dp,
                        cornerRadius = 10.dp,
                        isActive = true
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentSong.title,
                            color = PtColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentSong.artist,
                            color = PtColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.SkipPrevious, "Предыдущий", tint = PtColors.TextSecondary, modifier = Modifier.size(22.dp))
                    }
                    IconButton(
                        onClick = onToggle,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(PtColors.TextPrimary)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                            tint = PtColors.BackgroundBottom,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.SkipNext, "Следующий", tint = PtColors.TextSecondary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerDialog(
    equalizer: Equalizer?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF26272A),
        titleContentColor = PtColors.TextPrimary,
        textContentColor = PtColors.TextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (equalizer != null) PtColors.LedGreen else PtColors.LedOff)
                )
                Spacer(Modifier.width(8.dp))
                Text("Эквалайзер", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (equalizer == null) {
                    Text("Включите трек, чтобы настроить эквалайзер", color = PtColors.TextSecondary, fontSize = 14.sp)
                } else {
                    Text("Системный эквалайзер активен", color = PtColors.LedGreen, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    val numBands = equalizer.numberOfBands.toInt()
                    val minRange = equalizer.bandLevelRange[0].toFloat()
                    val maxRange = equalizer.bandLevelRange[1].toFloat()
                    for (i in 0 until numBands) {
                        val freq = equalizer.getCenterFreq(i.toShort()) / 1000
                        var bandLevel by remember(i, equalizer) {
                            mutableFloatStateOf(equalizer.getBandLevel(i.toShort()).toFloat())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("$freq Hz", color = PtColors.TextPrimary, fontSize = 11.sp)
                            Text("${bandLevel.toInt()} mB", color = PtColors.TextMuted, fontSize = 11.sp)
                        }
                        Slider(
                            value = bandLevel,
                            onValueChange = { newValue ->
                                bandLevel = newValue
                                equalizer.setBandLevel(i.toShort(), newValue.toInt().toShort())
                            },
                            valueRange = minRange..maxRange,
                            colors = SliderDefaults.colors(
                                thumbColor = PtColors.TextPrimary,
                                activeTrackColor = PtColors.LedGreen,
                                inactiveTrackColor = PtColors.Divider
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = PtColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun SleepTimerDialog(
    sleepTimerMinutes: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF26272A),
        titleContentColor = PtColors.TextPrimary,
        title = { Text("Таймер сна", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 15, 30, 45, 60).forEach { mins ->
                    val selected = sleepTimerMinutes == mins
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) PtColors.TextPrimary else PtColors.SurfaceRecessed)
                            .border(
                                0.75.dp,
                                if (selected) PtColors.TextPrimary else PtColors.Divider,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelect(mins) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (mins == 0) "Выключить таймер" else "$mins минут",
                            color = if (selected) PtColors.BackgroundBottom else PtColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = PtColors.TextSecondary)
            }
        }
    )
}

private fun formatTime(milliseconds: Long): String {
    if (milliseconds <= 0L || milliseconds == C.TIME_UNSET) return "0:00"
    val totalSeconds = milliseconds / 1000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
