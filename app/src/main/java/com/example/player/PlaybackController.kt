package com.example.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.TrackEntity
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RepeatModeOption(val playerMode: Int) {
    OFF(Player.REPEAT_MODE_OFF),
    ALL(Player.REPEAT_MODE_ALL),
    ONE(Player.REPEAT_MODE_ONE)
}

enum class SleepTimerOption(val durationMinutes: Int?) {
    OFF(null),
    MINUTES_5(5),
    MINUTES_15(15),
    MINUTES_30(30),
    END_OF_TRACK(0)
}

data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

data class PlaybackUiState(
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val currentTrack: TrackEntity? = null,
    val isPlaying: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val isConnected: Boolean = false
)

class PlaybackController(
    private val context: Context,
    private val onTrackStarted: (Long) -> Unit = {},
    private val onSleepTimerExpired: () -> Unit = {},
    private val onPlaybackError: () -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _progressState = MutableStateFlow(PlaybackProgress())
    val progressState: StateFlow<PlaybackProgress> = _progressState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var pendingAction: (() -> Unit)? = null
    private var activeUiConsumers = 0

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            updatePollingState()
            if (!isPlaying) {
                syncProgressSnapshot()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            if (_uiState.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                controller.pause()
                clearSleepTimer()
                onSleepTimerExpired()
            }
            syncCurrentTrackFromPlayer()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncProgressSnapshot()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = RepeatModeOption.entries.firstOrNull { it.playerMode == repeatMode }
                ?: RepeatModeOption.OFF
            _uiState.update { it.copy(repeatMode = mapped) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update { it.copy(isPlaying = false) }
            stopPositionPolling()
            onPlaybackError()
        }
    }

    fun onUiStarted() {
        activeUiConsumers++
        syncProgressSnapshot()
        updatePollingState()
    }

    fun onUiStopped() {
        activeUiConsumers = (activeUiConsumers - 1).coerceAtLeast(0)
        updatePollingState()
    }

    private fun updatePollingState() {
        val shouldPoll = activeUiConsumers > 0 && _uiState.value.isPlaying
        if (shouldPoll) {
            startPositionPolling()
        } else {
            stopPositionPolling()
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    _uiState.update {
                        it.copy(
                            isConnected = true,
                            shuffleEnabled = controller.shuffleModeEnabled,
                            repeatMode = RepeatModeOption.entries.firstOrNull { opt ->
                                opt.playerMode == controller.repeatMode
                            } ?: RepeatModeOption.OFF,
                            playbackSpeed = controller.playbackParameters.speed,
                            isPlaying = controller.isPlaying
                        )
                    }
                    pendingAction?.invoke()
                    pendingAction = null
                    syncCurrentTrackFromPlayer()
                    updatePollingState()
                } catch (_: Exception) {
                    _uiState.update { it.copy(isConnected = false) }
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    fun disconnect() {
        stopPositionPolling()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    fun applyInitialPreferences(shuffle: Boolean, repeatModeInt: Int, speed: Float) {
        val validRepeat = RepeatModeOption.entries.firstOrNull { it.playerMode == repeatModeInt }
            ?: RepeatModeOption.OFF
        mediaController?.let { controller ->
            controller.shuffleModeEnabled = shuffle
            controller.repeatMode = validRepeat.playerMode
            controller.playbackParameters = PlaybackParameters(speed)
        }
        _uiState.update {
            it.copy(
                shuffleEnabled = shuffle,
                repeatMode = validRepeat,
                playbackSpeed = speed
            )
        }
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val action = {
            val controller = mediaController
            if (controller != null) {
                val items = tracks.map { MediaItemMapper.toMediaItem(context, it) }
                _uiState.update {
                    it.copy(
                        queue = tracks,
                        currentIndex = safeIndex,
                        currentTrack = tracks[safeIndex]
                    )
                }
                _progressState.value = PlaybackProgress(
                    positionMs = 0L,
                    durationMs = tracks[safeIndex].durationMs
                )
                controller.setMediaItems(items, safeIndex, 0L)
                controller.prepare()
                controller.play()
                onTrackStarted(tracks[safeIndex].id)
            }
        }
        if (mediaController != null) action() else {
            pendingAction = action
            connect()
        }
    }

    fun playNext(track: TrackEntity) {
        val controller = mediaController
        val currentQueue = _uiState.value.queue
        if (controller == null || currentQueue.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val insertIndex = (controller.currentMediaItemIndex + 1).coerceIn(0, currentQueue.size)
        val updatedQueue = currentQueue.toMutableList().apply { add(insertIndex, track) }
        _uiState.update { it.copy(queue = updatedQueue) }
        controller.addMediaItem(insertIndex, MediaItemMapper.toMediaItem(context, track))
    }

    fun addToQueue(track: TrackEntity) {
        val controller = mediaController
        val currentQueue = _uiState.value.queue
        if (controller == null || currentQueue.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val updatedQueue = currentQueue + track
        _uiState.update { it.copy(queue = updatedQueue) }
        controller.addMediaItem(MediaItemMapper.toMediaItem(context, track))
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        val queue = _uiState.value.queue
        if (index !in queue.indices) return
        if (index == controller.currentMediaItemIndex) return
        controller.seekToDefaultPosition(index)
        if (!controller.isPlaying) {
            controller.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val controller = mediaController ?: return
        val queue = _uiState.value.queue.toMutableList()
        if (index !in queue.indices || index == controller.currentMediaItemIndex) return
        queue.removeAt(index)
        controller.removeMediaItem(index)
        val newCurrentIdx = controller.currentMediaItemIndex
        _uiState.update {
            it.copy(
                queue = queue,
                currentIndex = newCurrentIdx,
                currentTrack = queue.getOrNull(newCurrentIdx)
            )
        }
    }

    fun clearUpcomingQueue() {
        val controller = mediaController ?: return
        val currentIdx = controller.currentMediaItemIndex
        val currentQueue = _uiState.value.queue
        if (currentIdx !in currentQueue.indices) return
        val keepTrack = currentQueue[currentIdx]
        if (controller.mediaItemCount > currentIdx + 1) {
            controller.removeMediaItems(currentIdx + 1, controller.mediaItemCount)
        }
        if (currentIdx > 0) {
            controller.removeMediaItems(0, currentIdx)
        }
        _uiState.update {
            it.copy(
                queue = listOf(keepTrack),
                currentIndex = 0,
                currentTrack = keepTrack
            )
        }
    }

    fun updateTrackMetadataInQueue(updatedTrack: TrackEntity) {
        _uiState.update { state ->
            val newQueue = state.queue.map { if (it.id == updatedTrack.id) updatedTrack else it }
            val newCurrent = if (state.currentTrack?.id == updatedTrack.id) updatedTrack else state.currentTrack
            state.copy(queue = newQueue, currentTrack = newCurrent)
        }
    }

    fun removeTrackIfDeleted(trackId: Long) {
        val controller = mediaController
        val queue = _uiState.value.queue
        val indices = queue.mapIndexedNotNull { idx, t -> if (t.id == trackId) idx else null }
        if (indices.isEmpty()) return
        val remaining = queue.filterNot { it.id == trackId }
        if (remaining.isEmpty()) {
            controller?.stop()
            controller?.clearMediaItems()
            _uiState.update {
                it.copy(queue = emptyList(), currentIndex = -1, currentTrack = null, isPlaying = false)
            }
            _progressState.value = PlaybackProgress()
        } else {
            val wasCurrentDeleted = _uiState.value.currentTrack?.id == trackId
            if (wasCurrentDeleted) {
                playQueue(remaining, 0)
            } else if (controller != null) {
                indices.sortedDescending().forEach { idx ->
                    if (idx < controller.mediaItemCount) controller.removeMediaItem(idx)
                }
                val newIdx = controller.currentMediaItemIndex
                _uiState.update {
                    it.copy(queue = remaining, currentIndex = newIdx, currentTrack = remaining.getOrNull(newIdx))
                }
            }
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.play()
        }
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (_uiState.value.queue.isNotEmpty()) {
            controller.seekToDefaultPosition(0)
        }
        if (!controller.isPlaying) controller.play()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        controller.seekTo(clamped)
        _progressState.update { it.copy(positionMs = clamped) }
    }

    fun setShuffle(enabled: Boolean) {
        mediaController?.shuffleModeEnabled = enabled
        _uiState.update { it.copy(shuffleEnabled = enabled) }
    }

    fun setRepeatMode(option: RepeatModeOption) {
        mediaController?.repeatMode = option.playerMode
        _uiState.update { it.copy(repeatMode = option) }
    }

    fun setPlaybackSpeed(speed: Float) {
        mediaController?.playbackParameters = PlaybackParameters(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            clearSleepTimer()
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            _uiState.update {
                it.copy(sleepTimerOption = option, sleepTimerRemainingMs = 0L)
            }
            return
        }
        val totalMs = (option.durationMinutes ?: 0) * 60_000L
        _uiState.update {
            it.copy(sleepTimerOption = option, sleepTimerRemainingMs = totalMs)
        }
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L && isActive) {
                delay(1000L)
                remaining -= 1000L
                _uiState.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            if (isActive) {
                mediaController?.pause()
                clearSleepTimer()
                onSleepTimerExpired()
            }
        }
    }

    private fun clearSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _uiState.update {
            it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L)
        }
    }

    private fun syncCurrentTrackFromPlayer() {
        val controller = mediaController ?: return
        val idx = controller.currentMediaItemIndex
        val mediaId = controller.currentMediaItem?.mediaId?.toLongOrNull()
        val queue = _uiState.value.queue
        val track = queue.firstOrNull { it.id == mediaId } ?: queue.getOrNull(idx)
        val playerDuration = controller.duration.takeIf { it > 0L } ?: (track?.durationMs ?: 0L)
        _uiState.update {
            it.copy(
                currentIndex = idx,
                currentTrack = track
            )
        }
        _progressState.value = PlaybackProgress(
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = playerDuration
        )
        if (track != null && controller.isPlaying) {
            onTrackStarted(track.id)
        }
    }

    private fun syncProgressSnapshot() {
        val controller = mediaController ?: return
        val dur = controller.duration.takeIf { it > 0L } ?: (_uiState.value.currentTrack?.durationMs ?: 0L)
        _progressState.value = PlaybackProgress(
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = dur
        )
    }

    private fun startPositionPolling() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                syncProgressSnapshot()
                delay(500L)
            }
        }
    }

    private fun stopPositionPolling() {
        positionJob?.cancel()
        positionJob = null
    }
}
