package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistWithTracks
import com.example.data.local.SonoraDatabase
import com.example.data.local.TrackEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.player.PlaybackController
import com.example.player.PlaybackUiState
import com.example.player.RepeatModeOption
import com.example.player.SleepTimerOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter {
    ALL,
    FAVORITES,
    IMPORTED
}

enum class LibrarySort {
    RECENT,
    TITLE,
    ARTIST,
    MOST_PLAYED
}

data class LibraryUiState(
    val allTracks: List<TrackEntity> = emptyList(),
    val filteredTracks: List<TrackEntity> = emptyList(),
    val featuredTracks: List<TrackEntity> = emptyList(),
    val searchQuery: String = "",
    val filter: LibraryFilter = LibraryFilter.ALL,
    val sort: LibrarySort = LibrarySort.RECENT,
    val isImporting: Boolean = false
)

data class PlaylistsUiState(
    val userPlaylists: List<PlaylistWithTracks> = emptyList(),
    val favoriteCount: Int = 0,
    val favoriteTracksPreview: List<TrackEntity> = emptyList(),
    val mostPlayedCount: Int = 0,
    val mostPlayedPreview: List<TrackEntity> = emptyList()
)

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SonoraDatabase.getInstance(application)
    private val repository = MusicRepository(application, database.musicDao())
    private val prefsRepo = UserPreferencesRepository(application)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val playbackController = PlaybackController(
        context = application,
        onTrackStarted = { trackId ->
            viewModelScope.launch { repository.recordPlay(trackId) }
        },
        onSleepTimerExpired = {
            _events.tryEmit(application.getString(R.string.msg_sleep_timer_finished))
        },
        onPlaybackError = {
            _events.tryEmit(application.getString(R.string.msg_playback_error))
        }
    )

    val playbackState: StateFlow<PlaybackUiState> = playbackController.uiState

    private val searchQuery = MutableStateFlow("")
    private val filterType = MutableStateFlow(LibraryFilter.ALL)
    private val sortType = MutableStateFlow(LibrarySort.RECENT)
    private val isImporting = MutableStateFlow(false)
    private val _hasAudioPermission = MutableStateFlow(checkAudioPermission(application))
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission

    val darkTheme: StateFlow<Boolean> = prefsRepo.preferences
        .map { it.darkTheme }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val libraryUiState: StateFlow<LibraryUiState> = combine(
        repository.allTracks,
        searchQuery,
        filterType,
        sortType,
        isImporting
    ) { tracks, query, filter, sort, importing ->
        val trimmed = query.trim().lowercase()
        val afterFilter = when (filter) {
            LibraryFilter.ALL -> tracks
            LibraryFilter.FAVORITES -> tracks.filter { it.isFavorite }
            LibraryFilter.IMPORTED -> tracks.filter { !it.isBundled }
        }
        val afterSearch = if (trimmed.isEmpty()) {
            afterFilter
        } else {
            afterFilter.filter {
                it.title.lowercase().contains(trimmed) ||
                    it.artist.lowercase().contains(trimmed) ||
                    it.album.lowercase().contains(trimmed)
            }
        }
        val sorted = when (sort) {
            LibrarySort.RECENT -> afterSearch.sortedByDescending { it.dateAdded }
            LibrarySort.TITLE -> afterSearch.sortedBy { it.title.lowercase() }
            LibrarySort.ARTIST -> afterSearch.sortedBy { it.artist.lowercase() }
            LibrarySort.MOST_PLAYED -> afterSearch.sortedByDescending { it.playCount }
        }
        LibraryUiState(
            allTracks = tracks,
            filteredTracks = sorted,
            featuredTracks = tracks.take(6),
            searchQuery = query,
            filter = filter,
            sort = sort,
            isImporting = importing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    val playlistsUiState: StateFlow<PlaylistsUiState> = combine(
        repository.allPlaylistsWithTracks,
        repository.allTracks
    ) { playlists, tracks ->
        val favs = tracks.filter { it.isFavorite }
        val topPlayed = tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
            .ifEmpty { tracks.take(4) }
        PlaylistsUiState(
            userPlaylists = playlists,
            favoriteCount = favs.size,
            favoriteTracksPreview = favs.take(4),
            mostPlayedCount = topPlayed.size,
            mostPlayedPreview = topPlayed.take(4)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlaylistsUiState())

    init {
        playbackController.connect()
        viewModelScope.launch {
            repository.seedDefaultLibraryIfNeeded()
            if (_hasAudioPermission.value) {
                repository.scanDeviceAudioLibrary()
            }
            val prefs = prefsRepo.preferences.first()
            playbackController.applyInitialPreferences(
                shuffle = prefs.shuffleEnabled,
                repeatModeInt = prefs.repeatMode,
                speed = prefs.playbackSpeed
            )
        }
    }

    private fun checkAudioPermission(app: Application): Boolean {
        val perm = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return androidx.core.content.ContextCompat.checkSelfPermission(
            app,
            perm
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun onAudioPermissionResult(granted: Boolean) {
        _hasAudioPermission.value = granted
        if (granted) {
            scanDeviceMusic(showEmptyToast = false)
        }
    }

    fun scanDeviceMusic(showEmptyToast: Boolean = true) {
        if (!_hasAudioPermission.value) return
        viewModelScope.launch {
            isImporting.value = true
            val found = repository.scanDeviceAudioLibrary()
            isImporting.value = false
            val app = getApplication<Application>()
            if (found > 0) {
                _events.tryEmit(app.getString(R.string.msg_scanned_count, found))
            } else if (showEmptyToast) {
                _events.tryEmit(app.getString(R.string.msg_scanned_none))
            }
        }
    }

    override fun onCleared() {
        playbackController.disconnect()
        super.onCleared()
    }

    fun getPlaylist(playlistId: Long): Flow<PlaylistEntity?> = repository.getPlaylistById(playlistId)

    fun getPlaylistTracks(playlistId: Long): Flow<List<TrackEntity>> =
        repository.getOrderedTracksForPlaylist(playlistId)

    fun getSmartPlaylistTracks(smartType: String): Flow<List<TrackEntity>> =
        repository.allTracks.map { tracks ->
            when (smartType) {
                "favorites" -> tracks.filter { it.isFavorite }
                "most_played" -> tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
                    .ifEmpty { tracks.take(4) }
                else -> tracks
            }
        }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setFilter(filter: LibraryFilter) {
        filterType.value = filter
    }

    fun setSort(sort: LibrarySort) {
        sortType.value = sort
    }

    fun toggleTheme() {
        viewModelScope.launch {
            prefsRepo.setDarkTheme(!darkTheme.value)
        }
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isImporting.value = true
            val count = repository.importAudioUris(uris)
            isImporting.value = false
            val app = getApplication<Application>()
            if (count > 0) {
                _events.tryEmit(app.getString(R.string.msg_imported_count, count))
            } else {
                _events.tryEmit(app.getString(R.string.msg_import_error))
            }
        }
    }

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        playbackController.playQueue(tracks, startIndex)
    }

    fun playShuffled(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        playbackController.setShuffle(true)
        viewModelScope.launch { prefsRepo.setShuffle(true) }
        playbackController.playQueue(shuffled, 0)
    }

    fun playNext(track: TrackEntity) {
        playbackController.playNext(track)
        _events.tryEmit(getApplication<Application>().getString(R.string.msg_play_next))
    }

    fun addToQueue(track: TrackEntity) {
        playbackController.addToQueue(track)
        _events.tryEmit(getApplication<Application>().getString(R.string.msg_added_to_queue))
    }

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(track.id, track.isFavorite)
            playbackController.updateTrackMetadataInQueue(track.copy(isFavorite = !track.isFavorite))
        }
    }

    fun deleteTrack(track: TrackEntity) {
        viewModelScope.launch {
            playbackController.removeTrackIfDeleted(track.id)
            repository.deleteTrack(track.id)
        }
    }

    fun toggleShuffle() {
        val next = !playbackState.value.shuffleEnabled
        playbackController.setShuffle(next)
        viewModelScope.launch { prefsRepo.setShuffle(next) }
    }

    fun cycleRepeatMode() {
        val next = when (playbackState.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.OFF
        }
        playbackController.setRepeatMode(next)
        viewModelScope.launch { prefsRepo.setRepeatMode(next.playerMode) }
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackController.setPlaybackSpeed(speed)
        viewModelScope.launch { prefsRepo.setPlaybackSpeed(speed) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        playbackController.setSleepTimer(option)
    }

    fun createPlaylist(name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, description)
        }
    }

    fun renamePlaylist(playlistId: Long, name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, name, description)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun addTrackToPlaylist(playlistId: Long, playlistName: String, track: TrackEntity) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track.id)
            _events.tryEmit(getApplication<Application>().getString(R.string.msg_added_to_playlist, playlistName))
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }
}
