package com.uaybalam.adventio.core.video

sealed interface OverlayCommand {
    data class Thumb(val thumbnailPath: String?, val visible: Boolean, val fadeMs: Long) : OverlayCommand

    data class Black(val alpha: Float, val fadeMs: Long) : OverlayCommand

    data class GrayPrepare(val videoPath: String) : OverlayCommand

    data class GrayFade(val fadeMs: Long) : OverlayCommand

    data object GrayClear : OverlayCommand
}
