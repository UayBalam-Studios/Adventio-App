package com.uaybalam.adventio.platform

import android.app.Application
import android.os.SystemClock
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.data.art.ArtSource
import com.uaybalam.adventio.data.audio.MediaPlayerMusicPlayer
import com.uaybalam.adventio.data.audio.MediaPlayerNarrationPlayer
import com.uaybalam.adventio.data.audio.MusicLibrary
import com.uaybalam.adventio.data.audio.MusicPlayer
import com.uaybalam.adventio.data.audio.NarrationPlayer
import com.uaybalam.adventio.data.audio.VoiceLibrary
import com.uaybalam.adventio.data.art.BitmapCache
import com.uaybalam.adventio.data.art.BundledArtSource
import com.uaybalam.adventio.data.content.AssetContentRepository
import com.uaybalam.adventio.data.content.ContentRepository
import com.uaybalam.adventio.data.progress.FileProgressStore
import com.uaybalam.adventio.data.progress.FileSnapshotStore
import com.uaybalam.adventio.data.settings.PrefsSettingsStore
import com.uaybalam.adventio.data.video.ClipLibrary
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.data.video.LastFrames
import com.uaybalam.adventio.data.video.PosterVideoBackend
import com.uaybalam.adventio.data.video.VideoBackend
import com.uaybalam.adventio.debug.DebugHooksImpl
import com.uaybalam.adventio.domain.ProgressRepository
import com.uaybalam.adventio.domain.SettingsRepository
import com.uaybalam.adventio.domain.SnapshotRepository
import com.uaybalam.adventio.ecs.ObjectSounds
import com.uaybalam.adventio.ui.windows.theater.TheaterViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

class AppContainer(val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val clock: () -> Long = SystemClock::elapsedRealtime
    val epochClock: () -> Long = System::currentTimeMillis
    val debugHooks: DebugHooks = DebugHooksImpl()
    val debugCommands = MutableSharedFlow<DebugCommand>(extraBufferCapacity = 16)

    val progressRepository = ProgressRepository(FileProgressStore({ app.filesDir }, epochClock), appScope, clock, epochClock)
    val snapshotRepository = SnapshotRepository(FileSnapshotStore { app.filesDir }, appScope, clock)
    val settingsRepository = SettingsRepository(PrefsSettingsStore(app), appScope)

    val contentRepository: ContentRepository = AssetContentRepository(app.assets, appScope, clock)
    val clipLibrary = ClipLibrary(app.assets, appScope, clock).apply { hiddenClip = debugHooks.hiddenClip(app) }

    val lastFrames = LastFrames(app.assets, clock)

    val voiceLibrary = VoiceLibrary(app.assets, appScope)
    val narrationPlayer: NarrationPlayer = MediaPlayerNarrationPlayer(app.assets, voiceLibrary, clock)

    val musicLibrary = MusicLibrary(app.assets, appScope)
    val musicPlayer: MusicPlayer = MediaPlayerMusicPlayer(app.assets, musicLibrary, appScope, narrationPlayer.speaking, clock)

    val objectSounds = ObjectSounds(app.assets, appScope, clock, narrationPlayer.speaking, settingsRepository.settings.map { it.soundEffects })

    val artSource: ArtSource = BundledArtSource(app.assets, appScope, logMissing = debugHooks.enabled)
    val bitmapCache = BitmapCache(app.assets)

    private val seeds = SecureRandom()

    val theaterViewModel: TheaterViewModel by lazy { TheaterViewModel(this) }

    fun newSeed(): Long = (seeds.nextInt() and 0x7fffffff).toLong()

    fun createVideoBackend(scope: CoroutineScope): VideoBackend =
        if (debugHooks.videoBackend(app) == VideoConfig.BACKEND_POSTER) {
            PosterVideoBackend(scope)
        } else {
            CypressVideoBackend(app, scope, clock)
        }
}
