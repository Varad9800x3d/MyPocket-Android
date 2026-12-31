package com.github.varad9800x3d.mypocket

import android.annotation.TargetApi
import android.graphics.Rect
import android.view.WindowInsets

/** The space a camera notch or hole takes (Android 9 and newer). */
@TargetApi(28)
internal fun cutout(insets: WindowInsets): Rect {
    val notch = insets.displayCutout ?: return Rect()
    return Rect(notch.safeInsetLeft, notch.safeInsetTop, notch.safeInsetRight, notch.safeInsetBottom)
}
