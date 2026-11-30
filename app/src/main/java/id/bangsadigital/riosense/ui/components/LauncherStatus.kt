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
import id.bangsadigital.riosense.launcher.InstalledAppsRepository

/**
 * Live "is RioSense the default launcher?" state. Re-checked on every ON_RESUME so the UI
 * updates as soon as the user returns from the system Home-app settings.
 */
@Composable
fun rememberIsDefaultLauncher(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isDefault by remember {
        mutableStateOf(InstalledAppsRepository.isRioSenseDefaultLauncher(context))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefault = InstalledAppsRepository.isRioSenseDefaultLauncher(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isDefault
}
