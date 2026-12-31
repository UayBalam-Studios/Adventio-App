package com.uaybalam.adventio.ui.windows.theater

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.layout.DepthAlignment
import com.pico.spatial.ui.foundation.layout.alignDepth
import com.pico.spatial.ui.foundation.layout.requiredDepth
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.ecs.book.BOOK_PAGE_LEFT
import com.uaybalam.adventio.ecs.book.BOOK_PAGE_RIGHT
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AdventioApp
import com.uaybalam.adventio.ui.common.LocalBitmapCache
import com.uaybalam.adventio.ui.theme.AdventioGenreTheme
import com.uaybalam.adventio.ui.theme.AdventioReading
import com.uaybalam.adventio.ui.windows.theater.book.BookPanel
import com.uaybalam.adventio.ui.windows.theater.book.PageSide
import java.util.Locale

@Composable
fun AdventioWindow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as AdventioApp).container }
    val viewModel = container.theaterViewModel
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val session = remember { TheaterSession(container, scope) }
    val overlay by session.overlay.collectAsStateWithLifecycle()

    DisposableEffect(session) {
        viewModel.attach(session)
        onDispose {
            if (context.findActivity()?.isChangingConfigurations != true) viewModel.onWindowClosed(session)
            viewModel.detach(session)
            session.dispose()
        }
    }
    val navigator = LocalSpatialNavigator.current
    DisposableEffect(navigator) {
        viewModel.attachStageDoor(navigator)
        onDispose { viewModel.detachStageDoor(navigator) }
    }
    WindowLifecycleEffect(onForeground = viewModel::onLifecycle)
    LaunchedEffect(Unit) { viewModel.onWindowShown() }
    val storyId = state.story?.header?.storyId
    LaunchedEffect(storyId) { if (storyId != null) viewModel.onStoryShown() }

    val width = theaterDp(TheaterConfigCore.WINDOW_WIDTH_DP)
    val height = theaterDp(TheaterConfigCore.WINDOW_HEIGHT_DP)
    val layout = TheaterLayout.of(state.settings.screenSize)
    Box(modifier = modifier.size(width, height)) {
        TheaterSpatialView(session, Modifier.fillMaxSize()) { side ->
            BookPanel(side, session.bookPanels, session.bookLayers, viewModel.state, container.bitmapCache, viewModel::onEvent)
        }
        AdventioReading(textScale = state.settings.textScale, reduceMotion = state.settings.reduceMotion, bitmaps = container.bitmapCache) {
            AdventioGenreTheme(state.uiTheme()) {
                ScreenArea(
                    state = state,
                    overlay = overlay,
                    debug = container.debugHooks.enabled,
                    onEvent = viewModel::onEvent,
                    modifier =
                        Modifier
                            .offset(x = theaterDp(layout.screenLeftDp), y = theaterDp(layout.screenTopDp))
                            .size(theaterDp(layout.screenWidthDp), theaterDp(layout.screenHeightDp)),
                )
                ConsoleArea(
                    state = state,
                    onEvent = viewModel::onEvent,
                    modifier =
                        Modifier
                            .offset(x = theaterDp(layout.consoleLeftDp), y = theaterDp(layout.consoleTopDp))
                            .width(theaterDp(TheaterConfigCore.CONSOLE_WIDTH_DP))
                            .heightIn(max = theaterDp(layout.consoleHeightDp)),
                )
            }
        }
    }
}

@Composable
private fun TheaterSpatialView(
    session: TheaterSession,
    modifier: Modifier,
    page: @Composable (PageSide) -> Unit,
) {
    val converter = LocalPhysicalLengthConverter.current
    val metersPerDp = remember(converter) { converter.dpToLength(METERS_PER_DP_PROBE.dp, LengthUnit.Meters) / METERS_PER_DP_PROBE }
    Box(modifier = modifier.alignDepth(DepthAlignment.DepthBack)) {
        SpatialView(
            modifier = Modifier.fillMaxSize().requiredDepth(0.dp),
            attachments = {
                AttachmentPanel(BOOK_PAGE_LEFT) { page(PageSide.LEFT) }
                AttachmentPanel(BOOK_PAGE_RIGHT) { page(PageSide.RIGHT) }
            },
            initial = { content, attachments ->
                CyLog.evt("meters_per_dp", "value" to String.format(Locale.US, "%.6f", metersPerDp))
                session.onSpatialViewReady(content, metersPerDp, attachments)
            },
        )
    }
}

@Composable
private fun WindowLifecycleEffect(onForeground: (Boolean) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onForeground)
    DisposableEffect(owner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> callback(true)
                    Lifecycle.Event.ON_STOP -> callback(false)
                    else -> Unit
                }
            }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

private fun theaterDp(value: Float): Dp = (value * TheaterConfig.SCALE).dp

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private const val METERS_PER_DP_PROBE = 1000f
