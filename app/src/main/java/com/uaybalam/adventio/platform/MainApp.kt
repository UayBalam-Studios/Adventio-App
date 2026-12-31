package com.uaybalam.adventio.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.ui.stages.room.AdventioRoom
import com.uaybalam.adventio.ui.theme.AdventioTheme
import com.uaybalam.adventio.ui.windows.theater.AdventioWindow

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            AdventioTheme {
                AdventioWindow(
                    Modifier.windowConstraints(width = TheaterConfig.windowWidthDp().dp, height = TheaterConfig.windowHeightDp().dp),
                )
            }
        }
        Stage(id = RoomConfig.STAGE_ID) { AdventioRoom() }
    }
