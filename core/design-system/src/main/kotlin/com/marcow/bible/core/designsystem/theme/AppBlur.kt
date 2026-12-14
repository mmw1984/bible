package com.marcow.bible.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState

/**
 * Whether the app draws its frosted surfaces with a real blur.
 *
 * `AppControlSurface` consults this, and it is the native equivalent of the
 * `AppSettingsScope.state.navbarStyle == AppNavBarStyle.materialBlur` check in `AppControlSurface`
 * on the Flutter side. The host supplies it from the stored setting; the default is on, because
 * blur is the Flutter default (`AppNavBarStyle.materialBlur`).
 */
val LocalAppBlurEnabled = staticCompositionLocalOf { true }

val appBlurEnabled: Boolean
    @Composable
    get() = LocalAppBlurEnabled.current

/**
 * The window's Haze source, supplied by the app shell.
 *
 * Controls read this rather than owning a source themselves: a blur has to sample the screen
 * underneath the control, and only the shell can mark that screen as the source. Null is the
 * fallback for previews and tests, where the translucent tint alone is used.
 */
val LocalAppHazeState = compositionLocalOf<HazeState?> { null }
