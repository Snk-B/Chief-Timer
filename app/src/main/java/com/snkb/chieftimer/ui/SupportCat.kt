package com.snkb.chieftimer.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.view.HapticFeedbackConstants
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.snkb.chieftimer.R
import kotlinx.coroutines.launch

/** Animated pixel cat at the bottom of the Support page. Tap to hop and tilt (Android 9+). */
@Composable
internal fun SupportCat() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val hop = remember { Animatable(0f) }
    val tilt = remember { Animatable(0f) }
    var taps by remember { mutableIntStateOf(0) }
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AndroidView(
            modifier = Modifier.size(132.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    taps++
                    val side = if (taps % 2 == 0) 1f else -1f
                    scope.launch {
                        hop.snapTo(0f)
                        hop.animateTo(14f, tween(90))
                        hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f))
                    }
                    scope.launch {
                        tilt.snapTo(9f * side)
                        tilt.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = 300f))
                    }
                }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.3f, 1f)
                    rotationZ = tilt.value
                    translationY = -hop.value * density
                },
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.FIT_END
                    contentDescription = null
                    runCatching {
                        val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.resources, R.raw.support_cat))
                        setImageDrawable(d)
                        if (d is AnimatedImageDrawable) {
                            d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            d.start()
                        }
                    }
                }
            },
        )
        Text(
            stringResource(R.string.support_cat_thanks),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 20.dp),
        )
    }
}
