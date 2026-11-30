package id.bangsadigital.riosense.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.content.Context
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.launcher.MediaSessionBridge

/**
 * A system status (default launcher, notification access, ...) re-checked on every ON_RESUME,
 * so the UI updates as soon as the user returns from a system settings page.
 */
@Composable
fun rememberStatusOnResume(check: (Context) -> Boolean): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var value by remember { mutableStateOf(check(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) value = check(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return value
}

/** Live "is RioSense the default launcher?" state. */
@Composable
fun rememberIsDefaultLauncher(): Boolean =
    rememberStatusOnResume { InstalledAppsRepository.isRioSenseDefaultLauncher(it) }

/** Live "does RioSense have notification access for media controls?" state. */
@Composable
fun rememberHasMediaAccess(): Boolean =
    rememberStatusOnResume { MediaSessionBridge.hasListenerPermission(it) }
