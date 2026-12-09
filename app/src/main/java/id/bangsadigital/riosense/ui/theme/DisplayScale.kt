package id.bangsadigital.riosense.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Computes a gentle DPI scale multiplier for 9-inch+ landscape Android Head Units
 * while keeping phone layouts untouched (1.0f).
 */
fun computeHeadUnitUiScale(context: Context): Float {
    val dm = context.resources.displayMetrics
    val d = dm.density.coerceAtLeast(0.75f)
    val shortDp = minOf(dm.widthPixels, dm.heightPixels) / d
    val longDp = maxOf(dm.widthPixels, dm.heightPixels) / d
    if (shortDp <= 460f || longDp <= 780f) return 1.0f
    return minOf(shortDp / 465f, longDp / 820f).coerceIn(1.0f, 1.48f)
}

@Composable
fun rememberHeadUnitScaledDensity(): Density {
    val context = LocalContext.current
    val baseDensity = LocalDensity.current
    val scale = remember(context, baseDensity.density) { computeHeadUnitUiScale(context) }
    return remember(baseDensity, scale) {
        Density(density = baseDensity.density * scale, fontScale = baseDensity.fontScale)
    }
}
