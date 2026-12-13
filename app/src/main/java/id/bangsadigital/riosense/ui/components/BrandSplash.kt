package id.bangsadigital.riosense.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import id.bangsadigital.riosense.R
import id.bangsadigital.riosense.model.TopBarBrandLogo
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.delay

/** When to play the RioSense logo splash (see MainActivity): user toggle + smart boot/wake detection. */
object SplashPolicy {
    private const val PREFS = "riosense_persistent_state"
    private const val KEY_ENABLED = "brand_splash_enabled"
    /** A cold start this soon after the HU booted means the HU's own boot logo was just shown. */
    const val JUST_BOOTED_MS = 3 * 60_000L
    /** Screen must have been off at least this long to count as "engine off -> on" (not a quick blank). */
    const val MIN_SLEEP_MS = 60_000L

    private val _enabled = kotlinx.coroutines.flow.MutableStateFlow(true)
    val enabled: kotlinx.coroutines.flow.StateFlow<Boolean> = _enabled

    fun init(context: android.content.Context) {
        _enabled.value = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(context: android.content.Context, value: Boolean) {
        _enabled.value = value
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
    }
}

/**
 * Brand logo splash, replayed each time [showToken] changes to a new non-zero value.
 * It is an overlay — the dashboard is already live underneath, so nothing waits for it — and the image
 * leaves composition afterwards (its bitmap is released).
 */
@Composable
fun BrandSplashOverlay(
    showToken: Long,
    brandLogo: TopBarBrandLogo = TopBarBrandLogo.RIOSENSE
) {
    var visible by remember { mutableStateOf(showToken > 0L) }
    LaunchedEffect(showToken) {
        if (showToken > 0L) {
            visible = true
            delay(1_100L)
            visible = false
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(0)),
        exit = fadeOut(tween(420))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianColors.DeepObsidian),
            contentAlignment = Alignment.Center
        ) {
            val logoState = remember(showToken) {
                MutableTransitionState(false).apply { targetState = true }
            }
            AnimatedVisibility(
                visibleState = logoState,
                enter = fadeIn(tween(380)) + scaleIn(initialScale = 0.94f, animationSpec = tween(520))
            ) {
                val (resId, label, widthFraction) = when (brandLogo) {
                    TopBarBrandLogo.RIOSENSE -> Triple(R.drawable.riosense_splash, "RioSense", 0.38f)
                    TopBarBrandLogo.KIA_CLASSIC -> Triple(R.drawable.ic_kia_classic, "Kia", 0.26f)
                    TopBarBrandLogo.KIA_MODERN -> Triple(R.drawable.ic_kia_modern, "Kia", 0.36f)
                }
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(widthFraction)
                )
            }
        }
    }
}
