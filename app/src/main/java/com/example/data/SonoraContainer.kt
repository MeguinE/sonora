package com.example.data

import android.content.Context
import com.example.R
import com.example.data.local.SonoraDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.player.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class SonoraContainer private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database: SonoraDatabase = SonoraDatabase.getInstance(appContext)
    val repository: MusicRepository = MusicRepository(appContext, database.musicDao())
    val prefsRepo: UserPreferencesRepository = UserPreferencesRepository(appContext)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun emitEvent(message: String) {
        _events.tryEmit(message)
    }

    val playbackController: PlaybackController = PlaybackController(
        context = appContext,
        onTrackStarted = { trackId ->
            scope.launch { repository.recordPlay(trackId) }
        },
        onSleepTimerExpired = {
            _events.tryEmit(appContext.getString(R.string.msg_sleep_timer_finished))
        },
        onPlaybackError = {
            _events.tryEmit(appContext.getString(R.string.msg_playback_error))
        }
    )

    init {
        playbackController.connect()
    }

    companion object {
        @Volatile
        private var INSTANCE: SonoraContainer? = null

        fun get(context: Context): SonoraContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SonoraContainer(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
