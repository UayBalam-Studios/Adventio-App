package com.uaybalam.adventio.ui.windows.theater

import android.content.Context
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.book.BookPlan
import com.uaybalam.adventio.core.book.BookView
import com.uaybalam.adventio.core.config.TheaterGeometry
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.creature.CreatureState
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.SwingState
import com.uaybalam.adventio.core.room.StoryPropsSpace
import com.uaybalam.adventio.core.theme.UiTheme
import com.uaybalam.adventio.core.video.ClipMedia
import com.uaybalam.adventio.data.video.ClipAsset
import com.uaybalam.adventio.data.video.ClipSource
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.domain.ClipController
import com.uaybalam.adventio.domain.ScreenOverlayState
import com.uaybalam.adventio.ecs.ProbeResult
import com.uaybalam.adventio.ecs.PropHost
import com.uaybalam.adventio.ecs.PropLayout
import com.uaybalam.adventio.ecs.PropRenderer
import com.uaybalam.adventio.ecs.VideoPanel
import com.uaybalam.adventio.ecs.VideoPanelAssembler
import com.uaybalam.adventio.ecs.VideoProbe
import com.uaybalam.adventio.ecs.book.BookPageLayers
import com.uaybalam.adventio.ecs.book.BookPanels
import com.uaybalam.adventio.ecs.book.BookRenderer
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AppContainer
import com.uaybalam.adventio.ui.stages.room.RoomPropsSettings
import com.uaybalam.adventio.ui.stages.room.RoomSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class TheaterSession(
    private val container: AppContainer,
    private val scope: CoroutineScope,
) {
    private val context: Context get() = container.app
    private val backend = container.createVideoBackend(scope)
    private val clipController = ClipController(backend, scope, container.clock, container.lastFrames) { path -> ClipSource.AssetFd(path) }
    private var panel: VideoPanel? = null
    private var props: PropRenderer? = null
    private var storyMode = false
    private var pendingProps: PropSet? = null
    private var lobby: PropSet? = null
    private var storySet: PropSet? = null
    private var swing = SwingState()
    private var display = DisplayState()
    private var displayFallback = false
    private var bakedFire = false
    private var theme = UiTheme.LOBBY
    private var layout = TheaterLayout.of(container.settingsRepository.settings.value.screenSize)

    private var creatureModel: String? = null
    private var creature = CreatureState()
    private var creatureSkipped: String? = null

    private var runPaused = false
    private var clipHeld = false

    private var book: BookRenderer? = null
    private var bookView = BookView.COVER
    private var bookCurl = true
    private var reduceMotion = container.settingsRepository.settings.value.reduceMotion
    private val bookPanelState = MutableStateFlow(BookPanels())
    private val bookMovingState = MutableStateFlow(false)
    val bookLayers = BookPageLayers()
    val bookPanels: StateFlow<BookPanels> = bookPanelState.asStateFlow()
    val bookMoving: StateFlow<Boolean> = bookMovingState.asStateFlow()

    private var room: RoomSession? = null
    private var storySpace = StoryPropsSpace.WINDOW
    private var roomSettings = RoomPropsSettings(RoomConfig.SCALE)

    init {
        scope.launch {
            container.settingsRepository.settings.map { it.reduceMotion }.distinctUntilChanged().collect { reduce ->
                reduceMotion = reduce
                book?.reduceMotion = reduce
                updateSwing(swing.copy(reduceMotion = reduce))
                updateDisplay(display.copy(reduceMotion = reduce))
                updateCreature(creature.copy(reduceMotion = reduce))
            }
        }
        scope.launch {
            container.settingsRepository.settings.map { it.screenSize }.distinctUntilChanged().collect { size -> setLayout(TheaterLayout.of(size)) }
        }
    }

    private data class PropSet(val key: String, val set: String, val props: List<PropRef>, val catalog: PropCatalog, val runId: String?)

    val overlay: StateFlow<ScreenOverlayState> = clipController.overlay
    var metersPerDp: Float = 0f
        private set

    var anchor: Entity? = null
        private set
    val propsPlaced: Int get() = props?.placedCount ?: 0

    val swingSummary: String get() = listOfNotNull(if (swing.moving) "moving" else "still", "paused".takeIf { swing.paused }, "${props?.swingCount ?: 0}").joinToString(",")

    val swingControllers: String? get() = props?.swingControllers

    val creatureSummary: String?
        get() {
            val model = creatureModel?.takeIf { storyMode } ?: return null
            return if (storySpace == StoryPropsSpace.ROOM) room?.creatureSummary ?: "$model,no_room" else "$model,skipped,${storySpace.name.lowercase()}"
        }

    val effectSummary: String? get() = props?.effectSummary

    val displaySummary: String? get() = props?.displaySummary
    val clipState: String get() = clipController.phaseName
    val clipGray: String get() = clipController.graySummary
    val clipPositionMs: Long get() = backend.positionMs()

    val bookSummary: String get() = book?.summary ?: "${bookView.name.lowercase()},unbuilt"

    @MainThread
    fun onSpatialViewReady(
        content: SpatialViewContent,
        metersPerDp: Float,
        attachments: SpatialViewAttachments?,
    ) {
        this.metersPerDp = metersPerDp
        anchor = Entity().also {
            it.setName(ANCHOR_NAME)
            content.addEntity(it)
        }
        val player = (backend as? CypressVideoBackend)?.player
        if (player != null) {
            panel =
                VideoPanelAssembler.create(player, TheaterGeometry.videoPanel(layout, metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ()))?.also {
                    it.show(storyMode)
                    content.addEntity(it.entity)
                }
            if (theme != UiTheme.LOBBY) applyTheme()
        }
        props =
            PropRenderer(PropHost.Window(content), context.assets, scope, container.clock, container.objectSounds).also {
                it.setSwing(swing)
                it.setDisplay(display)
                it.forceDisplayFallback = displayFallback
            }
        pendingProps?.let { placeProps(it) }
        pendingProps = null
        book =
            BookRenderer(
                content = content,
                attachments = attachments,
                resources = context.resources,
                scope = scope,
                metersPerDp = metersPerDp,
                layout = layout,
                title = context.getString(R.string.app_name),
                subtitle = context.getString(R.string.book_cover_subtitle),
                layers = bookLayers,
                panelState = bookPanelState,
                movingState = bookMovingState,
            ).also {
                it.reduceMotion = reduceMotion
                it.curl = bookCurl
                it.jump(bookView)
                it.build()
            }
    }

    @MainThread
    fun showBook(
        view: BookView,
        jump: Boolean,
    ) {
        bookView = view
        val renderer = book ?: return
        if (jump) renderer.jump(view) else renderer.go(view)
    }

    @MainThread
    suspend fun layDownBook(): Boolean = book?.layDown() ?: false

    @MainThread
    fun setBookCurl(on: Boolean) {
        bookCurl = on
        book?.curl = on
        CyLog.evt("book_curl_set", "on" to on)
    }

    @MainThread
    fun setLobby(props: List<PropRef>, catalog: PropCatalog) {
        val set = PropSet(LOBBY_KEY, LOBBY_KEY, props, catalog, null)
        lobby = set
        if (!storyMode) placeProps(set)
    }

    @MainThread
    fun enterStory(story: Story, catalog: PropCatalog, runId: String?) {
        if (!storyMode) panel?.fade(scope, visible = true, ms = BookPlan.screenFadeMs(fadeIn = true, reduceMotion = reduceMotion))
        storyMode = true
        val set = PropSet("$STORY_SET:${story.id}", STORY_SET, story.props, catalog, runId)
        storySet = set
        creatureModel = story.creature?.model
        creatureSkipped = null
        placeStory(set)
        applyCreature()
    }

    @MainThread
    fun leaveStory() {
        storyMode = false
        storySet = null
        pendingProps = null
        clipController.detach()
        container.lastFrames.clear()
        backend.pause()
        panel?.fade(scope, visible = false, ms = BookPlan.screenFadeMs(fadeIn = false, reduceMotion = reduceMotion))
        updateSwing(SwingState(reduceMotion = swing.reduceMotion))
        updateDisplay(DisplayState(reduceMotion = display.reduceMotion))
        creatureModel = null
        creature = CreatureState(reduceMotion = creature.reduceMotion)
        applyCreature()
        room?.clearProps()
        props?.clear()
        lobby?.let { placeProps(it) }
    }

    @MainThread
    fun route(
        space: StoryPropsSpace,
        room: RoomSession?,
        settings: RoomPropsSettings,
    ) {
        roomSettings = settings
        if (room !== this.room) {
            this.room?.clearProps()
            this.room?.setCreature(null, creature)
            room?.setSwing(swing)
            room?.setDisplay(display)
            room?.setDisplayFallback(displayFallback)
            room?.setCreatureBakedFire(bakedFire)
            this.room = room
        } else if (space == storySpace) {
            return
        }
        storySpace = space
        if (storyMode) storySet?.let { placeStory(it) }
        applyCreature()
    }

    @MainThread
    fun replaceRoomProps(settings: RoomPropsSettings): Boolean {
        roomSettings = settings
        val set = storySet ?: return false
        val room = room ?: return false
        if (!storyMode || storySpace != StoryPropsSpace.ROOM) return false
        room.place(set.key, set.set, set.props, set.catalog, set.runId, anchor, metersPerDp, settings, replace = true, layout = layout)
        return true
    }

    private fun placeStory(set: PropSet) {
        val room = room
        when {
            storySpace == StoryPropsSpace.ROOM && room != null -> {
                dropWindowProps()
                room.place(set.key, set.set, set.props, set.catalog, set.runId, anchor, metersPerDp, roomSettings, layout = layout)
            }
            storySpace == StoryPropsSpace.HOLD -> {
                dropWindowProps()
                room?.clearProps()
            }
            else -> {
                room?.clearProps()
                placeProps(set)
            }
        }
    }

    private fun dropWindowProps() {
        pendingProps = null
        props?.clear()
    }

    @MainThread
    fun cue(cue: ClipCue, asset: ClipAsset) = clipController.cue(cue, ClipMedia(asset.video, asset.thumbnail))

    @MainThread
    fun setTheme(theme: UiTheme) {
        if (theme == this.theme) return
        this.theme = theme
        applyTheme()
    }

    @MainThread
    private fun setLayout(next: TheaterLayout) {
        if (next == layout) return
        layout = next
        book?.setLayout(next)
        val panel = panel
        val resized = panel?.setGeometry(TheaterGeometry.videoPanel(next, metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ(), theme.screenCornerDp))
        CyLog.evt(
            "screen_size",
            "size" to next.size.name,
            "w_dp" to next.screenWidthDp,
            "h_dp" to next.screenHeightDp,
            "console_max_dp" to next.consoleHeightDp,
        )
        if (panel != null) {
            CyLog.evt("video_panel_resized", "ok" to resized, "w_m" to panel.geometry.widthM, "h_m" to panel.geometry.heightM, "y_m" to panel.geometry.center.y)
        }
        val windowSet = if (storyMode) storySet?.takeIf { storySpace == StoryPropsSpace.WINDOW } else lobby
        if (windowSet != null) {
            props?.clear()
            placeProps(windowSet)
        }
    }

    private fun applyTheme() {
        val panel = panel ?: return
        val cornerM = TheaterGeometry.videoPanel(layout, metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ(), theme.screenCornerDp).cornerRadiusM
        val ok = panel.setCorner(cornerM)
        CyLog.evt("video_panel_corner", "theme" to theme.name, "corner_dp" to theme.screenCornerDp, "ok" to ok)
    }

    @MainThread
    fun swing(wanted: Boolean) = updateSwing(swing.copy(wanted = wanted))

    @MainThread
    fun creature(act: CreatureAct) = updateCreature(creature.copy(act = act))

    @MainThread
    fun display(on: Boolean) = updateDisplay(display.copy(on = on))

    @MainThread
    fun setDisplayFallback(on: Boolean) {
        displayFallback = on
        props?.forceDisplayFallback = on
        room?.setDisplayFallback(on)
    }

    @MainThread
    fun setCreatureBakedFire(on: Boolean) {
        bakedFire = on
        room?.setCreatureBakedFire(on)
    }

    fun pause(reason: String) {
        runPaused = true
        clipController.pause(reason)
        updateSwing(swing.copy(paused = true))
        updateDisplay(display.copy(paused = true))
        updateCreature(creature.copy(paused = true))
    }

    fun resume(reason: String) {
        runPaused = false
        if (!clipHeld) clipController.resume(reason)
        updateSwing(swing.copy(paused = false))
        updateDisplay(display.copy(paused = false))
        updateCreature(creature.copy(paused = false))
    }

    @MainThread
    fun holdClip(on: Boolean) {
        if (on == clipHeld) return
        clipHeld = on
        CyLog.evt("video_hold", "on" to on, "run_paused" to runPaused)
        if (on) clipController.pause(CLIP_HOLD_REASON) else if (!runPaused) clipController.resume(CLIP_HOLD_REASON)
    }

    suspend fun runProbe(onStatus: (String) -> Unit): List<ProbeResult> {
        clipController.detach()
        return VideoProbe(context, backend, container.clock).run(onStatus)
    }

    fun dispose() {
        clipController.stop()
        props?.dispose()
        book?.dispose()
        book = null
        room = null
    }

    private fun updateSwing(next: SwingState) {
        swing = next
        props?.setSwing(next)
        room?.setSwing(next)
    }

    private fun updateDisplay(next: DisplayState) {
        display = next
        props?.setDisplay(next)
        room?.setDisplay(next)
    }

    private fun updateCreature(next: CreatureState) {
        if (next == creature) return
        creature = next
        applyCreature()
    }

    private fun applyCreature() {
        val model = creatureModel?.takeIf { storyMode }
        if (model != null && storySpace == StoryPropsSpace.WINDOW && creatureSkipped != model) {
            creatureSkipped = model
            CyLog.evt("creature_skipped", "model" to model, "reason" to "no_room")
        }
        room?.setCreature(model?.takeIf { storySpace == StoryPropsSpace.ROOM }, creature)
    }

    private fun placeProps(set: PropSet) {
        val renderer = props
        if (renderer == null) {
            pendingProps = set
        } else {
            renderer.place(set.key, set.set, set.props, set.catalog, PropLayout.Window(metersPerDp, layout), set.runId)
        }
    }

    private companion object {
        const val CLIP_HOLD_REASON = "MINIGAME"
        const val LOBBY_KEY = "lobby"
        const val STORY_SET = "story"
        const val ANCHOR_NAME = "theater_anchor"
    }
}
