package com.example.ui.screens

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SonoraContainer
import com.example.data.local.TrackEntity
import com.example.player.PlaybackProgress
import com.example.player.PlaybackUiState
import com.example.player.RepeatModeOption
import com.example.ui.components.VinylHeroArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.SonoraTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LockScreenPlayerActivity : ComponentActivity() {

    private lateinit var container: SonoraContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        container = SonoraContainer.get(applicationContext)

        setContent {
            val playbackState by container.playbackController.uiState.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            SonoraTheme(darkTheme = true) {
                LockScreenPlayerView(
                    playbackState = playbackState,
                    progressStateFlow = container.playbackController.progressState,
                    onJumpToIndex = { index -> container.playbackController.jumpToQueueIndex(index) },
                    onTogglePlayPause = { container.playbackController.togglePlayPause() },
                    onSkipNext = { container.playbackController.skipNext() },
                    onSkipPrevious = { container.playbackController.skipPrevious() },
                    onSeekTo = { ms -> container.playbackController.seekTo(ms) },
                    onToggleFavorite = { track ->
                        scope.launch {
                            container.repository.toggleFavorite(track.id, track.isFavorite)
                            container.playbackController.updateTrackMetadataInQueue(
                                track.copy(isFavorite = !track.isFavorite)
                            )
                        }
                    },
                    onToggleShuffle = {
                        val next = !playbackState.shuffleEnabled
                        container.playbackController.setShuffle(next)
                        scope.launch { container.prefsRepo.setShuffle(next) }
                    },
                    onCycleRepeat = {
                        val next = when (playbackState.repeatMode) {
                            RepeatModeOption.OFF -> RepeatModeOption.ALL
                            RepeatModeOption.ALL -> RepeatModeOption.ONE
                            RepeatModeOption.ONE -> RepeatModeOption.OFF
                        }
                        container.playbackController.setRepeatMode(next)
                        scope.launch { container.prefsRepo.setRepeatMode(next.playerMode) }
                    },
                    onExitLockView = { finishAndRemoveTask() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.playbackController.onUiStarted()
    }

    override fun onStop() {
        container.playbackController.onUiStopped()
        super.onStop()
    }
}

@Composable
private fun LockScreenPlayerView(
    playbackState: PlaybackUiState,
    progressStateFlow: StateFlow<PlaybackProgress>,
    onJumpToIndex: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onExitLockView: () -> Unit
) {
    val queue = playbackState.queue
    val currentTrack = playbackState.currentTrack
    val trackAccent = Color(currentTrack?.accentHex ?: 0xFFFF6B4AL)

    var clockText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEEE, d MMM", Locale("es", "ES"))
        while (true) {
            val nowMs = System.currentTimeMillis()
            val now = Date(nowMs)
            clockText = timeFmt.format(now)
            dateText = dateFmt.format(now).replaceFirstChar { it.uppercase() }
            val msUntilNextMinute = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1000L)
            delay(msUntilNextMinute)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        trackAccent.copy(alpha = 0.22f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        trackAccent.copy(alpha = 0.35f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = trackAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.lock_mode_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    onClick = onExitLockView,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("lock_mode_close_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.lock_mode_exit),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 46.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (queue.isNotEmpty() && currentTrack != null) {
                val safeIndex = playbackState.currentIndex.coerceIn(0, queue.lastIndex)
                val latestIndex by rememberUpdatedState(playbackState.currentIndex)
                val pagerState = rememberPagerState(
                    initialPage = safeIndex,
                    pageCount = { queue.size }
                )

                var userInitiatedDrag by remember { mutableStateOf(false) }

                LaunchedEffect(pagerState) {
                    pagerState.interactionSource.interactions.collect { interaction ->
                        if (interaction is DragInteraction.Start) {
                            userInitiatedDrag = true
                        }
                    }
                }

                LaunchedEffect(safeIndex, queue.size) {
                    if (pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
                        userInitiatedDrag = false
                        pagerState.animateScrollToPage(safeIndex)
                    }
                }

                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.settledPage }
                        .distinctUntilChanged()
                        .collect { page ->
                            if (userInitiatedDrag && page in queue.indices && page != latestIndex) {
                                userInitiatedDrag = false
                                onJumpToIndex(page)
                            } else {
                                userInitiatedDrag = false
                            }
                        }
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lock_mode_song_pager")
                ) { page ->
                    val pageTrack = queue[page]
                    val isActivePage = page == playbackState.currentIndex
                    val artworkScale by animateFloatAsState(
                        targetValue = if (isActivePage && playbackState.isPlaying) 1.0f else 0.92f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "lockArtworkScale"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        VinylHeroArtwork(
                            track = pageTrack,
                            contentDescription = pageTrack.title,
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .widthIn(max = 288.dp)
                                .aspectRatio(1f)
                                .scale(artworkScale)
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = pageTrack.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pageTrack.artist,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.no_track_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (currentTrack != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LockProgressSection(
                        progressStateFlow = progressStateFlow,
                        trackAccent = trackAccent,
                        onSeekTo = onSeekTo
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onToggleFavorite(currentTrack) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lock_mode_favorite")
                        ) {
                            Icon(
                                imageVector = if (currentTrack.isFavorite) Icons.Rounded.Favorite
                                else Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(R.string.action_favorite),
                                tint = if (currentTrack.isFavorite) trackAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onSkipPrevious,
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("lock_mode_previous")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.action_previous),
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .shadow(
                                    elevation = 16.dp,
                                    shape = CircleShape,
                                    ambientColor = trackAccent,
                                    spotColor = trackAccent
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            trackAccent,
                                            MaterialTheme.colorScheme.primary
                                        )
                                    )
                                )
                                .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                .clickable(onClick = onTogglePlayPause)
                                .testTag("lock_mode_play_pause"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause
                                else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (playbackState.isPlaying) R.string.action_pause else R.string.action_play
                                ),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        IconButton(
                            onClick = onSkipNext,
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("lock_mode_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.action_next),
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        IconButton(
                            onClick = onCycleRepeat,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            val repeatIcon = if (playbackState.repeatMode == RepeatModeOption.ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            }
                            Icon(
                                imageVector = repeatIcon,
                                contentDescription = stringResource(R.string.action_repeat),
                                tint = if (playbackState.repeatMode != RepeatModeOption.OFF) trackAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleShuffle,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = stringResource(R.string.action_shuffle),
                                tint = if (playbackState.shuffleEnabled) trackAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        TextButton(onClick = onExitLockView) {
                            Text(
                                text = stringResource(R.string.lock_mode_exit),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockProgressSection(
    progressStateFlow: StateFlow<PlaybackProgress>,
    trackAccent: Color,
    onSeekTo: (Long) -> Unit
) {
    val progressState by progressStateFlow.collectAsStateWithLifecycle()
    val duration = progressState.durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val progressFraction = if (isDragging) {
        dragFraction
    } else {
        (progressState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = progressFraction,
            onValueChange = { value ->
                isDragging = true
                dragFraction = value
            },
            onValueChangeFinished = {
                onSeekTo((dragFraction * duration).toLong())
                isDragging = false
            },
            colors = SliderDefaults.colors(
                thumbColor = trackAccent,
                activeTrackColor = trackAccent,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val displayedPos = if (isDragging) {
                (dragFraction * duration).toLong()
            } else {
                progressState.positionMs
            }
            Text(
                text = formatDuration(displayedPos),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatDuration(progressState.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
