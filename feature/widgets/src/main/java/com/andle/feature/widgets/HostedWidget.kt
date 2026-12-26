package com.andle.feature.widgets

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.platform.widgets.WidgetHostManager

/**
 * Embeds a real Android widget hosted by AppWidgetHost. Third-party widgets keep their own
 * lifecycle; Andle only provides the host container. When the widget is no longer bound (its app
 * was uninstalled, or the host lost it) a short note is shown instead of an empty box.
 */
@Composable
fun HostedWidget(
    appWidgetId: Int,
    widgetHostManager: WidgetHostManager,
    modifier: Modifier = Modifier,
) {
    val available = remember(appWidgetId) { widgetHostManager.isAvailable(appWidgetId) }
    if (!available) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Widget unavailable",
                style = MaterialTheme.typography.bodySmall,
                color = AndleTheme.colors.onWallpaper.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            widgetHostManager.createHostView(appWidgetId) ?: View(context)
        },
    )
}
